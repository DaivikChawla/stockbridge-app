package com.teamterra.stockbridge.feature.stock

import android.content.ContentResolver
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import com.teamterra.stockbridge.feature.stock.ui.SharedIntakeResult
import com.teamterra.stockbridge.feature.stock.ui.SharedIntakeStore
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SharedIntakeStoreTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `reads a shared bill off the calling thread`() = runBlocking {
        val caller = Thread.currentThread()
        val reader = AtomicReference<Thread>()
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getContentResolver(): ContentResolver {
                reader.set(Thread.currentThread())
                return super.getContentResolver()
            }
        }
        val photo = folder.newFile("bill.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, Uri.fromFile(photo))
        }
        val store = SharedIntakeStore()

        store.handleShareIntent(context, intent)

        assertNotNull(reader.get())
        assertNotSame(caller, reader.get())
        assertTrue(store.pending.value is SharedIntakeResult.Accepted)
    }
}
