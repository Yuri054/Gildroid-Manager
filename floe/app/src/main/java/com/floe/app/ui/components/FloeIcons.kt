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
}
