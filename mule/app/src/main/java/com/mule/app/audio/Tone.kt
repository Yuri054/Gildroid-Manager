package com.mule.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Plays a reference note, plucked-string style, to tune a string by ear. */
object Tone {
    private const val RATE = 44100
    private var track: AudioTrack? = null

    fun play(frequency: Double, seconds: Double = 2.0) {
        stop()
        val n = (RATE * seconds).toInt()
        val pcm = ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            // A few harmonics, fading, so it sounds more like a string than a beep.
            val wave = sin(2 * PI * frequency * t) + 0.5 * sin(4 * PI * frequency * t) + 0.25 * sin(6 * PI * frequency * t)
            val attack = min(1.0, t * 200)
            (wave / 1.75 * attack * exp(-t * 1.6) * 0.8 * Short.MAX_VALUE).toInt().toShort()
        }
        val t = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(n * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return
        t.write(pcm, 0, n)
        t.play()
        track = t
    }

    fun stop() {
        track?.let { runCatching { it.stop() }; it.release() }
        track = null
    }
}
