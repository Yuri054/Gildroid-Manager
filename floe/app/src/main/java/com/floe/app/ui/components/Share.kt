package com.floe.app.ui.components

import android.content.Context
import android.content.Intent
import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.ShareLinks
import com.floe.app.api.Song
import kotlinx.coroutines.launch

/** Shares [song] as a Spotify link, through Android's share sheet. */
fun shareSong(app: FloeApp, context: Context, song: Song) =
    share(app, context, "${song.title} by ${song.artist}") { ShareLinks.song(song.title, song.artist) }

/** Shares [album] as a Spotify link, through Android's share sheet. */
fun shareAlbum(app: FloeApp, context: Context, album: Album) =
    share(app, context, "${album.name} by ${album.artist}") { ShareLinks.album(album.name, album.artist) }

/**
 * Finds the link, then opens the share sheet with "Name by Artist" and it. When it isn't on the
 * services (a demo, say, or offline), the name alone is shared, and Floe says so.
 */
private fun share(app: FloeApp, context: Context, text: String, find: suspend () -> String?) {
    app.scope.launch {
        val link = runCatching { find() }.getOrNull()
        if (link == null) app.say("Couldn't find it on Spotify, so sharing its name")
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, if (link != null) "$text\n$link" else text)
        runCatching {
            context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
