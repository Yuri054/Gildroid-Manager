@file:OptIn(ExperimentalMaterial3Api::class)

package com.lingwah.app.ui.screens

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingwah.app.Speaker
import com.lingwah.app.data.Card
import com.lingwah.app.data.CardState
import com.lingwah.app.data.Counts
import com.lingwah.app.data.CourseInfo
import com.lingwah.app.data.Courses
import com.lingwah.app.data.Lingwah
import com.lingwah.app.data.Note
import com.lingwah.app.data.Rating
import com.lingwah.app.data.Scheduler
import com.lingwah.app.data.StudyQueue
import com.lingwah.app.ui.components.CountsText
import com.lingwah.app.ui.components.genderColor
import com.lingwah.app.ui.components.genderedWord
import com.lingwah.app.ui.theme.CardFont
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil

private const val LEARN_MORE = 10

/** One study session: a card, its answer, and how well you knew it. */
@Composable
fun StudyScreen(lingwah: Lingwah, speaker: Speaker, code: String, onBack: () -> Unit) {
    val info = Courses.byCode(code) ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val autoplay by lingwah.settings.autoplay.collectAsStateWithLifecycle()
    val missingVoice by speaker.missingVoice.collectAsStateWithLifecycle()
    val notes = remember(code) { lingwah.notes(code).associateBy { it.key } }

    var queue by remember { mutableStateOf<StudyQueue?>(null) }
    var current by remember { mutableStateOf<Card?>(null) }
    var counts by remember { mutableStateOf(Counts(0, 0, 0)) }
    var revealed by remember { mutableStateOf(false) }
    var shownAt by remember { mutableLongStateOf(0L) }
    // The last answer, so it can be undone: the card as it was, and its log entry.
    var lastAnswer by remember { mutableStateOf<Pair<Card, Long>?>(null) }
    var waitingUntil by remember { mutableStateOf<Long?>(null) }
    var loads by remember { mutableIntStateOf(0) }

    fun show(q: StudyQueue, now: Long = System.currentTimeMillis()) {
        val next = q.next(now)
        current = next
        counts = q.counts(now)
        revealed = false
        shownAt = now
        waitingUntil = if (next == null) q.nextLearningDue() else null
        if (next != null && autoplay && !next.reverse) notes[next.noteKey]?.let { speaker.speak(it.word, info.locale) }
    }

    LaunchedEffect(loads) {
        val q = lingwah.queue(code)
        queue = q
        show(q)
    }
    // While waiting for a learning card, check again once it's due.
    LaunchedEffect(waitingUntil) {
        val until = waitingUntil ?: return@LaunchedEffect
        delay((until - System.currentTimeMillis()).coerceAtLeast(0) + 500)
        queue?.let { show(it) }
    }
    LaunchedEffect(missingVoice) {
        val locale = missingVoice ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(
            "No ${locale.getDisplayLanguage()} voice is installed on this phone",
            actionLabel = "Get one",
        )
        speaker.dismissMissingVoice()
        if (result == SnackbarResult.ActionPerformed) {
            runCatching {
                context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    fun reveal() {
        if (revealed) return
        revealed = true
        val card = current ?: return
        if (autoplay && card.reverse) notes[card.noteKey]?.let { speaker.speak(it.word, info.locale) }
    }

    fun answer(rating: Rating) {
        val q = queue ?: return
        val card = current ?: return
        val now = System.currentTimeMillis()
        val updated = lingwah.scheduler.answer(card, rating, now)
        q.answered(card, updated)
        val took = (now - shownAt).coerceIn(0, 60_000)
        scope.launch {
            val logId = lingwah.answer(card, updated, rating, now, took)
            lastAnswer = card to logId
        }
        show(q, now)
    }

    fun undo() {
        val (before, logId) = lastAnswer ?: return
        lastAnswer = null
        scope.launch {
            lingwah.undo(before, logId)
            val q = lingwah.queue(code)
            queue = q
            current = before
            counts = q.counts(System.currentTimeMillis())
            revealed = false
            shownAt = System.currentTimeMillis()
            waitingUntil = null
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(info.name, fontFamily = CardFont, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (queue != null) CountsText(counts, Modifier.padding(end = 8.dp))
                    IconButton(onClick = ::undo, enabled = lastAnswer != null) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val card = current
            when {
                queue == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                card == null -> Finished(
                    info = info,
                    waitingUntil = waitingUntil,
                    canLearnMore = remember(queue) { true },
                    onLearnMore = {
                        lingwah.settings.addExtraNew(code, lingwah.scheduler.day(System.currentTimeMillis()), LEARN_MORE)
                        loads++
                    },
                    onBack = onBack,
                )
                else -> {
                    if (notes[card.noteKey] == null) {
                        // A word that's no longer in the course; skip it.
                        LaunchedEffect(card.id) {
                            queue?.let { it.answered(card, card.copy(state = CardState.REVIEW, due = Long.MAX_VALUE)); show(it) }
                        }
                    }
                    AnimatedContent(
                        targetState = card,
                        contentKey = { it.id to it.reps },
                        transitionSpec = { fadeIn(tween(160)).togetherWith(fadeOut(tween(90))) },
                        label = "card",
                    ) { shown ->
                        val note = notes[shown.noteKey] ?: return@AnimatedContent
                        val isCurrent = shown.id == current?.id
                        FlashCard(
                            code = code,
                            note = note,
                            card = shown,
                            revealed = revealed && isCurrent,
                            preview = remember(shown, revealed) { lingwah.scheduler.preview(shown, System.currentTimeMillis()) },
                            onReveal = { if (isCurrent) reveal() },
                            onAnswer = { if (isCurrent) answer(it) },
                            onSpeak = { speaker.speak(note.word, info.locale) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashCard(
    code: String,
    note: Note,
    card: Card,
    revealed: Boolean,
    preview: Map<Rating, Long>,
    onReveal: () -> Unit,
    onAnswer: (Rating) -> Unit,
    onSpeak: () -> Unit,
) {
    val gender = Courses.gender(code, note)
    val word = genderedWord(note.word, genderColor(gender))
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !revealed,
                    onClick = onReveal,
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.height(32.dp))
            if (card.state == CardState.NEW) {
                Text(
                    "New word",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            // The question.
            if (card.reverse) {
                Text(note.meaning, style = MaterialTheme.typography.headlineMedium, fontFamily = CardFont, textAlign = TextAlign.Center)
                Text(
                    "${note.partOfSpeechLabel} · say it in ${Courses.byCode(code)?.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                WordLine(word, onSpeak)
            }
            // The answer.
            if (revealed) {
                HorizontalDivider(Modifier.padding(vertical = 24.dp).width(120.dp))
                if (card.reverse) {
                    WordLine(word, onSpeak)
                } else {
                    Text(note.meaning, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                }
                Text(
                    listOfNotNull(note.partOfSpeechLabel, gender?.label).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (note.notes.isNotBlank()) {
                    Text(
                        note.notes,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
        }

        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
            if (!revealed) {
                Button(onClick = onReveal, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Show answer") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Rating.entries.forEach { r ->
                        AnswerButton(r, preview[r] ?: 0, Modifier.weight(1f)) { onAnswer(r) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WordLine(word: androidx.compose.ui.text.AnnotatedString, onSpeak: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            word,
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp, lineHeight = 44.sp),
            fontFamily = CardFont,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false),
        )
        IconButton(onClick = onSpeak) { Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = "Say it") }
    }
}

@Composable
private fun AnswerButton(rating: Rating, delay: Long, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (rating) {
        Rating.AGAIN -> colors.errorContainer to colors.onErrorContainer
        Rating.HARD -> colors.surfaceContainerHighest to colors.onSurface
        Rating.GOOD -> colors.primary to colors.onPrimary
        Rating.EASY -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        shape = RoundedCornerShape(16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp, horizontal = 4.dp),
        modifier = modifier.heightIn(min = 64.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Scheduler.formatDelay(delay), style = MaterialTheme.typography.labelSmall)
            Text(rating.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Finished(info: CourseInfo, waitingUntil: Long?, canLearnMore: Boolean, onLearnMore: () -> Unit, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (waitingUntil != null) {
            val minutes = ceil((waitingUntil - System.currentTimeMillis()) / 60_000.0).toInt().coerceAtLeast(1)
            Icon(Icons.Outlined.HourglassTop, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(16.dp))
            Text("Nearly there", style = MaterialTheme.typography.headlineSmall, fontFamily = CardFont, textAlign = TextAlign.Center)
            Text(
                if (minutes == 1) "The next card is ready in a minute." else "The next card is ready in $minutes minutes. It'll appear here on its own.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            Icon(Icons.Outlined.Celebration, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(16.dp))
            Text("All done for today!", style = MaterialTheme.typography.headlineSmall, fontFamily = CardFont, textAlign = TextAlign.Center)
            Text(
                "You've studied all of today's ${info.name}. Come back tomorrow for your reviews.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack) { Text("Back") }
            if (canLearnMore) FilledTonalButton(onClick = onLearnMore) { Text("Learn $LEARN_MORE more words") }
        }
    }
}

