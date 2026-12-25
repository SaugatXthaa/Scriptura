package com.chordlib.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Decodes the bundled chord JSON once and shares it across every screen that
 *  needs voicings (the chord library section and the Songs tab's chord popup).
 *  A failed load (broken bundle) is not memoized so a later attempt can still
 *  succeed. */
object ChordLibCache {
    @Volatile private var cached: ChordLibrary? = null
    private val mutex = Mutex()

    suspend fun get(): ChordLibrary? {
        cached?.let { return it }
        return mutex.withLock {
            cached ?: ChordLibrary.load()?.also { cached = it }
        }
    }
}
