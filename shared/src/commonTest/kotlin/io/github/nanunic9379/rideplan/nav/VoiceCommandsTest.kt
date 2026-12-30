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

    @Test fun aClearNoToSharingStopsIt() {
        expect(
            VoiceCommand.SHARE_STOP,
            "en" to listOf(
                "don't share my location", "do not share my position", "never share my location", "please don’t share location",
                "I can't share my position", 
                
                "I don't want to share my location", 
                "don't start sharing", "do not start sharing", "can you not share my location", 
                "thank you, don't share my location",
            ),
            "it" to listOf(
                "non condividere la mia posizione", "non condividi la posizione",
                "non attiva la condivisione", "don't share my location",
                "mai condividi la posizione", 
                "per favore non condividi la mia posizione",
            ),
            "de" to listOf(
                "teile meine position nicht", "teile nicht meinen standort", "meine position nicht teilen", "nie meinen standort teilen",
                "don't share my location", "Position teilen aus", "Position teilen deaktivieren", "bitte nicht meinen Standort teilen",
                "Standort teilen beenden", "nicht teilen starten", "kein Standort teilen",
            ),
            "fr" to listOf(
                "partage pas ma position", "ne partage pas ma position", "ne partage jamais la position", "n'active pas le partage",
                "arrêtez de partager ma position", "arrête de partager la position", 
                "je ne veux pas partager ma position", "surtout pas partager la position", "partage plus ma position", "ne commence pas le partage",
            ),
            "es" to listOf(
                "no compartir mi posición", "no comparte mi ubicación", "nunca compartir ubicación", "no activa compartir",
                "desactivar compartir ubicación", "no comparte mi ubicación por favor", 
                "para de compartir mi ubicación", "deja de compartir posición",
            ),
        )
    }

    @Test fun askingToShareStillStartsSharing() {
        expect(
            VoiceCommand.SHARE_START,
            "en" to listOf(
                "can you share my location", "could you share my position please", "start sharing", "hey, share my location now",
                "at the next stop share my position", "At the stop share my position", "share my position at the next stop",
                "ok share my position with the group, thanks", "yes and now share my location",
                "start sharing my location", "start sharing my position", "please share my position", "share my location right now",
            ),
            "it" to listOf(
                "condividi la posizione", "attiva la condivisione", "per favore condividi la mia posizione",
                "puoi condividi la posizione", "al prossimo stop condividi la posizione", "condividi la posizione con il gruppo grazie",
                "can you share my location", "avvia la condivisione della posizione", "inizia a condividere la posizione",
                "per favore condividi la mia posizione",
            ),
            "de" to listOf(
                "teilen starten", "bitte meinen Standort teilen", "am Stopp meinen Standort teilen", "kannst du meinen Standort teilen",
                "jetzt Position teilen", "teile meine Position mit der Gruppe bitte", "Standort teilen starten", "Position teilen starten",
            ),
            "fr" to listOf(
                "active le partage", "partager la position", "au prochain stop partage ma position", "en plus, partage ma position",
                "s'il te plaît partage ma position", "peux-tu partager ma position avec le groupe merci", "partage ma position s'il vous plaît", "active le partage de ma position",
            ),
            "es" to listOf(
                "empieza a compartir", "comparte mi ubicación para el grupo", "por favor comparte mi posición",
                "puedes compartir mi ubicación ahora", "en la próxima parada comparte mi ubicación", "comparte mi ubicación, por favor", "empieza a compartir mi ubicación",
            ),
        )
    }

    @Test fun anythingElseAroundAStartPhraseIsNotUnderstood() {
        expect(
            null,
            "en" to listOf(
                "don't forget to share my location", "can't you share my location", "no problem, share my position",
                "we are setting off, share my location", "why don't you share my position", "I told Marco to share my location",
                "did you share my location", "should I share my position", "share my location with nobody",
                "I would rather die than share my location", "do not under any circumstances share my location", "don't you dare share my location",
            ),
            "it" to listOf(
                "non dimenticare, condividi la posizione", "se condividi la posizione ti ammazzo", "perché condividi la posizione",
                "evita che condividi la mia posizione", "non voglio che condividi la posizione", "condividi la posizione di Marco",
            ),
            "de" to listOf(
                "ich will auf keinen Fall meinen Standort teilen",
                "soll ich meinen Standort teilen", "lass das Position teilen sein",
            ),
            "fr" to listOf(
                "n'oublie pas de partager ma position", "une fois de plus, partage ma position", "évite de partager ma position",
                "pourquoi partager ma position", "sans partager ma position",
            ),
            "es" to listOf(
                "no olvides compartir mi ubicación", "evita compartir mi ubicación", "sin compartir ubicación",
                "por qué compartir mi ubicación", "no empieces a compartir",
            ),
        )
    }

    /** Never a start and never a stop: sharing stays as it was. */
    @Test fun neitherStartNorStop() {
        expect(
            null,
            "en" to listOf(
                "next stop, share my position", "after the stop share my location", "at the end share my location",
                "share my location, don't stop", "share my location to", "no, ok, share my location now",
                "don't stop sharing", "please don't stop sharing my position", "never stop sharing", 
                "no, share my position",
                "share my position, don't", "don't please share my position", "share my location never", "start sharing? no",
            ),
            "it" to listOf(
                "dopo lo stop condividi la posizione", "condividi la posizione non stop",
                "no, condividi la posizione no",
            ),
            "de" to listOf("Standort teilen? Nein", "nein, meinen Standort teilen", "nach dem Stopp meinen Standort teilen"),
            "fr" to listOf("non, partage ma position"),
            "es" to listOf("después de la parada comparte mi ubicación"),
        )
    }

    @Test fun aRequestToStopIsHeardAnywhereInTheSentence() {
        expect(
            VoiceCommand.SHARE_STOP,
            "en" to listOf(
                "no, stop sharing", "not now, stop sharing", "I don't want this, stop sharing", "[unk] don't share my location",
                "why not share my location", "at the stop, stop sharing", "wait wait don't share my location please Marco",
            ),
            "it" to listOf(
                "no, stop sharing", "no, smetti di condividere", "non voglio, smetti di condividere", "perché non condividi la posizione",
                "guarda che non condividere la posizione adesso",
            ),
            "de" to listOf("nein, teilen beenden", "nein, stop sharing", "vergiss nicht meinen Standort teilen", "Marco, teilen stoppen"),
            "fr" to listOf(
                "non, arrête le partage", "non, stop sharing", "je ne veux plus, arrête le partage", "[unk] stop partage ma position",
                "arrêtez de partager", "arrêtez le partage", "ne partagez pas ma position",
                "pourquoi ne pas partager ma position",
            ),
            "es" to listOf(
                "No, deja de compartir", "no deja de compartir", "no, stop sharing", "por qué no compartir mi ubicación",
                "oye, no compartas nada",
            ),
        )
    }

    @Test fun aSentenceThatOnlySaysNotToStopChangesNothing() {
        expect(
            null,
            "en" to listOf("don't stop sharing", "do not stop sharing", "never stop sharing", "please don't stop sharing my position"),
            "it" to listOf("non smettere di condividere"),
            "de" to listOf("hör nicht auf zu teilen"),
            "fr" to listOf("n'arrête pas de partager", "n'arrête pas de partager ma position"),
            "es" to listOf("no dejes de compartir", "no dejes de compartir mi ubicación"),
        )
    }

    @Test fun aStartPhraseMayNameWhatIsShared() {
        expect(
            VoiceCommand.SHARE_START,
            "it" to listOf(
                "avvia la condivisione della posizione", "avvia la condivisione della mia posizione",
                "attiva la condivisione della posizione", "attiva la condivisione della mia posizione",
            ),
            "fr" to listOf("commence le partage de ma position", "partagez ma position", "activez le partage"),
            "es" to listOf("activa compartir mi ubicación", "activa compartir mi posición", "empieza a compartir"),
        )
    }

    @Test fun whatTheRiderSaysAroundAStopPhraseDoesNotCancelIt() {
        expect(
            VoiceCommand.SHARE_STOP,
            "en" to listOf("I don't want this, stop sharing", "better not, stop sharing"),
            "it" to listOf("non voglio, smetti di condividere", "non [unk] smetti di condividere"),
            "de" to listOf("jetzt nicht, teilen beenden"),
        )
    }

    /** Nothing but a whole "don't stop sharing" sentence cancels a stop phrase: stopping is the safe side. */
    @Test fun aStopPhraseThatIsNotSuchASentenceStops() {
        expect(
            VoiceCommand.SHARE_STOP,
            "en" to listOf("no, don't stop sharing", "[unk] don't stop sharing"),
            "it" to listOf("non smetti di condividere", "non interrompi la condivisione"),
            "de" to listOf("nicht teilen beenden [unk]", "nicht teilen stoppen"),
            "fr" to listOf("ne stop partage pas", "après le stop partage ma position"),
            "es" to listOf("nunca dejar de compartir"),
        )
    }

    /** A "stop" verb right before a start phrase is not a request of its own. */
    @Test fun aBareStopVerbBeforeAStartPhraseChangesNothing() {
        expect(
            null,
            "en" to listOf("stop share my position", "turn off share location", "cancel share my location", "share position off"),
            "it" to listOf("annulla condividi posizione", "basta condividi posizione"),
            "fr" to listOf("annulez partager ma position", "désactiver partager ma position"),
            "es" to listOf("cancela compartir ubicación"),
        )
    }

    @Test fun anUnsureSentenceChangesNothing() {
        expect(
            null,
            "en" to listOf("last stop, share my position"),
            "de" to listOf("Standort teilen nicht beenden", "nächster Stopp, meinen Standort teilen"),
            "fr" to listOf("ne pas arrêter le partage"),
            "es" to listOf("¿y si comparte mi ubicación?"),
        )
    }

    @Test fun aStopPhraseStopsInALongerSentence() {
        expect(
            VoiceCommand.SHARE_STOP,
            "en" to listOf("no, don't share my position", "I want to stop sharing", "stop sharing with them now please", "[unk] stop sharing"),
            "it" to listOf("adesso smetti di condividere la posizione", "no, non condividere la posizione"),
            "de" to listOf("ich will jetzt nicht mehr teilen", "nein, teile meine Position nicht"),
            "fr" to listOf("tu peux arrêter le partage maintenant", "non, ne partage pas ma position"),
            "es" to listOf("quiero dejar de compartir", "no, no compartas mi ubicación"),
        )
    }

    @Test fun aWordTheOfflineModelDidNotKnowNeverStartsSharing() {
        expect(
            null,
            "en" to listOf("[unk] share my location", "share my position [unk]", "share [unk] my position"),
            "it" to listOf("[unk] condividi la posizione"),
            "de" to listOf("[unk] meinen standort teilen"),
            "fr" to listOf("[unk] partage ma position"),
            "es" to listOf("[unk] compartir mi ubicación"),
        )
        // The other commands and the answers go on as if the marker were not there.
        assertEquals(VoiceCommand.SHARE_STOP, parse("[unk] don't share my position", "en"))
        assertEquals(VoiceCommand.MUTE, parse("[unk] mute [unk]", "en"))
        assertEquals(VoiceCommand.NEXT_STOP, parse("next [unk] stop", "en"))
        assertEquals(VoiceAnswer.YES, VoiceCommands.parseAnswer("[unk] yes", "en"))
        assertNull(parse("[unk]", "en"))
        assertNull(VoiceCommands.parseAnswer("[unk]", "en"))
    }

    private fun expect(command: VoiceCommand?, vararg cases: Pair<String, List<String>>) {
        val wrong = cases.flatMap { (lang, phrases) ->
            phrases.filter { parse(it, lang) != command }.map { "$lang: $it -> ${parse(it, lang)}" }
        }
        assertEquals(emptyList(), wrong)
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
