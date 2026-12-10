package com.floe.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Icons Material doesn't have. Drawn on the usual 24 grid; tinted like any icon. */
object FloeIcons {
    /** A speech bubble with lines of words and a note beside it. */
    val Lyrics: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder("Lyrics", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = ink, strokeLineWidth = 1.8f, strokeLineJoin = StrokeJoin.Round, strokeLineCap = StrokeCap.Round) {
                moveTo(5f, 3.5f); lineTo(12.5f, 3.5f)
                quadTo(14.5f, 3.5f, 14.5f, 5.5f); lineTo(14.5f, 11f)
                quadTo(14.5f, 13f, 12.5f, 13f); lineTo(8.5f, 13f)
                lineTo(5.5f, 16f); lineTo(5.5f, 13f)
                quadTo(3f, 13f, 3f, 11f); lineTo(3f, 5.5f)
                quadTo(3f, 3.5f, 5f, 3.5f); close()
            }
            path(stroke = ink, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round) {
                moveTo(6f, 7f); lineTo(11.5f, 7f)
                moveTo(6f, 9.8f); lineTo(10f, 9.8f)
            }
            path(stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(19.5f, 16.5f); lineTo(19.5f, 6.5f); lineTo(22f, 5.5f)
            }
            path(fill = ink) {
                moveTo(19.5f, 17f)
                arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 14.7f, 17f)
                arcTo(2.4f, 2.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 19.5f, 17f)
                close()
            }
        }.build()
    }

    /** A house with a doorway, as an outline; [filled] fills it in, leaving the doorway open. */
    private fun house(name: String, filled: Boolean): ImageVector {
        val ink = SolidColor(Color.Black)
        return ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = if (filled) ink else null,
                stroke = ink, strokeLineWidth = 2f, strokeLineJoin = StrokeJoin.Round, strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(3.5f, 10f); lineTo(12f, 3f); lineTo(20.5f, 10f)
                lineTo(20.5f, 21f); lineTo(14.5f, 21f); lineTo(14.5f, 15f)
                lineTo(9.5f, 15f); lineTo(9.5f, 21f); lineTo(3.5f, 21f); close()
            }
        }.build()
    }

    /** A magnifier filling the square, centred; [bold] for the chosen tab. */
    private fun lens(name: String, bold: Boolean): ImageVector {
        val ink = SolidColor(Color.Black)
        val w = if (bold) 3f else 2.2f
        return ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = ink, strokeLineWidth = w) {
                moveTo(17.5f, 10.5f)
                arcTo(7f, 7f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.5f, 10.5f)
                arcTo(7f, 7f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.5f, 10.5f)
                close()
            }
            path(stroke = ink, strokeLineWidth = w, strokeLineCap = StrokeCap.Round) {
                moveTo(15.6f, 15.6f); lineTo(20.8f, 20.8f)
            }
        }.build()
    }

    /** Books on a shelf: two upright spines and one leaning on them; [filled] fills the leaning one. */
    private fun books(name: String, filled: Boolean): ImageVector {
        val ink = SolidColor(Color.Black)
        return ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = ink, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(4f, 3.5f); lineTo(4f, 20.5f)
                moveTo(8.8f, 3.5f); lineTo(8.8f, 20.5f)
            }
            path(
                fill = if (filled) ink else null,
                stroke = ink, strokeLineWidth = 2f, strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(13f, 4.2f); lineTo(16.4f, 3.4f); lineTo(20.6f, 19.6f); lineTo(17.2f, 20.5f); close()
            }
        }.build()
    }

    val Home: ImageVector by lazy { house("Home", false) }
    val HomeFilled: ImageVector by lazy { house("HomeFilled", true) }
    val Search: ImageVector by lazy { lens("Search", false) }
    val SearchBold: ImageVector by lazy { lens("SearchBold", true) }
    val Library: ImageVector by lazy { books("Library", false) }
    val LibraryFilled: ImageVector by lazy { books("LibraryFilled", true) }
}
