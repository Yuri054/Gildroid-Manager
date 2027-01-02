package com.gildroid.home.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AbsListView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.gildroid.home.data.Widgets
import kotlin.math.abs
import kotlin.math.roundToInt

/** A widget's view, which can also be held to bring up its menu, whatever is under the finger. */
class HomeWidgetView(context: Context) : AppWidgetHostView(context) {
    /** Held, at this point within the widget. */
    var onHold: ((Float, Float) -> Unit)? = null
    private var held = false
    private var downX = 0f
    private var downY = 0f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val hold = Runnable {
        held = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onHold?.invoke(downX, downY)
    }

    private fun track(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                held = false
                downX = event.x
                downY = event.y
                removeCallbacks(hold)
                postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (abs(event.x - downX) > slop || abs(event.y - downY) > slop) removeCallbacks(hold)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(hold)
        }
    }

    // Once held, the touch is taken from the widget, so letting go doesn't also tap it.
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        track(event)
        return held
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        track(event)
        return true
    }

    override fun cancelLongPress() {
        super.cancelLongPress()
        removeCallbacks(hold)
    }

    /** Whether it has a list that scrolls, so a swipe up or down here is the widget's. */
    fun scrolls(): Boolean = hasList(this)

    private fun hasList(view: View): Boolean = view is AbsListView && (view.canScrollVertically(1) || view.canScrollVertically(-1)) ||
        view is ViewGroup && (0 until view.childCount).any { hasList(view.getChildAt(it)) }
}

/** The widget [id] itself, filling [modifier]'s space. */
@Composable
fun HomeWidget(
    widgets: Widgets,
    id: Int,
    info: AppWidgetProviderInfo,
    onView: (HomeWidgetView) -> Unit,
    onHold: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val held by rememberUpdatedState(onHold)
    val density = context.resources.displayMetrics.density
    key(id) {
        val view = remember {
            (widgets.host.createView(context as Activity, id, info) as HomeWidgetView)
        }
        AndroidView(
            factory = {
                onView(view)
                view.onHold = { x, y -> held(x, y) }
                view
            },
            modifier = modifier.onSizeChanged { size ->
                // The widget lays itself out for the room it has.
                val width = (size.width / density).roundToInt()
                val height = (size.height / density).roundToInt()
                runCatching {
                    view.updateAppWidgetOptions(
                        Bundle().apply {
                            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
                            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
                            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
                            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
                        },
                    )
                }
            },
        )
    }
}

/** Which widget to put on the home screen. */
@Composable
fun WidgetPickerDialog(widgets: Widgets, onSelect: (AppWidgetProviderInfo) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val all = remember { widgets.available() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a widget") },
        text = {
            if (all.isEmpty()) {
                Text("No installed app offers a widget.")
            } else {
                LazyColumn {
                    items(all) { info ->
                        val label = remember(info) { info.loadLabel(context.packageManager) }
                        val appName = remember(info) { widgets.appName(info) }
                        Row(Modifier.fillMaxWidth().clickable { onSelect(info) }.padding(vertical = 10.dp)) {
                            Column {
                                Text(label, style = MaterialTheme.typography.bodyLarge)
                                Text(appName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
