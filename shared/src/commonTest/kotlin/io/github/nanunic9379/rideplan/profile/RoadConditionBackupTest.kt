package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.ConditionCategory
import io.github.nanunic9379.rideplan.route.ConditionSeverity
import io.github.nanunic9379.rideplan.route.RoadConditionReporter
import io.github.nanunic9379.rideplan.route.RoadConditionStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoadConditionBackupTest {
    private val now = 1_700_000_000_000L

    private fun reporter() = RoadConditionReporter(
        RoadConditionStore(read = { null }, write = {}, now = { now }), { "me" }, { now }, { ProfileData.newId() },
    )

    private fun profile(r: RoadConditionReporter?) = ProfileStore(read = { null }, write = {}, now = { now }).also { it.roadConditions = r?.backup }

    @Test
    fun aBackupCarriesTheReportsAndARestoreBringsThemBack() {
        val old = reporter()
        val c = old.report(LatLon(46.0, 10.0), 90.0)
        old.complete(c.id, ConditionCategory.POTHOLE, ConditionSeverity.HIGH, "deep")
        val text = profile(old).backupText()
        val fresh = reporter()
        profile(fresh).restore(text)
        assertEquals(old.conditions, fresh.conditions)
    }

    @Test
    fun anEncryptedBackupCarriesThemToo() {
        val old = reporter()
        old.report(LatLon(46.0, 10.0), null)
        val text = profile(old).backupText("secret")
        val fresh = reporter()
        profile(fresh).restoreFile(text, "secret")
        assertEquals(1, fresh.conditions.size)
    }

    @Test
    fun theProfileFileItselfNeverHoldsThem() {
        val r = reporter()
        r.report(LatLon(46.0, 10.0), null)
        val store = profile(r)
        assertTrue(store.data.roadConditions.isEmpty())
        assertTrue(ProfileStore.decode(store.backupText()).roadConditions.size == 1)
    }

    @Test
    fun aBackupFromBeforeHasNoReportsAndRestoresFine() {
        val store = profile(reporter())
        val plain = ProfileStore.encode(ProfileData.fresh(now))
        store.restore(plain)
        assertTrue(store.roadConditions!!.export().isEmpty())
    }

    @Test
    fun wipingClearsTheReports() {
        val r = reporter()
        r.report(LatLon(46.0, 10.0), null)
        profile(r).wipe()
        assertTrue(r.conditions.isEmpty())
    }
}
