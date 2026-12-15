package io.github.nanunic9379.rideplan.social

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Nostr profile (#193): what is published, what is read back and what is refused. */
class ProfileEventTest {
    private val author = "3bf0c63fcb93463407af97a5e5ee64fa883d107ef9e558472c4eb9aaaefa459d"
    private val yes: SchnorrVerifier = { _, _, _ -> true }
    private val no: SchnorrVerifier = { _, _, _ -> false }

    private fun signed(draft: NostrDraft, pubkey: String = author): NostrEvent {
        val id = NostrEvent.idOf(draft, pubkey, 1000)
        return NostrEvent(id, pubkey, 1000, draft.kind, draft.tags, draft.content, "00".repeat(64))
    }

    @Test
    fun nothingIsPublishedByDefault() {
        val own = OwnProfile(instagram = "nico_rides", facebook = "nico.rides", website = "example.com")
        assertTrue(own.publicLinks.isEmpty())
        assertFalse(own.hasAnything)
        val draft = ProfileEvent.draft(own)
        assertEquals(0, draft.kind)
        assertEquals("{}", draft.content)
        assertTrue(draft.tags.isEmpty())
    }

    @Test
    fun publishesNicknameAndBikeOnly() {
        val draft = ProfileEvent.draft(OwnProfile(nickname = "Nico", bike = "Tuono 660"))
        assertTrue(draft.content.contains("\"name\":\"Nico\""))
        assertTrue(draft.content.contains("\"bike\":\"Tuono 660\""))
        assertFalse(draft.content.contains("picture"))
        assertTrue(draft.tags.isEmpty())
    }

    @Test
    fun linksNeedTheirSwitch() {
        val own = OwnProfile(nickname = "N", instagram = "@nico_rides", facebook = "nico.rides", shareInstagram = true)
        val draft = ProfileEvent.draft(own)
        assertEquals(listOf(listOf("i", "instagram:nico_rides", "")), draft.tags)
        assertFalse(draft.content.contains("facebook"))
    }

    @Test
    fun websiteGoesInTheWebsiteField() {
        val draft = ProfileEvent.draft(OwnProfile(website = "nico.example/rides", shareWebsite = true))
        assertTrue(draft.content.contains("\"website\":\"https://nico.example/rides\""))
    }

    @Test
    fun keepsFieldsOfOtherApps() {
        val previous = """{"name":"Old","about":"Hi","picture":"https://x.example/p.jpg","website":"https://old.example"}"""
        val draft = ProfileEvent.draft(OwnProfile(nickname = "New"), previous)
        assertTrue(draft.content.contains("\"about\":\"Hi\""))
        assertTrue(draft.content.contains("\"picture\":\"https://x.example/p.jpg\""))
        assertTrue(draft.content.contains("\"name\":\"New\""))
        assertFalse(draft.content.contains("old.example"))
    }

    @Test
    fun ignoresBrokenPreviousContent() {
        assertEquals("{\"name\":\"A\"}", ProfileEvent.draft(OwnProfile(nickname = "A"), "not json").content)
    }

    @Test
    fun linksAcceptHandlesAndUrlsButOnlySafeOnes() {
        assertEquals("https://www.instagram.com/nico", ProfileEvent.link("instagram", "https://instagram.com/nico/?hl=it")?.url)
        assertEquals("https://www.facebook.com/nico.rides", ProfileEvent.link("facebook", "https://m.facebook.com/nico.rides")?.url)
        assertNull(ProfileEvent.link("instagram", "javascript:alert(1)"))
        assertNull(ProfileEvent.link("instagram", "nico/../x"))
        assertNull(ProfileEvent.link("website", "http://plain.example"))
        assertNull(ProfileEvent.link("website", "https://evil.example\" onclick=\"x"))
        assertNull(ProfileEvent.link("website", "localhost"))
        assertNotNull(ProfileEvent.link("website", "https://nico.example/a?b=c"))
    }

    @Test
    fun longTextIsShortenedAndCleaned() {
        val draft = ProfileEvent.draft(OwnProfile(nickname = "A\nB" + "x".repeat(100)))
        val parsed = ProfileEvent.parse(signed(draft), 5, yes)
        assertNotNull(parsed)
        assertEquals(40, parsed.nickname.length)
        assertTrue(parsed.nickname.startsWith("A B"))
    }

    @Test
    fun readsBackWhatWasPublished() {
        val own = OwnProfile("Nico", "Tuono 660", "nico_rides", "nico.rides", "nico.example", true, true, true)
        val parsed = ProfileEvent.parse(signed(ProfileEvent.draft(own)), 99, yes)
        assertNotNull(parsed)
        assertEquals("Nico", parsed.nickname)
        assertEquals("Tuono 660", parsed.bike)
        assertEquals(listOf("instagram", "facebook", "website"), parsed.links.map { it.kind })
        assertEquals(99, parsed.fetchedAt)
        assertEquals(author, parsed.pubkey)
    }

    @Test
    fun refusesBadSignatureAndOtherKinds() {
        val draft = ProfileEvent.draft(OwnProfile(nickname = "Nico"))
        assertNull(ProfileEvent.parse(signed(draft), 0, no))
        assertNull(ProfileEvent.parse(signed(NostrDraft(1, emptyList(), draft.content)), 0, yes))
        assertNull(ProfileEvent.parse(signed(NostrDraft(0, emptyList(), "[1,2]")), 0, yes))
    }

    @Test
    fun readingDropsUnsafeLinksFromOthers() {
        val draft = NostrDraft(
            0,
            listOf(listOf("i", "instagram:bad handle!", ""), listOf("i", "github:someone", "proof")),
            """{"name":"X","website":"http://insecure.example"}""",
        )
        val parsed = ProfileEvent.parse(signed(draft), 0, yes)
        assertNotNull(parsed)
        assertTrue(parsed.links.isEmpty())
        assertEquals("X", parsed.nickname)
    }

    @Test
    fun contentOfOwnEventOnly() {
        val e = signed(ProfileEvent.draft(OwnProfile(nickname = "A")))
        assertNotNull(ProfileEvent.content(e, author, yes))
        assertNull(ProfileEvent.content(e, "aa".repeat(32), yes))
    }
}
