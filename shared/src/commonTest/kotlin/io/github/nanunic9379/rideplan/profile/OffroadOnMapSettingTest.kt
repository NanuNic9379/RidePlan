package io.github.nanunic9379.rideplan.profile

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The off-road overlay switch of the Explore map is kept in the settings (#143). */
class OffroadOnMapSettingTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun offByDefault() {
        assertFalse(AppSettings().offroadOnMap)
        assertFalse(json.decodeFromString<AppSettings>("{}").offroadOnMap)
    }

    @Test
    fun onSurvivesASaveAndReload() {
        val saved = json.encodeToString(AppSettings.serializer(), AppSettings(offroadOnMap = true))
        assertTrue(json.decodeFromString<AppSettings>(saved).offroadOnMap)
    }
}
