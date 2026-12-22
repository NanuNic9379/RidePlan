package io.github.nanunic9379.rideplan.route

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoadConditionTest {
    private val day = RoadCondition.MS_PER_DAY
    private val t0 = 1_700_000_000_000L

    private fun pending(author: String? = "me") = RoadCondition.pending("c1", 46.0, 10.0, 90.0, t0, author)

    private fun active(category: ConditionCategory = ConditionCategory.POTHOLE) =
        pending().complete(category, ConditionSeverity.HIGH, t0 + 1000)!!

    @Test
    fun defaultExpiryPerCategory() {
        assertEquals(3, ConditionCategory.OIL_WET.defaultExpiryDays)
        assertEquals(30, ConditionCategory.ROADWORKS.defaultExpiryDays)
        assertEquals(90, ConditionCategory.POTHOLE.defaultExpiryDays)
        assertEquals(90, ConditionCategory.DAMAGED_ASPHALT.defaultExpiryDays)
        assertEquals(14, ConditionCategory.LOOSE_MATERIAL.defaultExpiryDays)
        assertEquals(14, ConditionCategory.OTHER.defaultExpiryDays)
        assertEquals(7, ConditionCategory.UNSPECIFIED.defaultExpiryDays)
    }

    @Test
    fun oneTapReportIsPending() {
        val p = pending()
        assertEquals(ConditionStatus.PENDING, p.status)
        assertEquals(ConditionCategory.UNSPECIFIED, p.category)
        assertEquals(t0 + 7 * day, p.expiresAt)
        assertEquals(ConditionSource.MANUAL, p.source)
    }

    @Test
    fun headingIsNormalised() {
        assertEquals(350.0, RoadCondition.pending("x", 0.0, 0.0, -10.0, t0, null).headingDeg)
        assertEquals(10.0, RoadCondition.pending("x", 0.0, 0.0, 370.0, t0, null).headingDeg)
    }

    @Test
    fun completingMakesItActiveWithExpiryFromReportTime() {
        val a = pending().complete(ConditionCategory.OIL_WET, ConditionSeverity.HIGH, t0 + 5000, note = "  slick  ")!!
        assertEquals(ConditionStatus.ACTIVE, a.status)
        assertEquals(t0 + 3 * day, a.expiresAt)
        assertEquals("slick", a.note)
    }

    @Test
    fun completingRejectsUnspecifiedNonPendingAndLate() {
        assertNull(pending().complete(ConditionCategory.UNSPECIFIED, ConditionSeverity.LOW, t0))
        assertNull(active().complete(ConditionCategory.OTHER, ConditionSeverity.LOW, t0))
        assertNull(pending().complete(ConditionCategory.POTHOLE, ConditionSeverity.LOW, t0 + 8 * day))
    }

    @Test
    fun blankNoteBecomesNullAndLongNoteIsCut() {
        assertNull(pending().complete(ConditionCategory.OTHER, ConditionSeverity.LOW, t0, note = "   ")!!.note)
        assertEquals(RoadCondition.MAX_NOTE, pending().complete(ConditionCategory.OTHER, ConditionSeverity.LOW, t0, note = "x".repeat(900))!!.note!!.length)
    }

    @Test
    fun liveUntilExpiry() {
        val a = active(ConditionCategory.OIL_WET)
        assertTrue(a.isLive(t0 + 2 * day))
        assertFalse(a.isLive(a.expiresAt))
        assertEquals(ConditionStatus.EXPIRED, a.statusAt(a.expiresAt))
        assertEquals(ConditionStatus.ACTIVE, a.statusAt(t0 + day))
        assertEquals(ConditionStatus.EXPIRED, a.expireIfDue(a.expiresAt).status)
        assertEquals(a, a.expireIfDue(t0 + day))
    }

    @Test
    fun otherRidersConfirmationsRaiseConfidenceAndStatus() {
        val a = active()
        assertEquals(0.5, a.confidence, 1e-9)
        val c = a.review("bob", true, t0 + day)
        assertEquals(ConditionStatus.CONFIRMED, c.status)
        assertEquals(0.65, c.confidence, 1e-9)
        val c2 = c.review("eve", true, t0 + 2 * day)
        assertEquals(0.8, c2.confidence, 1e-9)
        assertEquals(2, c2.confirmations)
    }

    @Test
    fun authorsOwnConfirmationDoesNotRaiseConfidence() {
        val a = active()
        val same = a.review("me", true, t0 + day)
        assertEquals(a, same)
        // Even a review stored for the author (e.g. imported data) is ignored in the count.
        val forged = a.copy(reviews = listOf(ConditionReview("me", true, t0)))
        assertEquals(0.5, forged.confidence, 1e-9)
        assertEquals(0, forged.confirmations)
    }

    @Test
    fun sameRiderCountsOnceWithTheirLatestOpinion() {
        val a = active().review("bob", true, t0 + 10).review("bob", true, t0 + 20)
        assertEquals(1, a.confirmations)
        val flipped = a.review("bob", false, t0 + 30)
        assertEquals(0, flipped.confirmations)
        assertEquals(1, flipped.disputes)
        assertEquals(ConditionStatus.DISPUTED, flipped.status)
    }

    @Test
    fun disputeLowersConfidenceAndBalanceDecidesStatus() {
        val d = active().review("bob", false, t0 + 10)
        assertEquals(ConditionStatus.DISPUTED, d.status)
        assertEquals(0.3, d.confidence, 1e-9)
        val level = d.review("eve", true, t0 + 20)
        assertEquals(ConditionStatus.ACTIVE, level.status)
        val up = level.review("zed", true, t0 + 30)
        assertEquals(ConditionStatus.CONFIRMED, up.status)
    }

    @Test
    fun confidenceStaysInRange() {
        var c = active()
        repeat(10) { c = c.review("r$it", false, t0 + it) }
        assertEquals(0.0, c.confidence, 1e-9)
        var u = active()
        repeat(10) { u = u.review("r$it", true, t0 + it) }
        assertEquals(1.0, u.confidence, 1e-9)
    }

    @Test
    fun confirmationRenewsExpiryButDisputeDoesNot() {
        val a = active(ConditionCategory.OIL_WET)
        val late = t0 + 2 * day
        assertEquals(late + 3 * day, a.review("bob", true, late).expiresAt)
        assertEquals(a.expiresAt, a.review("bob", false, late).expiresAt)
    }

    @Test
    fun pendingResolvedAndExpiredTakeNoReviews() {
        val p = pending()
        assertEquals(p, p.review("bob", true, t0 + 1))
        val r = active().resolve(t0 + 5)!!
        assertEquals(r, r.review("bob", true, t0 + 6))
        val a = active()
        assertEquals(a, a.review("bob", true, a.expiresAt + 1))
    }

    @Test
    fun importedStartsLowerAndPendingLowest() {
        assertEquals(0.3, pending().confidence, 1e-9)
        assertEquals(0.4, active().copy(source = ConditionSource.IMPORTED).confidence, 1e-9)
    }

    @Test
    fun resolveEndsTheLifecycle() {
        val r = active().resolve(t0 + 99)!!
        assertEquals(ConditionStatus.RESOLVED, r.status)
        assertEquals(t0 + 99, r.finishedAt)
        assertNull(r.resolve(t0 + 100))
        assertFalse(r.isLive(t0 + 100))
        assertNotNull(pending().resolve(t0))
    }

    @Test
    fun allowedTransitions() {
        assertTrue(pending().canMoveTo(ConditionStatus.ACTIVE))
        assertFalse(pending().canMoveTo(ConditionStatus.CONFIRMED))
        assertTrue(active().canMoveTo(ConditionStatus.DISPUTED))
        assertFalse(active().canMoveTo(ConditionStatus.PENDING))
        val done = active().resolve(t0)!!
        ConditionStatus.entries.forEach { assertFalse(done.canMoveTo(it)) }
        val exp = active().copy(status = ConditionStatus.EXPIRED)
        ConditionStatus.entries.forEach { assertFalse(exp.canMoveTo(it)) }
    }

    @Test
    fun finishedAtIsNullWhileLive() {
        assertNull(active().finishedAt)
        val e = active().expireIfDue(active().expiresAt)
        assertEquals(e.expiresAt, e.finishedAt)
    }
}
