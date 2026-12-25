package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.ride.SettingsSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsSearchTest {
    private fun row(key: String, title: String, help: String? = null, vararg synonyms: String) =
        SearchableRow(key, title, "Riding", help, synonyms.toList())

    private val rows = listOf(
        row("battery", "Risparmio batteria in navigazione", "Lo schermo si spegne nei tratti lunghi", "energia", "battery"),
        row("hairpin", "Avvisi tornanti stretti", "Avvisa prima delle curve con raggio sotto i 25 m. Le curve vicine sono raggruppate."),
        row("theme", "Tema", "Scuro riposa gli occhi la sera", "dark", "modalità notte"),
    )

    private fun keys(query: String) = SettingsSearch.search(rows, query).map { it.row.key }

    @Test
    fun foldIgnoresCaseAndAccents() {
        assertEquals("modalita notte", SettingsSearch.fold("MODALITÀ Notte"))
        assertEquals("cafe", SettingsSearch.fold("Café"))
        assertEquals("ubicacion", SettingsSearch.fold("Ubicación"))
    }

    @Test
    fun matchesWithoutCaseOrAccents() {
        assertEquals(listOf("battery"), keys("BATTERIA"))
        assertEquals(listOf("theme"), keys("modalita"))
        assertEquals(listOf("theme"), keys("MODALITÀ"))
    }

    @Test
    fun matchesTheHelpTextAndShowsAnExcerpt() {
        val hit = SettingsSearch.search(rows, "raggio").single()
        assertEquals("hairpin", hit.row.key)
        assertTrue(hit.titleMarks.isEmpty())
        val snippet = assertNotNull(hit.snippet)
        assertTrue("raggio" in snippet)
        val mark = hit.snippetMarks.single()
        assertEquals("raggio", snippet.substring(mark.start, mark.end))
    }

    @Test
    fun matchesSynonyms() {
        val hit = SettingsSearch.search(rows, "dark").single()
        assertEquals("theme", hit.row.key)
        assertNull(hit.snippet)
    }

    @Test
    fun titleMatchesComeFirst() {
        val list = listOf(
            row("help", "Other", "Mentions the battery here"),
            row("synonym", "Another", null, "battery"),
            row("title", "Battery saver"),
        )
        assertEquals(listOf("title", "synonym", "help"), SettingsSearch.search(list, "battery").map { it.row.key })
    }

    @Test
    fun everyWordMustMatch() {
        assertEquals(listOf("battery"), keys("batteria schermo"))
        assertTrue(keys("batteria zzz").isEmpty())
        assertTrue(keys("   ").isEmpty())
    }

    @Test
    fun highlightsTheMatchInTheTitle() {
        val hit = SettingsSearch.search(rows, "tornanti").single()
        val mark = hit.titleMarks.single()
        assertEquals("tornanti", hit.row.title.substring(mark.start, mark.end))
    }

    @Test
    fun everySettingsRowIsInTheIndex() {
        val entries = SettingEntries.all
        assertEquals(entries.size, entries.map { it.key }.toSet().size, "keys are unique")
        // Stand-in texts: the resource name for the title, so each row is told apart.
        val index = entries.map { e ->
            SettingsSearch.rowOf(e, title = e.title.key, group = e.section.name, help = e.help?.key, synonyms = e.synonyms?.key)
        }
        for (e in entries) {
            assertTrue(e.title.key.isNotBlank())
            val found = SettingsSearch.search(index, e.title.key).map { it.row.key }
            assertTrue(e.key in found, "${e.key} is found by its title")
        }
        for (section in SettingsSection.entries) {
            assertTrue(entries.any { it.section == section }, "$section has rows")
        }
    }

    private fun section(key: String) = SettingEntries.all.single { it.key == key }.section

    private fun advanced(key: String) = SettingEntries.all.single { it.key == key }.advanced

    @Test
    fun everyPageHasRowsAndOnlySomeHaveAnAdvancedGroup() {
        val entries = SettingEntries.all
        for (section in SettingsSection.entries) {
            assertTrue(entries.any { it.section == section && !it.advanced } || section == SettingsSection.ABOUT, "$section has plain rows")
        }
        val withAdvanced = SettingsSection.entries.filter { s -> entries.any { it.section == s && it.advanced } }.toSet()
        assertEquals(
            setOf(
                SettingsSection.RIDING, SettingsSection.PLANNING, SettingsSection.MAPS,
                SettingsSection.RIDES, SettingsSection.GROUPS, SettingsSection.ABOUT,
            ),
            withAdvanced,
        )
    }

    @Test
    fun rowsAreOnThePagesOfTheCanvas() {
        // Riding
        for (k in listOf("emergency", "break_reminder", "auto_recenter", "hairpin", "voice", "now_playing", "now_playing_reset", "voice_headset", "voice_offline_model")) assertEquals(SettingsSection.RIDING, section(k), k)
        for (k in listOf("road_report_data", "ride_layouts", "pip")) assertTrue(advanced(k), k)
        // Planning
        for (k in listOf("suggest_days", "day_by_day", "suggest_fuel_stops", "cheap_fuel", "prices", "toll", "weather")) { assertEquals(SettingsSection.PLANNING, section(k), k); assertFalse(advanced(k), k) }
        for (k in listOf("place_search", "place_details", "external_links", "shorter_variant", "show_all_stations", "route_diff", "old_route")) { assertEquals(SettingsSection.PLANNING, section(k), k); assertTrue(advanced(k), k) }
        // Maps and data: the whole ZTL group, with the warning distance
        for (k in listOf("ztl_map", "ztl_planning", "ztl_avoid", "ztl", "ztl_lez", "ztl_trust", "photo_spots", "map_data")) { assertEquals(SettingsSection.MAPS, section(k), k); assertFalse(advanced(k), k) }
        for (k in listOf("background_data", "photo_hint", "offline_notice", "ask_location")) { assertEquals(SettingsSection.MAPS, section(k), k); assertTrue(advanced(k), k) }
        // Rides and bike
        for (k in listOf("auto_ride", "odometer_km", "track_mode", "track_sessions", "lean", "trends", "report", "maintenance_notices", "bike_history", "rides_filters")) { assertEquals(SettingsSection.RIDES, section(k), k); assertFalse(advanced(k), k) }
        assertEquals(SettingsSection.RIDES, section("raw_ride"))
        assertTrue(advanced("raw_ride"))
        // Groups and sharing
        for (k in listOf("room_share", "groups", "member_details", "nostr")) { assertEquals(SettingsSection.GROUPS, section(k), k); assertFalse(advanced(k), k) }
        for (k in listOf("group_link", "group_link_ask")) { assertEquals(SettingsSection.GROUPS, section(k), k); assertTrue(advanced(k), k) }
        // Privacy and backup
        for (k in listOf("share_nickname", "widget_summary", "launcher_shortcuts", "privacy", "delete_all")) { assertEquals(SettingsSection.PRIVACY, section(k), k); assertFalse(advanced(k), k) }
        // About and updates: the crash report switches are under Advanced
        assertEquals(SettingsSection.ABOUT, section("crash_reports"))
        assertTrue(advanced("crash_reports"))
    }

    @Test
    fun scrollTargetsAreRowsOfTheSamePage() {
        val byKey = SettingEntries.all.associateBy { it.key }
        for (e in SettingEntries.all) {
            val target = e.scrollTo ?: continue
            val row = byKey[target]
            assertTrue(row != null, "${e.key} scrolls to $target, which is no setting")
            assertEquals(e.section, row.section, "${e.key} scrolls to a row of its own page")
        }
    }

    @Test
    fun theSearchResultNamesTheAdvancedGroup() {
        assertEquals("Planning", SettingsSearch.groupLabel("Planning", false, "Advanced"))
        assertEquals("Planning › Advanced", SettingsSearch.groupLabel("Planning", true, "Advanced"))
    }
}
