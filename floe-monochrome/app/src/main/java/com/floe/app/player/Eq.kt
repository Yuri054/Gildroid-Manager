package com.floe.app.player

import android.media.audiofx.Equalizer
import com.floe.app.data.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The equalizer: Android's own, on the player's audio session. Its bands and presets come from
 * the phone, so they differ between phones; your levels are kept in [Settings] and put back
 * whenever the player (or its audio session) starts again. Some phones, and some Bluetooth
 * paths, don't let apps change the sound: then [info] stays null and [failed] says so.
 */
object Eq {
    /** What this phone's equalizer offers: its bands' centres (Hz), the range of a band (millibels), its presets. */
    data class Info(val bands: List<Int>, val min: Int, val max: Int, val presets: List<String>)

    private var eq: Equalizer? = null
    private val _info = MutableStateFlow<Info?>(null)
    val info: StateFlow<Info?> = _info.asStateFlow()
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()
    /** The player's audio session, for the phone's own equalizer screen. */
    var sessionId: Int = 0
        private set

    /** Puts the equalizer on audio session [id], with your settings. */
    @Synchronized
    fun attach(id: Int, settings: Settings) {
        if (id <= 0 || (id == sessionId && eq != null)) return
        release()
        sessionId = id
        val made = runCatching { Equalizer(0, id) }.getOrNull()
        if (made == null) { _failed.value = true; return }
        eq = made
        _failed.value = false
        _info.value = runCatching {
            val range = made.bandLevelRange
            Info(
                bands = (0 until made.numberOfBands).map { made.getCenterFreq(it.toShort()) / 1000 },
                min = range[0].toInt(), max = range[1].toInt(),
                presets = (0 until made.numberOfPresets).map { made.getPresetName(it.toShort()) },
            )
        }.getOrNull()
        apply(settings)
    }

    @Synchronized
    fun release() {
        runCatching { eq?.release() }
        eq = null
    }

    /** Sets the equalizer as [settings] say: on or off, and each band's level. */
    @Synchronized
    fun apply(settings: Settings) {
        val e = eq ?: return
        runCatching {
            val levels = settings.eqLevels.value
            val info = _info.value
            for (b in 0 until e.numberOfBands) {
                val level = levels.getOrNull(b) ?: 0
                e.setBandLevel(b.toShort(), level.coerceIn(info?.min ?: level, info?.max ?: level).toShort())
            }
            e.enabled = settings.eqOn.value
        }.onFailure { _failed.value = true }
    }

    /** Uses the phone's preset [index]: its levels become yours. */
    @Synchronized
    fun usePreset(index: Int, settings: Settings) {
        val e = eq ?: return
        runCatching {
            e.usePreset(index.toShort())
            val levels = (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()).toInt() }
            settings.setEq(levels, index)
            e.enabled = settings.eqOn.value
        }.onFailure { _failed.value = true }
    }

    /** Every band back to 0 dB. */
    fun setFlat(settings: Settings) {
        settings.setEq(List(_info.value?.bands?.size ?: 0) { 0 }, -1)
        apply(settings)
    }

    /** Sets band [band] to [level] (millibels): your own levels, no longer a preset. */
    fun setBand(band: Int, level: Int, settings: Settings) {
        val levels = settings.eqLevels.value.toMutableList()
        val bands = _info.value?.bands?.size ?: return
        while (levels.size < bands) levels += 0
        levels[band] = level
        settings.setEq(levels, -1)
        apply(settings)
    }
}
