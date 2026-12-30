package io.github.nanunic9379.rideplan.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VoiceCommandsTest {
    private fun parse(text: String, lang: String) = VoiceCommands.parse(text, lang)

    @Test fun english() {
        assertEquals(VoiceCommand.REPEAT, parse("Repeat that", "en"))
        assertEquals(VoiceCommand.NEXT_STOP, parse("what is the next stop", "en"))
        assertEquals(VoiceCommand.HOW_FAR, parse("How far is it?", "en"))
        assertEquals(VoiceCommand.SKIP_STOP, parse("skip the stop please", "en"))
        assertEquals(VoiceCommand.MUTE, parse("mute", "en"))
        assertEquals(VoiceCommand.UNMUTE, parse("Unmute", "en"))
        assertEquals(VoiceCommand.END_NAVIGATION, parse("end navigation", "en"))
    }

    @Test fun italian() {
        assertEquals(VoiceCommand.REPEAT, parse("ripeti", "it"))
        assertEquals(VoiceCommand.NEXT_STOP, parse("prossima tappa", "it"))
        assertEquals(VoiceCommand.HOW_FAR, parse("quanto manca?", "it"))
        assertEquals(VoiceCommand.SKIP_STOP, parse("salta la prossima tappa", "it"))
        assertEquals(VoiceCommand.MUTE, parse("silenzio", "it"))
        assertEquals(VoiceCommand.UNMUTE, parse("riattiva la voce", "it"))
        assertEquals(VoiceCommand.MUTE, parse("disattiva la voce", "it"))
        assertEquals(VoiceCommand.END_NAVIGATION, parse("termina la navigazione", "it"))
    }

    @Test fun german() {
        assertEquals(VoiceCommand.REPEAT, parse("wiederhole", "de"))
        assertEquals(VoiceCommand.NEXT_STOP, parse("Nächster Halt", "de"))
        assertEquals(VoiceCommand.HOW_FAR, parse("wie weit noch", "de"))
        assertEquals(VoiceCommand.SKIP_STOP, parse("Halt überspringen", "de"))
        assertEquals(VoiceCommand.MUTE, parse("Ton aus", "de"))
        assertEquals(VoiceCommand.UNMUTE, parse("Ton an", "de"))
        assertEquals(VoiceCommand.END_NAVIGATION, parse("Navigation beenden", "de"))
    }

    @Test fun french() {
        assertEquals(VoiceCommand.REPEAT, parse("répète", "fr"))
        assertEquals(VoiceCommand.NEXT_STOP, parse("Prochain arrêt", "fr"))
        assertEquals(VoiceCommand.HOW_FAR, parse("c'est encore loin ?", "fr"))
        assertEquals(VoiceCommand.SKIP_STOP, parse("saute l'arrêt", "fr"))
        assertEquals(VoiceCommand.MUTE, parse("coupe le son", "fr"))
        assertEquals(VoiceCommand.UNMUTE, parse("remets le son", "fr"))
        assertEquals(VoiceCommand.END_NAVIGATION, parse("termine la navigation", "fr"))
    }

    @Test fun spanish() {
        assertEquals(VoiceCommand.REPEAT, parse("repite", "es"))
        assertEquals(VoiceCommand.NEXT_STOP, parse("siguiente parada", "es"))
        assertEquals(VoiceCommand.HOW_FAR, parse("¿cuánto falta?", "es"))
        assertEquals(VoiceCommand.SKIP_STOP, parse("salta la siguiente parada", "es"))
        assertEquals(VoiceCommand.MUTE, parse("silencio", "es"))
        assertEquals(VoiceCommand.UNMUTE, parse("quita el silencio", "es"))
        assertEquals(VoiceCommand.END_NAVIGATION, parse("termina la navegación", "es"))
    }

    @Test fun sharingInEveryLanguageAndStopWinsOverStart() {
        val cases = mapOf(
            "en" to listOf("Share my position", "stop sharing my position", "Stop sharing"),
            "it" to listOf("condividi la mia posizione", "smetti di condividere la posizione", "Smetti di condividere"),
            "de" to listOf("Teile meinen Standort", "Standort teilen aus", "Teilen beenden"),
            "fr" to listOf("Partage ma position", "arrête de partager ma position", "Arrêter le partage"),
            "es" to listOf("Comparte mi posición", "deja de compartir mi posición", "Dejar de compartir"),
        )
        for ((lang, phrases) in cases) {
            assertEquals(VoiceCommand.SHARE_START, parse(phrases[0], lang), "$lang: ${phrases[0]}")
            assertEquals(VoiceCommand.SHARE_STOP, parse(phrases[1], lang), "$lang: ${phrases[1]}")
            assertEquals(VoiceCommand.SHARE_STOP, parse(phrases[2], lang), "$lang: the label of the button on the screen")
        }
        // The other commands are untouched by the new phrases.
        assertEquals(VoiceCommand.END_NAVIGATION, parse("stop navigation", "en"))
        assertEquals(VoiceCommand.UNMUTE, parse("riattiva la voce", "it"))
        assertEquals(VoiceCommand.END_NAVIGATION, parse("arrête la navigation", "fr"))
    }

    @Test fun aSentenceThatSaysNotToShareNeverStartsSharing() {
        val cases = mapOf(
            "en" to listOf(
                "don't share my location", "do not share my position", "never share my location", "please don’t share location",
                "I can't share my position", "no share position", "stop share my position", "turn off share location",
            ),
            "it" to listOf(
                "non condividere la mia posizione", "non condividi la posizione", "non avviare condivisione, non avvia la condivisione",
                "no, condividi la posizione no", "non attiva la condivisione", "don't share my location",
            ),
            "de" to listOf(
                "teile meine position nicht", "teile nicht meinen standort", "meine position nicht teilen", "nie meinen standort teilen",
                "don't share my location",
            ),
            "fr" to listOf("ne partage pas ma position", "partage pas ma position", "ne partage jamais la position", "n'active pas le partage"),
            "es" to listOf("no compartir mi posición", "no comparte mi ubicación", "nunca compartir ubicación", "no activa compartir"),
        )
        for ((lang, phrases) in cases) {
            for (phrase in phrases) assertEquals(VoiceCommand.SHARE_STOP, parse(phrase, lang), "$lang: $phrase")
        }
    }

    @Test fun askingToShareStillStartsSharing() {
        val cases = mapOf(
            "en" to listOf("can you share my location", "start sharing", "at the next stop share my position"),
            "it" to listOf("condividi la posizione", "attiva la condivisione"),
            "de" to listOf("teilen starten", "bitte meinen Standort teilen"),
            "fr" to listOf("active le partage", "partager la position"),
            "es" to listOf("empieza a compartir", "comparte mi ubicación para el grupo"),
        )
        for ((lang, phrases) in cases) {
            for (phrase in phrases) assertEquals(VoiceCommand.SHARE_START, parse(phrase, lang), "$lang: $phrase")
        }
    }

    @Test fun englishWorksInEveryLanguageAndRegionTagsAreAccepted() {
        assertEquals(VoiceCommand.MUTE, parse("mute", "de"))
        assertEquals(VoiceCommand.REPEAT, parse("ripeti", "it-IT"))
        assertEquals(VoiceCommand.REPEAT, parse("repeat", "xx"))
    }

    @Test fun unknownOrBlankIsNothing() {
        assertNull(parse("", "en"))
        assertNull(parse("play some music", "en"))
        assertNull(parse("muted", "en"))
        assertNull(parse("tell me a joke", "it"))
    }

    @Test fun nearestFuelInEveryLanguage() {
        assertEquals(VoiceCommand.NEAREST_FUEL, parse("Where is the nearest fuel?", "en"))
        assertEquals(VoiceCommand.NEAREST_FUEL, parse("nearest gas station", "en"))
        assertEquals(VoiceCommand.NEAREST_FUEL, parse("distributore più vicino", "it"))
        assertEquals(VoiceCommand.NEAREST_FUEL, parse("dove faccio benzina", "it"))
        assertEquals(VoiceCommand.NEAREST_FUEL, parse("Nächste Tankstelle", "de"))
        assertEquals(VoiceCommand.NEAREST_FUEL, parse("station-service la plus proche", "fr"))
        assertEquals(VoiceCommand.NEAREST_FUEL, parse("où faire le plein", "fr"))
        assertEquals(VoiceCommand.NEAREST_FUEL, parse("gasolinera más cercana", "es"))
        assertEquals(VoiceCommand.NEAREST_FUEL, parse("dónde repostar", "es"))
        // It does not steal the neighbours.
        assertEquals(VoiceCommand.NEXT_STOP, parse("next stop", "en"))
        assertEquals(VoiceCommand.NEXT_STOP, parse("prochain arrêt", "fr"))
    }

    @Test fun answers() {
        assertEquals(VoiceAnswer.YES, VoiceCommands.parseAnswer("yes", "en"))
        assertEquals(VoiceAnswer.NO, VoiceCommands.parseAnswer("no thanks", "en"))
        assertEquals(VoiceAnswer.YES, VoiceCommands.parseAnswer("Sì", "it"))
        assertEquals(VoiceAnswer.YES, VoiceCommands.parseAnswer("ja", "de"))
        assertEquals(VoiceAnswer.NO, VoiceCommands.parseAnswer("non", "fr"))
        assertEquals(VoiceAnswer.YES, VoiceCommands.parseAnswer("vale", "es"))
        assertNull(VoiceCommands.parseAnswer("maybe", "en"))
    }
}
