package com.teamterra.stockbridge.core.network.realtime

import kotlin.math.min
import kotlin.random.Random

/** Exponential backoff with jitter: 1 s, 2 s, 4 s ... up to 30 s, each scaled by a random 0.5 to 1. */
class Backoff(
    private val baseMs: Long = 1_000,
    private val maxMs: Long = 30_000,
    private val random: Random = Random.Default,
) {
    fun delayFor(attempt: Int): Long {
        val shift = attempt.coerceIn(0, MAX_SHIFT)
        val ceiling = min(maxMs, baseMs shl shift)
        val factor = 0.5 + random.nextDouble() * 0.5
        return (ceiling * factor).toLong().coerceAtLeast(1)
    }

    private companion object {
        const val MAX_SHIFT = 16
    }
}
