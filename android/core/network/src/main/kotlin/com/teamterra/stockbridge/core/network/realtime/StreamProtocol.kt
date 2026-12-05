package com.teamterra.stockbridge.core.network.realtime

import com.teamterra.stockbridge.core.model.api.EventOut
import com.teamterra.stockbridge.core.network.StockbridgeJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Which live stream to open (ARCHITECTURE section 5.1). */
sealed interface StreamTarget {
    val path: String

    data class Shop(val shopId: String) : StreamTarget {
        override val path: String get() = "/v1/ws/shop/$shopId"
    }

    data class Route(val routeId: String) : StreamTarget {
        override val path: String get() = "/v1/ws/route/$routeId"
    }
}

/** The first client message. The token is never in the URL. */
@Serializable
data class AuthMessage(
    @SerialName("token") val token: String,
    @SerialName("last_seq") val lastSeq: Int?,
    @SerialName("route_id") val routeId: String?,
    @SerialName("type") val type: String = "auth"
)

@Serializable
data class ClientPing(@SerialName("type") val type: String = "ping")

/** A frame from the server: a control message or an event. */
sealed interface ServerFrame {
    /** Replay done (or nothing to replay on a first connect): live events above [headSeq] follow. */
    data class Ready(val headSeq: Int, val routeId: String?) : ServerFrame

    /** The gap can't be replayed: fetch REST state again and continue from [headSeq]. */
    data class Resync(val headSeq: Int, val routeId: String?) : ServerFrame

    /** Every 15 s. [headSeq] is the stream's cursor: everything before it has been sent. */
    data class Ping(val headSeq: Int, val routeId: String?) : ServerFrame

    data object Pong : ServerFrame

    data class Event(val event: EventOut) : ServerFrame

    /**
     * An event this app version can't read (a new event type or a bad field). It may change state, so the stream
     * reloads a snapshot at its [seq] rather than skip it.
     */
    data class Undecodable(val seq: Int?) : ServerFrame

    /** A control message this app version does not know. Skipped. */
    data class Unknown(val type: String?) : ServerFrame
}

object StreamProtocol {
    fun authMessage(token: String, cursor: StreamCursor?): String = StockbridgeJson.encodeToString(
        AuthMessage.serializer(),
        AuthMessage(token = token, lastSeq = cursor?.seq, routeId = cursor?.routeId)
    )

    fun ping(): String = StockbridgeJson.encodeToString(ClientPing.serializer(), ClientPing())

    fun parse(text: String): ServerFrame {
        val obj: JsonObject =
            try {
                StockbridgeJson.parseToJsonElement(text).jsonObject
            } catch (_: SerializationException) {
                return ServerFrame.Unknown(null)
            } catch (_: IllegalArgumentException) {
                return ServerFrame.Unknown(null)
            }
        val type = obj["type"]?.jsonPrimitive?.contentOrNull
        val headSeq = obj["head_seq"]?.jsonPrimitive?.intOrNull
        val routeId = obj["route_id"]?.jsonPrimitive?.contentOrNull
        return when {
            type == "ready" && headSeq != null -> ServerFrame.Ready(headSeq, routeId)

            type == "resync" && headSeq != null -> ServerFrame.Resync(headSeq, routeId)

            type == "ping" && headSeq != null -> ServerFrame.Ping(headSeq, routeId)

            type == "pong" -> ServerFrame.Pong

            obj.containsKey("seq") && obj.containsKey("entity_id") ->
                try {
                    ServerFrame.Event(StockbridgeJson.decodeFromJsonElement(EventOut.serializer(), obj))
                } catch (_: SerializationException) {
                    ServerFrame.Undecodable(obj["seq"]?.jsonPrimitive?.intOrNull)
                } catch (_: IllegalArgumentException) {
                    ServerFrame.Undecodable(obj["seq"]?.jsonPrimitive?.intOrNull)
                }

            else -> ServerFrame.Unknown(type)
        }
    }
}

/** Server close codes (ARCHITECTURE section 5.1) and what the client does about each. */
enum class CloseAction { Reconnect, ReconnectNow, SignIn, Stop }

object CloseCodes {
    const val BAD_FIRST_MESSAGE = 4400
    const val SIGN_IN_AGAIN = 4401
    const val FORBIDDEN = 4403
    const val NOT_FOUND = 4404
    const val AUTH_TIMEOUT = 4408
    const val ACCESS_CHANGED = 4001
    const val TOO_SLOW = 1013

    fun action(code: Int?): CloseAction = when (code) {
        SIGN_IN_AGAIN -> CloseAction.SignIn

        FORBIDDEN, NOT_FOUND, BAD_FIRST_MESSAGE -> CloseAction.Stop

        ACCESS_CHANGED, TOO_SLOW -> CloseAction.ReconnectNow

        // 4408 (no auth in time) is usually a slow network: retry with backoff and show it.
        else -> CloseAction.Reconnect
    }
}
