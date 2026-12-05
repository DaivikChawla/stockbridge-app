package com.teamterra.stockbridge.feature.counter.speech

import kotlin.math.max
import kotlin.math.sqrt

/** What the VAD says about one frame: the frames to send now (with the pre-roll), and whether speech just ended. */
data class VadStep(val send: List<ShortArray>, val speaking: Boolean, val ended: Boolean)

/**
 * A small energy VAD for the Sarvam path, so only speech leaves the phone (and is paid for). It follows the room's
 * noise floor, starts after [startFrames] loud frames, keeps [preRollFrames] before the start so the first word is
 * not clipped, and ends after [hangFrames] quiet ones. Plain Kotlin: cheap on battery and tested on the JVM.
 * Silero is the follow-up if a busy counter proves too noisy for it (ADR in DECISIONS.md).
 */
class EnergyVad(
    private val preRollFrames: Int = 10,
    private val startFrames: Int = 3,
    private val hangFrames: Int = 30,
    private val minThreshold: Double = 400.0,
    private val ratio: Double = 3.0
) {
    private var floor = minThreshold / ratio
    private val preRoll = ArrayDeque<ShortArray>()
    private var loudRun = 0
    private var quietRun = 0
    var speaking = false
        private set

    fun process(frame: ShortArray): VadStep {
        val level = rms(frame)
        val threshold = max(minThreshold, floor * ratio)
        val loud = level > threshold
        if (!speaking) {
            if (!loud) floor = floor * (1 - FLOOR_ALPHA) + level * FLOOR_ALPHA
            preRoll.addLast(frame.copyOf())
            while (preRoll.size > preRollFrames) preRoll.removeFirst()
            loudRun = if (loud) loudRun + 1 else 0
            if (loudRun >= startFrames) {
                speaking = true
                quietRun = 0
                val out = preRoll.toList()
                preRoll.clear()
                return VadStep(out, speaking = true, ended = false)
            }
            return VadStep(emptyList(), speaking = false, ended = false)
        }
        quietRun = if (loud) 0 else quietRun + 1
        if (quietRun >= hangFrames) {
            speaking = false
            loudRun = 0
            return VadStep(listOf(frame.copyOf()), speaking = false, ended = true)
        }
        return VadStep(listOf(frame.copyOf()), speaking = true, ended = false)
    }

    private companion object {
        const val FLOOR_ALPHA = 0.05

        fun rms(frame: ShortArray): Double {
            if (frame.isEmpty()) return 0.0
            var sum = 0.0
            for (s in frame) sum += s.toDouble() * s
            return sqrt(sum / frame.size)
        }
    }
}
