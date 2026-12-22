package io.github.nanunic9379.rideplan.social

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModerationTest {
    private fun pk(n: Int) = n.toString(16).padStart(64, '0')
    private val yes: SchnorrVerifier = { _, _, _ -> true }
    private val no: SchnorrVerifier = { _, _, _ -> false }

    private val author = pk(900)
    private val ride = "30078:${pk(900)}:giau"
    private val comment = pk(777)

    private fun data(
        follows: List<String> = (1..5).map(::pk),
        reports: List<ReportSeen> = emptyList(),
        muted: List<String> = emptyList(),
        hiddenHere: List<String> = emptyList(),
        hideReported: Boolean = true,
    ) = ModerationData(
        hideReported = hideReported,
        muted = muted.map { MutedPerson(it) },
        hiddenHere = hiddenHere,
        follows = follows,
        reports = reports,
    )

    private fun reports(target: String, vararg reporters: Int) = reporters.map { ReportSeen(target, pk(it), 1) }

    @Test
    fun threeReportsFromPeopleYouFollowHideIt() {
        val d = data(reports = reports(ride, 1, 2, 3))
        assertEquals(HiddenReason.REPORTED, ContentFilter.verdict(d, ride, author))
    }

    @Test
    fun twoReportsAreNotEnough() {
        val d = data(reports = reports(ride, 1, 2))
        assertNull(ContentFilter.verdict(d, ride, author))
    }

    @Test
    fun reportsFromPeopleYouDoNotFollowDoNotCount() {
        // 10 and 11 are strangers: three reports in all, two from followed people.
        val d = data(reports = reports(ride, 1, 2, 10, 11))
        assertEquals(2, ContentFilter.reporters(d, ride).size)
        assertNull(ContentFilter.verdict(d, ride, author))
    }

    @Test
    fun theSamePersonReportingTwiceCountsOnce() {
        val d = data(reports = reports(ride, 1, 1, 2, 2))
        assertEquals(2, ContentFilter.reporters(d, ride).size)
        assertNull(ContentFilter.verdict(d, ride, author))
    }

    @Test
    fun theAuthorReportingTheirOwnContentDoesNotCount() {
        val d = data(follows = (1..3).map(::pk) + author, reports = reports(ride, 1, 2) + ReportSeen(ride, author, 1))
        assertEquals(2, ContentFilter.reporters(d, ride, author).size)
        assertNull(ContentFilter.verdict(d, ride, author))
    }

    @Test
    fun reportsAboutAnotherItemDoNotHideThisOne() {
        val d = data(reports = reports(comment, 1, 2, 3))
        assertNull(ContentFilter.verdict(d, ride, author))
        assertEquals(HiddenReason.REPORTED, ContentFilter.verdict(d, comment, author))
    }

    @Test
    fun theSwitchTurnsReportHidingOff() {
        val d = data(reports = reports(ride, 1, 2, 3), hideReported = false)
        assertNull(ContentFilter.verdict(d, ride, author))
    }

    @Test
    fun aMutedPersonIsHiddenWhateverTheSwitch() {
        val d = data(muted = listOf(author), hideReported = false)
        assertEquals(HiddenReason.MUTED, ContentFilter.verdict(d, ride, author))
        assertEquals(HiddenReason.MUTED, ContentFilter.verdict(d, null, author))
    }

    @Test
    fun hidingOneItemHidesOnlyThatItem() {
        val d = data(hiddenHere = listOf(comment))
        assertEquals(HiddenReason.HIDDEN_BY_YOU, ContentFilter.verdict(d, comment, author))
        assertNull(ContentFilter.verdict(d, ride, author))
    }

    @Test
    fun yourOwnContentIsNeverHidden() {
        val d = data(muted = listOf(author), reports = reports(ride, 1, 2, 3))
        assertNull(ContentFilter.verdict(d, ride, author, self = author))
    }

    @Test
    fun mergingReportsKeepsOneByPersonAndTargetAndTheNewest() {
        val old = listOf(ReportSeen("a", pk(1), 10), ReportSeen("b", pk(1), 5))
        val fresh = listOf(ReportSeen("a", pk(1), 20), ReportSeen("a", pk(2), 7))
        val merged = ContentFilter.mergeReports(old, fresh)
        assertEquals(3, merged.size)
        assertEquals(20L, merged.first().at)
        val many = (1..1500).map { ReportSeen("t$it", pk(1), it.toLong()) }
        assertEquals(ContentFilter.KEEP_REPORTS, ContentFilter.mergeReports(emptyList(), many).size)
    }

    // NIP-56

    @Test
    fun reportDraftCarriesTheTypeOnTheTagAndTheAuthor() {
        val d = Nip56.draft(author, ReportReason.SPAM, eventId = comment)
        assertEquals(Nip56.KIND, d.kind)
        assertEquals(listOf(listOf("e", comment, "spam"), listOf("p", author)), d.tags)
        val r = Nip56.draft(author, ReportReason.FALSE_INFO, coordinate = ride)
        assertEquals(listOf(listOf("a", ride, "other"), listOf("p", author)), r.tags)
        assertEquals("false-or-dangerous", r.content)
    }

    @Test
    fun reportDraftNeedsATargetAndAValidAuthor() {
        assertFailsWith<IllegalArgumentException> { Nip56.draft(author, ReportReason.OTHER) }
        assertFailsWith<IllegalArgumentException> { Nip56.draft("nothex", ReportReason.OTHER, eventId = comment) }
        assertFailsWith<IllegalArgumentException> { Nip56.draft(author, ReportReason.OTHER, eventId = "short") }
    }

    private fun reportEvent(by: Int, tags: List<List<String>>, kind: Int = Nip56.KIND): NostrEvent {
        val key = pk(by)
        val draft = NostrDraft(kind, tags, "")
        val id = NostrEvent.idOf(draft, key, 100)
        return NostrEvent(id, key, 100, kind, tags, "", "ab".repeat(64))
    }

    @Test
    fun seenReportsComeFromFollowedPeopleWithAValidSignatureOnly() {
        val events = listOf(
            reportEvent(1, listOf(listOf("e", comment, "spam"), listOf("p", author))),
            reportEvent(2, listOf(listOf("a", ride, "other"), listOf("p", author))),
            reportEvent(50, listOf(listOf("e", comment, "spam"), listOf("p", author))),
            reportEvent(3, listOf(listOf("e", comment)), kind = 1),
        )
        val follows = setOf(pk(1), pk(2), pk(3))
        val seen = Nip56.seen(events, follows, yes)
        assertEquals(setOf(ReportSeen(comment, pk(1), 100), ReportSeen(ride, pk(2), 100)), seen.toSet())
        assertTrue(Nip56.seen(events, follows, no).isEmpty())
    }

    @Test
    fun followsAreTheValidPTagsOfAContactList() {
        val event = reportEvent(
            1,
            listOf(listOf("p", pk(7).uppercase()), listOf("p", pk(7)), listOf("p", "xyz"), listOf("e", pk(8)), listOf("p", pk(9), "wss://relay.example")),
            kind = Nip02.KIND,
        )
        assertEquals(listOf(pk(7), pk(9)), Nip02.follows(event))
        assertTrue(Nip02.follows(reportEvent(1, listOf(listOf("p", pk(7))), kind = 1)).isEmpty())
    }

    // The API the other screens call

    private fun moderation(): Moderation {
        var saved = ""
        val store = SocialStore(read = { null }, write = { saved = it })
        return Moderation(store) { 1234L }
    }

    @Test
    fun muteUnmuteAndHideHereWorkThroughTheApi() {
        val m = moderation()
        assertNull(m.isHidden(ride, author))
        m.mute(author, "Offerte_Moto")
        assertEquals(HiddenReason.MUTED, m.isHidden(ride, author))
        assertEquals("Offerte_Moto", m.data.muted.single().name)
        m.mute(author, "again")
        assertEquals(1, m.data.muted.size)
        m.unmute(author)
        assertNull(m.isHidden(ride, author))
        m.hideHere(comment)
        assertEquals(HiddenReason.HIDDEN_BY_YOU, m.isHidden(comment, pk(5)))
    }

    @Test
    fun theSwitchAndTheListSurviveASaveAndLoad() {
        var saved = ""
        val store = SocialStore(read = { saved.ifEmpty { null } }, write = { saved = it })
        val m = Moderation(store) { 1L }
        m.mute(author, "X")
        m.setHideReported(false)
        val again = SocialStore(read = { saved }, write = {}).data.moderation
        assertEquals(listOf(author), again.muted.map { it.pubkey })
        assertEquals(false, again.hideReported)
        // An older file with no moderation part opens with the defaults: hiding on, nobody muted.
        val old = SocialStore.decode("""{"enabled":true}""").moderation
        assertEquals(ModerationData(), old)
        assertTrue(old.hideReported)
    }

    // The comment and rating hook (#196 with #195)

    private fun withSigner(self: String): Moderation {
        val store = SocialStore(read = { null }, write = {})
        store.update { it.copy(signer = SignerInfo(self, "test")) }
        return Moderation(store) { 1L }
    }

    @Test
    fun theFeedbackFilterHidesMutedPeopleAndSingleItems() {
        val m = moderation()
        val f = FeedbackFilter.moderated(m)
        assertNull(f.reasonFor(comment, author))
        m.mute(author)
        assertEquals(HiddenReason.MUTED, f.reasonFor(comment, author))
        m.unmute(author)
        m.hideHere(comment)
        assertEquals(HiddenReason.HIDDEN_BY_YOU, f.reasonFor(comment, author))
        assertNull(f.reasonFor(pk(778), author))
    }

    @Test
    fun theFeedbackFilterHidesAfterThreeReportsFromFollowedPeople() {
        val m = moderation()
        val f = FeedbackFilter.moderated(m)
        m.saveRefresh(follows = (1..5).map(::pk), reports = reports(comment, 1, 2), at = 1)
        assertNull(f.reasonFor(comment, author))
        m.saveRefresh(follows = null, reports = reports(comment, 3), at = 2)
        assertEquals(HiddenReason.REPORTED, f.reasonFor(comment, author))
        assertEquals(3, m.reportCount(comment, author))
        // The switch turns the report rule off; the filter follows it at once.
        m.setHideReported(false)
        assertNull(f.reasonFor(comment, author))
    }

    @Test
    fun theFilterIgnoresReportsFromStrangers() {
        val m = moderation()
        m.saveRefresh(follows = listOf(pk(1)), reports = reports(comment, 1, 8, 9), at = 1)
        assertNull(FeedbackFilter.moderated(m).reasonFor(comment, author))
    }

    @Test
    fun yourOwnCommentIsNeverHiddenByTheFilter() {
        val me = pk(42)
        val m = withSigner(me)
        m.mute(me)
        m.hideHere(comment)
        assertNull(FeedbackFilter.moderated(m).reasonFor(comment, me))
    }
}
