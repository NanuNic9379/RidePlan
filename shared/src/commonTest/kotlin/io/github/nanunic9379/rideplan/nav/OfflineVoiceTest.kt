package io.github.nanunic9379.rideplan.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OfflineVoiceTest {
    private val italian = VoiceModels.forLanguage("it")

    @Test fun oneModelPerAppLanguage() {
        assertEquals(VoiceCommands.languages.toSet(), VoiceModels.all.map { it.language }.toSet())
        VoiceModels.all.forEach { m ->
            assertTrue(m.url.startsWith("https://alphacephei.com/vosk/models/vosk-model-small-"), m.url)
            assertTrue(m.url.endsWith(".zip"))
            assertEquals(64, m.sha256.length)
            assertTrue(m.sha256.all { it in '0'..'9' || it in 'a'..'f' })
            assertTrue(m.bytes in 30_000_000L..60_000_000L)
        }
    }

    @Test fun modelForLanguage() {
        assertEquals("vosk-model-small-it-0.22", VoiceModels.forLanguage("it").name)
        assertEquals("it", VoiceModels.forLanguage("it-IT").language)
        assertEquals("de", VoiceModels.forLanguage("de_AT").language)
        // A language the app does not have: the English commands, so the English model.
        assertEquals("en", VoiceModels.forLanguage("pt").language)
    }

    @Test fun checksum() {
        assertTrue(VoiceModels.checksumMatches(italian, italian.sha256))
        assertTrue(VoiceModels.checksumMatches(italian, italian.sha256.uppercase()))
        val last = italian.sha256.last()
        assertFalse(VoiceModels.checksumMatches(italian, italian.sha256.dropLast(1) + (if (last == '0') '1' else '0')))
        assertFalse(VoiceModels.checksumMatches(italian, ""))
        assertFalse(VoiceModels.checksumMatches(italian, italian.sha256 + "00"))
        assertFalse(VoiceModels.checksumMatches(italian, VoiceModels.forLanguage("fr").sha256))
    }

    @Test fun zipEntriesStayInTheModelFolder() {
        val n = italian.name
        assertEquals("am/final.mdl", VoiceModels.entryPath(italian, "$n/am/final.mdl"))
        assertEquals("graph", VoiceModels.entryPath(italian, "$n/graph/"))
        assertEquals("conf/model.conf", VoiceModels.entryPath(italian, "$n\\conf\\model.conf"))
        assertNull(VoiceModels.entryPath(italian, "$n/"))
        assertNull(VoiceModels.entryPath(italian, "$n/../../shared_prefs/x.xml"))
        assertNull(VoiceModels.entryPath(italian, "$n/am/../../x"))
        assertNull(VoiceModels.entryPath(italian, "$n/./am"))
        assertNull(VoiceModels.entryPath(italian, "$n//am"))
        assertNull(VoiceModels.entryPath(italian, "/etc/passwd"))
        assertNull(VoiceModels.entryPath(italian, "other/am/final.mdl"))
        assertNull(VoiceModels.entryPath(italian, "am/final.mdl"))
    }

    @Test fun resume() {
        assertEquals(0L, VoiceModels.resumeFrom(italian, 0))
        assertEquals(1234L, VoiceModels.resumeFrom(italian, 1234))
        assertEquals(0L, VoiceModels.resumeFrom(italian, -1))
        // Complete or too big: the part is not trusted, the download starts over.
        assertEquals(0L, VoiceModels.resumeFrom(italian, italian.bytes))
        assertEquals(0L, VoiceModels.resumeFrom(italian, italian.bytes + 10))
    }

    @Test fun fallbackOrder() {
        assertEquals(VoiceEngine.PHONE, VoiceModels.choose(phoneAvailable = true, modelInstalled = false, preferModel = false))
        assertEquals(VoiceEngine.PHONE, VoiceModels.choose(phoneAvailable = true, modelInstalled = false, preferModel = true))
        assertEquals(VoiceEngine.PHONE, VoiceModels.choose(phoneAvailable = true, modelInstalled = true, preferModel = false))
        assertEquals(VoiceEngine.OFFLINE_MODEL, VoiceModels.choose(phoneAvailable = true, modelInstalled = true, preferModel = true))
        assertEquals(VoiceEngine.OFFLINE_MODEL, VoiceModels.choose(phoneAvailable = false, modelInstalled = true, preferModel = false))
        assertEquals(VoiceEngine.NONE, VoiceModels.choose(phoneAvailable = false, modelInstalled = false, preferModel = true))
    }

    @Test fun grammarEndsWithUnknown() {
        VoiceCommands.languages.forEach { lang ->
            val grammar = VoiceCommands.grammar(lang)
            assertEquals(VoiceCommands.UNKNOWN, grammar.last(), lang)
            assertEquals(grammar.size, grammar.toSet().size, lang)
            assertTrue(grammar.dropLast(1).none { it.isBlank() || it != it.lowercase() }, lang)
        }
    }

    @Test fun everyGrammarPhraseIsUnderstood() {
        VoiceCommands.languages.forEach { lang ->
            // The words around a share phrase are not commands of their own.
            val fillers = VoiceCommands.fillers(lang).map(VoiceCommands::grammarForm).toSet()
            val grammar = VoiceCommands.grammar(lang).dropLast(1)
            grammar.filterNot { it in fillers }.forEach { phrase ->
                val understood = VoiceCommands.parse(phrase, lang) != null || VoiceCommands.parseAnswer(phrase, lang) != null
                assertTrue(understood, "$lang: \"$phrase\"")
            }
            // Every command and both answers can still be said to the offline model.
            val commands = grammar.mapNotNull { VoiceCommands.parse(it, lang) }.toSet()
            assertEquals(VoiceCommand.entries.toSet(), commands, lang)
            val answers = grammar.mapNotNull { VoiceCommands.parseAnswer(it, lang) }.toSet()
            assertEquals(VoiceAnswer.entries.toSet(), answers, lang)
        }
    }

    @Test fun theWordsAroundSharingAreHeardButDoNothingAlone() {
        VoiceCommands.languages.forEach { lang ->
            val grammar = VoiceCommands.grammar(lang)
            val answers = VoiceCommands.grammar(lang).filter { VoiceCommands.parseAnswer(it, lang) != null }.toSet()
            val fillers = VoiceCommands.fillers(lang).map(VoiceCommands::grammarForm)
            fillers.forEach { filler ->
                // "At the next stop" alone still asks for the next stop, as it did before.
                val command = VoiceCommands.parse(filler, lang)
                assertTrue(command == null || command == VoiceCommand.NEXT_STOP, "$lang: \"$filler\" -> $command")
                assertTrue(filler in answers || VoiceCommands.parseAnswer(filler, lang) == null, "$lang: \"$filler\"")
            }
            assertTrue(fillers.first() in grammar, lang)
        }
        assertTrue("please" in VoiceCommands.grammar("en"))
        assertTrue("don't" in VoiceCommands.grammar("en"))
        assertTrue("s'il te plaît" in VoiceCommands.grammar("fr"))
    }

    @Test fun grammarPerLanguage() {
        val en = VoiceCommands.grammar("en")
        assertTrue("next stop" in en)
        assertFalse("unmute" in en) // not in the small English model
        val fr = VoiceCommands.grammar("fr")
        assertTrue(fr.any { "l'arrêt" in it })
        assertTrue("tais-toi" in fr)
        val italianGrammar = VoiceCommands.grammar("it")
        assertTrue(italianGrammar.any { "dov'è" in it })
        val de = VoiceCommands.grammar("de")
        assertTrue(de.none { it.startsWith("überspringe") || it == "stummschaltung aus" })
        // A language without commands of its own: the English grammar.
        assertEquals(en, VoiceCommands.grammar("pt-BR"))
    }

    @Test fun grammarJson() {
        val json = VoiceCommands.grammarJson("fr")
        assertTrue(json.startsWith("[\"") && json.endsWith("\"[unk]\"]"), json)
        assertFalse('\\' in json)
        assertEquals(VoiceCommands.grammar("fr").size, json.split("\",\"").size)
    }

    @Test fun grammarForm() {
        assertEquals("où est l'arrêt", VoiceCommands.grammarForm("Où est  l'arrêt ?"))
        assertEquals("tais-toi", VoiceCommands.grammarForm("Tais-toi!"))
    }
}
