package com.floe.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.floe.app.FloeApp
import com.floe.app.MainActivity
import com.floe.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Now playing on the home screen: the cover, the song and its artist, and previous, play or
 * pause, and next. 4x1 lays it all in a row; taller, the cover grows and the controls go under
 * the song. Tapping it opens the player. [WidgetState] keeps what it shows, written by
 * PlaybackService whenever the song or playing changes.
 */
class NowPlayingWidget : GlanceAppWidget() {
    companion object {
        private val ROW = DpSize(250.dp, 50.dp)
        private val TALL = DpSize(250.dp, 110.dp)
    }

    override val sizeMode = SizeMode.Responsive(setOf(ROW, TALL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val now = WidgetState.read(context)
        val cover = now.artwork?.let { loadCover(context, it) }
        provideContent { Content(now, cover) }
    }

    private suspend fun loadCover(context: Context, address: String): Bitmap? = runCatching {
        val request = coil.request.ImageRequest.Builder(context)
            .data(android.net.Uri.parse(address))
            .size(300)
            .allowHardware(false)
            .build()
        val result = coil.Coil.imageLoader(context).execute(request)
        (result as? coil.request.SuccessResult)?.drawable?.toBitmap(300, 300)
    }.getOrNull()

    @Composable
    private fun Content(now: WidgetState.Now, cover: Bitmap?) {
        val tall = LocalSize.current.height >= TALL.height
        val open = actionStartActivity(
            Intent(Glance.context(), MainActivity::class.java)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_NOW_PLAYING, now.title != null),
        )
        Box(
            GlanceModifier.fillMaxSize().cornerRadius(16.dp).background(Color(0xFF1F1F1F)).clickable(open).padding(8.dp),
        ) {
            val side = (LocalSize.current.height - 16.dp).coerceIn(34.dp, 140.dp)
            Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                CoverImage(cover, side)
                Spacer(GlanceModifier.width(12.dp))
                if (tall) {
                    Column(GlanceModifier.defaultWeight()) {
                        Words(now, GlanceModifier.fillMaxWidth())
                        Spacer(GlanceModifier.height(8.dp))
                        Controls(now)
                    }
                } else {
                    Words(now, GlanceModifier.defaultWeight())
                    Controls(now)
                }
            }
        }
    }

    @Composable
    private fun Words(now: WidgetState.Now, modifier: GlanceModifier) {
        Column(modifier) {
            Text(
                now.title ?: "Floe",
                maxLines = 1,
                style = TextStyle(color = ColorProvider(Color.White), fontSize = 15.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                now.artist ?: if (now.title == null) "Nothing playing" else "",
                maxLines = 1,
                style = TextStyle(color = ColorProvider(Color(0xFFB3B3B3)), fontSize = 13.sp),
            )
        }
    }

    @Composable
    private fun Controls(now: WidgetState.Now) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Control(R.drawable.ic_widget_previous, "Previous", "previous", 36)
            Control(if (now.playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play, if (now.playing) "Pause" else "Play", "toggle", 44)
            Control(R.drawable.ic_widget_next, "Next", "next", 36)
        }
    }

    @Composable
    private fun CoverImage(cover: Bitmap?, side: androidx.compose.ui.unit.Dp) {
        val modifier = GlanceModifier.size(side).cornerRadius(6.dp)
        if (cover != null) Image(ImageProvider(cover), contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
        else Box(modifier.background(Color(0xFF333333)), contentAlignment = Alignment.Center) {
            Image(ImageProvider(R.drawable.ic_floe_mark), contentDescription = null, modifier = GlanceModifier.size(side / 2))
        }
    }

    @Composable
    private fun Control(icon: Int, label: String, what: String, size: Int) {
        Image(
            ImageProvider(icon),
            contentDescription = label,
            modifier = GlanceModifier.size(size.dp).padding(6.dp)
                .clickable(actionRunCallback<ControlAction>(actionParametersOf(ControlAction.WHAT to what))),
        )
    }
}

/** Glance's context, for building the player's intent. */
private object Glance {
    @Composable
    fun context(): Context = androidx.glance.LocalContext.current
}

/** The widget's buttons: they work the player through the app, as the app's own buttons do. */
class ControlAction : ActionCallback {
    companion object {
        val WHAT = ActionParameters.Key<String>("what")
    }

    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as? FloeApp ?: return
        withContext(Dispatchers.Main) {
            when (parameters[WHAT]) {
                "toggle" -> app.player.toggle()
                "next" -> app.player.next()
                "previous" -> app.player.previous()
            }
        }
    }
}

class NowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NowPlayingWidget()
}

/** What the widget shows, kept on the phone so it's there after a restart. */
object WidgetState {
    data class Now(val title: String?, val artist: String?, val artwork: String?, val playing: Boolean)

    private var last: Now? = null

    fun read(context: Context): Now {
        val p = context.getSharedPreferences("widget", Context.MODE_PRIVATE)
        return Now(p.getString("title", null), p.getString("artist", null), p.getString("artwork", null), p.getBoolean("playing", false))
    }

    /** Keeps [now] and redraws the widgets, if anything changed. */
    fun save(app: FloeApp, now: Now) {
        if (now == last) return
        last = now
        app.getSharedPreferences("widget", Context.MODE_PRIVATE).edit()
            .putString("title", now.title).putString("artist", now.artist).putString("artwork", now.artwork)
            .putBoolean("playing", now.playing)
            .apply()
        app.scope.launch { runCatching { NowPlayingWidget().updateAll(app) } }
    }
}
