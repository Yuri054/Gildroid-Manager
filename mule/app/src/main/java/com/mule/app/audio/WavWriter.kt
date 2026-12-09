package com.mule.app.audio

import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/** Writes 16-bit mono PCM to a .wav file, filling in the lengths when it's closed. */
class WavWriter(private val file: File, private val sampleRate: Int) : Closeable {
    private val out = BufferedOutputStream(FileOutputStream(file), 64 * 1024)
    private val bytes = ByteArray(8192)
    var samples = 0L
        private set

    init {
        out.write(ByteArray(HEADER)) // filled in by close()
    }

    fun write(pcm: ShortArray, count: Int) {
        var i = 0
        while (i < count) {
            val n = minOf(count - i, bytes.size / 2)
            for (k in 0 until n) {
                val s = pcm[i + k].toInt()
                bytes[2 * k] = s.toByte()
                bytes[2 * k + 1] = (s shr 8).toByte()
            }
            out.write(bytes, 0, 2 * n)
            i += n
        }
        samples += count
    }

    val durationMs: Long get() = samples * 1000 / sampleRate

    override fun close() {
        out.close()
        RandomAccessFile(file, "rw").use { it.write(header(sampleRate, samples)) }
    }

    companion object {
        const val HEADER = 44

        fun header(sampleRate: Int, samples: Long): ByteArray {
            val data = samples * 2
            val b = ByteArray(HEADER)
            fun text(at: Int, s: String) = s.forEachIndexed { i, c -> b[at + i] = c.code.toByte() }
            fun int(at: Int, v: Long) = (0 until 4).forEach { b[at + it] = (v shr (8 * it)).toByte() }
            fun short(at: Int, v: Int) = (0 until 2).forEach { b[at + it] = (v shr (8 * it)).toByte() }
            text(0, "RIFF"); int(4, 36 + data); text(8, "WAVE")
            text(12, "fmt "); int(16, 16); short(20, 1); short(22, 1)
            int(24, sampleRate.toLong()); int(28, sampleRate * 2L); short(32, 2); short(34, 16)
            text(36, "data"); int(40, data)
            return b
        }

        /**
         * Reads a 16-bit mono .wav written by Mule: the sample rate and the samples as -1..1.
         * Returns null for anything else.
         */
        fun read(file: File): Pair<Int, FloatArray>? = runCatching {
            val all = file.readBytes()
            if (all.size < HEADER || String(all, 0, 4, Charsets.US_ASCII) != "RIFF") return null
            val rate = (all[24].toInt() and 0xff) or ((all[25].toInt() and 0xff) shl 8) or
                ((all[26].toInt() and 0xff) shl 16) or ((all[27].toInt() and 0xff) shl 24)
            val channels = all[22].toInt()
            val bits = all[34].toInt()
            if (channels != 1 || bits != 16) return null
            val n = (all.size - HEADER) / 2
            val samples = FloatArray(n) { i ->
                val lo = all[HEADER + 2 * i].toInt() and 0xff
                val hi = all[HEADER + 2 * i + 1].toInt()
                ((hi shl 8) or lo) / 32768f
            }
            rate to samples
        }.getOrNull()
    }
}
