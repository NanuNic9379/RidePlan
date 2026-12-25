package io.github.nanunic9379.rideplan.live

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Riding to you" (#967): who it is for, the notification states and the chip. */
class RidingToYouTest {
    // --- who it is for ---

    @Test
    fun isItForMe() {
        assertTrue(RidingToYou.forMe("abc", "abc"))
        assertFalse(RidingToYou.forMe("abc", "abd"))
        assertFalse(RidingToYou.forMe(null, "abc"))
        assertFalse(RidingToYou.forMe("", ""))
        assertEquals("abc", RidingToYou.memberOf("group1:abc"))
        assertEquals("abc", RidingToYou.memberOf("abc"))
    }

    // --- the notification ---

    private fun rider(key: String = "marco", name: String = "Marco", eta: Int? = 720, m: Int = 8400, stale: Boolean = false) =
        RidingRider(key, name, eta, m, stale)

    @Test
    fun theNoticeShowsNameTimeAndTheProgress() {
        val t = RidingToYouTracker()
        val first = t.update(listOf(rider(m = 8000, eta = 720)), 0).notices.single()
        assertEquals(NoticePhase.RIDING, first.phase)
        assertEquals(0f, first.progress)
        assertEquals(12, RidingToYou.etaMinutes(first.etaSeconds))
        val half = t.update(listOf(rider(m = 4000, eta = 360)), 5_000).notices.single()
        assertEquals(0.5f, half.progress)
        assertEquals(6, RidingToYou.etaMinutes(half.etaSeconds))
    }

    @Test
    fun arrivalShowsHasArrivedForTenSecondsThenGoes() {
        val t = RidingToYouTracker()
        t.update(listOf(rider(m = 900)), 0)
        assertEquals(NoticePhase.ARRIVED, t.update(listOf(rider(m = 120, eta = 30)), 1_000).notices.single().phase)
        assertEquals(1, t.update(listOf(rider(m = 100, eta = 20)), 10_999).notices.size)
        assertTrue(t.update(listOf(rider(m = 100, eta = 20)), 11_000).notices.isEmpty())
        // Still around: it does not come back.
        assertTrue(t.update(listOf(rider(m = 400, eta = 90)), 20_000).notices.isEmpty())
    }

    @Test
    fun underAMinuteCountsAsArrived() {
        val t = RidingToYouTracker()
        assertEquals(NoticePhase.ARRIVED, t.update(listOf(rider(m = 700, eta = 59)), 0).notices.single().phase)
        assertEquals(NoticePhase.RIDING, RidingToYouTracker().update(listOf(rider(m = 700, eta = 60)), 0).notices.single().phase)
        assertEquals(NoticePhase.RIDING, RidingToYouTracker().update(listOf(rider(m = 151, eta = null)), 0).notices.single().phase)
    }

    @Test
    fun staleOrStoppedRemovesItAtOnce() {
        val t = RidingToYouTracker()
        assertEquals(1, t.update(listOf(rider()), 0).notices.size)
        assertTrue(t.update(listOf(rider(stale = true)), 1_000).notices.isEmpty())
        // The rider stopped navigating: no longer riding to you.
        assertEquals(1, t.update(listOf(rider()), 2_000).notices.size)
        val gone = t.update(emptyList(), 3_000)
        assertTrue(gone.notices.isEmpty())
        assertNull(gone.chip)
    }

    @Test
    fun aRideAfterAnArrivalStartsClean() {
        val t = RidingToYouTracker()
        t.update(listOf(rider(m = 100, eta = 10)), 0)
        t.update(emptyList(), 1_000)
        val again = t.update(listOf(rider(m = 5000, eta = 400)), 2_000).notices.single()
        assertEquals(NoticePhase.RIDING, again.phase)
        assertEquals(0f, again.progress)
    }

    @Test
    fun muteSilencesThatRiderUntilTheyStop() {
        val t = RidingToYouTracker()
        t.update(listOf(rider(), rider("luca", "Luca")), 0)
        t.mute("marco")
        assertEquals(listOf("luca"), t.update(listOf(rider(), rider("luca", "Luca")), 1_000).notices.map { it.key })
        // They stop, then ride to you again: announced again.
        t.update(listOf(rider("luca", "Luca")), 2_000)
        assertEquals(setOf("marco", "luca"), t.update(listOf(rider(), rider("luca", "Luca")), 3_000).notices.map { it.key }.toSet())
    }

    // --- the chip ---

    @Test
    fun oneRiderChip() {
        val chip = assertNotNull(RidingToYouTracker().update(listOf(rider()), 0).chip)
        assertEquals("Marco", chip.name)
        assertEquals(0, chip.others)
        assertEquals(720, chip.etaSeconds)
    }

    @Test
    fun severalRidersNameTheNearestAndCountTheOthers() {
        val chip = assertNotNull(
            RidingToYouTracker().update(
                listOf(rider("a", "Marco", eta = 900, m = 9000), rider("b", "Luca", eta = 300, m = 3000), rider("c", "Sara", eta = 600, m = 6000)), 0,
            ).chip,
        )
        assertEquals("Luca", chip.name)
        assertEquals("b", chip.key)
        assertEquals(2, chip.others)
        assertEquals(300, chip.etaSeconds)
    }

    @Test
    fun hidingTheChipHoldsForThoseRidersOnly() {
        val t = RidingToYouTracker()
        t.update(listOf(rider()), 0)
        t.hideChip()
        assertNull(t.update(listOf(rider()), 1_000).chip)
        // The notification is not the chip's business.
        assertEquals(1, t.update(listOf(rider()), 1_500).notices.size)
        // Someone new riding to you shows it again.
        assertNotNull(t.update(listOf(rider(), rider("luca", "Luca")), 2_000).chip)
    }

    @Test
    fun anArrivedRiderLeavesTheChip() {
        val t = RidingToYouTracker()
        val snap = t.update(listOf(rider(m = 100, eta = 10)), 0)
        assertNull(snap.chip)
        assertEquals(1, snap.notices.size)
    }

    @Test
    fun minutesRoundUpAndNeverShowZero() {
        assertEquals(1, RidingToYou.etaMinutes(0))
        assertEquals(1, RidingToYou.etaMinutes(61 - 1))
        assertEquals(2, RidingToYou.etaMinutes(61))
        assertNull(RidingToYou.etaMinutes(null))
    }

    @Test
    fun theMapFitsBothRiders() {
        val near = RidingToYou.fitZoom(10.0, 20.0, 10.01, 20.01)
        val far = RidingToYou.fitZoom(10.0, 20.0, 11.0, 21.0)
        assertTrue(near > far)
        assertTrue(far in 4.0..16.0 && near in 4.0..16.0)
    }
}
