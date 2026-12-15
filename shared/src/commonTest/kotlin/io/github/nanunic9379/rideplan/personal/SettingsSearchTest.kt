package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.ride.SettingsSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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
}
