package com.aura.core

import kotlin.math.max
import kotlin.math.min

/**
 * An icon the user describes and the on-device model draws. The model never writes code or markup:
 * it writes one shape per line from a short fixed list, and only numbers that pass the checks
 * below are kept. Everything is white on the dark tile, on a 108 x 108 grid.
 */
sealed interface IconShape {
    val faint: Boolean

    data class Circle(val cx: Double, val cy: Double, val r: Double, override val faint: Boolean) : IconShape
    data class Ring(val cx: Double, val cy: Double, val r: Double, val width: Double, override val faint: Boolean) : IconShape
    /** [start] is in degrees clockwise from 3 o'clock. */
    data class Arc(val cx: Double, val cy: Double, val r: Double, val start: Double, val sweep: Double, val width: Double, override val faint: Boolean) : IconShape
    data class Line(val x1: Double, val y1: Double, val x2: Double, val y2: Double, val width: Double, override val faint: Boolean) : IconShape
    /** A filled star. */
    data class Star(val cx: Double, val cy: Double, val r: Double, val points: Int, override val faint: Boolean) : IconShape
    /** A filled regular polygon: 3 is a triangle, 4 a diamond, 6 a hexagon. [rotation] is in degrees. */
    data class Poly(val cx: Double, val cy: Double, val r: Double, val sides: Int, val rotation: Double, override val faint: Boolean) : IconShape
    /** A filled heart, [r] is half its width. */
    data class Heart(val cx: Double, val cy: Double, val r: Double, override val faint: Boolean) : IconShape
    /** A disc in the tile's own colour, drawn on top of what came before: it cuts a hole, which makes a crescent. */
    data class Hole(val cx: Double, val cy: Double, val r: Double) : IconShape { override val faint get() = false }
    data class Box(val x: Double, val y: Double, val w: Double, val h: Double, val radius: Double, override val faint: Boolean) : IconShape
    data class Frame(val x: Double, val y: Double, val w: Double, val h: Double, val radius: Double, val width: Double, override val faint: Boolean) : IconShape
}

/** The corner points of a [IconShape.Star] or [IconShape.Poly], so each platform only has to fill a polygon. */
fun IconShape.corners(): List<Pair<Double, Double>> = when (this) {
    is IconShape.Star -> (0 until points * 2).map { i ->
        val angle = Math.toRadians(-90.0 + i * 180.0 / points)
        val radius = if (i % 2 == 0) r else r * 0.45
        (cx + radius * Math.cos(angle)) to (cy + radius * Math.sin(angle))
    }
    is IconShape.Poly -> (0 until sides).map { i ->
        val angle = Math.toRadians(-90.0 + rotation + i * 360.0 / sides)
        (cx + r * Math.cos(angle)) to (cy + r * Math.sin(angle))
    }
    is IconShape.Heart -> (0 until 48).map { i ->
        val t = i * 2 * Math.PI / 48
        val x = 16 * Math.pow(Math.sin(t), 3.0)
        val y = -(13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t))
        (cx + x * r / 16) to (cy + y * r / 16 + r * 0.08)
    }
    else -> emptyList()
}

data class CustomIcon(val shapes: List<IconShape>) {
    /** The icon as the lines the model writes, so it can be stored and read back through [parse]. */
    fun toText(): String = shapes.joinToString("\n") { s ->
        val tail = if (s.faint) " faint" else ""
        when (s) {
            is IconShape.Circle -> "circle ${n(s.cx)} ${n(s.cy)} ${n(s.r)}"
            is IconShape.Ring -> "ring ${n(s.cx)} ${n(s.cy)} ${n(s.r)} ${n(s.width)}"
            is IconShape.Arc -> "arc ${n(s.cx)} ${n(s.cy)} ${n(s.r)} ${n(s.start)} ${n(s.sweep)} ${n(s.width)}"
            is IconShape.Line -> "line ${n(s.x1)} ${n(s.y1)} ${n(s.x2)} ${n(s.y2)} ${n(s.width)}"
            is IconShape.Star -> "star ${n(s.cx)} ${n(s.cy)} ${n(s.r)} ${s.points}"
            is IconShape.Poly -> "poly ${n(s.cx)} ${n(s.cy)} ${n(s.r)} ${s.sides} ${n(s.rotation)}"
            is IconShape.Heart -> "heart ${n(s.cx)} ${n(s.cy)} ${n(s.r)}"
            is IconShape.Hole -> "hole ${n(s.cx)} ${n(s.cy)} ${n(s.r)}"
            is IconShape.Box -> "box ${n(s.x)} ${n(s.y)} ${n(s.w)} ${n(s.h)} ${n(s.radius)}"
            is IconShape.Frame -> "frame ${n(s.x)} ${n(s.y)} ${n(s.w)} ${n(s.h)} ${n(s.radius)} ${n(s.width)}"
        } + tail
    }

    companion object {
        const val GRID = 108.0
        const val MAX_SHAPES = 16
        /** The widest the artwork may be. A launcher mask can cut the corners of the tile. */
        const val FIT = 58.0

        /** Reads the model's reply. Lines that are not a shape are ignored. Null when no shape survives. */
        fun parse(text: String): CustomIcon? {
            val shapes = text.lineSequence().mapNotNull(::line).take(MAX_SHAPES).toList()
            if (shapes.none { it !is IconShape.Hole }) return null
            return CustomIcon(fit(shapes))
        }

        private fun n(v: Double): String = if (v == Math.rint(v)) v.toLong().toString() else "%.1f".format(java.util.Locale.US, v)

        private fun line(raw: String): IconShape? {
            val words = raw.trim().trim('`', '*', '-', ' ').lowercase().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return null
            val faint = words.last() == "faint"
            val body = if (faint) words.dropLast(1) else words
            val kind = body.firstOrNull() ?: return null
            val vals = body.drop(1).map { it.toDoubleOrNull()?.takeIf(Double::isFinite) ?: return null }
            fun pos(x: Double) = x.coerceIn(0.0, GRID)
            fun size(x: Double, hi: Double) = x.coerceIn(1.0, hi)
            // A model often leaves off the last number or two. The missing ones take a plain default.
            fun v(i: Int, default: Double) = vals.getOrElse(i) { default }
            fun has(min: Int, max: Int) = vals.size in min..max
            return when (kind) {
                "circle" -> if (has(3, 3)) IconShape.Circle(pos(v(0, 0.0)), pos(v(1, 0.0)), size(v(2, 0.0), 50.0), faint) else null
                "heart" -> if (has(3, 3)) IconShape.Heart(pos(v(0, 0.0)), pos(v(1, 0.0)), size(v(2, 0.0), 50.0), faint) else null
                "hole" -> if (has(3, 3)) IconShape.Hole(pos(v(0, 0.0)), pos(v(1, 0.0)), size(v(2, 0.0), 50.0)) else null
                "ring" -> if (has(3, 4)) IconShape.Ring(pos(v(0, 0.0)), pos(v(1, 0.0)), size(v(2, 0.0), 50.0), size(v(3, 5.0), 16.0), faint) else null
                "arc" -> if (has(5, 6)) {
                    IconShape.Arc(pos(v(0, 0.0)), pos(v(1, 0.0)), size(v(2, 0.0), 50.0), v(3, 0.0) % 360.0, v(4, 90.0).coerceIn(-359.0, 359.0), size(v(5, 5.0), 16.0), faint)
                } else null
                "line" -> if (has(4, 5)) IconShape.Line(pos(v(0, 0.0)), pos(v(1, 0.0)), pos(v(2, 0.0)), pos(v(3, 0.0)), size(v(4, 5.0), 16.0), faint) else null
                "star" -> if (has(3, 4)) IconShape.Star(pos(v(0, 0.0)), pos(v(1, 0.0)), size(v(2, 0.0), 50.0), v(3, 5.0).toInt().coerceIn(4, 12), faint) else null
                "poly" -> if (has(4, 5)) IconShape.Poly(pos(v(0, 0.0)), pos(v(1, 0.0)), size(v(2, 0.0), 50.0), v(3, 3.0).toInt().coerceIn(3, 12), v(4, 0.0) % 360.0, faint) else null
                "box" -> if (has(4, 5)) IconShape.Box(pos(v(0, 0.0)), pos(v(1, 0.0)), size(v(2, 0.0), GRID), size(v(3, 0.0), GRID), v(4, 6.0).coerceIn(0.0, 50.0), faint) else null
                "frame" -> if (has(4, 6)) {
                    IconShape.Frame(pos(v(0, 0.0)), pos(v(1, 0.0)), size(v(2, 0.0), GRID), size(v(3, 0.0), GRID), v(4, 6.0).coerceIn(0.0, 50.0), size(v(5, 4.0), 16.0), faint)
                } else null
                else -> null
            }
        }

        /** Centres the artwork on the tile and shrinks it (never grows it) until it is at most [FIT] wide and tall. */
        private fun fit(shapes: List<IconShape>): List<IconShape> {
            var x0 = Double.MAX_VALUE; var y0 = Double.MAX_VALUE; var x1 = -Double.MAX_VALUE; var y1 = -Double.MAX_VALUE
            fun grow(a: Double, b: Double, c: Double, d: Double) { x0 = min(x0, a); y0 = min(y0, b); x1 = max(x1, c); y1 = max(y1, d) }
            for (s in shapes) when (s) {
                is IconShape.Circle -> grow(s.cx - s.r, s.cy - s.r, s.cx + s.r, s.cy + s.r)
                is IconShape.Ring -> (s.r + s.width / 2).let { grow(s.cx - it, s.cy - it, s.cx + it, s.cy + it) }
                is IconShape.Arc -> (s.r + s.width / 2).let { grow(s.cx - it, s.cy - it, s.cx + it, s.cy + it) }
                is IconShape.Line -> (s.width / 2).let { grow(min(s.x1, s.x2) - it, min(s.y1, s.y2) - it, max(s.x1, s.x2) + it, max(s.y1, s.y2) + it) }
                is IconShape.Star -> grow(s.cx - s.r, s.cy - s.r, s.cx + s.r, s.cy + s.r)
                is IconShape.Poly -> grow(s.cx - s.r, s.cy - s.r, s.cx + s.r, s.cy + s.r)
                is IconShape.Heart -> grow(s.cx - s.r, s.cy - s.r, s.cx + s.r, s.cy + s.r)
                is IconShape.Hole -> Unit
                is IconShape.Box -> grow(s.x, s.y, s.x + s.w, s.y + s.h)
                is IconShape.Frame -> grow(s.x - s.width / 2, s.y - s.width / 2, s.x + s.w + s.width / 2, s.y + s.h + s.width / 2)
            }
            // Holes alone draw nothing, so there is nothing to centre.
            if (x0 > x1) return shapes
            val k = min(1.0, FIT / max(max(x1 - x0, y1 - y0), 1.0))
            val dx = GRID / 2 - k * (x0 + x1) / 2
            val dy = GRID / 2 - k * (y0 + y1) / 2
            fun px(v: Double) = k * v + dx
            fun py(v: Double) = k * v + dy
            return shapes.map { s ->
                when (s) {
                    is IconShape.Circle -> s.copy(cx = px(s.cx), cy = py(s.cy), r = k * s.r)
                    is IconShape.Ring -> s.copy(cx = px(s.cx), cy = py(s.cy), r = k * s.r, width = k * s.width)
                    is IconShape.Arc -> s.copy(cx = px(s.cx), cy = py(s.cy), r = k * s.r, width = k * s.width)
                    is IconShape.Line -> s.copy(x1 = px(s.x1), y1 = py(s.y1), x2 = px(s.x2), y2 = py(s.y2), width = k * s.width)
                    is IconShape.Star -> s.copy(cx = px(s.cx), cy = py(s.cy), r = k * s.r)
                    is IconShape.Poly -> s.copy(cx = px(s.cx), cy = py(s.cy), r = k * s.r)
                    is IconShape.Heart -> s.copy(cx = px(s.cx), cy = py(s.cy), r = k * s.r)
                    is IconShape.Hole -> s.copy(cx = px(s.cx), cy = py(s.cy), r = k * s.r)
                    is IconShape.Box -> s.copy(x = px(s.x), y = py(s.y), w = k * s.w, h = k * s.h, radius = k * s.radius)
                    is IconShape.Frame -> s.copy(x = px(s.x), y = py(s.y), w = k * s.w, h = k * s.h, radius = k * s.radius, width = k * s.width)
                }
            }
        }
    }
}
