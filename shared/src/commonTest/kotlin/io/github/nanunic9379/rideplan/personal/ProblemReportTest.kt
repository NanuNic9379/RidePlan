package io.github.nanunic9379.rideplan.personal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProblemReportTest {
    @Test
    fun subjectHasVersion() {
        assertEquals("RidePlan 0.1.250 - problem report", ProblemReport.subject("0.1.250"))
    }

    @Test
    fun bodyHasDeviceAndEmptySection() {
        val body = ProblemReport.body("0.1.250", ProblemReport.Device("14 (API 34)", "Google Pixel 8"))
        assertTrue("App version: 0.1.250" in body)
        assertTrue("Android: 14 (API 34)" in body)
        assertTrue("Phone: Google Pixel 8" in body)
        assertTrue(body.trimEnd().endsWith("What happened / Steps:"))
    }

    @Test
    fun bodyWithoutDeviceSkipsPhoneLines() {
        val body = ProblemReport.body("1", null)
        assertFalse("Android:" in body)
        assertFalse("Phone:" in body)
    }

    @Test
    fun modelAvoidsDuplicateMaker() {
        assertEquals("Google Pixel 8", ProblemReport.model("Google", "Pixel 8"))
        assertEquals("Samsung SM-S918B", ProblemReport.model("samsung", "SM-S918B"))
        assertEquals("Xiaomi 13", ProblemReport.model("Xiaomi", "Xiaomi 13"))
        assertEquals("Pixel", ProblemReport.model("", "Pixel"))
    }
}
