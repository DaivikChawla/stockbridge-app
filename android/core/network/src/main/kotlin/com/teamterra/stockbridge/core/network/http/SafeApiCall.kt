package com.teamterra.stockbridge.core.network.http

import com.teamterra.stockbridge.core.model.api.Problem
import com.teamterra.stockbridge.core.network.StockbridgeJson
import io.ktor.client.call.body
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import java.io.IOException

/**
 * Runs one request and maps every outcome to [ApiResult]: 2xx bodies decode to [T]; 401 is [ApiError.Unauthorized];
 * other statuses carry the server's Problem; timeouts and I/O errors are [ApiError.Timeout] and [ApiError.Offline].
 */
suspend inline fun <reified T> safeApiCall(crossinline request: suspend () -> HttpResponse): ApiResult<T> = try {
    val response = request()
    if (response.status.isSuccess()) {
        if (T::class == Unit::class) {
            @Suppress("UNCHECKED_CAST")
            ApiResult.Ok(Unit as T)
        } else {
            ApiResult.Ok(response.body<T>())
        }
    } else {
        ApiResult.Failure(httpError(response.status, response.bodyAsText()))
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    ApiResult.Failure(mapThrowable(e))
}

/** Maps a non-2xx status and its body to an [ApiError]. */
fun httpError(status: HttpStatusCode, body: String): ApiError {
    val problem = parseProblem(body)
    return if (status == HttpStatusCode.Unauthorized) {
        ApiError.Unauthorized(problem)
    } else {
        ApiError.Http(status.value, problem)
    }
}

fun parseProblem(body: String): Problem? = if (body.isBlank()) {
    null
} else {
    try {
        StockbridgeJson.decodeFromString(Problem.serializer(), body)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

fun mapThrowable(e: Throwable): ApiError = when (e) {
    is HttpRequestTimeoutException, is ConnectTimeoutException, is SocketTimeoutException -> ApiError.Timeout
    is IOException -> ApiError.Offline
    is SerializationException, is ContentConvertException -> ApiError.Decode(e.message.orEmpty())
    is IllegalArgumentException -> ApiError.Decode(e.message.orEmpty())
    else -> ApiError.Unknown(e::class.simpleName.orEmpty())
}
