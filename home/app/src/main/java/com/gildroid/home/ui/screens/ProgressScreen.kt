package com.gildroid.home.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gildroid.home.data.Gildroid
import com.gildroid.home.data.LaunchableApp
import com.gildroid.home.data.ProgressRow
import com.gildroid.home.ui.components.AppIconImage
import com.gildroid.home.ui.components.ScreenBounds
import com.gildroid.home.ui.components.wallpaperTextStyle
import com.gildroid.home.ui.theme.TitleFont
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * The home screen's second page, a swipe to the left: each Gildroid app's daily
 * streak and how far today has got, straight on the wallpaper.
 */
@Composable
fun ProgressScreen(
    rows: List<ProgressRow>?,
    darkText: Boolean,
    simpleIcons: Boolean,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = wallpaperInk(darkText)
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale) { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d", locale)) }
    val shared = rows.orEmpty().mapNotNull { it.progress }
    val done = shared.count { it.doneToday }

    Column(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            "Today",
            style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 62.sp), darkText),
        )
        Text(
            if (shared.isEmpty()) date else "$date  ·  $done of ${shared.size} done",
            style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 20.sp), darkText),
        )
        Spacer(Modifier.height(32.dp))
        when {
            rows == null -> Unit
            rows.isEmpty() -> Text(
                "Your Gildroid apps' streaks show up here. Install Word Nerd, Buchmory, Scribidib, Lingwah or Ordelees from Gildroid Manager to start one.",
                style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontSize = 18.sp, lineHeight = 26.sp), darkText),
                modifier = Modifier.alpha(0.85f),
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                for (row in rows) ProgressItem(row, darkText, simpleIcons, ink, onOpen)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ProgressItem(
    row: ProgressRow,
    darkText: Boolean,
    simpleIcons: Boolean,
    ink: androidx.compose.ui.graphics.Color,
    onOpen: (LaunchableApp, android.graphics.Rect?) -> Unit,
) {
    val p = row.progress
    val bounds = remember { ScreenBounds() }
    val label = when {
        p == null -> "${row.app.label}: update it to see its streak"
        else -> "${row.app.label}: ${p.streak}-day streak, ${if (p.doneToday) "done today" else "not done yet today"}. ${p.summary}"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Open ${row.app.label}") { onOpen(row.app, bounds.rect()) }
            .onPlaced { bounds.coordinates = it }
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val glyph = Gildroid.glyph(row.app.packageName)
        if (simpleIcons && glyph != null) {
            Icon(painterResource(glyph), contentDescription = null, tint = ink, modifier = Modifier.size(36.dp))
        } else {
            AppIconImage(row.app, 40.dp, Modifier.size(40.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.app.label,
                    style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 22.sp), darkText),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (p?.doneToday == true) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = ink, modifier = Modifier.padding(start = 8.dp).size(20.dp))
                }
            }
            Text(
                p?.summary?.ifEmpty { null } ?: if (p == null) "Update it to see its streak here" else "",
                style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontSize = 16.sp, lineHeight = 22.sp), darkText),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(0.85f),
            )
            val fraction = p?.progress ?: if (p?.doneToday == true) 1f else null
            if (fraction != null) {
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ink.copy(alpha = 0.25f)),
                ) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(ink))
                }
            }
        }
        if (p != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    p.streak.toString(),
                    style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 36.sp), darkText),
                )
                Text(
                    if (p.streak == 1) "day" else "days",
                    style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontSize = 14.sp), darkText),
                    modifier = Modifier.alpha(0.85f),
                )
                if (p.best > p.streak) {
                    Text(
                        "best ${p.best}",
                        style = wallpaperTextStyle(TextStyle(fontFamily = TitleFont, fontSize = 12.sp), darkText),
                        modifier = Modifier.alpha(0.7f),
                    )
                }
            }
        }
    }
}
