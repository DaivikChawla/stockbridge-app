package com.teamterra.stockbridge.feature.books

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import com.teamterra.stockbridge.feature.books.report.shareIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The weekly card's share (task 32b): the picture goes as a stream and as the clip, with a read grant. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShareIntentTest {
    @Test
    fun theCardIsSentAsAPictureTheChosenAppCanRead() {
        val uri = Uri.parse("content://com.teamterra.stockbridge.shop.books.share/share/stockbridge-week-1.png")
        val chooser = shareIntent(ApplicationProvider.getApplicationContext(), uri, "Share this week")
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertTrue(chooser.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/png", send.type)
        assertEquals(uri, IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(uri, send.clipData!!.getItemAt(0).uri)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }
}
