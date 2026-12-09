package com.mule.app.audio

/** How the mic's sound is cut up for finding pitches, shared by listening live and analysing a recording. */
object Frames {
    const val SAMPLE_RATE = 44100
    /** Samples looked at for each pitch: 46 ms, enough for a drop-C string. */
    const val WINDOW = 2048
    /** Samples between pitches: a new reading every 23 ms. */
    const val HOP = 1024
    /** Quieter than this (RMS, about -46 dBFS) and there's no note, instead of a guess at room noise. */
    const val GATE = 0.005f
}
