package com.floe.app.ui.components

import android.content.Context
import android.content.Intent
import com.floe.app.FloeApp
import com.floe.app.api.Album
import com.floe.app.api.ShareLinks
import com.floe.app.api.Song
import com.floe.app.data.ShareMethod
import kotlinx.coroutines.launch

/** Shares [song] the way Settings > Developer options says (a Spotify link unless changed). */
fun shareSong(app: FloeApp, context: Context, song: Song) =
    share(app, context, "${song.title} by ${song.artist}", song.id) { spotify -> ShareLinks.song(song.title, song.artist, spotify) }

/** Shares [album] the way Settings > Developer options says. */
fun shareAlbum(app: FloeApp, context: Context, album: Album) =
    share(app, context, "${album.name} by ${album.artist}", album.id) { spotify -> ShareLinks.album(album.name, album.artist, spotify) }

/**
 * Finds the link, then opens the share sheet with "Name by Artist" and it.
 * - Spotify or song.link: when it isn't on the services (a demo, say, or offline), the name alone.
 * - Your server: it makes a share page, at the public address if one is set. If it can't, Floe
 *   says why and shares the Spotify link instead.
 */
private fun share(app: FloeApp, context: Context, text: String, id: String, find: suspend (spotify: Boolean) -> String?) {
    app.scope.launch {
        val method = app.settings.shareMethod.value
        var link: String? = null
        if (method == ShareMethod.SERVER && !com.floe.app.api.Monochrome.isId(id)) {
            val api = app.api
            link = runCatching {
                api?.createShare(id, text, app.settings.publicAddress.value)
            }.onFailure { app.say("Your server couldn't share it (${it.message ?: "no answer"}), so sharing the Spotify link") }
                .getOrNull()
        }
        if (link == null) {
            link = runCatching { find(method != ShareMethod.SONGLINK) }.getOrNull()
            if (link == null) app.say("Couldn't find it on other services, so sharing its name")
        }
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, if (link != null) "$text\n$link" else text)
        runCatching {
            context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
