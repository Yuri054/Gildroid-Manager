package com.floe.app

import com.floe.app.api.GlobalCounts
import com.floe.app.api.Song
import com.floe.app.data.Popular
import com.floe.app.data.PopularSongs
import com.floe.app.data.PopularStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class PopularSongsTest {
    private val library = (1..12).map { Song("s$it", "Song $it", "Ann") }
    private fun plays(songs: List<Song>) = GlobalCounts(5, 9, songs.associate { it.id to it.id.drop(1).toLong() }, "Last.fm")
    private fun run(
        weigh: Boolean = true, top: suspend () -> List<Song>?, all: suspend () -> List<Song>?,
        counts: suspend (List<Song>) -> GlobalCounts? = { plays(it) }, also: (Popular, Boolean) -> Unit = { _, _ -> },
    ): List<Pair<List<String>, Boolean>> = runBlocking {
        val seen = ArrayList<Pair<List<String>, Boolean>>()
        PopularSongs.find(weigh, top, all, counts) { p, settled -> seen += p.songs.map { it.id } to settled; also(p, settled) }
        seen
    }

    @Test fun settlesWithoutWaitingForTheServersOwnList() {
        // The server's list only comes once the settled one has shown: waiting for it would hang.
        val shown = CompletableDeferred<Unit>()
        val seen = run(top = { shown.await(); library.take(3) }, all = { library }) { _, settled -> if (settled) shown.complete(Unit) }
        assertEquals(listOf((12 downTo 3).map { "s$it" } to true), seen)
    }

    @Test fun showsTheServersListWhilePlaysAreLookedUp() {
        val shown = CompletableDeferred<Unit>()
        val seen = run(top = { library.take(3) }, all = { library }, counts = { shown.await(); plays(it) }) { _, settled -> if (!settled) shown.complete(Unit) }
        assertEquals(listOf("s1", "s2", "s3") to false, seen[0])
        assertEquals("s12", seen[1].first[0])
        assertEquals(2, seen.size)
    }

    @Test fun fewKnownSongsAreFilledUpFromTheServersList() {
        val few = library.take(4)
        val seen = run(top = { few }, all = { few }, counts = { plays(few.take(2)) })
        assertEquals(listOf("s2", "s1", "s3", "s4") to true, seen.last())
    }

    @Test fun withoutPlayCountsItIsTheServersList() {
        assertEquals(listOf(listOf("s1", "s2") to true), run(weigh = false, top = { library.take(2) }, all = { error("not asked") }))
    }

    @Test fun nothingSettlesWhenNothingAnswers() {
        assertTrue(run(top = { null }, all = { null }).isEmpty())
    }

    @Test fun theSameVersionIsPickedWhateverHasCome() {
        val plain = Song("a", "Song", "Ann", year = 1990)
        val later = Song("b", "Song", "Ann", year = 2005)
        val remaster = Song("c", "Song (2004 Remaster)", "Ann", year = 1980)
        assertEquals(listOf(plain), PopularSongs.pool(emptyList(), listOf(remaster, later, plain)))
        assertEquals(listOf(plain), PopularSongs.pool(listOf(remaster), listOf(later, plain)))
    }

    @Test fun keepsWhatWasShown() {
        val dir = Files.createTempDirectory("popular").toFile()
        val store = PopularStore(dir.resolve("p"))
        assertNull(store.read("ann"))
        store.write("ann", Popular(library.take(2), plays(library)))
        val (kept, at) = PopularStore(dir.resolve("p")).read("ann")!!
        assertEquals(listOf("s1", "s2"), kept.songs.map { it.id })
        assertEquals(mapOf("s1" to 1L, "s2" to 2L), kept.counts!!.songs)
        assertTrue(at > 0)
        store.forget()
        assertNull(store.read("ann"))
        dir.deleteRecursively()
    }
}
