package com.scribidib.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SentimentDissatisfied
import androidx.compose.material.icons.outlined.SentimentNeutral
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.SentimentVeryDissatisfied
import androidx.compose.material.icons.outlined.SentimentVerySatisfied
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.scribidib.app.data.Mood
import com.scribidib.app.ui.theme.WritingFont
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

val Mood.icon: ImageVector
    get() = when (this) {
        Mood.AWFUL -> Icons.Outlined.SentimentVeryDissatisfied
        Mood.BAD -> Icons.Outlined.SentimentDissatisfied
        Mood.OKAY -> Icons.Outlined.SentimentNeutral
        Mood.GOOD -> Icons.Outlined.SentimentSatisfied
        Mood.GREAT -> Icons.Outlined.SentimentVerySatisfied
    }

private val longDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
private val monthYear = DateTimeFormatter.ofPattern("LLLL yyyy")

fun LocalDate.longDate(): String = longDate.format(this)
fun LocalDate.weekday(style: TextStyle = TextStyle.FULL): String = dayOfWeek.getDisplayName(style, Locale.getDefault())
fun java.time.YearMonth.title(): String = monthYear.format(this)

/** The app's name in the same bold serif as the other Gildroid apps. */
@Composable
fun AppTitle() {
    Text(
        "Scribidib",
        style = MaterialTheme.typography.headlineMedium,
        fontFamily = WritingFont,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}
