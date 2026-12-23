package com.aura.app.ui

import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Icon
import com.aura.core.CustomIcon
import com.aura.core.IconShape
import com.aura.core.corners
import java.io.File

private const val SHORTCUT_ID = "custom-icon"
private const val TILE = "#0E0E0E"

/** The one icon the user makes themselves. Kept as the drawing text in a private file; no image leaves the device. */
internal object CustomIconStore {
    private fun file(context: Context) = File(context.filesDir, "custom_icon.txt")

    fun load(context: Context): CustomIcon? = runCatching { CustomIcon.parse(file(context).readText()) }.getOrNull()

    /** True when the drawing is on disk; false leaves the previous icon untouched. */
    fun save(context: Context, icon: CustomIcon): Boolean = try {
        write(context, icon)
        true
    } catch (e: java.io.IOException) {
        false
    }

    private fun write(context: Context, icon: CustomIcon) {
        val target = file(context)
        val temp = File(target.path + ".tmp")
        temp.writeText(icon.toText())
        try {
            java.nio.file.Files.move(temp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        } catch (e: java.io.IOException) {
            temp.delete()
            throw e
        }
    }

    /** Draws the icon on the dark tile; [size] is in pixels and the grid is 108 units. */
    fun render(icon: CustomIcon, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.parseColor(TILE))
        val k = size / CustomIcon.GRID.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (s in icon.shapes) {
            paint.color = android.graphics.Color.argb(if (s.faint) 90 else 255, 255, 255, 255)
            when (s) {
                is IconShape.Circle -> { paint.style = Paint.Style.FILL; canvas.drawCircle(s.cx.toFloat() * k, s.cy.toFloat() * k, s.r.toFloat() * k, paint) }
                is IconShape.Ring -> {
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = s.width.toFloat() * k
                    canvas.drawCircle(s.cx.toFloat() * k, s.cy.toFloat() * k, s.r.toFloat() * k, paint)
                }
                is IconShape.Arc -> {
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = s.width.toFloat() * k; paint.strokeCap = Paint.Cap.ROUND
                    val r = s.r.toFloat() * k
                    val oval = RectF(s.cx.toFloat() * k - r, s.cy.toFloat() * k - r, s.cx.toFloat() * k + r, s.cy.toFloat() * k + r)
                    canvas.drawArc(oval, s.start.toFloat(), s.sweep.toFloat(), false, paint)
                    paint.strokeCap = Paint.Cap.BUTT
                }
                is IconShape.Line -> {
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = s.width.toFloat() * k; paint.strokeCap = Paint.Cap.ROUND
                    canvas.drawLine(s.x1.toFloat() * k, s.y1.toFloat() * k, s.x2.toFloat() * k, s.y2.toFloat() * k, paint)
                    paint.strokeCap = Paint.Cap.BUTT
                }
                is IconShape.Star, is IconShape.Poly, is IconShape.Heart -> {
                    paint.style = Paint.Style.FILL
                    val path = android.graphics.Path()
                    s.corners().forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x.toFloat() * k, y.toFloat() * k) else path.lineTo(x.toFloat() * k, y.toFloat() * k) }
                    path.close()
                    paint.strokeJoin = Paint.Join.ROUND
                    canvas.drawPath(path, paint)
                }
                is IconShape.Hole -> {
                    paint.style = Paint.Style.FILL
                    paint.color = android.graphics.Color.parseColor(TILE)
                    canvas.drawCircle(s.cx.toFloat() * k, s.cy.toFloat() * k, s.r.toFloat() * k, paint)
                }
                is IconShape.Box -> {
                    paint.style = Paint.Style.FILL
                    val rect = RectF(s.x.toFloat() * k, s.y.toFloat() * k, (s.x + s.w).toFloat() * k, (s.y + s.h).toFloat() * k)
                    val r = minOf(s.radius.toFloat() * k, rect.width() / 2, rect.height() / 2)
                    canvas.drawRoundRect(rect, r, r, paint)
                }
                is IconShape.Frame -> {
                    paint.style = Paint.Style.STROKE; paint.strokeWidth = s.width.toFloat() * k
                    val rect = RectF(s.x.toFloat() * k, s.y.toFloat() * k, (s.x + s.w).toFloat() * k, (s.y + s.h).toFloat() * k)
                    val r = minOf(s.radius.toFloat() * k, rect.width() / 2, rect.height() / 2)
                    canvas.drawRoundRect(rect, r, r, paint)
                }
            }
        }
        return bitmap
    }

    fun canPin(context: Context): Boolean =
        context.getSystemService(ShortcutManager::class.java)?.isRequestPinShortcutSupported == true

    /**
     * Puts the icon on the home screen as a shortcut that opens AURA. The first time the launcher asks the
     * user to confirm; after that the same shortcut is updated in place, so it can change any number of times.
     * Returns true when the launcher was asked or an existing shortcut was updated.
     */
    fun pin(context: Context, icon: CustomIcon): Boolean {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
        // Opens the activity itself, not whichever icon alias is on now, so it keeps working when the preset icon changes.
        val launch = android.content.Intent(android.content.Intent.ACTION_MAIN)
            .setComponent(android.content.ComponentName(context.packageName, "com.aura.app.MainActivity"))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        val info = ShortcutInfo.Builder(context, SHORTCUT_ID)
            .setShortLabel("AURA")
            .setIcon(Icon.createWithAdaptiveBitmap(render(icon, 432)))
            .setIntent(launch)
            .build()
        if (manager.pinnedShortcuts.any { it.id == SHORTCUT_ID }) {
            return manager.updateShortcuts(listOf(info))
        }
        if (!manager.isRequestPinShortcutSupported) return false
        return manager.requestPinShortcut(info, null)
    }

    fun isPinned(context: Context): Boolean =
        context.getSystemService(ShortcutManager::class.java)?.pinnedShortcuts?.any { it.id == SHORTCUT_ID } == true
}
