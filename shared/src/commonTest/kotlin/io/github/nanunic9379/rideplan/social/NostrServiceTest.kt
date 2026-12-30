package io.github.nanunic9379.rideplan.social

import io.github.nanunic9379.rideplan.profile.ProfileStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Where [NostrService] sends deletions and when it dares to replace the rider's profile. */
class NostrServiceTest {
    private val author = "a".repeat(64)
    private val rider = "b".repeat(64)
    private val mine = "wss://mine.example.com"
    private val hint = "wss://hint.example.com"
    private val stranger = "wss://stranger.example.com"
    private val ride = NostrAddress(RideEvent.KIND, author, "ride-1", listOf(hint, stranger))

    /** Relays that accept every event; they end a REQ with no events, or stay silent when [answerReads] is false. */
    private class Relays(private val answerReads: Boolean = true) : RelayTransport {
        val events = mutableListOf<Pair<String, NostrEvent>>()

        fun sentTo(kind: Int): Set<String> = events.filter { it.second.kind == kind }.map { it.first }.toSet()

        override fun connect(url: String, listener: RelayListener): RelaySocket {
            listener.onOpen()
            return object : RelaySocket {
                override fun send(text: String): Boolean {
                    if (text.startsWith("[\"EVENT\",")) {
                        val event = NostrEvent.parse(text.removePrefix("[\"EVENT\",").removeSuffix("]"))!!
                        events += url to event
                        listener.onMessage("[\"OK\",\"${event.id}\",true,\"\"]")
                    } else if (answerReads && text.startsWith("[\"REQ\"")) {
                        val sub = text.substringAfter("[\"REQ\",\"").substringBefore('"')
                        listener.onMessage("[\"EOSE\",\"$sub\"]")
                    }
                    return true
                }
                override fun close() {}
            }
        }
    }

    private val signer = object : NostrSigner {
        override fun installed() = true
        override suspend fun connect(): SignerInfo? = null
        override suspend fun sign(unsignedJson: String, id: String, signer: SignerInfo): String = "c".repeat(128)
    }

    private fun service(net: Relays): NostrService {
        val saved = SocialStore.encode(
            SocialData(
                enabled = true,
                comments = true,
                relays = listOf(mine),
                approvedRelayHints = listOf(hint),
                signer = SignerInfo(rider, "test.signer"),
                profile = OwnProfile(nickname = "Rider"),
            ),
        )
        return NostrService(
            store = SocialStore({ saved }, {}),
            profile = ProfileStore(read = { null }, write = {}, now = { 1_000_000L }),
            signer = signer,
            pool = RelayPool(net),
            verifier = { _, _, _ -> true },
        )
    }

    @Test
    fun aCommentIsDeletedOnEveryRelayItWasSentTo() = runTest {
        val net = Relays()
        val nostr = service(net)
        val sent = nostr.publishComment(ride, "Gravel on the pass") as FeedbackOutcome.Done
        nostr.deleteComment(sent.eventId, ride)

        assertEquals(setOf(mine, hint), net.sentTo(CommentEvent.KIND))
        // 5 is the NIP-09 deletion request.
        assertEquals(setOf(mine, hint), net.sentTo(5))
    }

    @Test
    fun theProfileIsNotReplacedWhenNoRelayAnswersTheRead() = runTest {
        val net = Relays(answerReads = false)
        val outcome = service(net).publishProfile()

        assertEquals(RelayListOutcome.Failed(PublishError.NOBODY_ACCEPTED), outcome)
        assertTrue(net.events.isEmpty())
    }

    @Test
    fun theProfileIsPublishedWhenRelaysAnswerWithoutOne() = runTest {
        val net = Relays()
        val outcome = service(net).publishProfile()

        assertEquals(RelayListOutcome.Published(1, 1), outcome)
        assertEquals(setOf(mine), net.sentTo(ProfileEvent.KIND))
    }
}
