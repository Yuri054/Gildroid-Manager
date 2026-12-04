@file:OptIn(ExperimentalMaterial3Api::class)

package com.lingwah.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingwah.app.data.CourseSummary
import com.lingwah.app.data.Lingwah
import com.lingwah.app.ui.components.AppTitle
import com.lingwah.app.ui.components.CountsText
import com.lingwah.app.ui.theme.CardFont

@Composable
fun HomeScreen(
    lingwah: Lingwah,
    onStudy: (String) -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val summaries by lingwah.summaries.collectAsStateWithLifecycle()
    val streak by lingwah.streak.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { lingwah.refresh() }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { AppTitle() },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                },
            )
        },
    ) { padding ->
        val list = summaries
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "streak") { StreakRow(streak) }
            items(list, key = { it.info.code }) { summary ->
                CourseCard(summary, onStudy = { onStudy(summary.info.code) }, onOpen = { onOpenCourse(summary.info.code) })
            }
        }
    }
}

@Composable
private fun StreakRow(streak: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
        Icon(
            Icons.Outlined.LocalFireDepartment,
            contentDescription = null,
            tint = if (streak > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            when (streak) {
                0 -> "Study today to start a streak"
                1 -> "1 day in a row"
                else -> "$streak days in a row"
            },
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
private fun CourseCard(summary: CourseSummary, onStudy: () -> Unit, onOpen: () -> Unit) {
    val stats = summary.stats
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(summary.info.name, style = MaterialTheme.typography.headlineSmall, fontFamily = CardFont, fontWeight = FontWeight.Bold)
                    Text(summary.info.nativeName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                CountsText(summary.counts)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { if (stats.total == 0) 0f else stats.learned / stats.total.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "${stats.learned} of ${stats.total} words started · ${stats.mature} well known",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (summary.counts.total > 0) {
                    Button(onClick = onStudy) {
                        Icon(Icons.Outlined.School, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Study")
                    }
                } else {
                    FilledTonalButton(onClick = onStudy) { Text("Done for today") }
                }
                TextButton(onClick = onOpen) { Text("Words & options") }
            }
        }
    }
}
