package io.github.nanunic9379.rideplan.social

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.currentCoroutineContext
import kotlin.random.Random

/** Wait before reconnecting: doubles from [initialMs] up to [maxMs], with +/- [jitter] spread. */
class Backoff(val initialMs: Long = 1_000, val maxMs: Long = 60_000, val jitter: Double = 0.2) {
    fun delayMs(attempt: Int): Long {
        val base = minOf(maxMs, initialMs shl attempt.coerceIn(0, 20))
        val spread = (base * jitter).toLong()
        return if (spread <= 0) base else base - spread + Random.nextLong(2 * spread + 1)
    }
}

/**
 * Long-lived subscriptions on several relays at once, unlike [RelayPool] which opens a socket per
 * exchange. Used for live positions during a ride (#16, #198).
 *
 * - Every relay gets its own connection loop: connect, send the REQ for the current [filters],
 *   read events; when the socket closes or the relay closes the subscription, wait ([Backoff])
 *   and reconnect.
 * - [subscribe] replaces the filters (e.g. when the topic window rotates): every open connection
 *   closes its old subscription and opens a new one.
 * - Events are checked (id and signature), deduplicated by id across relays and emitted on
 *   [events]. Relays are untrusted: whatever reaches [events] is only known to be well signed.
 * - [publish] hands an event to every relay connected right now; nothing is queued (a live
 *   position that missed its moment is worthless, the next one follows).
 * - Everything runs in a child of [scope]: [close] or cancelling [scope] closes every socket.
 */
class LiveRelay(
    private val transport: RelayTransport,
    relays: List<String>,
    scope: CoroutineScope,
    filters: List<NostrFilter> = emptyList(),
    private val backoff: Backoff = Backoff(),
    private val verifier: SchnorrVerifier = Secp256k1Verifier,
    /** How often the subscription is sent again on each open connection. */
    private val refreshMs: Long = REFRESH_MS,
) {
    internal val job = SupervisorJob(scope.coroutineContext[Job])
    private val filterState = MutableStateFlow(filters)
    private val open = MutableStateFlow<Map<String, RelaySocket>>(emptyMap())
    private val incoming = MutableSharedFlow<NostrEvent>(extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val seenLock = Mutex()
    private val seen = LinkedHashSet<String>()
    private var subscriptionCounter = 0
    private val counterLock = Mutex()

    /** Valid events from any relay, each id once. Hot: only events arriving while collected are seen. */
    val events: SharedFlow<NostrEvent> = incoming.asSharedFlow()

    /** How many collectors [events] has right now: the flow is hot, so tests wait for this before sending. */
    internal val eventCollectors: StateFlow<Int> get() = incoming.subscriptionCount

    /**
     * What each relay did so far, in the order the relays were given (no address: the position in the list
     * is enough for the diagnostics, #966). Counts only.
     */
    val stats: StateFlow<List<RelayStat>> get() = statState.asStateFlow()
    private val statState = MutableStateFlow(relays.distinct().map { RelayStat() })
    private val order = relays.distinct()

    private fun stat(url: String, change: (RelayStat) -> RelayStat) {
        val i = order.indexOf(url)
        if (i >= 0) statState.update { list -> list.mapIndexed { j, s -> if (j == i) change(s) else s } }
    }

    /** What one relay did: sockets opened, subscriptions sent, subscriptions it closed itself, events it sent us (before dedupe). */
    data class RelayStat(
        val connects: Int = 0,
        val subscribed: Int = 0,
        val closedByRelay: Int = 0,
        val events: Int = 0,
        /** Currently connected and subscribed. */
        val up: Boolean = false,
    ) {
        override fun toString(): String = "${if (up) "up" else "down"}/c$connects/s$subscribed/x$closedByRelay/e$events"
    }

    /** Relays with an open socket and the current subscription sent. */
    val connected: StateFlow<Set<String>> get() = connectedUrls.asStateFlow()
    private val connectedUrls = MutableStateFlow<Set<String>>(emptySet())

    init {
        val child = CoroutineScope(scope.coroutineContext + job)
        relays.distinct().forEach { url -> child.launch { connectionLoop(url) } }
    }

    /** Replaces the subscription on every relay (now and after each reconnection). */
    fun subscribe(filters: List<NostrFilter>) {
        filterState.value = filters
    }

    val filters: List<NostrFilter> get() = filterState.value

    /** Sends [event] to every connected relay; how many took it. */
    fun publish(event: NostrEvent): Int {
        val text = ClientMessage.event(event)
        return open.value.values.count { runCatching { it.send(text) }.getOrDefault(false) }
    }

    /** Closes every connection for good. */
    fun close() = job.cancel()

    private sealed interface Signal {
        data object Open : Signal
        data class Text(val text: String) : Signal
        data object Closed : Signal
    }

    private suspend fun connectionLoop(url: String) {
        var attempt = 0
        while (currentCoroutineContext().isActive) {
            val signals = Channel<Signal>(Channel.UNLIMITED)
            val socket = runCatching {
                transport.connect(url, object : RelayListener {
                    override fun onOpen() { signals.trySend(Signal.Open) }
                    override fun onMessage(text: String) { if (text.length <= MAX_MESSAGE_CHARS) signals.trySend(Signal.Text(text)) }
                    override fun onClosed() { signals.trySend(Signal.Closed) }
                })
            }.getOrNull()
            if (socket != null) {
                try {
                    if (session(url, socket, signals)) attempt = 0
                } finally {
                    connectedUrls.update { it - url }
                    open.update { it - url }
                    stat(url) { it.copy(up = false) }
                    runCatching { socket.close() }
                    signals.close()
                }
            }
            delay(backoff.delayMs(attempt++))
        }
    }

    /** One connection, until it closes. True if it opened (the next wait starts from scratch). */
    private suspend fun session(url: String, socket: RelaySocket, signals: Channel<Signal>): Boolean = coroutineScope {
        var opened = false
        var mine = emptySet<String>()
        var current: String? = null
        var sentFilters: List<NostrFilter>? = null
        val lock = Mutex()

        suspend fun resubscribe(filters: List<NostrFilter>, force: Boolean = false): Boolean = lock.withLock {
            if (!force && filters == sentFilters) return@withLock true
            // The new subscription goes first and the old one is closed after it: with no gap at a window rotation (#966).
            val old = current
            var took = true
            if (filters.isNotEmpty()) {
                val id = counterLock.withLock { "live${++subscriptionCounter}" }
                took = socket.send(ClientMessage.req(id, *filters.toTypedArray()))
                current = id
                mine = mine + id
                if (took) stat(url) { it.copy(subscribed = it.subscribed + 1) }
            } else current = null
            sentFilters = filters
            old?.let { runCatching { socket.send(ClientMessage.close(it)) } }
            took
        }

        var watcher: Job? = null
        var refresher: Job? = null
        try {
            for (signal in signals) {
                when (signal) {
                    Signal.Open -> if (!opened) {
                        opened = true
                        resubscribe(filterState.value)
                        open.update { it + (url to socket) }
                        connectedUrls.update { it + url }
                        stat(url) { it.copy(connects = it.connects + 1, up = true) }
                        watcher = launch { filterState.collect { resubscribe(it) } }
                        // A relay may stop forwarding on a long-lived subscription without saying so (rate limit, restart
                        // behind a proxy): asking again now and then costs one small message and heals it (#856).
                        refresher = launch {
                            while (true) {
                                delay(refreshMs)
                                // A socket that no longer takes a message is dead whatever it says: start over on a new one.
                                if (!resubscribe(filterState.value, force = true)) { signals.trySend(Signal.Closed); break }
                            }
                        }
                    }
                    is Signal.Text -> when (val m = RelayMessage.parse(signal.text)) {
                        is RelayMessage.Event -> if (m.subscription in lock.withLock { mine }) m.event?.let { stat(url) { s -> s.copy(events = s.events + 1) }; accept(it) }
                        // The relay dropped our subscription (rate limit, restart...): reconnect.
                        is RelayMessage.Closed -> if (m.subscription == lock.withLock { current }) { stat(url) { it.copy(closedByRelay = it.closedByRelay + 1) }; break }
                        else -> Unit
                    }
                    Signal.Closed -> break
                }
            }
        } finally {
            watcher?.cancel()
            refresher?.cancel()
        }
        opened
    }

    private suspend fun accept(event: NostrEvent) {
        if (!event.verify(verifier)) return
        val fresh = seenLock.withLock {
            if (!seen.add(event.id)) return@withLock false
            if (seen.size > MAX_SEEN) seen.remove(seen.first())
            true
        }
        if (fresh) incoming.emit(event)
    }

    companion object {
        /** A relay message longer than this (characters) is dropped unread: a position event is a few hundred. */
        internal const val MAX_MESSAGE_CHARS = 128 * 1024
        private const val MAX_SEEN = 4096
        const val REFRESH_MS = 120_000L
    }
}
