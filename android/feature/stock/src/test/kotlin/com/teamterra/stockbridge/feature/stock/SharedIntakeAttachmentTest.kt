package com.teamterra.stockbridge.feature.stock

import com.teamterra.stockbridge.feature.stock.ui.MAX_SHARED_AUDIO_BYTES
import com.teamterra.stockbridge.feature.stock.ui.MAX_SHARED_IMAGE_BYTES
import com.teamterra.stockbridge.feature.stock.ui.SharedIntakeResult
import com.teamterra.stockbridge.feature.stock.ui.SharedMediaError
import com.teamterra.stockbridge.feature.stock.ui.SharedMediaKind
import com.teamterra.stockbridge.feature.stock.ui.validateSharedMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focused tests for WhatsApp/Files Share/Open-in attachment validation and deduplication (p80). */
class SharedIntakeAttachmentTest {
    @Test
    fun acceptsSupportedImageAndWhatsAppOggVoiceNoteWithParameters() {
        val img = validateSharedMedia("image/jpeg", byteArrayOf(1, 2, 3, 4))
        assertTrue(img is SharedIntakeResult.Accepted)
        val imgAtt = (img as SharedIntakeResult.Accepted).attachment
        assertEquals(SharedMediaKind.Image, imgAtt.kind)
        assertEquals("image/jpeg", imgAtt.mimeType)
        assertEquals(4, imgAtt.sizeBytes)

        val audio = validateSharedMedia("audio/ogg; codecs=opus", byteArrayOf(5, 6, 7))
        assertTrue(audio is SharedIntakeResult.Accepted)
        val audioAtt = (audio as SharedIntakeResult.Accepted).attachment
        assertEquals(SharedMediaKind.Audio, audioAtt.kind)
        assertEquals("audio/ogg", audioAtt.mimeType)
    }

    @Test
    fun rejectsUnsupportedMimeEmptyAndOversizedAttachments() {
        assertEquals(
            SharedIntakeResult.Rejected(SharedMediaError.UnsupportedType),
            validateSharedMedia("application/pdf", byteArrayOf(1, 2))
        )
        assertEquals(
            SharedIntakeResult.Rejected(SharedMediaError.Unreadable),
            validateSharedMedia("image/png", ByteArray(0))
        )
        assertEquals(
            SharedIntakeResult.Rejected(SharedMediaError.TooLarge),
            validateSharedMedia("image/png", ByteArray(MAX_SHARED_IMAGE_BYTES + 1))
        )
        assertEquals(
            SharedIntakeResult.Rejected(SharedMediaError.TooLarge),
            validateSharedMedia("audio/ogg", ByteArray(MAX_SHARED_AUDIO_BYTES + 1))
        )
    }

    @Test
    fun dedupeKeyMatchesRepeatedAttachmentAndDiffersForNewContent() {
        val first = validateSharedMedia("audio/ogg", byteArrayOf(9, 8, 7)) as SharedIntakeResult.Accepted
        val repeat = validateSharedMedia("audio/ogg; codecs=opus", byteArrayOf(9, 8, 7)) as SharedIntakeResult.Accepted
        val different = validateSharedMedia("audio/ogg", byteArrayOf(9, 8, 6)) as SharedIntakeResult.Accepted
        assertEquals(first.attachment.dedupeKey, repeat.attachment.dedupeKey)
        assertNotEquals(first.attachment.dedupeKey, different.attachment.dedupeKey)
    }
}
