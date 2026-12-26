package com.aura.app.tools

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.provider.ContactsContract.PhoneLookup
import android.content.pm.PackageManager
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.aura.core.Tool
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import com.aura.core.ToolSpec

/**
 * phone.dial and messaging.prepare_message. Both only hand off to another app:
 * the user presses call or send, so results are HandedOff, never Success.
 * Message text and numbers are never logged.
 */
fun commsTools(context: Context, isForeground: () -> Boolean): List<Tool> = listOf(
    CommsLambdaTool(ToolCatalog.byName("phone.dial")!!, context) { args -> dial(context, isForeground, args) },
    CommsLambdaTool(ToolCatalog.byName("messaging.prepare_message")!!, context) { args ->
        prepareMessage(context, isForeground, args)
    },
)

private class CommsLambdaTool(
    override val spec: ToolSpec,
    private val context: Context,
    private val run: suspend (Map<String, String>) -> ToolResult,
) : Tool {
    /** Shows who, which number and the exact words before approval, so a real but wrong number or text is visible. */
    override suspend fun describe(args: Map<String, String>): String? = withContext(Dispatchers.IO) {
        val number = (args["number"] ?: args["recipient"])?.trim() ?: return@withContext null
        val name = if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) null else {
            val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }
        val who = if (name == null) "$number (not in your contacts)" else "${oneLine(name)}, $number"
        val body = args["body"]?.let { "\nMessage: " + oneLine(it).take(300) }.orEmpty()
        val via = args["app"]?.trim()?.lowercase()?.takeIf { it == "whatsapp" }?.let { "\nApp: WhatsApp" }.orEmpty()
        "To: $who$via$body"
    }

    override suspend fun execute(args: Map<String, String>): ToolResult = run(args)
}

private fun dial(context: Context, isForeground: () -> Boolean, args: Map<String, String>): ToolResult {
    val number = args["number"]?.trim().orEmpty()
    if (!isValidPhone(number)) {
        return ToolResult.Failure("Number must contain only digits, spaces, and + - ( )")
    }
    if (!isForeground()) {
        return ToolResult.Failure("AURA must be on screen to open the dialer", retryable = true)
    }
    val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", dialable(number), null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        ToolResult.HandedOff("Dialer opened. You press call.")
    } catch (e: ActivityNotFoundException) {
        ToolResult.Failure("No dialer app is available")
    }
}

private fun prepareMessage(context: Context, isForeground: () -> Boolean, args: Map<String, String>): ToolResult {
    val recipient = args["recipient"]?.trim().orEmpty()
    if (!isValidPhone(recipient)) {
        return ToolResult.Failure("Recipient must be a phone number with country code")
    }
    val body = args["body"].orEmpty()
    if (body.isBlank()) return ToolResult.Failure("Message body is empty")

    val app = args["app"]?.trim()?.lowercase().orEmpty().ifEmpty { "sms" }
    val intent: Intent
    val label: String
    when (app) {
        "whatsapp" -> {
            // wa.me takes digits only, no '+'.
            val digits = recipient.filter { it.isDigit() }
            if (digits.isEmpty()) return ToolResult.Failure("Recipient must contain digits")
            val uri = Uri.parse("https://wa.me/$digits?text=${Uri.encode(body)}")
            // Naming the app means a missing WhatsApp fails here instead of opening the link in a browser and reporting a draft.
            intent = Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp")
            label = "WhatsApp"
        }
        "sms" -> {
            intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", dialable(recipient), null))
                .putExtra("sms_body", body)
            label = "SMS"
        }
        else -> return ToolResult.Failure("Unsupported app. Use whatsapp or sms")
    }

    if (!isForeground()) {
        return ToolResult.Failure("AURA must be on screen to open a message", retryable = true)
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        ToolResult.HandedOff("Draft opened in $label. You press send.")
    } catch (e: ActivityNotFoundException) {
        ToolResult.Failure("No $label app is available")
    }
}

private val PHONE_PATTERN = Regex("[0-9+\\-() ]+")

/** Digits, spaces, + - ( ) only, with at least one digit and a sane length. */
private fun isValidPhone(number: String): Boolean =
    number.length in 1..32 && PHONE_PATTERN.matches(number) && number.any { it.isDigit() }

/** Keeps only the characters a tel:/smsto: URI should carry. */
private fun dialable(number: String): String = number.filter { it.isDigit() || it == '+' }
