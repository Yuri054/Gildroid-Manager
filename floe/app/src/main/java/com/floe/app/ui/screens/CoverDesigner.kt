package com.floe.app.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.floe.app.ui.components.LocalFloe
import com.floe.app.ui.components.LocalNav
import com.floe.app.ui.components.Loaded
import com.floe.app.ui.components.rememberLoader
import com.floe.app.ui.theme.TitleFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// --- The design ---

private enum class CoverKind { TEXT, STICKER, IMAGE }

private enum class CoverEffect(val label: String) { NONE("None"), SHADOW("Shadow"), OUTLINE("Outline"), GLOW("Glow"), BOX("Box"), PILL("Pill") }

private enum class CoverFace(val label: String) { SANS("Sans"), TITLE("Theme"), SERIF("Serif"), MONO("Mono"), HAND("Hand") }

private enum class CoverFill(val label: String) { HORIZONTAL("Horizontal"), VERTICAL("Vertical"), RADIAL("Radial"), CORNERS("Corners"), SOLID("Solid") }

/** One thing on the cover. [x] and [y] place its middle, as fractions of the cover; [size] is text height as a fraction of its width. */
private data class CoverLayer(
    val id: Long,
    val kind: CoverKind,
    val text: String = "",
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val size: Float = 0.1f,
    val weight: Int = 800,
    val spacing: Float = 0f,
    val face: CoverFace = CoverFace.SANS,
    val color: Color = Color.White,
    val effect: CoverEffect = CoverEffect.NONE,
    val image: ImageBitmap? = null,
)

/** A colour of the background: a [base] from the palette, darkened toward black or lightened toward white by [tone] (0.5 is the base). */
private data class CoverStop(val base: Color, val tone: Float = 0.5f) {
    val color: Color get() = if (tone < 0.5f) lerp(Color.Black, base, tone * 2f) else lerp(base, Color.White, (tone - 0.5f) * 2f)
}

private val PALETTE = listOf(
    Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFFFFE135), Color(0xFF34E36B), Color(0xFF00E5FF), Color(0xFF2F6BFF),
    Color(0xFF6E3BFF), Color(0xFFFF3DF5), Color(0xFFB026FF), Color(0xFFFF5C8A), Color.Black, Color.White,
)

/** Stickers: emoji, drawn by the phone's own emoji font. */
private val STICKERS = listOf(
    "Music" to listOf("🎵", "🎶", "🎸", "🎧", "🎤", "🥁", "🎹", "🎷", "🎺", "🎻", "📻", "💿", "📼", "🪩", "🔊", "🪕"),
    "Moods" to listOf("☀️", "🌙", "⭐", "✨", "🔥", "💧", "🌈", "⚡", "❄️", "☁️", "🌪️", "🌊", "💤", "💫", "🌀", "🫧"),
    "Love" to listOf("❤️", "💖", "💔", "💘", "💋", "🎀", "🌹", "🥀", "💌", "😍", "🫶", "💜"),
    "Fun" to listOf("😎", "🤘", "👽", "👾", "🤖", "💀", "👻", "🎃", "🍕", "🍦", "🍒", "🍩", "🏀", "🎮", "🛹", "🚀"),
    "Nature" to listOf("🌵", "🌸", "🌻", "🍄", "🌲", "🍁", "🐍", "🦋", "🐸", "🦖", "🐈", "🐕", "🌍", "🪐", "🌋", "🏝️"),
    "Road" to listOf("🚗", "🏎️", "🚲", "✈️", "🚂", "🗺️", "🏙️", "🌃", "🌅", "🏔️", "⛺", "🎡"),
)

private fun randomStops(): List<CoverStop> {
    val count = if (Random.nextInt(4) == 0) 3 else 2
    return PALETTE.take(10).shuffled().take(count).map { CoverStop(it, 0.5f) }
}

// --- The screen ---

/**
 * Design a playlist's cover, as on Spotify: a background of one to four colours in a gradient,
 * the playlist's name as a label, more text, your own pictures and stickers, each dragged,
 * pinched and turned on the cover. Saved as a picture on the phone, used wherever the
 * playlist's cover shows.
 */
@Composable
fun CoverDesignerScreen(playlistId: String) {
    val app = LocalFloe.current
    val loader = rememberLoader(playlistId) { app.api?.playlist(playlistId)?.playlist ?: error("Not signed in.") }
    Box(Modifier.fillMaxSize().background(Color(0xFF121212))) {
        Loaded(loader) { playlist -> Designer(playlist.id, playlist.name, playlist.coverArt) }
    }
}

private enum class CoverPanel(val label: String, val icon: ImageVector) {
    LABELS("Labels", Icons.Outlined.Sell),
    TEXT("Text", Icons.Outlined.TextFields),
    IMAGE("Image", Icons.Outlined.Image),
    BACKGROUND("Background", Icons.Outlined.Gradient),
    STICKERS("Stickers", Icons.Outlined.EmojiEmotions),
}

@Composable
private fun Designer(playlistId: String, name: String, coverArt: String?) {
    val app = LocalFloe.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nextId by remember { mutableStateOf(2L) }
    fun newId() = nextId++
    val layers = remember {
        mutableStateListOf(CoverLayer(1L, CoverKind.TEXT, text = name, y = 0.62f, size = 0.09f, weight = 800, effect = CoverEffect.BOX, rotation = -2f))
    }
    var stops by remember { mutableStateOf(randomStops()) }
    var fill by remember { mutableStateOf(CoverFill.VERTICAL) }
    var selected by remember { mutableStateOf<Long?>(null) }
    var panel by remember { mutableStateOf(CoverPanel.LABELS) }
    var saving by remember { mutableStateOf(false) }
    val shot = rememberGraphicsLayer()

    fun update(id: Long, change: (CoverLayer) -> CoverLayer) {
        val i = layers.indexOfFirst { it.id == id }
        if (i >= 0) layers[i] = change(layers[i])
    }
    fun add(layer: CoverLayer) {
        layers.add(layer)
        selected = layer.id
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val bitmap = withContext(Dispatchers.IO) { runCatching { decode(context, uri, 1600) }.getOrNull() }
            if (bitmap == null) app.say("Couldn't open that picture.") else add(CoverLayer(newId(), CoverKind.IMAGE, image = bitmap))
        }
    }

    fun save() {
        val ids = listOfNotNull(coverArt).ifEmpty { listOf("pl-$playlistId") }
        saving = true
        selected = null
        scope.launch {
            // Let the cover draw once without the selection outline before taking it.
            withFrameNanos { }
            withFrameNanos { }
            val result = runCatching {
                val bitmap = shot.toImageBitmap().asAndroidBitmap()
                withContext(Dispatchers.IO) {
                    val dir = File(context.filesDir, "covers").apply { mkdirs() }
                    // A new name each time, so nothing shows an older copy kept under the same address.
                    dir.listFiles { f -> f.name.startsWith("playlist-$playlistId-") }?.forEach { it.delete() }
                    val file = File(dir, "playlist-$playlistId-${System.currentTimeMillis()}.jpg")
                    file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
                    file
                }
            }
            saving = false
            result.onSuccess { file ->
                app.artwork.set("playlist:$playlistId", ids, Uri.fromFile(file).toString())
                app.say("Cover saved")
                nav.back()
            }.onFailure { app.say("Couldn't save the cover.") }
        }
    }

    BackHandler(selected != null) { selected = null }

    Column(Modifier.fillMaxSize().imePadding()) {
        // Cancel, the title, Save.
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = nav::back) { Text("Cancel", color = Color.White) }
            Text("Create cover art", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            TextButton(onClick = ::save, enabled = !saving) { Text("Save", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .aspectRatio(1f, matchHeightConstraintsFirst = true)
                    .drawWithContent {
                        shot.record { this@drawWithContent.drawContent() }
                        drawLayer(shot)
                    },
            ) {
                CoverCanvas(layers, stops, fill, selected, onSelect = { selected = it; if (it != null) panel = panelFor(layers.firstOrNull { l -> l.id == it }) })
            }
        }
        // The panel for what's picked, or for the tab.
        Column(
            Modifier
                .fillMaxWidth()
                .height(270.dp)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(Color(0xFF1F1F1F)),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(width = 32.dp, height = 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f)))
            val current = layers.firstOrNull { it.id == selected }
            if (current != null) {
                LayerPanel(
                    current,
                    onChange = { change -> update(current.id, change) },
                    onFront = { layers.remove(current); layers.add(current) },
                    onBack = { layers.remove(current); layers.add(0, current) },
                    onCopy = { add(current.copy(id = newId(), x = (current.x + 0.05f).coerceAtMost(1f), y = (current.y + 0.05f).coerceAtMost(1f))) },
                    onDelete = { layers.remove(current); selected = null },
                    onDone = { selected = null },
                )
            } else when (panel) {
                CoverPanel.LABELS -> LabelsPanel { style ->
                    // The playlist's name: restyle the first text, or add it back if it's gone.
                    val title = layers.firstOrNull { it.kind == CoverKind.TEXT }
                    if (title == null) add(style(CoverLayer(newId(), CoverKind.TEXT, text = name, y = 0.62f)))
                    else update(title.id, style)
                }
                CoverPanel.TEXT -> PanelBody("Add text and make it yours with colours, styles and effects.") {
                    com.floe.app.ui.components.PillButton(onClick = { add(CoverLayer(newId(), CoverKind.TEXT, text = "Text", y = 0.35f, size = 0.08f)) }) {
                        Text("Add text", color = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                CoverPanel.IMAGE -> PanelBody("Add pictures from your phone. Pinch to size them, turn with two fingers.") {
                    com.floe.app.ui.components.PillButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Add image", color = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                CoverPanel.BACKGROUND -> BackgroundPanel(stops, fill, onStops = { stops = it }, onFill = { fill = it })
                CoverPanel.STICKERS -> StickersPanel { emoji ->
                    add(CoverLayer(newId(), CoverKind.STICKER, text = emoji, x = 0.3f + Random.nextFloat() * 0.4f, y = 0.25f + Random.nextFloat() * 0.3f, size = 0.16f))
                }
            }
        }
        // The tabs.
        Row(Modifier.fillMaxWidth().background(Color(0xFF1F1F1F)).navigationBarsPadding().height(60.dp)) {
            CoverPanel.entries.forEach { p ->
                val on = p == panel && selected == null
                Column(
                    Modifier.weight(1f).fillMaxSize().clickable { selected = null; panel = p },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val tint = if (on) Color.White else Color.White.copy(alpha = 0.6f)
                    Icon(p.icon, null, tint = tint, modifier = Modifier.size(22.dp))
                    Text(p.label, color = tint, fontSize = 11.sp)
                }
            }
        }
    }
}

private fun panelFor(layer: CoverLayer?): CoverPanel = when (layer?.kind) {
    CoverKind.STICKER -> CoverPanel.STICKERS
    CoverKind.IMAGE -> CoverPanel.IMAGE
    else -> CoverPanel.TEXT
}

// --- The cover itself ---

@Composable
private fun CoverCanvas(
    layers: MutableList<CoverLayer>,
    stops: List<CoverStop>,
    fill: CoverFill,
    selected: Long?,
    onSelect: (Long?) -> Unit,
) {
    val density = LocalDensity.current
    // Where each layer is, before it's scaled and turned: for finding what a touch lands on.
    val bounds = remember { mutableStateMapOf<Long, Rect>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val slop = with(density) { 14.dp.toPx() }
    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(2.dp))
            .onGloballyPositioned { origin = it.positionInRoot() }
            .drawBehind { drawRect(background(stops, fill, size.width, size.height)) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val hit = layers.lastOrNull { l -> bounds[l.id]?.let { touches(it, l, down.position, slop) } == true }?.id
                    onSelect(hit)
                    if (hit == null) return@awaitEachGesture
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.none { it.pressed }) break
                        val zoom = event.calculateZoom()
                        val turn = event.calculateRotation()
                        val pan = event.calculatePan()
                        if (pan == Offset.Zero && zoom == 1f && turn == 0f) continue
                        val i = layers.indexOfFirst { it.id == hit }
                        if (i < 0) break
                        val l = layers[i]
                        layers[i] = l.copy(
                            x = (l.x + pan.x / size.width).coerceIn(0f, 1f),
                            y = (l.y + pan.y / size.height).coerceIn(0f, 1f),
                            scale = (l.scale * zoom).coerceIn(0.2f, 8f),
                            rotation = l.rotation + turn,
                        )
                        event.changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        val widthPx = remember { mutableStateOf(0f) }
        Box(Modifier.fillMaxSize().onGloballyPositioned { widthPx.value = it.size.width.toFloat() })
        val w = widthPx.value
        if (w > 0f) layers.forEach { layer ->
            Box(
                Modifier
                    .centredAt(layer.x, layer.y)
                    .onGloballyPositioned { c ->
                        val p = c.positionInRoot() - origin
                        bounds[layer.id] = Rect(p, androidx.compose.ui.geometry.Size(c.size.width.toFloat(), c.size.height.toFloat()))
                    }
                    .graphicsLayer {
                        scaleX = layer.scale
                        scaleY = layer.scale
                        rotationZ = layer.rotation
                    }
                    .then(if (layer.id == selected) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(4.dp)) else Modifier),
            ) {
                LayerContent(layer, w)
            }
        }
    }
}

/** Whether [p] falls on [layer], laid out at [r] and then scaled and turned about its middle. */
private fun touches(r: Rect, layer: CoverLayer, p: Offset, slop: Float): Boolean {
    val c = r.center
    val a = Math.toRadians(-layer.rotation.toDouble())
    val dx = p.x - c.x
    val dy = p.y - c.y
    val lx = (dx * cos(a) - dy * sin(a)).toFloat() / layer.scale
    val ly = (dx * sin(a) + dy * cos(a)).toFloat() / layer.scale
    return kotlin.math.abs(lx) <= r.width / 2 + slop && kotlin.math.abs(ly) <= r.height / 2 + slop
}

/** Places its content with its middle at ([fx], [fy]) of the space it's given. */
private fun Modifier.centredAt(fx: Float, fy: Float) = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        p.place((constraints.maxWidth * fx - p.width / 2f).roundToInt(), (constraints.maxHeight * fy - p.height / 2f).roundToInt())
    }
}

private fun background(stops: List<CoverStop>, fill: CoverFill, w: Float, h: Float): Brush {
    val colors = stops.map { it.color }
    if (fill == CoverFill.SOLID || colors.size < 2) return androidx.compose.ui.graphics.SolidColor(colors.firstOrNull() ?: Color.DarkGray)
    return when (fill) {
        CoverFill.HORIZONTAL -> Brush.horizontalGradient(colors)
        CoverFill.VERTICAL -> Brush.verticalGradient(colors)
        CoverFill.RADIAL -> Brush.radialGradient(colors, center = Offset(w / 2, h / 2), radius = maxOf(w, h) * 0.75f)
        else -> Brush.linearGradient(colors, start = Offset.Zero, end = Offset(w, h))
    }
}

@Composable
private fun fontOf(face: CoverFace): FontFamily = when (face) {
    CoverFace.SANS -> FontFamily.SansSerif
    CoverFace.TITLE -> TitleFont
    CoverFace.SERIF -> FontFamily.Serif
    CoverFace.MONO -> FontFamily.Monospace
    CoverFace.HAND -> FontFamily.Cursive
}

/** A layer as it shows: [w] is the cover's width in pixels, which text sizes go by. */
@Composable
private fun LayerContent(layer: CoverLayer, w: Float) {
    val density = LocalDensity.current
    when (layer.kind) {
        CoverKind.IMAGE -> layer.image?.let { img ->
            val width = with(density) { (w * 0.6f).toDp() }
            Image(img, null, Modifier.width(width).aspectRatio(img.width.toFloat() / img.height.coerceAtLeast(1)), contentScale = ContentScale.Crop)
        }
        CoverKind.STICKER -> Text(layer.text, fontSize = with(density) { (w * layer.size).toSp() }, lineHeight = with(density) { (w * layer.size * 1.15f).toSp() })
        CoverKind.TEXT -> {
            val px = w * layer.size
            val size = with(density) { px.toSp() }
            val base = TextStyle(
                fontSize = size,
                lineHeight = size * 1.1f,
                fontWeight = FontWeight(layer.weight.coerceIn(100, 1000)),
                fontFamily = fontOf(layer.face),
                letterSpacing = layer.spacing.em,
                textAlign = TextAlign.Center,
                color = layer.color,
            )
            val style = when (layer.effect) {
                CoverEffect.SHADOW -> base.copy(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, px * 0.06f), px * 0.12f))
                CoverEffect.GLOW -> base.copy(shadow = Shadow(layer.color, Offset.Zero, px * 0.45f))
                CoverEffect.OUTLINE -> base.copy(drawStyle = Stroke(width = px * 0.05f))
                else -> base
            }
            val pad = with(density) { (px * 0.28f).toDp() }
            when (layer.effect) {
                CoverEffect.BOX -> Box(Modifier.graphicsLayer { rotationZ = 1.5f }.background(Color.Black, RoundedCornerShape(3.dp)).padding(horizontal = pad, vertical = pad * 0.45f)) {
                    Text(layer.text, style = style.copy(color = if (layer.color == Color.Black) Color.White else layer.color), modifier = Modifier.graphicsLayer { rotationZ = -1.5f })
                }
                CoverEffect.PILL -> Box(Modifier.background(Color.White, CircleShape).padding(horizontal = pad * 1.2f, vertical = pad * 0.4f)) {
                    Text(layer.text, style = style.copy(color = if (layer.color == Color.White) Color.Black else layer.color))
                }
                else -> Text(layer.text, style = style)
            }
        }
    }
}

// --- The panels ---

@Composable
private fun PanelBody(note: String, button: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        button()
        Spacer(Modifier.height(12.dp))
        Text(note, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PanelTitle(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center)
}

/** Ready-made looks for the playlist's name. */
@Composable
private fun LabelsPanel(apply: ((CoverLayer) -> CoverLayer) -> Unit) {
    val looks: List<Pair<String, (CoverLayer) -> CoverLayer>> = listOf(
        "Box" to { l: CoverLayer -> l.copy(effect = CoverEffect.BOX, face = CoverFace.SANS, weight = 800, color = Color.White, size = 0.09f, spacing = 0f, rotation = -2f) },
        "Plain" to { l: CoverLayer -> l.copy(effect = CoverEffect.NONE, face = CoverFace.SANS, weight = 900, color = Color.White, size = 0.11f, spacing = -0.02f, rotation = 0f) },
        "Shadow" to { l: CoverLayer -> l.copy(effect = CoverEffect.SHADOW, face = CoverFace.SANS, weight = 800, color = Color.White, size = 0.1f, spacing = 0f, rotation = 0f) },
        "Pill" to { l: CoverLayer -> l.copy(effect = CoverEffect.PILL, face = CoverFace.SANS, weight = 700, color = Color.Black, size = 0.07f, spacing = 0f, rotation = 0f) },
        "Outline" to { l: CoverLayer -> l.copy(effect = CoverEffect.OUTLINE, face = CoverFace.SANS, weight = 900, color = Color.White, size = 0.13f, spacing = 0.02f, rotation = 0f) },
        "Glow" to { l: CoverLayer -> l.copy(effect = CoverEffect.GLOW, face = CoverFace.SANS, weight = 700, color = Color.White, size = 0.1f, spacing = 0.04f, rotation = 0f) },
        "Classic" to { l: CoverLayer -> l.copy(effect = CoverEffect.NONE, face = CoverFace.SERIF, weight = 700, color = Color.White, size = 0.1f, spacing = 0f, rotation = 0f) },
        "Hand" to { l: CoverLayer -> l.copy(effect = CoverEffect.SHADOW, face = CoverFace.HAND, weight = 600, color = Color.White, size = 0.12f, spacing = 0f, rotation = -6f) },
        "Type" to { l: CoverLayer -> l.copy(effect = CoverEffect.NONE, face = CoverFace.MONO, weight = 700, color = Color.White, size = 0.08f, spacing = 0.08f, rotation = 0f) },
    )
    Column(Modifier.fillMaxSize()) {
        PanelTitle("Labels")
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(looks) { (name, look) ->
                // Each look shown on "Title" over a dark gradient.
                Box(
                    Modifier
                        .height(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF3A3A6A), Color(0xFF1E5E5A))))
                        .clickable { apply(look) },
                    contentAlignment = Alignment.Center,
                ) {
                    LayerContent(look(CoverLayer(0, CoverKind.TEXT, text = "Title")), with(LocalDensity.current) { 170.dp.toPx() })
                    Text(name, Modifier.align(Alignment.BottomEnd).padding(4.dp), color = Color.White.copy(alpha = 0.55f), fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun Tabs(options: List<String>, at: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
        options.forEachIndexed { i, label ->
            Column(Modifier.clickable { onPick(i) }.padding(horizontal = 14.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, color = if (i == at) Color.White else Color.White.copy(alpha = 0.55f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(width = 24.dp, height = 2.dp).background(if (i == at) Color.White else Color.Transparent))
            }
        }
    }
}

@Composable
private fun Swatches(current: Color?, onPick: (Color) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PALETTE.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { c ->
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(if (c == current) 3.dp else 1.dp, if (c == current) Color.White else Color.White.copy(alpha = 0.25f), CircleShape)
                            .clickable { onPick(c) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LabelledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.width(64.dp))
        Slider(
            value, onChange, Modifier.weight(1f), valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.25f)),
        )
    }
}

@Composable
private fun BackgroundPanel(stops: List<CoverStop>, fill: CoverFill, onStops: (List<CoverStop>) -> Unit, onFill: (CoverFill) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    var at by remember { mutableStateOf(0) }
    val index = at.coerceIn(0, stops.lastIndex)
    Column(Modifier.fillMaxSize()) {
        Tabs(listOf("Color", "Style"), tab) { tab = it }
        if (tab == 0) {
            Spacer(Modifier.height(8.dp))
            Swatches(stops[index].base) { c -> onStops(stops.toMutableList().also { it[index] = CoverStop(c, 0.5f) }) }
            LabelledSlider("Shade", stops[index].tone, 0.1f..0.9f) { t -> onStops(stops.toMutableList().also { it[index] = it[index].copy(tone = t) }) }
            // The colours in the gradient: pick one to change, add or take one away, or let chance choose.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Colors", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.width(56.dp))
                stops.forEachIndexed { i, s ->
                    Box(
                        Modifier
                            .padding(end = 8.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(s.color)
                            .border(if (i == index) 3.dp else 1.dp, if (i == index) Color.White else Color.White.copy(alpha = 0.3f), CircleShape)
                            .clickable { at = i },
                    )
                }
                if (stops.size > 1) IconButton(onClick = { onStops(stops.filterIndexed { i, _ -> i != index }); at = 0 }) {
                    Icon(Icons.Rounded.Remove, "Remove this colour", tint = Color.White)
                }
                if (stops.size < 4) IconButton(onClick = { onStops(stops + CoverStop(PALETTE.random(), 0.5f)); at = stops.size }) {
                    Icon(Icons.Rounded.Add, "Add a colour", tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { onStops(randomStops()); at = 0 }) { Icon(Icons.Rounded.Shuffle, "Random colours", tint = Color.White) }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CoverFill.entries.forEach { f ->
                    val on = f == fill
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (on) Color.White else Color(0xFF2A2A2A))
                            .clickable { onFill(f) }
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .drawBehind { drawRect(background(stops, f, size.width, size.height)) },
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(f.label, color = if (on) Color.Black else Color.White, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StickersPanel(onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PanelTitle("Stickers")
        LazyVerticalGrid(GridCells.Fixed(6), Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            STICKERS.forEach { (group, emoji) ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(group, Modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                items(emoji) { e ->
                    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).clickable { onPick(e) }, contentAlignment = Alignment.Center) {
                        Text(e, fontSize = 30.sp)
                    }
                }
            }
        }
    }
}

/** The tools for the picked layer: its text and style for words, and moving it up or down, copying or deleting for all. */
@Composable
private fun ColumnScope.LayerPanel(
    layer: CoverLayer,
    onChange: ((CoverLayer) -> CoverLayer) -> Unit,
    onFront: () -> Unit,
    onBack: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onFront) { Icon(Icons.Outlined.FlipToFront, "Bring to front", tint = Color.White) }
        IconButton(onClick = onBack) { Icon(Icons.Outlined.FlipToBack, "Send to back", tint = Color.White) }
        IconButton(onClick = onCopy) { Icon(Icons.Outlined.ContentCopy, "Copy", tint = Color.White) }
        IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Delete", tint = Color.White) }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onDone) { Text("Done", color = Color.White, fontWeight = FontWeight.Bold) }
    }
    when (layer.kind) {
        CoverKind.TEXT -> {
            var tab by remember { mutableStateOf(0) }
            OutlinedTextField(
                layer.text, { t -> onChange { it.copy(text = t) } },
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                singleLine = false, maxLines = 2,
                textStyle = TextStyle(color = Color.White),
            )
            Tabs(listOf("Style", "Color", "Effects"), tab) { tab = it }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                when (tab) {
                    0 -> {
                        LabelledSlider("Size", layer.size, 0.04f..0.25f) { v -> onChange { it.copy(size = v) } }
                        LabelledSlider("Weight", layer.weight.toFloat(), 300f..900f) { v -> onChange { it.copy(weight = (v / 100).roundToInt() * 100) } }
                        LabelledSlider("Spacing", layer.spacing, -0.06f..0.3f) { v -> onChange { it.copy(spacing = v) } }
                        Chips(CoverFace.entries.map { it.label }, layer.face.ordinal) { i -> onChange { it.copy(face = CoverFace.entries[i]) } }
                    }
                    1 -> {
                        Spacer(Modifier.height(8.dp))
                        Swatches(layer.color) { c -> onChange { it.copy(color = c) } }
                    }
                    else -> Chips(CoverEffect.entries.map { it.label }, layer.effect.ordinal) { i -> onChange { it.copy(effect = CoverEffect.entries[i]) } }
                }
            }
        }
        CoverKind.STICKER, CoverKind.IMAGE -> {
            Text(
                "Drag to move it. Pinch to size it and turn it with two fingers.",
                Modifier.fillMaxWidth().padding(16.dp),
                color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, textAlign = TextAlign.Center,
            )
            LabelledSlider("Size", layer.scale, 0.2f..4f) { v -> onChange { it.copy(scale = v) } }
            LabelledSlider("Turn", layer.rotation, -180f..180f) { v -> onChange { it.copy(rotation = v) } }
        }
    }
}

@Composable
private fun Chips(labels: List<String>, at: Int, onPick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == at
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (on) Color.White else Color(0xFF2A2A2A))
                    .clickable { onPick(i) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) { Text(label, color = if (on) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** A picture from the phone, made small enough to work with ([max] pixels on its longer side at most, roughly). */
private fun decode(context: Context, uri: Uri, max: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= max) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
}
