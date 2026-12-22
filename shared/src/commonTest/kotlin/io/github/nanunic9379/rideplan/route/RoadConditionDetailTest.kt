package io.github.nanunic9379.rideplan.route

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoadConditionDetailTest {
    private val day = RoadCondition.MS_PER_DAY
    private val now = 100 * day

    private fun report(author: String? = "me", status: ConditionStatus = ConditionStatus.ACTIVE, expiresAt: Long = now + 12 * day) = RoadCondition(
        id = "r1", category = ConditionCategory.POTHOLE, severity = ConditionSeverity.HIGH, lat = 45.0, lon = 9.0,
        createdAt = now - 2 * day, expiresAt = expiresAt, authorId = author, status = status,
    )

    @Test
    fun detailReadsTheModel() {
        val d = RoadConditionDetails.of(report(), "me", now)
        assertTrue(d.own)
        assertEquals(12, d.daysLeft)
        assertEquals(2, d.ageDays)
        assertEquals(ConfidenceLevel.MEDIUM, d.confidence)
        assertFalse(d.canReview)
        assertTrue(d.canResolve)
    }

    @Test
    fun anotherRiderCanReviewAndResolve() {
        val d = RoadConditionDetails.of(report(author = "other"), "me", now)
        assertTrue(d.canReview)
        assertTrue(d.canResolve)
    }

    @Test
    fun anotherRidersReportIsNotOwn() {
        assertFalse(RoadConditionDetails.of(report(author = "other"), "me", now).own)
        assertFalse(RoadConditionDetails.of(report(author = null), "me", now).own)
    }

    @Test
    fun partOfADayLeftCountsAsOneDay() {
        assertEquals(1, RoadConditionDetails.of(report(expiresAt = now + 1), "me", now).daysLeft)
    }

    @Test
    fun anExpiredReportOffersNothing() {
        val d = RoadConditionDetails.of(report(expiresAt = now - 1), "me", now)
        assertEquals(0, d.daysLeft)
        assertFalse(d.canReview)
        assertFalse(d.canResolve)
        assertEquals(ConditionStatus.EXPIRED, d.status)
    }

    @Test
    fun aPendingReportCanBeResolvedButNotReviewed() {
        val d = RoadConditionDetails.of(report(status = ConditionStatus.PENDING), "other", now)
        assertFalse(d.canReview)
        assertTrue(d.canResolve)
    }

    @Test
    fun ownConfirmationDoesNotRaiseConfidence() {
        val before = report()
        val after = assertNotNull(RoadConditionDetails.apply(before, ConditionAction.CONFIRM, "me", now))
        assertEquals(before.confidence, after.confidence)
        assertEquals(0, after.confirmations)
        assertEquals(ConditionStatus.ACTIVE, after.status)
    }

    @Test
    fun anotherRiderConfirmingRaisesConfidenceAndRenewsExpiry() {
        val after = assertNotNull(RoadConditionDetails.apply(report(expiresAt = now + day), ConditionAction.CONFIRM, "other", now))
        assertEquals(1, after.confirmations)
        assertEquals(ConditionStatus.CONFIRMED, after.status)
        assertTrue(after.confidence > report().confidence)
        assertTrue(after.expiresAt > now + day)
    }

    @Test
    fun disputeLowersConfidence() {
        val after = assertNotNull(RoadConditionDetails.apply(report(), ConditionAction.DISPUTE, "other", now))
        assertEquals(1, after.disputes)
        assertEquals(ConditionStatus.DISPUTED, after.status)
        assertTrue(after.confidence < report().confidence)
    }

    @Test
    fun aRiderChangingTheirMindCountsOnce() {
        val yes = assertNotNull(RoadConditionDetails.apply(report(), ConditionAction.CONFIRM, "other", now))
        val no = assertNotNull(RoadConditionDetails.apply(yes, ConditionAction.DISPUTE, "other", now + 1))
        assertEquals(0, no.confirmations)
        assertEquals(1, no.disputes)
    }

    @Test
    fun resolveClosesALiveReportOnlyOnce() {
        val done = assertNotNull(RoadConditionDetails.apply(report(), ConditionAction.RESOLVE, "other", now))
        assertEquals(ConditionStatus.RESOLVED, done.status)
        assertEquals(now, done.closedAt)
        assertNull(RoadConditionDetails.apply(done, ConditionAction.RESOLVE, "me", now))
        assertNull(RoadConditionDetails.apply(done, ConditionAction.CONFIRM, "other", now))
    }

    @Test
    fun nothingChangesAfterExpiry() {
        val old = report(expiresAt = now - 1)
        assertNull(RoadConditionDetails.apply(old, ConditionAction.CONFIRM, "other", now))
        assertNull(RoadConditionDetails.apply(old, ConditionAction.RESOLVE, "other", now))
    }

    @Test
    fun confidenceLevelBands() {
        assertEquals(ConfidenceLevel.LOW, ConfidenceLevel.of(0.3))
        assertEquals(ConfidenceLevel.MEDIUM, ConfidenceLevel.of(0.5))
        assertEquals(ConfidenceLevel.HIGH, ConfidenceLevel.of(0.8))
    }

    @Test
    fun compassPoints() {
        assertEquals(Compass.NORTH, Compass.of(0.0))
        assertEquals(Compass.NORTH, Compass.of(350.0))
        assertEquals(Compass.EAST, Compass.of(90.0))
        assertEquals(Compass.SOUTH_WEST, Compass.of(225.0))
        assertEquals(Compass.NORTH_WEST, Compass.of(-45.0))
    }
}
