package com.teamterra.stockbridge.core.network.realtime

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** A real WebSocket server (OkHttp MockWebServer) that a test scripts frame by frame. */
class FakeStreamServer : AutoCloseable {
    val server = MockWebServer()

    /** One accepted socket. */
    inner class Connection {
        val opened = CompletableDeferred<WebSocket>()
        val received = Channel<String>(Channel.UNLIMITED)

        val listener =
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    opened.complete(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    received.trySend(text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }
            }

        suspend fun socket(): WebSocket = withTimeout(TIMEOUT_MS) { opened.await() }

        suspend fun nextMessage(): String = withTimeout(TIMEOUT_MS) { received.receive() }

        suspend fun send(vararg frames: String) {
            val ws = socket()
            frames.forEach { ws.send(it) }
        }

        suspend fun close(code: Int, reason: String = "") {
            socket().close(code, reason)
        }
    }

    init {
        server.start()
    }

    val baseUrl: String get() = server.url("/").toString().trimEnd('/')

    /** Accepts the next connection. Call before the client connects. */
    fun accept(): Connection {
        val connection = Connection()
        server.enqueue(MockResponse.Builder().webSocketUpgrade(connection.listener).build())
        return connection
    }

    override fun close() {
        server.close()
    }

    companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
