package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.social.RelayListener
import io.github.nanunic9379.rideplan.social.RelayProxy
import io.github.nanunic9379.rideplan.social.RelaySocket
import io.github.nanunic9379.rideplan.social.RelayTransport
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

/**
 * Websockets to Nostr relays (#3) with OkHttp: plain Java, no Google services, so the F-Droid
 * build works the same. Only wss:// addresses reach here (see Relays.normalize).
 */
class OkHttpRelayTransport(
    private val base: OkHttpClient = DEFAULT_CLIENT,
    /**
     * The SOCKS proxy (Orbot/Tor) for relay traffic (#161), read at every connection so a change
     * applies at once; null = direct. It throws when the proxy is on but unusable: the connection
     * fails and never falls back to a direct one, which would show the rider's address.
     * Required (no default): a transport built without the setting would bypass the proxy.
     */
    private val proxy: () -> RelayProxy?,
) : RelayTransport {
    override fun connect(url: String, listener: RelayListener): RelaySocket {
        val request = Request.Builder().url(url).header("User-Agent", "RidePlan").build()
        val client = when (val p = proxy()) {
            null -> base
            // Unresolved, so the proxy looks the relay name up and the phone's resolver never sees it.
            else -> base.newBuilder()
                .proxy(Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved(p.host, p.port)))
                .connectTimeout(30, TimeUnit.SECONDS)
                .build()
        }
        val socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = listener.onOpen()
            override fun onMessage(webSocket: WebSocket, text: String) = listener.onMessage(text)
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                listener.onClosed()
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = listener.onClosed()
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = listener.onClosed()
        })
        return object : RelaySocket {
            override fun send(text: String): Boolean = socket.send(text)
            override fun close() {
                if (!socket.close(1000, null)) socket.cancel()
            }
        }
    }

    private companion object {
        val DEFAULT_CLIENT: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }
}
