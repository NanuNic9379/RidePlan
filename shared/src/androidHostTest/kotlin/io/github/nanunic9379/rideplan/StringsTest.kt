package io.github.nanunic9379.rideplan

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.w3c.dom.Element

/**
 * Checks the translations (#33): every language has all the keys of English (the base language),
 * no extra keys, and the same placeholders (%1$s, %1$d) as the English text.
 */
class StringsTest {
    private val dir = File("src/commonMain/composeResources")
    private val placeholder = Regex("""%\d+\$[sd]""")

    private fun load(folder: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(folder, "strings.xml"))
        val out = linkedMapOf<String, String>()
        val strings = doc.getElementsByTagName("string")
        for (i in 0 until strings.length) {
            val e = strings.item(i) as Element
            out[e.getAttribute("name")] = e.textContent
        }
        val plurals = doc.getElementsByTagName("plurals")
        for (i in 0 until plurals.length) {
            val e = plurals.item(i) as Element
            val other = e.getElementsByTagName("item").let { items ->
                (0 until items.length).map { items.item(it) as Element }.first { it.getAttribute("quantity") == "other" }
            }
            out["plurals:" + e.getAttribute("name")] = other.textContent
        }
        return out
    }

    /** Every card of the guided tour (#295) has a title and a text in every language. */
    @Test
    fun tourStepsTranslated() {
        val folders = dir.listFiles { f -> f.isDirectory && f.name.startsWith("values") }!!
        assertEquals(5, folders.size)
        for (folder in folders) {
            val tr = load(folder)
            for (step in io.github.nanunic9379.rideplan.personal.TourStep.entries) {
                for (part in listOf("title", "text")) {
                    val key = "tour_${step.key}_$part"
                    assertTrue(!tr[key].isNullOrBlank(), "Missing $key in ${folder.name}")
                }
            }
            for (key in listOf(
                "tour_reopen_hint", "tour_progress", "tour_next", "tour_back", "tour_skip", "tour_done", "tour_open",
                "tour_show_more", "tour_chapter_pick", "tour_chapter_basics", "tour_chapter_more",
                "tour_functions_row", "tour_functions_expanded", "tour_functions_collapsed",
            )) {
                assertTrue(!tr[key].isNullOrBlank(), "Missing $key in ${folder.name}")
            }
            // The function list of each step (#885): every string exists, is "Function|Where" and none is left over.
            val expected = mutableSetOf<String>()
            for (step in io.github.nanunic9379.rideplan.personal.TourStep.entries) {
                val count = io.github.nanunic9379.rideplan.personal.TourFunctions.of(step).size
                for (n in 1..count) {
                    val key = "tour_fn_${step.key}_$n"
                    expected += key
                    val text = tr[key]
                    assertTrue(!text.isNullOrBlank(), "Missing $key in ${folder.name}")
                    assertEquals(1, text.count { it == '|' }, "$key in ${folder.name} must be \"Function|Where\": $text")
                    assertTrue(text.substringBefore('|').isNotBlank() && text.substringAfter('|').isNotBlank(), "$key in ${folder.name} has an empty side")
                }
            }
            val leftover = tr.keys.filter { it.startsWith("tour_fn_") } - expected
            assertTrue(leftover.isEmpty(), "Unused function strings in ${folder.name}: $leftover")
            // Only the steps of the tour: no strings left from removed steps.
            val steps = io.github.nanunic9379.rideplan.personal.TourStep.entries.map { it.key }.toSet()
            val stale = tr.keys.filter { it.matches(Regex("tour_.+_(title|text)")) && it.removePrefix("tour_").substringBeforeLast('_') !in steps + "offer" }
            assertTrue(stale.isEmpty(), "Unused tour strings in ${folder.name}: $stale")
        }
    }

    /** Every highlight of What's New is written in every language. */
    @Test
    fun whatsNewHighlightsTranslated() {
        val folders = dir.listFiles { f -> f.isDirectory && f.name.startsWith("values") }!!
        for (folder in folders) {
            val tr = load(folder)
            for (release in io.github.nanunic9379.rideplan.personal.WhatsNewHighlights.releases) {
                for (item in release.items) {
                    assertTrue(!tr[item.text.key].isNullOrBlank(), "Missing ${item.text.key} in ${folder.name}")
                }
            }
            for (key in listOf("whats_new_all_changes", "whats_new_take_tour")) {
                assertTrue(!tr[key].isNullOrBlank(), "Missing $key in ${folder.name}")
            }
        }
    }

    @Test
    fun everyLanguageComplete() {
        val base = load(File(dir, "values"))
        val languages = dir.listFiles { f -> f.isDirectory && f.name.startsWith("values-") }!!.sortedBy { it.name }
        assertTrue(languages.isNotEmpty())
        for (lang in languages) {
            val tr = load(lang)
            assertEquals(base.keys, tr.keys, "Different keys in ${lang.name}")
            for ((key, text) in base) {
                assertEquals(
                    placeholder.findAll(text).map { it.value }.toSet(),
                    placeholder.findAll(tr.getValue(key)).map { it.value }.toSet(),
                    "Different placeholders in ${lang.name}/$key",
                )
                assertTrue(tr.getValue(key).isNotBlank(), "Empty text in ${lang.name}/$key")
            }
        }
    }

    /**
     * Compose resources (1.12) turn only \n, \t, \uXXXX and \\ into characters: any other backslash
     * stays on screen. So apostrophes and quotes are written plainly ("l'app", not "l\'app") and
     * no other escape may appear. Android's own res/values rules (AAPT) do not apply here.
     */
    @Test
    fun onlyEscapesComposeUnderstands() {
        val known = Regex("""\\(?:u[0-9a-fA-F]{4}|n|t|\\)""")
        val folders = dir.listFiles { f -> f.isDirectory && f.name.startsWith("values") }!!.sortedBy { it.name }
        for (folder in folders) {
            for ((key, text) in load(folder)) {
                assertTrue('\\' !in known.replace(text, ""), "Backslash shown as is in ${folder.name}/$key: $text")
            }
        }
    }

    /** The languages offered by Android 13+ in the app settings must be the translated ones. */
    @Test
    fun androidLanguagesAligned() {
        val translated = dir.listFiles { f -> f.isDirectory && f.name.startsWith("values-") }!!
            .map { it.name.removePrefix("values-") }.toSet() + "en"
        val config = File("../androidApp/src/main/res/xml/locales_config.xml").readText()
        val declared = Regex("""android:name="([^"]+)"""").findAll(config).map { it.groupValues[1] }.toSet()
        assertEquals(translated, declared)
    }
}
