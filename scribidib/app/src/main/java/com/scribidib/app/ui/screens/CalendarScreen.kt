@file:OptIn(ExperimentalMaterial3Api::class)

package com.scribidib.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scribidib.app.data.Journal
import com.scribidib.app.data.Stats
import com.scribidib.app.ui.components.AppTitle
import com.scribidib.app.ui.components.longDate
import com.scribidib.app.ui.components.title
import com.scribidib.app.ui.theme.WritingFont
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** Your streak and totals, and a month calendar of the days you wrote. */
@Composable
fun CalendarScreen(
    journal: Journal,
    today: LocalDate,
    onOpen: (LocalDate) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summaries by journal.summaries.collectAsStateWithLifecycle()
    val list = summaries.orEmpty()
    val stats = remember(list, today) { Stats.of(list, today) }
    val written = remember(list) { list.mapTo(HashSet()) { it.day } }
    var monthIndex by rememberSaveable { mutableStateOf(YearMonth.from(today).let { it.year * 12L + it.monthValue - 1 }) }
    val month = YearMonth.of((monthIndex / 12).toInt(), (monthIndex % 12).toInt() + 1)
    val thisMonth = YearMonth.from(today)

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { AppTitle() },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val numbers = remember { NumberFormat.getIntegerInstance() }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(
                    numbers.format(stats.currentStreak),
                    "day streak",
                    highlight = true,
                    modifier = Modifier.weight(1f),
                )
                StatCard(numbers.format(stats.longestStreak), "longest streak", modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(numbers.format(stats.entries), if (stats.entries == 1) "entry" else "entries", modifier = Modifier.weight(1f))
                StatCard(numbers.format(stats.words), if (stats.words == 1) "word" else "words", modifier = Modifier.weight(1f))
            }

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { monthIndex-- }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                        }
                        Text(
                            month.title(),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = WritingFont,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        IconButton(onClick = { monthIndex++ }, enabled = month < thisMonth) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                        }
                    }
                    MonthGrid(month, today, written, onOpen)
                }
            }
            val inMonth = list.count { YearMonth.from(it.day) == month }
            Text(
                when (inMonth) {
                    0 -> "No entries in ${month.title()}."
                    1 -> "1 entry in ${month.title()}."
                    else -> "$inMonth entries in ${month.title()}."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun StatCard(value: String, label: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontFamily = WritingFont, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, today: LocalDate, written: Set<LocalDate>, onOpen: (LocalDate) -> Unit) {
    val firstDay = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    val weekdays = remember(firstDay) { (0L until 7L).map { firstDay.plus(it) } }
    val offset = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    val cells = offset + month.lengthOfMonth()
    val rows = (cells + 6) / 7

    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        weekdays.forEach { d: DayOfWeek ->
            Text(
                d.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
    for (row in 0 until rows) {
        Row(Modifier.fillMaxWidth()) {
            for (col in 0 until 7) {
                val n = row * 7 + col - offset + 1
                Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                    if (n in 1..month.lengthOfMonth()) {
                        DayCell(month.atDay(n), today, written, onOpen)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, today: LocalDate, written: Set<LocalDate>, onOpen: (LocalDate) -> Unit) {
    val has = day in written
    val isToday = day == today
    val future = day.isAfter(today)
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .then(if (has) Modifier.background(colors.primary) else Modifier)
            .then(if (isToday && !has) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier)
            .clickable(enabled = !future) { onOpen(day) }
            .semantics { contentDescription = day.longDate() + if (has) ", written" else "" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isToday || has) FontWeight.Bold else FontWeight.Normal,
            color = when {
                has -> colors.onPrimary
                future -> colors.onSurfaceVariant.copy(alpha = 0.4f)
                else -> colors.onSurface
            },
        )
    }
}
