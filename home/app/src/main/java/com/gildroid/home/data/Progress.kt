package com.gildroid.home.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What a Gildroid app says about today: its streak, and how far today has got. */
@Immutable
data class AppProgress(
    /** What the streak counts, like "Days written". */
    val name: String,
    val streak: Int,
    val best: Int,
    val doneToday: Boolean,
    /** Today in a line, like "412 words written today". */
    val summary: String,
    /** How far today has got, 0 to 1, if the app measures it. */
    val progress: Float?,
)

/** A Gildroid app on the progress page: its progress, or null if it's too old to share it. */
@Immutable
data class ProgressRow(val app: LaunchableApp, val progress: AppProgress?)

/**
 * Reads the Gildroid apps' progress for the home screen's second page. Each app
 * shares it from content://<package>.progress/today, readable only by apps signed
 * with the same key, with the columns name, streak, best, done_today, summary and
 * progress (0 to 1, or below 0 if it doesn't measure one).
 */
object Progress {
    /** The Gildroid apps with a daily habit to keep up. */
    val tracked = setOf(
        Gildroid.WORD_NERD,
        "com.buchmory.app",
        "io.github.yuri054.scribidib",
        "io.github.yuri054.lingwah",
        "io.github.yuri054.ordelees",
        "io.github.yuri054.mule",
    )

    fun uri(packageName: String): Uri = Uri.parse("content://$packageName.progress/today")

    suspend fun read(context: Context, family: List<LaunchableApp>): List<ProgressRow> = coroutineScope {
        family.filter { it.packageName in tracked }.map { app ->
            async(Dispatchers.IO) { ProgressRow(app, withTimeoutOrNull(3_000) { readOne(context, app.packageName) }) }
        }.awaitAll()
    }

    private suspend fun readOne(context: Context, packageName: String): AppProgress? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(uri(packageName), null, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                fun int(name: String) = c.getColumnIndex(name).takeIf { it >= 0 }?.let { c.getInt(it) } ?: 0
                fun text(name: String) = c.getColumnIndex(name).takeIf { it >= 0 }?.let { c.getString(it) }.orEmpty()
                val p = c.getColumnIndex("progress").takeIf { it >= 0 && !c.isNull(it) }?.let { c.getDouble(it) }
                AppProgress(
                    name = text("name").ifEmpty { "Day streak" },
                    streak = int("streak").coerceAtLeast(0),
                    best = int("best").coerceAtLeast(0),
                    doneToday = int("done_today") != 0,
                    summary = text("summary"),
                    progress = p?.takeIf { it >= 0 }?.toFloat()?.coerceIn(0f, 1f),
                )
            }
        }.getOrNull()
    }
}
