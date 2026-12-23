package com.aura.app.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import com.aura.core.Tool
import com.aura.core.ToolCatalog
import com.aura.core.ToolResult
import com.aura.core.ToolSpec

private const val MAX_TIMER_SECONDS = 24 * 3600

/**
 * alarm.set and timer.set. Both only open the clock app with the values filled in. Some clock apps save at once and
 * some wait for the user, and AURA cannot tell which, so the result is HandedOff, never Success, and AURA never claims an alarm exists. The label is never logged.
 */
fun clockTools(context: Context, isForeground: () -> Boolean): List<Tool> = listOf(
    ClockTool(ToolCatalog.byName("alarm.set")!!) { args -> setAlarm(context, isForeground, args) },
    ClockTool(ToolCatalog.byName("timer.set")!!) { args -> setTimer(context, isForeground, args) },
)

private class ClockTool(override val spec: ToolSpec, private val run: suspend (Map<String, String>) -> ToolResult) : Tool {
    override suspend fun execute(args: Map<String, String>): ToolResult = run(args)
}

private fun digits(text: String?): Int? = text?.trim()?.takeIf { it.isNotEmpty() && it.length <= 6 && it.all(Char::isDigit) }?.toIntOrNull()

private fun cleanLabel(text: String?): String = (text ?: "").filter { !it.isISOControl() }.trim().take(60)

private fun setAlarm(context: Context, isForeground: () -> Boolean, args: Map<String, String>): ToolResult {
    val hour = digits(args["hour"])?.takeIf { it in 0..23 }
        ?: return ToolResult.Failure("Argument 'hour' must be a whole number from 0 to 23, digits only.")
    val minute = digits(args["minute"])?.takeIf { it in 0..59 }
        ?: return ToolResult.Failure("Argument 'minute' must be a whole number from 0 to 59, digits only.")
    if (!isForeground()) return ToolResult.Failure("AURA must be on screen to open the clock", retryable = true)
    val intent = Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR, hour)
        .putExtra(AlarmClock.EXTRA_MINUTES, minute)
        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    cleanLabel(args["label"]).takeIf { it.isNotEmpty() }?.let { intent.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
    return try {
        context.startActivity(intent)
        ToolResult.HandedOff("Clock app opened with an alarm for %02d:%02d. AURA cannot see whether it was saved; check it there.".format(hour, minute))
    } catch (e: ActivityNotFoundException) {
        ToolResult.Failure("No clock app is available")
    }
}

private fun setTimer(context: Context, isForeground: () -> Boolean, args: Map<String, String>): ToolResult {
    val seconds = digits(args["seconds"])?.takeIf { it in 1..MAX_TIMER_SECONDS }
        ?: return ToolResult.Failure("Argument 'seconds' must be a whole number from 1 to $MAX_TIMER_SECONDS, digits only.")
    if (!isForeground()) return ToolResult.Failure("AURA must be on screen to open the clock", retryable = true)
    val intent = Intent(AlarmClock.ACTION_SET_TIMER)
        .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    cleanLabel(args["label"]).takeIf { it.isNotEmpty() }?.let { intent.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
    return try {
        context.startActivity(intent)
        ToolResult.HandedOff("Clock app opened with a timer for $seconds seconds. AURA cannot see whether it started; check it there.")
    } catch (e: ActivityNotFoundException) {
        ToolResult.Failure("No clock app is available")
    }
}
