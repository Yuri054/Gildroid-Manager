package com.scribidib.app.data

import java.util.Locale

/**
 * Handwriting on a note, kept as text: strokes split by ";", each a run of "x,y" points split by
 * spaces. x is the share of the page's width (0 to 1), so writing keeps its shape on another
 * screen; y is in dp from the top of the page.
 */
object Ink {
    data class Point(val x: Float, val y: Float)
    data class Stroke(val points: List<Point>)

    fun encode(strokes: List<Stroke>): String = strokes
        .filter { it.points.isNotEmpty() }
        .joinToString(";") { s -> s.points.joinToString(" ") { String.format(Locale.ROOT, "%.4f,%.1f", it.x, it.y) } }

    fun decode(text: String): List<Stroke> = text.split(';').mapNotNull { stroke ->
        val points = stroke.trim().split(' ').mapNotNull { p ->
            val parts = p.split(',')
            val x = parts.getOrNull(0)?.toFloatOrNull()
            val y = parts.getOrNull(1)?.toFloatOrNull()
            if (x == null || y == null) null else Point(x, y)
        }
        points.takeIf { it.isNotEmpty() }?.let(::Stroke)
    }

    /** How far down the page (dp) the lowest stroke goes; 0 with none. */
    fun bottom(strokes: List<Stroke>): Float = strokes.maxOfOrNull { s -> s.points.maxOf { it.y } } ?: 0f
}
