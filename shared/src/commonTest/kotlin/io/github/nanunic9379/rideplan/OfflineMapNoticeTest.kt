package io.github.nanunic9379.rideplan

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OfflineMapNoticeTest {
    @Test
    fun showsOnlyWhenOfflineAndEnabled() {
        assertTrue(OfflineMapNotice.shows(online = false, enabled = true))
        assertFalse(OfflineMapNotice.shows(online = true, enabled = true))
        assertFalse(OfflineMapNotice.shows(online = false, enabled = false))
    }

    @Test
    fun unknownConnectionNeverShows() {
        assertFalse(OfflineMapNotice.shows(online = null, enabled = true))
    }
}
