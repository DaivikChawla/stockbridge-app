package com.teamterra.stockbridge.feature.stock.ui

import java.security.MessageDigest

internal const val MAX_SHARED_IMAGE_BYTES = 5 * 1024 * 1024
internal const val MAX_SHARED_AUDIO_BYTES = 10 * 1024 * 1024

internal val ALLOWED_IMAGE_MIMES = setOf("image/png", "image/jpeg", "image/webp")
internal val ALLOWED_AUDIO_MIMES = setOf(
    "audio/ogg",
    "audio/opus",
    "audio/mpeg",
    "audio/mp4",
    "audio/m4a",
    "audio/aac",
    "audio/wav",
    "audio/x-wav",
    "audio/webm"
)

internal enum class SharedMediaKind { Image, Audio }

internal enum class SharedMediaError { UnsupportedType, TooLarge, Unreadable }

/** Metadata for a WhatsApp/Files attachment handed to Stockbridge via Android Share/Open-in (p80). */
internal data class SharedIntakeAttachment(val kind: SharedMediaKind, val mimeType: String, val sizeBytes: Int, val dedupeKey: String)

internal sealed interface SharedIntakeResult {
    data class Accepted(val attachment: SharedIntakeAttachment, val isDuplicate: Boolean) : SharedIntakeResult

    data class Rejected(val error: SharedMediaError) : SharedIntakeResult
}

internal fun baseMimeType(raw: String?): String = raw.orEmpty().substringBefore(';').trim().lowercase()

internal fun mediaKindFor(rawMime: String?): SharedMediaKind? = when (baseMimeType(rawMime)) {
    in ALLOWED_IMAGE_MIMES -> SharedMediaKind.Image
    in ALLOWED_AUDIO_MIMES -> SharedMediaKind.Audio
    else -> null
}

internal fun maxBytesFor(kind: SharedMediaKind): Int = when (kind) {
    SharedMediaKind.Image -> MAX_SHARED_IMAGE_BYTES
    SharedMediaKind.Audio -> MAX_SHARED_AUDIO_BYTES
}

internal fun sha256Hex(mimeType: String, bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(mimeType.toByteArray(Charsets.UTF_8))
    digest.update(0)
    digest.update(bytes)
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** Validates MIME type, size limit, and computes a SHA-256 dedupe key without persisting or logging bytes. */
internal fun validateSharedMedia(rawMime: String?, bytes: ByteArray?): SharedIntakeResult {
    val mime = baseMimeType(rawMime)
    val kind = mediaKindFor(mime) ?: return SharedIntakeResult.Rejected(SharedMediaError.UnsupportedType)
    if (bytes == null || bytes.isEmpty()) return SharedIntakeResult.Rejected(SharedMediaError.Unreadable)
    if (bytes.size > maxBytesFor(kind)) return SharedIntakeResult.Rejected(SharedMediaError.TooLarge)
    return SharedIntakeResult.Accepted(
        attachment = SharedIntakeAttachment(
            kind = kind,
            mimeType = mime,
            sizeBytes = bytes.size,
            dedupeKey = sha256Hex(mime, bytes)
        ),
        isDuplicate = false
    )
}
