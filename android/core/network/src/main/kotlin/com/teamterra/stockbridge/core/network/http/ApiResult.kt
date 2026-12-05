package com.teamterra.stockbridge.core.network.http

import com.teamterra.stockbridge.core.model.api.Problem

/** The result of one API call. Screens map [ApiError] to words; they never show raw exceptions. */
sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>

    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

/** What went wrong, in the terms a screen needs. */
sealed interface ApiError {
    /** No network, DNS failure or the connection dropped. Writes go to the outbox. */
    data object Offline : ApiError

    /** The server took too long. Safe to retry with the same idempotency key. */
    data object Timeout : ApiError

    /** 401: the session ended. Sign in again. */
    data class Unauthorized(val problem: Problem?) : ApiError

    /** Any other non-2xx answer, with the RFC 7807 body when the server sent one. */
    data class Http(val status: Int, val problem: Problem?) : ApiError {
        val code: String? get() = problem?.code
    }

    /** The body did not match the contract. */
    data class Decode(val message: String) : ApiError

    data class Unknown(val message: String) : ApiError
}

inline fun <T, R> ApiResult<T>.map(transform: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Ok -> ApiResult.Ok(transform(value))
    is ApiResult.Failure -> this
}

fun <T> ApiResult<T>.getOrNull(): T? = (this as? ApiResult.Ok)?.value
