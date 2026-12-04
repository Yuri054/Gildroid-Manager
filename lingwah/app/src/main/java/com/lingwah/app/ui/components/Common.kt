package com.lingwah.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.lingwah.app.data.Counts
import com.lingwah.app.data.Gender
import com.lingwah.app.ui.theme.CardFont

/** The app's name in the same bold serif as the other Gildroid apps. */
@Composable
fun AppTitle() {
    Text(
        "Lingwah",
        style = MaterialTheme.typography.headlineMedium,
        fontFamily = CardFont,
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

/** Colours for noun genders, a common memory aid: blue masculine, red feminine, green neuter. */
@Composable
@ReadOnlyComposable
fun genderColor(gender: Gender?): Color? {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (gender) {
        Gender.MASCULINE -> if (dark) Color(0xFF8AB4FF) else Color(0xFF1A5BC4)
        Gender.FEMININE -> if (dark) Color(0xFFFF9AA8) else Color(0xFFC0304A)
        Gender.NEUTER -> if (dark) Color(0xFF7FD9A0) else Color(0xFF1F7A45)
        null -> null
    }
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** The word with its article (der/die/das, le/la/l') coloured by gender. */
fun genderedWord(word: String, color: Color?): AnnotatedString = buildAnnotatedString {
    if (color == null) {
        append(word)
        return@buildAnnotatedString
    }
    val article = Regex("""^(der |die |das |le |la |l')""").find(word)?.value
    if (article == null) {
        withStyle(SpanStyle(color = color)) { append(word) }
    } else {
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(article) }
        append(word.removePrefix(article))
    }
}

/** Anki's three numbers: new (blue), learning (red), to review (green). */
@Composable
fun CountsText(counts: Counts, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val blue = if (dark) Color(0xFF8AB4FF) else Color(0xFF1A5BC4)
    val red = if (dark) Color(0xFFFF9AA8) else Color(0xFFC0304A)
    val green = if (dark) Color(0xFF7FD9A0) else Color(0xFF1F7A45)
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = blue, fontWeight = FontWeight.Bold)) { append("${counts.new}") }
            append("  ")
            withStyle(SpanStyle(color = red, fontWeight = FontWeight.Bold)) { append("${counts.learning}") }
            append("  ")
            withStyle(SpanStyle(color = green, fontWeight = FontWeight.Bold)) { append("${counts.review}") }
        },
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier,
    )
}

@Composable
fun Pill(text: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}
