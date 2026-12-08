package com.lingwah.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingwah.app.data.Courses
import com.lingwah.app.data.Lesson
import com.lingwah.app.data.LessonState
import com.lingwah.app.data.Lingwah
import com.lingwah.app.data.Path
import com.lingwah.app.data.PathUnit
import com.lingwah.app.ui.components.Bubble
import com.lingwah.app.ui.components.ChunkyButton
import com.lingwah.app.ui.components.GoalRing
import com.lingwah.app.ui.components.Raised
import com.lingwah.app.ui.components.RoundNode
import com.lingwah.app.ui.components.StreakBadge
import com.lingwah.app.ui.components.gameColors
import com.lingwah.app.ui.components.lip
import com.lingwah.app.ui.components.rememberPulse
import com.lingwah.app.ui.theme.CardFont
import kotlinx.coroutines.delay

/** Each unit's colour, in turn along the path. */
private val unitColors = listOf(
    Color(0xFF3F4AA8), // indigo, Lingwah's own
    Color(0xFF1F8A82), // teal
    Color(0xFF8B4A9C), // plum
    Color(0xFFB8670F), // amber
    Color(0xFFC0445E), // rose
    Color(0xFF2E8B57), // green
)

private fun unitColor(unit: Int) = unitColors[unit % unitColors.size]

/** How far each lesson sits from the middle, so the path winds. */
private val wave = listOf(0, 44, 70, 44, 0, -44, -70, -44)

@Immutable
private sealed interface PathRow {
    val key: String

    data class Header(val unit: PathUnit) : PathRow {
        override val key get() = "unit${unit.index}"
    }

    data class Node(val unit: Int, val lesson: Lesson) : PathRow {
        override val key get() = "lesson${lesson.index}"
    }
}

/** The main screen: today's streak and XP, words to review, and the path of lessons. */
@Composable
fun LearnScreen(
    lingwah: Lingwah,
    onStart: (String) -> Unit,
    onWords: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val settings = lingwah.settings
    val code by settings.course.collectAsStateWithLifecycle()
    val today by lingwah.today.collectAsStateWithLifecycle()
    val goal by settings.dailyGoal.collectAsStateWithLifecycle()
    val summaries by lingwah.summaries.collectAsStateWithLifecycle()
    val version by lingwah.version.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { lingwah.refresh() }

    var units by remember(code) { mutableStateOf<List<PathUnit>?>(null) }
    LaunchedEffect(code, version) { units = lingwah.path(code) }
    val rows = remember(units) {
        units.orEmpty().flatMap { u -> listOf(PathRow.Header(u)) + u.lessons.map { PathRow.Node(u.index, it) } }
    }
    val summary = summaries?.firstOrNull { it.info.code == code }
    val due = summary?.counts?.let { it.learning + it.review } ?: 0
    var open by rememberSaveable(code) { mutableStateOf<Int?>(null) }

    val list = rememberLazyListState()
    // Start with the next lesson in view.
    var scrolled by remember(code) { mutableStateOf(false) }
    LaunchedEffect(rows) {
        if (!scrolled && rows.isNotEmpty()) {
            scrolled = true
            val i = rows.indexOfFirst { it is PathRow.Node && it.lesson.state == LessonState.CURRENT }
            if (i > 2) list.scrollToItem(i - 1)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        TopBar(
            code = code,
            onCourse = settings::setCourse,
            streak = today.streak,
            lit = today.studied,
            xp = today.xp,
            goal = goal,
            onWords = { onWords(code) },
            onSettings = onSettings,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        if (units == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        ) {
            if (due > 0) {
                item(key = "review") { ReviewBanner(due, onReview = { onStart("review/$code") }) }
            }
            items(rows, key = { it.key }, contentType = { it::class }) { row ->
                when (row) {
                    is PathRow.Header -> UnitHeader(row.unit)
                    is PathRow.Node -> LessonNode(
                        row.lesson,
                        color = unitColor(row.unit),
                        open = open == row.lesson.index,
                        onClick = { open = if (open == row.lesson.index) null else row.lesson.index },
                        onStart = {
                            open = null
                            onStart(
                                if (row.lesson.state == LessonState.DONE) "practice/$code/${row.lesson.index}"
                                else "lesson/$code/${row.lesson.index}",
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    code: String,
    onCourse: (String) -> Unit,
    streak: Int,
    lit: Boolean,
    xp: Int,
    goal: Int,
    onWords: () -> Unit,
    onSettings: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            val info = Courses.byCode(code)
            Raised(
                onClick = { menu = true },
                face = MaterialTheme.colorScheme.primaryContainer,
                lip = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .testTag("course")
                    .semantics { contentDescription = "Course: ${info?.name}" },
            ) {
                Text(
                    code.uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                for (c in Courses.all) {
                    DropdownMenuItem(
                        text = { Text("${c.name} · ${c.nativeName}") },
                        leadingIcon = { if (c.code == code) Icon(Icons.Rounded.Check, contentDescription = null) },
                        onClick = { menu = false; onCourse(c.code) },
                    )
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        StreakBadge(streak, lit, Modifier.semantics { contentDescription = "$streak day streak" })
        Spacer(Modifier.width(16.dp))
        GoalRing(xp, goal, Modifier.semantics { contentDescription = "$xp of $goal XP today" })
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onWords) {
            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = "Words")
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
        }
    }
}

@Composable
private fun ReviewBanner(due: Int, onReview: () -> Unit) {
    val game = gameColors()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .background(game.rightContainer, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).background(game.right, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    if (due == 1) "1 word to review" else "$due words to review",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = game.onRightContainer,
                )
                Text(
                    "Each comes back just before you'd forget it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = game.onRightContainer,
                )
            }
        }
        ChunkyButton("Review", onClick = onReview, color = game.right, contentColor = Color.White, height = 46.dp)
    }
}

@Composable
private fun UnitHeader(unit: PathUnit) {
    val color = unitColor(unit.index)
    val first = unit.index * Path.LESSONS_PER_UNIT + 1
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = if (unit.index == 0) 0.dp else 24.dp, bottom = 12.dp)
            .background(color.lip(), RoundedCornerShape(18.dp))
            .padding(bottom = 4.dp)
            .background(color, RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "UNIT ${unit.number}",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (unit.done) Icon(Icons.Rounded.Check, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Text(
            unit.preview,
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            fontFamily = CardFont,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "Lessons $first–${first + unit.lessons.size - 1}",
            color = Color.White.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun LessonNode(lesson: Lesson, color: Color, open: Boolean, onClick: () -> Unit, onStart: () -> Unit) {
    val game = gameColors()
    val x = wave[lesson.index % wave.size].dp
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .offset(x = x)
                .padding(top = if (lesson.state == LessonState.CURRENT) 4.dp else 10.dp, bottom = 10.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (lesson.state == LessonState.CURRENT && !open) {
                    Bubble("Start", color, Color.White, Modifier.padding(bottom = 4.dp))
                }
                Box(contentAlignment = Alignment.Center) {
                    if (lesson.state == LessonState.CURRENT) PulseRing(color)
                    val (face, lip) = when (lesson.state) {
                        LessonState.LOCKED -> game.locked to game.lockedLip
                        else -> color to color.lip()
                    }
                    RoundNode(
                        face = face,
                        lip = lip,
                        onClick = onClick,
                        modifier = Modifier
                            .testTag("lesson${lesson.index}")
                            .semantics {
                                contentDescription = "Lesson ${lesson.number}, " + when (lesson.state) {
                                    LessonState.DONE -> "done"
                                    LessonState.CURRENT -> "next"
                                    LessonState.LOCKED -> "locked"
                                }
                            },
                    ) {
                        Icon(
                            when (lesson.state) {
                                LessonState.DONE -> Icons.Rounded.Check
                                LessonState.CURRENT -> Icons.Rounded.Star
                                LessonState.LOCKED -> Icons.Rounded.Lock
                            },
                            contentDescription = null,
                            tint = if (lesson.state == LessonState.LOCKED) game.onLocked else Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            LessonCard(lesson, color, onStart)
        }
    }
}

/** A soft ring spreading out from the next lesson. */
@Composable
private fun PulseRing(color: Color) {
    val t = rememberPulse()
    Canvas(Modifier.size(104.dp)) {
        val base = 36.dp.toPx()
        val r = base + (size.minDimension / 2 - base) * t
        drawCircle(color.copy(alpha = 0.35f * (1f - t)), radius = r, style = Stroke(5.dp.toPx() * (1f - t) + 1f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LessonCard(lesson: Lesson, color: Color, onStart: () -> Unit) {
    val locked = lesson.state == LessonState.LOCKED
    val colors = MaterialTheme.colorScheme
    // Opened near the bottom of the screen: scroll so all of it, button included, shows.
    val inView = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) {
        delay(300) // once it has expanded
        inView.bringIntoView()
    }
    Column(
        Modifier
            .bringIntoViewRequester(inView)
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .background(if (locked) colors.surfaceContainerHigh else color, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val ink = if (locked) colors.onSurfaceVariant else Color.White
        Text("Lesson ${lesson.number}", color = ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            lesson.notes.joinToString(" · ") { Path.bare(it.word) },
            color = ink,
            fontFamily = CardFont,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            when (lesson.state) {
                LessonState.DONE -> "Done. Practise these words again, without changing their reviews."
                LessonState.CURRENT -> "${lesson.notes.size} new words."
                LessonState.LOCKED -> "Finish the lessons before this one to unlock it."
            },
            color = ink.copy(alpha = 0.85f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Start,
        )
        Spacer(Modifier.height(4.dp))
        if (!locked) {
            ChunkyButton(
                if (lesson.state == LessonState.DONE) "Practise +5 XP" else "Start +10 XP",
                onClick = onStart,
                color = Color.White,
                contentColor = color,
                lip = Color.White.lip(),
                height = 46.dp,
            )
        }
    }
}
