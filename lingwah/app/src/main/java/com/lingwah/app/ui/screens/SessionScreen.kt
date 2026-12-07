package com.lingwah.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingwah.app.LingwahApp
import com.lingwah.app.data.Check
import com.lingwah.app.data.CourseInfo
import com.lingwah.app.data.Courses
import com.lingwah.app.data.Exercise
import com.lingwah.app.data.Note
import com.lingwah.app.ui.components.ChunkyButton
import com.lingwah.app.ui.components.LessonProgress
import com.lingwah.app.ui.components.OptionTile
import com.lingwah.app.ui.components.Raised
import com.lingwah.app.ui.components.ResultTile
import com.lingwah.app.ui.components.TileState
import com.lingwah.app.ui.components.gameColors
import com.lingwah.app.ui.components.genderColor
import com.lingwah.app.ui.components.genderedWord
import com.lingwah.app.ui.components.lip
import com.lingwah.app.ui.theme.CardFont
import kotlinx.coroutines.delay

/** A lesson, review or practice round, one exercise at a time. */
@Composable
fun SessionScreen(app: LingwahApp, route: String, onClose: () -> Unit) {
    val speaker = app.speaker
    val missingVoice by speaker.missingVoice.collectAsStateWithLifecycle()
    var session by remember { mutableStateOf(app.session?.takeIf { it.route == route }) }
    LaunchedEffect(route) {
        if (session == null) {
            val s = Session.start(route, app.lingwah, canListen = missingVoice == null)
            if (s == null) onClose() else {
                app.session = s
                session = s
            }
        }
    }
    val s = session
    if (s == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val info = Courses.byCode(s.course) ?: return
    var confirmQuit by rememberSaveable { mutableStateOf(false) }
    fun close() {
        s.quit()
        app.session = null
        onClose()
    }
    BackHandler { if (s.result == null) confirmQuit = true else close() }

    // The phone has no voice for this language: no listening exercises, then.
    LaunchedEffect(missingVoice) {
        if (missingVoice != null) {
            s.cantListen()
            speaker.dismissMissingVoice()
        }
    }

    val result = s.result
    if (result != null) {
        Results(result, onContinue = ::close)
        return
    }

    val autoplay by app.settings.autoplay.collectAsStateWithLifecycle()
    val ex = s.current
    LaunchedEffect(s.step) {
        val e = s.current ?: return@LaunchedEffect
        when {
            e is Exercise.Listen -> speaker.speak(e.note.word, info.locale)
            autoplay && (e is Exercise.Intro || e is Exercise.ChooseMeaning) -> speaker.speak(e.note.word, info.locale)
        }
    }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(s.checked) {
        val c = s.checked ?: return@LaunchedEffect
        if (c == Check.WRONG) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val e = s.current
        if (autoplay && e != null && (e is Exercise.ChooseWord || e is Exercise.Type)) speaker.speak(e.note.word, info.locale)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 20.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { confirmQuit = true }) {
                Icon(Icons.Rounded.Close, contentDescription = "Quit", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LessonProgress(s.progress, Modifier.weight(1f))
        }
        Box(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = s.step,
                transitionSpec = {
                    (slideInHorizontally(tween(250)) { it / 5 } + fadeIn(tween(250)))
                        .togetherWith(slideOutHorizontally(tween(200)) { -it / 5 } + fadeOut(tween(150)))
                },
                label = "exercise",
            ) { step ->
                // Only the exercise for this step; the old one fades out as it was.
                val shown = remember(step) { s.current }
                if (shown != null) {
                    ExerciseBody(
                        s, shown, info,
                        onSpeak = { speaker.speak(it, info.locale) },
                        active = step == s.step,
                    )
                }
            }
            if (s.combo >= 3 && s.checked == null) {
                Text(
                    "${s.combo} in a row",
                    color = gameColors().gold.lip(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 20.dp, top = 4.dp),
                )
            }
        }
        BottomBar(s, ex)
    }

    if (confirmQuit) {
        AlertDialog(
            onDismissRequest = { confirmQuit = false },
            title = { Text(if (s.kind == SessionKind.LESSON) "Quit this lesson?" else "Stop here?") },
            text = {
                Text(
                    when (s.kind) {
                        SessionKind.LESSON -> "You'll lose your progress in this lesson."
                        SessionKind.REVIEW -> "Your answers so far are saved. The rest will wait."
                        SessionKind.PRACTICE -> "Practice doesn't change anything, so nothing is lost."
                    },
                )
            },
            confirmButton = { TextButton(onClick = { confirmQuit = false; close() }) { Text("Quit") } },
            dismissButton = { TextButton(onClick = { confirmQuit = false }) { Text("Keep going") } },
        )
    }
}

@Composable
private fun BottomBar(s: Session, ex: Exercise?) {
    val game = gameColors()
    val checked = s.checked
    AnimatedContent(
        targetState = checked to ex,
        contentKey = { it.first },
        transitionSpec = {
            (slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(220)))
                .togetherWith(fadeOut(tween(120)))
        },
        label = "feedback",
    ) { (c, ex) ->
        if (c == null || ex == null) {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                when (ex) {
                    is Exercise.Intro -> ChunkyButton("Continue", onClick = s::check)
                    is Exercise.Match -> ChunkyButton("Check", onClick = s::check, enabled = s.canCheck)
                    else -> ChunkyButton("Check", onClick = s::check, enabled = s.canCheck)
                }
            }
        } else {
            val (color, container, ink) = when (c) {
                Check.RIGHT -> Triple(game.right, game.rightContainer, game.onRightContainer)
                Check.ALMOST -> Triple(game.gold, game.goldContainer, game.gold.lip().lip())
                Check.WRONG -> Triple(game.wrong, game.wrongContainer, game.onWrongContainer)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(container)
                    .navigationBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (c == Check.WRONG) Icons.Rounded.Error else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        feedbackTitle(c, s.step, ex),
                        color = ink,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                feedbackDetail(c, ex)?.let { (main, sub) ->
                    Text(main, color = ink, style = MaterialTheme.typography.titleMedium, fontFamily = CardFont, fontWeight = FontWeight.Bold)
                    if (sub != null) Text(sub, color = ink, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(6.dp))
                ChunkyButton(
                    if (c == Check.WRONG) "Got it" else "Continue",
                    onClick = s::next,
                    color = if (c == Check.ALMOST) game.gold else color,
                    contentColor = if (c == Check.ALMOST) game.onGold else Color.White,
                )
            }
        }
    }
}

private val praise = listOf("Nice!", "Great!", "Correct!", "Well done!", "Excellent!", "You got it!")

private fun feedbackTitle(c: Check, step: Int, ex: Exercise): String = when (c) {
    Check.RIGHT -> praise[step % praise.size]
    Check.ALMOST -> if (ex is Exercise.Match) "Matched!" else "Almost!"
    Check.WRONG -> "Correct answer:"
}

/** The right answer, and the other side of the word, shown after checking. */
private fun feedbackDetail(c: Check, ex: Exercise): Pair<String, String?>? = when {
    ex is Exercise.Match -> if (c == Check.ALMOST) "A few mix-ups along the way." to null else null
    ex is Exercise.ChooseMeaning -> if (c == Check.WRONG) ex.note.meaning to ex.note.word else "${ex.note.word} — ${ex.note.meaning}" to null
    c == Check.ALMOST -> ex.note.word to "Watch the spelling: accents, capitals and the article count."
    c == Check.WRONG -> ex.note.word to ex.note.meaning
    else -> "${ex.note.word} — ${ex.note.meaning}" to null
}

@Composable
private fun ExerciseBody(s: Session, ex: Exercise, info: CourseInfo, onSpeak: (String) -> Unit, active: Boolean) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (ex) {
            is Exercise.Intro -> Intro(ex.note, info, onSpeak)
            is Exercise.ChooseMeaning -> {
                Prompt("What does this mean?")
                SpokenWord(ex.note, info, onSpeak)
                Options(s, ex.options, right = ex.note.meaning, serif = false, active = active)
            }
            is Exercise.ChooseWord -> {
                Prompt("Which is the ${info.name} for…")
                Meaning(ex.note)
                Options(s, ex.options, right = ex.note.word, serif = true, active = active)
            }
            is Exercise.Listen -> {
                Prompt("Tap what you hear")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Raised(
                        onClick = { onSpeak(ex.note.word) },
                        face = MaterialTheme.colorScheme.primary,
                        lip = MaterialTheme.colorScheme.primary.lip(),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.size(96.dp, 100.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Play again",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    if (s.checked == null) TextButton(onClick = s::cantListen) { Text("Can't listen now") }
                }
                Options(s, ex.options, right = ex.note.word, serif = true, active = active)
            }
            is Exercise.Type -> {
                Prompt("Write this in ${info.name}")
                Meaning(ex.note)
                TypeAnswer(s, ex.note, info, active)
            }
            is Exercise.Match -> {
                Prompt("Tap the matching pairs")
                Match(s, ex, active)
            }
        }
    }
}

@Composable
private fun Prompt(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
}

@Composable
private fun Intro(note: Note, info: CourseInfo, onSpeak: (String) -> Unit) {
    val game = gameColors()
    Text(
        "NEW WORD",
        color = game.gold.lip(),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(game.goldContainer, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
    SpokenWord(note, info, onSpeak, big = true)
    Text(note.meaning, style = MaterialTheme.typography.headlineSmall)
    val gender = Courses.gender(info.code, note)
    Text(
        listOfNotNull(note.partOfSpeechLabel, gender?.label).joinToString(" · "),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (note.notes.isNotBlank()) {
        Text(
            note.notes,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp))
                .padding(16.dp),
        )
    }
}

/** The word, coloured by gender, with a button to hear it. */
@Composable
private fun SpokenWord(note: Note, info: CourseInfo, onSpeak: (String) -> Unit, big: Boolean = false) {
    val color = genderColor(Courses.gender(info.code, note))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Raised(
            onClick = { onSpeak(note.word) },
            face = MaterialTheme.colorScheme.primary,
            lip = MaterialTheme.colorScheme.primary.lip(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.size(52.dp, 56.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Say it",
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            genderedWord(note.word, color),
            fontFamily = CardFont,
            fontWeight = FontWeight.Bold,
            style = if (big) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium,
        )
    }
}

@Composable
private fun Meaning(note: Note) {
    Column {
        Text("“${note.meaning}”", style = MaterialTheme.typography.headlineSmall, fontFamily = CardFont)
        if (note.partOfSpeech == "n") {
            Text(
                "noun, with its article",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Options(s: Session, options: List<String>, right: String, serif: Boolean, active: Boolean) {
    // Frozen once checked, so the outgoing exercise keeps its colours as it slides away.
    val checked = s.checked
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
        options.forEachIndexed { i, option ->
            val state = when {
                !active -> TileState.IDLE
                checked == null -> if (s.selected == option) TileState.SELECTED else TileState.IDLE
                option == right -> TileState.RIGHT
                option == s.selected -> TileState.WRONG
                else -> TileState.IDLE
            }
            OptionTile(
                state = state,
                onClick = { s.selected = option },
                enabled = active && checked == null,
                modifier = Modifier.testTag("option$i"),
            ) {
                Text(
                    option,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = if (serif) CardFont else null,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun accents(code: String) = when (code) {
    "de" -> listOf("ä", "ö", "ü", "ß", "Ä", "Ö", "Ü")
    "fr" -> listOf("é", "è", "ê", "à", "â", "ç", "ô", "î", "û", "ù", "ë", "ï", "œ")
    else -> emptyList()
}

@Composable
private fun TypeAnswer(s: Session, note: Note, info: CourseInfo, active: Boolean) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(active) {
        if (active) {
            delay(250) // after the slide in
            runCatching { focus.requestFocus() }
        }
    }
    val checked = s.checked
    val game = gameColors()
    val border = when (checked) {
        null -> MaterialTheme.colorScheme.primary
        Check.RIGHT -> game.right
        Check.ALMOST -> game.gold
        Check.WRONG -> game.wrong
    }
    OutlinedTextField(
        value = if (active) s.typed else TextFieldValue(""),
        onValueChange = { if (checked == null) s.typed = it },
        readOnly = checked != null,
        placeholder = { Text("Type in ${info.name}") },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleLarge.copy(fontFamily = CardFont),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = border, unfocusedBorderColor = border.copy(alpha = 0.6f)),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { if (s.canCheck) s.check() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .testTag("answer"),
    )
    if (checked == null) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (a in accents(info.code)) {
                Raised(
                    onClick = {
                        val v = s.typed
                        val text = v.text.replaceRange(v.selection.min, v.selection.max, a)
                        s.typed = TextFieldValue(text, TextRange(v.selection.min + a.length))
                    },
                    face = MaterialTheme.colorScheme.surface,
                    lip = MaterialTheme.colorScheme.outlineVariant,
                    border = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(44.dp, 48.dp),
                ) {
                    Text(a, style = MaterialTheme.typography.titleMedium, fontFamily = CardFont)
                }
            }
        }
    }
}

@Composable
private fun Match(s: Session, ex: Exercise.Match, active: Boolean) {
    val mismatch = s.mismatch
    LaunchedEffect(mismatch) {
        if (mismatch != null) {
            delay(450)
            s.clearMismatch()
        }
    }
    // All paired: check straight away.
    LaunchedEffect(s.matched.size, active) {
        if (active && s.matched.size == ex.notes.size && s.checked == null) {
            delay(250)
            s.check()
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ex.notes.forEachIndexed { i, n ->
                val state = when {
                    !active -> TileState.DONE
                    n.key in s.matched -> TileState.DONE
                    mismatch?.first == n.key -> TileState.WRONG
                    s.pickedWord == n.key -> TileState.SELECTED
                    else -> TileState.IDLE
                }
                OptionTile(state, onClick = { s.tapWord(n.key) }, enabled = active, modifier = Modifier.testTag("word$i")) {
                    Text(n.word, style = MaterialTheme.typography.titleMedium, fontFamily = CardFont, textAlign = TextAlign.Center)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ex.meanings.forEachIndexed { i, m ->
                val done = ex.notes.any { it.meaning == m && it.key in s.matched }
                val state = when {
                    !active || done -> TileState.DONE
                    mismatch?.second == m -> TileState.WRONG
                    s.pickedMeaning == m -> TileState.SELECTED
                    else -> TileState.IDLE
                }
                OptionTile(state, onClick = { s.tapMeaning(m) }, enabled = active, modifier = Modifier.testTag("meaning$i")) {
                    Text(m, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun Results(result: SessionResult, onContinue: () -> Unit) {
    val game = gameColors()
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(120.dp)
                .background(game.goldContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = game.gold, modifier = Modifier.size(72.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text(
            when (result.kind) {
                SessionKind.LESSON -> if (result.perfect) "Perfect lesson!" else "Lesson complete!"
                SessionKind.REVIEW -> "Review done!"
                SessionKind.PRACTICE -> "Practice complete!"
            },
            color = game.gold.lip(),
            fontFamily = CardFont,
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
            textAlign = TextAlign.Center,
        )
        Text(
            when (result.kind) {
                SessionKind.LESSON -> "These words are now in your reviews. They'll come back just before you'd forget them."
                SessionKind.REVIEW -> "Each word's next review is set by how well you knew it."
                SessionKind.PRACTICE -> "Practice doesn't change when words come back."
            },
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, start = 12.dp, end = 12.dp),
        )
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ResultTile("Total XP", "${result.xp}", game.gold, icon = {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = game.gold)
            }, modifier = Modifier.weight(1f))
            ResultTile(
                if (result.accuracy == 100) "Amazing" else "Accuracy",
                "${result.accuracy}%",
                game.right,
                icon = { Icon(Icons.Rounded.TrackChanges, contentDescription = null, tint = game.right) },
                modifier = Modifier.weight(1f),
            )
            val secs = result.millis / 1000
            ResultTile("Time", "%d:%02d".format(secs / 60, secs % 60), colors.primary, icon = {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = colors.primary)
            }, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.weight(1f))
        ChunkyButton("Continue", onClick = onContinue)
    }
}
