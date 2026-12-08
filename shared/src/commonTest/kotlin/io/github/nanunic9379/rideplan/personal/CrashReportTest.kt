package io.github.nanunic9379.rideplan.personal

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashReportTest {
    @Test
    fun removesLinksPayloadsAndCoordinates() {
        val trace = """
            java.lang.IllegalStateException: bad https://nanunic9379.github.io/RidePlan/r/#abc123 and rideplan://r?d=QUJDREVGR0g
            Caused by: java.lang.NumberFormatException: For input string "40.68949,16.97413" a@b.com
            at io.github.nanunic9379.rideplan.ride.RideLink.decode(RideLink.kt:70)
            blob ${"A".repeat(60)}
        """.trimIndent()
        val out = CrashReport.clean(trace)
        assertFalse(out.contains("://"))
        assertFalse(out.contains("QUJDREVGR0g"))
        assertFalse(out.contains("40.68949"))
        assertFalse(out.contains("a@b.com"))
        assertFalse(out.contains("AAAAAAAAAA"))
        assertTrue(out.contains("RideLink.decode(RideLink.kt:70)"))
    }

    @Test
    fun reportHasDeviceHeader() {
        val out = CrashReport.format("1.2", "14 (API 34)", "Xiaomi 11T Pro", "boom")
        assertTrue(out.contains("App version: 1.2") && out.contains("Xiaomi 11T Pro") && out.endsWith("boom"))
    }
}
