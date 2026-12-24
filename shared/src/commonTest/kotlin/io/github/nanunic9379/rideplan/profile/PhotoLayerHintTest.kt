package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PhotoLayerHintTest {
    private val off = AppSettings(photoSpots = false, photographerSpots = false)
    private val photoOn = off.copy(photoSpots = true)
    private val photo = PhotoSpot(id = "a", name = "A", lat = 1.0, lon = 2.0, photoUrl = "https://x.org/a.jpg")
    private val photographer = PhotoSpot(id = "b", name = "B", lat = 1.0, lon = 2.0, kind = PhotoSpotKind.PHOTOGRAPHER)

    @Test fun emptyWhenSwitchedOnWithNoSpots() =
        assertEquals(PhotoLayerHint.EMPTY_PHOTO, PhotoLayerHint.forChange(off, photoOn, emptyList()))

    @Test fun photographerLayerHasItsOwnHint() =
        assertEquals(PhotoLayerHint.EMPTY_PHOTOGRAPHER, PhotoLayerHint.forChange(off, off.copy(photographerSpots = true), listOf(photo)))

    @Test fun silentWhenASpotWillShow() =
        assertNull(PhotoLayerHint.forChange(off, photoOn, listOf(photo)))

    @Test fun otherKindDoesNotCount() =
        assertEquals(PhotoLayerHint.EMPTY_PHOTO, PhotoLayerHint.forChange(off, photoOn, listOf(photographer)))

    @Test fun allSpotsSwitchedOff() =
        assertEquals(PhotoLayerHint.ALL_OFF_PHOTO, PhotoLayerHint.forChange(off, photoOn, listOf(photo.copy(enabled = false))))

    @Test fun silentWhenLayerAlreadyOnOrSwitchedOff() {
        assertNull(PhotoLayerHint.forChange(photoOn, photoOn, emptyList()))
        assertNull(PhotoLayerHint.forChange(photoOn, off, emptyList()))
    }

    @Test fun silentWhenTheHintSwitchIsOff() =
        assertNull(PhotoLayerHint.forChange(off, photoOn, emptyList(), enabled = false))

    @Test fun unrelatedSettingChangeIsSilent() =
        assertNull(PhotoLayerHint.forChange(photoOn, photoOn.copy(offlineMapNotice = false), emptyList()))
}
