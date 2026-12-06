package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.feature.counter.speech.EnergyVad
import com.teamterra.stockbridge.feature.counter.speech.toLittleEndian
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnergyVadTest {
    private fun frame(level: Int, marker: Short = 0) = ShortArray(320) { i ->
        if (i ==
            0
        ) {
            marker
        } else if (i % 2 == 0) {
            level.toShort()
        } else {
            (-level).toShort()
        }
    }

    @Test
    fun silenceSendsNothing() {
        val vad = EnergyVad()
        repeat(100) { assertTrue(vad.process(frame(30)).send.isEmpty()) }
        assertFalse(vad.speaking)
    }

    @Test
    fun speechStartsWithThePreRollAndEndsAfterTheHangOver() {
        val vad = EnergyVad(preRollFrames = 5, startFrames = 3, hangFrames = 4)
        repeat(20) { vad.process(frame(30)) }
        assertTrue(vad.process(frame(3000, 1)).send.isEmpty())
        assertTrue(vad.process(frame(3000, 2)).send.isEmpty())
        val start = vad.process(frame(3000, 3))
        assertTrue(start.speaking)
        // The pre-roll keeps the quiet frames before the first word, so it is not clipped.
        assertEquals(5, start.send.size)
        assertEquals(listOf<Short>(0, 0, 1, 2, 3), start.send.map { it[0] })
        repeat(3) { assertFalse(vad.process(frame(30)).ended) }
        val end = vad.process(frame(30))
        assertTrue(end.ended)
        assertFalse(vad.speaking)
    }

    @Test
    fun aSteadyNoisyRoomRaisesTheFloor() {
        val vad = EnergyVad(minThreshold = 400.0, ratio = 3.0)
        // A constant fan at 300 is below the start threshold and lifts the floor; then 600 is no longer speech.
        repeat(200) { vad.process(frame(300)) }
        repeat(10) { assertTrue(vad.process(frame(600)).send.isEmpty()) }
    }

    @Test
    fun pcmIsLittleEndian() {
        assertEquals(listOf<Byte>(0x34, 0x12), shortArrayOf(0x1234).toLittleEndian().toList())
    }
}
