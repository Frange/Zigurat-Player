package com.frange.zigurat.presentation.main

/** Lets platform code (for example Android's Picture-in-Picture) know whether a stream is on screen. */
object PlaybackFlags {
    @Volatile
    var playing: Boolean = false

    /** Why the last playback attempt failed (engine or player detail), shown next to the generic message. */
    @Volatile
    var lastError: String? = null
}
