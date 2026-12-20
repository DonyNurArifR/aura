package com.aura.app.tools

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
    CommsLambdaTool(ToolCatalog.byName("phone.dial")!!) { args -> dial(context, isForeground, args) },
    CommsLambdaTool(ToolCatalog.byName("messaging.prepare_message")!!) { args ->
        prepareMessage(context, isForeground, args)
    },
)

private class CommsLambdaTool(
    override val spec: ToolSpec,
    private val run: suspend (Map<String, String>) -> ToolResult,
) : Tool {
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
            intent = Intent(Intent.ACTION_VIEW, uri)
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
