package io.github.nanunic9379.rideplan.social

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class Nip65Test {
    private val key = "3bf0c63fcb93463407af97a5e5ee64fa883d107ef9e558472c4eb9aaaefa459d"
    private val yes: SchnorrVerifier = { _, _, _ -> true }

    private fun list(tags: List<List<String>>, kind: Int = Nip65.KIND): NostrEvent {
        val draft = NostrDraft(kind, tags, "")
        val id = NostrEvent.idOf(draft, key, 1_700_000_000)
        return NostrEvent(id, key, 1_700_000_000, draft.kind, draft.tags, draft.content, "ab".repeat(64))
    }

    @Test
    fun draftPublishesEachRelayOnceForReadAndWrite() {
        val draft = Nip65.draft(listOf("relay.damus.io", "wss://nos.lol/", "wss://nos.lol", "ws://plain.example"))
        assertEquals(Nip65.KIND, draft.kind)
        assertEquals(listOf(listOf("r", "wss://relay.damus.io"), listOf("r", "wss://nos.lol")), draft.tags)
        assertEquals("", draft.content)
    }

    @Test
    fun writeRelaysAreWhereTheAuthorPublishes() {
        val event = list(
            listOf(
                listOf("r", "wss://both.example.org"),
                listOf("r", "wss://out.example.org", "write"),
                listOf("r", "wss://in.example.org", "read"),
                listOf("r", "wss://127.0.0.1"),
                listOf("r", "wss://home.local"),
                listOf("p", "wss://not-a-relay.example.org"),
                listOf("r"),
            ),
        )
        assertEquals(listOf("wss://both.example.org", "wss://out.example.org"), Nip65.writeRelays(event, yes))
    }

    @Test
    fun ownDraftReadsBackAsWriteRelays() {
        val relays = listOf("wss://relay.damus.io", "wss://nos.lol")
        assertEquals(relays, Nip65.writeRelays(list(Nip65.draft(relays).tags), yes))
    }

    @Test
    fun rejectsWrongKindOrBadSignature() {
        val tags = listOf(listOf("r", "wss://out.example.org"))
        assertNull(Nip65.writeRelays(list(tags, kind = 1), yes))
        assertNull(Nip65.writeRelays(list(tags)) { _, _, _ -> false })
    }

    @Test
    fun keepsAtMostTheRelayLimit() {
        val tags = (1..20).map { listOf("r", "wss://r$it.example.org") }
        assertEquals(Relays.MAX, Nip65.writeRelays(list(tags), yes)?.size)
    }
}
