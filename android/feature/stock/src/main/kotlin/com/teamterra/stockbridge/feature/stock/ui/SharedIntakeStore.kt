package com.teamterra.stockbridge.feature.stock.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val MAX_SEEN_KEYS = 64

/**
 * In-memory handoff for audio/image attachments shared via Android Share/Open-in (p80).
 * Never writes attachments to disk, never logs contents or sender IDs, and deduplicates repeated shares in-session.
 */
@Singleton
class SharedIntakeStore @Inject constructor() {
    private val mutablePending = MutableStateFlow<SharedIntakeResult?>(null)
    internal val pending: StateFlow<SharedIntakeResult?> = mutablePending.asStateFlow()

    private val seenKeys = LinkedHashSet<String>()

    /** Handle an incoming `ACTION_SEND` intent safely; returns true when it was a share intent worth routing. */
    fun handleShareIntent(context: Context, intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_SEND) return false
        val uri = intent.streamUri()
        val mime = intent.type ?: uri?.let(context.contentResolver::getType)
        val kind = mediaKindFor(mime)
        if (kind == null) {
            mutablePending.value = SharedIntakeResult.Rejected(SharedMediaError.UnsupportedType)
            return true
        }
        val bytes = uri?.let { readBounded(context, it, maxBytesFor(kind)) }
        val validated = when {
            bytes == null -> SharedIntakeResult.Rejected(SharedMediaError.Unreadable)
            bytes.size > maxBytesFor(kind) -> SharedIntakeResult.Rejected(SharedMediaError.TooLarge)
            else -> validateSharedMedia(mime, bytes)
        }
        mutablePending.value = when (validated) {
            is SharedIntakeResult.Accepted -> {
                val duplicate = synchronized(seenKeys) {
                    val already = !seenKeys.add(validated.attachment.dedupeKey)
                    if (seenKeys.size > MAX_SEEN_KEYS) {
                        seenKeys.iterator().let {
                            it.next()
                            it.remove()
                        }
                    }
                    already
                }
                validated.copy(isDuplicate = duplicate)
            }

            is SharedIntakeResult.Rejected -> validated
        }
        return true
    }

    fun dismiss() {
        mutablePending.value = null
    }

    fun clearSession() {
        mutablePending.value = null
        synchronized(seenKeys) { seenKeys.clear() }
    }

    private fun Intent.streamUri(): Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(Intent.EXTRA_STREAM)
    }

    private fun readBounded(context: Context, uri: Uri, maxBytes: Int): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) return@use ByteArray(maxBytes + 1)
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }.getOrNull()
}
