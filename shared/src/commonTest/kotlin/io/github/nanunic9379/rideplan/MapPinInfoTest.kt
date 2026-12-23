package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MapPinInfoTest {
    @Test fun nameWinsOverBrand() = assertEquals("Shell Roma", MapPinInfo.title(" Shell Roma ", "Shell"))

    @Test fun brandIsUsedWhenNameIsBlank() = assertEquals("Eni", MapPinInfo.title("  ", "Eni"))

    @Test fun noTitleWhenTileHasNeither() = assertNull(MapPinInfo.title(null, ""))

    @Test fun layerIdMapsToKind() {
        assertEquals(PinKind.CHARGING, MapPinInfo.kindOf("poi-charging-markers"))
        assertNull(MapPinInfo.kindOf("other"))
    }

    @Test fun noDistanceWithoutPosition() = assertNull(MapPinInfo.distanceText(null, LatLon(45.0, 9.0), Units.KM, false))

    @Test fun shortDistanceInMetres() {
        // About 450 m north.
        assertEquals("450\u00A0m", MapPinInfo.distanceText(LatLon(45.0, 9.0), LatLon(45.00405, 9.0), Units.KM, false))
    }

    @Test fun longDistanceInKm() {
        assertEquals("111\u00A0km", MapPinInfo.distanceText(LatLon(45.0, 9.0), LatLon(46.0, 9.0), Units.KM, false))
    }
}
