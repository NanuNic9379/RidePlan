package io.github.nanunic9379.rideplan.nav

import kotlin.test.Test
import kotlin.test.assertEquals

class LocationGateTest {
    @Test fun grantedAndOnIsReady() =
        assertEquals(LocationGate.READY, LocationGate.decide(granted = true, servicesOn = true, permanentlyDenied = false))

    @Test fun grantedButServicesOffAsks() =
        assertEquals(LocationGate.SERVICES_OFF, LocationGate.decide(granted = true, servicesOn = false, permanentlyDenied = false))

    @Test fun notGrantedYetAsksForThePermission() =
        assertEquals(LocationGate.ASK_PERMISSION, LocationGate.decide(granted = false, servicesOn = true, permanentlyDenied = false))

    @Test fun permissionComesBeforeTheServicesSwitch() =
        assertEquals(LocationGate.ASK_PERMISSION, LocationGate.decide(granted = false, servicesOn = false, permanentlyDenied = false))

    @Test fun permanentlyDeniedSendsToTheAppSettings() {
        assertEquals(LocationGate.PERMISSION_BLOCKED, LocationGate.decide(granted = false, servicesOn = true, permanentlyDenied = true))
        assertEquals(LocationGate.PERMISSION_BLOCKED, LocationGate.decide(granted = false, servicesOn = false, permanentlyDenied = true))
    }

    @Test fun switchOffKeepsTheOldBehaviour() {
        assertEquals(LocationGate.READY, LocationGate.decide(true, servicesOn = false, permanentlyDenied = false, askToTurnOn = false))
        assertEquals(LocationGate.ASK_PERMISSION, LocationGate.decide(false, servicesOn = true, permanentlyDenied = true, askToTurnOn = false))
    }
}
