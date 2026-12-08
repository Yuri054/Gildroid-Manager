package com.gildroid.home.data

/**
 * A place on the home screen's grid for the phone, music and browser bar: the column
 * its first button is in, and the row. The grid is [COLUMNS] wide (each button takes
 * one column) and [ROWS] high, over the whole home screen.
 */
data class BarSpot(val column: Int, val row: Int) {
    override fun toString() = "$column,$row"

    /** This spot for a bar [buttons] wide, kept on the grid. */
    fun fitted(buttons: Int) = BarSpot(column.coerceIn(0, (COLUMNS - buttons).coerceAtLeast(0)), row.coerceIn(0, ROWS - 1))

    companion object {
        const val COLUMNS = 5
        const val ROWS = 9

        fun parse(text: String?): BarSpot? {
            val parts = text?.split(',')?.mapNotNull { it.trim().toIntOrNull() } ?: return null
            return if (parts.size == 2) BarSpot(parts[0], parts[1]) else null
        }

        /** The spot nearest a bar [buttons] wide whose top-left corner is at ([x], [y]) on a grid of [cellW] by [cellH]. */
        fun nearest(x: Float, y: Float, cellW: Float, cellH: Float, barH: Float, buttons: Int): BarSpot =
            BarSpot(Math.round(x / cellW), Math.round((y - (cellH - barH) / 2) / cellH)).fitted(buttons)
    }
}
