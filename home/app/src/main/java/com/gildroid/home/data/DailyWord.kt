package com.gildroid.home.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * Word Nerd's word of the day for the home screen. Asked for once a day (and again
 * an hour later if Word Nerd wasn't there), not every time you come home, so Word
 * Nerd isn't woken up for nothing.
 */
class DailyWord(private val context: Context) {
    private val _word = MutableStateFlow<WordOfTheDay?>(null)
    val word: StateFlow<WordOfTheDay?> = _word.asStateFlow()

    private val mutex = Mutex()
    private var loadedOn: LocalDate? = null
    private var triedAt = 0L

    suspend fun refresh(force: Boolean = false) = mutex.withLock {
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        val fresh = _word.value != null && loadedOn == today
        if (!force && (fresh || (_word.value == null && now - triedAt < RETRY_MS && loadedOn == today))) return@withLock
        triedAt = now
        loadedOn = today
        _word.value = WordNerd.today(context)
    }

    private companion object {
        const val RETRY_MS = 60 * 60 * 1000L
    }
}
