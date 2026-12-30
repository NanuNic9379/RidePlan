package io.github.nanunic9379.rideplan.nav

/** What the rider can ask by voice during navigation (#227): a small fixed grammar, no free dictation. */
enum class VoiceCommand {
    REPEAT, NEXT_STOP, HOW_FAR, NEAREST_FUEL, SKIP_STOP, MUTE, UNMUTE, END_NAVIGATION,
    /** Start sending the position to the ride group (#199); only on a ride with a group. */
    SHARE_START,
    /** Stop sending the position to the ride group. */
    SHARE_STOP,
}

/** The answer to "End navigation?" (#227). */
enum class VoiceAnswer { YES, NO }

/**
 * Turns the words the recognizer heard (the phone's own, or the offline Vosk model) into a [VoiceCommand] (#227). Pure text: the
 * phrases of the app language are tried first, then English. Accents, case and punctuation are
 * ignored and a phrase must match whole words, so "unmute" is never read as "mute".
 *
 * Sharing the position has its own rules: see [sharing].
 */
object VoiceCommands {
    /** The languages of the app. */
    val languages = listOf("en", "it", "de", "fr", "es")

    fun parse(heard: String, language: String): VoiceCommand? {
        val text = " ${words(heard)} "
        if (text.isBlank()) return null
        // [UNKNOWN] stays here: a word the offline model did not know may have been a "don't".
        val share = sharing(normalize(heard).split(" "), order(language))
        for (lang in order(language)) {
            val grammar = commands[lang] ?: continue
            // Order is the priority: "unmute" and "skip the stop" come before "mute" and "stop",
            // "stop sharing my position" before "share my position".
            for (command in PRIORITY) {
                if (command == VoiceCommand.SHARE_STOP || command == VoiceCommand.SHARE_START) {
                    when (share) {
                        Share.START -> return VoiceCommand.SHARE_START
                        Share.STOP -> return VoiceCommand.SHARE_STOP
                        // Not understood, so that sharing stays as it is.
                        Share.UNCLEAR -> return null
                        null -> {}
                    }
                } else if (grammar[command].orEmpty().any { text.contains(" $it ") }) {
                    return command
                }
            }
        }
        return null
    }

    /** Yes or no to a question the app asked by voice; null when it is neither. */
    fun parseAnswer(heard: String, language: String): VoiceAnswer? {
        val text = " ${words(heard)} "
        for (lang in order(language)) {
            val grammar = answers[lang] ?: continue
            for (answer in listOf(VoiceAnswer.NO, VoiceAnswer.YES)) {
                if (grammar[answer].orEmpty().any { text.contains(" $it ") }) return answer
            }
        }
        return null
    }

    private fun order(language: String): List<String> {
        val own = language.lowercase().substringBefore('-').substringBefore('_')
        return if (own == "en" || own !in languages) listOf("en") else listOf(own, "en")
    }

    /** [heard] [normalize]d and without the offline model's marker for unknown words. */
    private fun words(heard: String): String = normalize(heard.replace(UNKNOWN, " "))

    private enum class Share { START, STOP, UNCLEAR }

    /**
     * What a sentence asks about sharing the position, in the app language or in English; null when
     * it says nothing about it. The two answers are not equal: a position sent by mistake and a
     * sharing that goes on after "stop" both expose the rider.
     *
     * Stop is heard generously, anywhere in the sentence and with unknown words: a stop phrase, or
     * a "no" or a "stop" verb right before a start phrase, or a "no" in it or right after it. Only
     * a "no" that governs the stop ("don't stop sharing") cancels it.
     *
     * Start must be sure: no unknown word, and the whole sentence is a start phrase once the
     * harmless phrases ("please", "at the next stop") are off its two ends.
     *
     * Any other sentence with a share phrase is [Share.UNCLEAR]. [heard] are the normalized words,
     * unknown ones included.
     */
    private fun sharing(heard: List<String>, languages: List<String>): Share? {
        fun all(map: Map<String, List<String>>) = languages.flatMap { map[it].orEmpty() }.map { normalize(it).split(" ") }
        fun phrases(command: VoiceCommand) = languages.flatMap { commands[it]?.get(command).orEmpty() }.map { it.split(" ") }
        val known = heard.filter { it != UNKNOWN_WORD }
        val starts = phrases(VoiceCommand.SHARE_START)
        val stops = phrases(VoiceCommand.SHARE_STOP)
        // "Ne partage pas ma position": the "no" in the middle of a start phrase.
        val split = starts.flatMap { start -> all(INSIDE).flatMap { no -> (1 until start.size).map { start.take(it) + no + start.drop(it) } } }

        val road = all(BEFORE_A_PLACE).map { it.single() }.toSet()
        val governing = all(GOVERNING)
        // "The next stop", "am Stopp", "at the end": a place on the road, not a request.
        fun isPlace(at: Int) = known[at] in PLACE_WORDS && known.getOrNull(at - 1) in road
        fun isGoverned(at: Int) = governing.any { known.take(at).takeLast(it.size) == it }
        fun stopsAt(phrases: List<List<String>>, governable: Boolean) = phrases.any { phrase ->
            known.indicesOfPhrase(phrase).any { !isPlace(it) && !(governable && isGoverned(it)) }
        }

        val refused = all(NEGATIONS).flatMap { no -> starts.map { no + it } } + split +
            all(AFTER).flatMap { no -> starts.map { it + no } }
        val stopVerbs = all(STOP_VERBS).flatMap { verb -> starts.map { verb + it } }
        if (stopsAt(stops + stopVerbs, governable = true) || stopsAt(refused, governable = false)) return Share.STOP

        // The longest first: "right now" before "now".
        val harmless = all(HARMLESS).sortedByDescending { it.size }
        if (known.size == heard.size && trimmed(known, harmless) in starts) return Share.START
        return if ((starts + stops).any { known.indicesOfPhrase(it).isNotEmpty() }) Share.UNCLEAR else null
    }

    /** [said] without the [harmless] phrases at its start and at its end. */
    private fun trimmed(said: List<String>, harmless: List<List<String>>): List<String> {
        var out = said
        while (true) {
            val head = harmless.firstOrNull { out.take(it.size) == it }
            val tail = harmless.firstOrNull { out.takeLast(it.size) == it }
            out = when {
                head != null -> out.drop(head.size)
                tail != null -> out.dropLast(tail.size)
                else -> return out
            }
        }
    }

    private fun List<String>.indicesOfPhrase(phrase: List<String>): List<Int> =
        (0..size - phrase.size).filter { subList(it, it + phrase.size) == phrase }

    // The words around a share phrase, as written: the offline model hears them too (see [grammar]).

    /** Phrases at the start or end of a sentence that change nothing. Keep it short. */
    private val HARMLESS: Map<String, List<String>> = mapOf(
        "en" to listOf(
            "please", "can you", "could you", "would you", "now", "right now", "hey", "ok", "okay", "yes", "and", "thanks",
            "thank you", "with the group", "with my group", "to the group", "at the stop", "at the next stop",
        ),
        "it" to listOf(
            "per favore", "per piacere", "puoi", "potresti", "ora", "adesso", "ehi", "ok", "sì", "si", "e", "grazie",
            "con il gruppo", "col gruppo", "al gruppo", "alla prossima tappa", "alla prossima fermata", "al prossimo stop", "allo stop",
        ),
        "de" to listOf(
            "bitte", "kannst du", "könntest du", "jetzt", "hey", "ok", "ja", "und", "danke", "mit der gruppe", "an die gruppe",
            "am stopp", "am halt", "am nächsten stopp", "am nächsten halt", "beim nächsten stopp", "beim nächsten halt",
        ),
        "fr" to listOf(
            "s'il te plaît", "s'il vous plaît", "peux-tu", "tu peux", "pouvez-vous", "maintenant", "ok", "oui", "et", "merci",
            "en plus", "avec le groupe", "au groupe", "au stop", "au prochain stop", "à l'arrêt", "au prochain arrêt",
        ),
        "es" to listOf(
            "por favor", "puedes", "podrías", "ahora", "vale", "ok", "sí", "si", "y", "gracias", "con el grupo", "al grupo",
            "para el grupo", "en la parada", "en la próxima parada", "en la siguiente parada",
        ),
    )

    /** A "no" right before a start phrase. A "no" said on its own is not one: "no, share my position". */
    private val NEGATIONS: Map<String, List<String>> = mapOf(
        "en" to listOf(
            "not", "never", "don't", "dont", "do not", "can't", "cant", "cannot", "i can't", "won't", "wont",
            "shouldn't", "not to", "i don't want to", "i do not want to",
        ),
        "it" to listOf("non", "mai"),
        "de" to listOf("nicht", "nie", "niemals", "kein", "keine", "keinen"),
        "fr" to listOf("ne", "n", "pas", "jamais", "ne pas", "surtout pas", "je ne veux pas"),
        "es" to listOf("no", "nunca", "jamás", "ni"),
    )

    /** A "stop" right before a start phrase. */
    private val STOP_VERBS: Map<String, List<String>> = mapOf(
        "en" to listOf("stop", "stop to", "cancel", "disable", "deactivate", "turn off", "switch off"),
        "it" to listOf("stop", "smetti di", "annulla", "basta", "ferma", "interrompi", "disattiva"),
        "de" to listOf("stop", "stopp", "beende", "deaktiviere"),
        "fr" to listOf(
            "stop", "arrête", "arrête de", "arrêtez", "arrêtez de", "arrêter", "désactive", "désactivez", "désactiver",
            "annule", "annulez", "annuler",
        ),
        "es" to listOf("stop", "desactiva", "desactivar", "cancela", "cancelar", "detener", "deja de", "dejar de", "para de"),
    )

    /** A "no" in the middle of a start phrase. */
    private val INSIDE: Map<String, List<String>> = mapOf(
        "de" to listOf("nicht", "nie"),
        "fr" to listOf("pas", "plus", "jamais"),
    )

    /**
     * A "no" right before a stop that turns it around: "don't stop sharing". Not a "no" said on its
     * own, so not the Spanish "no" either: "no, deja de compartir" must stop.
     */
    private val GOVERNING: Map<String, List<String>> = mapOf(
        "en" to listOf("not", "never", "don't", "dont", "can't", "cant", "cannot", "won't", "wont", "shouldn't"),
        "it" to listOf("non", "mai"),
        "de" to listOf("nicht", "nie", "niemals"),
        "fr" to listOf("ne", "n", "ne jamais"),
        "es" to listOf("nunca", "jamás"),
    )

    /** "Stop" (or "end") after one of these words is a place on the road. */
    private val PLACE_WORDS = setOf("stop", "stopp", "end")

    private val BEFORE_A_PLACE: Map<String, List<String>> = mapOf(
        "en" to listOf("the", "next", "this", "that", "a", "each", "every"),
        "it" to listOf("lo", "al", "allo", "prossimo", "questo", "quello", "uno", "dello"),
        "de" to listOf("dem", "am", "nächsten", "den", "der", "einem", "beim"),
        "fr" to listOf("le", "au", "prochain", "ce", "un", "du"),
        "es" to listOf("el", "un", "este", "ese", "siguiente", "próximo", "al"),
    )

    /** A "no" after a start phrase: "teile meine Position nicht". */
    private val AFTER: Map<String, List<String>> = mapOf(
        "en" to listOf("not", "off"),
        "de" to listOf("nicht", "aus", "stoppen", "beenden", "abbrechen", "deaktivieren", "deaktiviert"),
    )

    private val PRIORITY = listOf(
        VoiceCommand.UNMUTE, VoiceCommand.MUTE, VoiceCommand.END_NAVIGATION, VoiceCommand.SKIP_STOP,
        VoiceCommand.SHARE_STOP, VoiceCommand.SHARE_START,
        VoiceCommand.NEXT_STOP, VoiceCommand.HOW_FAR, VoiceCommand.NEAREST_FUEL, VoiceCommand.REPEAT,
    )

    private val ACCENTS = mapOf(
        'à' to 'a', 'á' to 'a', 'â' to 'a', 'ä' to 'a', 'ã' to 'a', 'è' to 'e', 'é' to 'e', 'ê' to 'e', 'ë' to 'e',
        'ì' to 'i', 'í' to 'i', 'î' to 'i', 'ï' to 'i', 'ò' to 'o', 'ó' to 'o', 'ô' to 'o', 'ö' to 'o', 'õ' to 'o',
        'ù' to 'u', 'ú' to 'u', 'û' to 'u', 'ü' to 'u', 'ç' to 'c', 'ñ' to 'n',
    )

    /** Lower case, no accents, punctuation as single spaces: "Où est l'arrêt ?" becomes "ou est l arret". */
    internal fun normalize(text: String): String {
        val out = StringBuilder()
        for (c in text.lowercase()) {
            when {
                c == 'ß' -> out.append("ss")
                c.isLetterOrDigit() -> out.append(ACCENTS[c] ?: c)
                else -> out.append(' ')
            }
        }
        return out.toString().trim().replace(Regex(" +"), " ")
    }

    /**
     * The phrases of one language as a recognizer with a fixed grammar (the offline Vosk model) wants
     * them: lower case, accents, apostrophes and hyphens kept ("l'arrêt", "tais-toi"), other
     * punctuation as spaces. Commands first, then yes and no, then the words around sharing
     * ([fillers], so that "please" or "don't" arrive with the sentence), then "[unk]" so that other words are
     * heard as unknown instead of being forced onto the nearest command. Phrases with a word the
     * model does not know are left out: the model would drop that word and hear another phrase.
     */
    fun grammar(language: String): List<String> {
        val lang = modelLanguage(language)
        val skip = NOT_IN_MODEL[lang].orEmpty()
        val all = phrases[lang].orEmpty().values.flatten() + yesNoPhrases[lang].orEmpty().values.flatten() + fillers(lang)
        return all.map(::grammarForm).filter { it.isNotEmpty() && it !in skip }.distinct() + UNKNOWN
    }

    /** The words around a share phrase in [language]: alone they are neither a command nor an answer of their own. */
    internal fun fillers(language: String): List<String> =
        listOf(HARMLESS, NEGATIONS, STOP_VERBS, INSIDE, AFTER).flatMap { it[language].orEmpty() }

    /** [grammar] as the JSON array Vosk takes: `["next stop", "mute", "[unk]"]`. */
    fun grammarJson(language: String): String =
        grammar(language).joinToString(",", "[", "]") { "\"$it\"" }

    /** The language of the commands for an app language: its own when the app has it, English otherwise. */
    fun modelLanguage(language: String): String = order(language).first()

    /** The word Vosk returns for speech outside the grammar. */
    const val UNKNOWN = "[unk]"

    /** [UNKNOWN] once [normalize]d. */
    private const val UNKNOWN_WORD = "unk"

    internal fun grammarForm(phrase: String): String {
        val out = StringBuilder()
        for (c in phrase.lowercase()) out.append(if (c.isLetterOrDigit() || c == '\'' || c == '-') c else ' ')
        return out.toString().trim().replace(Regex(" +"), " ")
    }

    /**
     * Phrases with a word missing from the small Vosk model of the language (checked against the
     * vocabulary of the pinned models in [VoiceModels]); the system recognizer still hears them.
     */
    private val NOT_IN_MODEL = mapOf(
        "en" to setOf("unmute"),
        "de" to setOf("überspringe den halt", "überspringe den stopp", "stummschaltung aus"),
    )

    /** Every verb with every object; an empty object leaves the verb alone. */
    private fun each(verbs: List<String>, objects: List<String>): List<String> =
        verbs.flatMap { verb -> objects.map { "$verb $it".trim() } }

    private fun grammar(vararg entries: Pair<VoiceCommand, List<String>>): Map<VoiceCommand, List<String>> = entries.toMap()

    private fun yesNo(yes: List<String>, no: List<String>): Map<VoiceAnswer, List<String>> =
        mapOf(VoiceAnswer.YES to yes, VoiceAnswer.NO to no)

    /** The phrases as written, per language. */
    private val phrases: Map<String, Map<VoiceCommand, List<String>>> = mapOf(
        "en" to grammar(
            VoiceCommand.REPEAT to listOf("repeat", "say again", "say that again", "repeat that"),
            VoiceCommand.NEXT_STOP to listOf("next stop", "where is the next stop"),
            VoiceCommand.HOW_FAR to listOf("how far", "how long", "how much longer", "time left", "arrival time", "eta", "when do i arrive"),
            VoiceCommand.NEAREST_FUEL to listOf("nearest fuel", "nearest gas", "nearest gas station", "nearest petrol", "nearest petrol station", "next fuel", "next gas station", "where can i refuel", "where can i get fuel"),
            VoiceCommand.SKIP_STOP to listOf("skip stop", "skip the stop", "skip next stop", "skip the next stop"),
            VoiceCommand.MUTE to listOf("mute", "be quiet", "silence", "voice off"),
            VoiceCommand.UNMUTE to listOf("unmute", "voice on", "sound on", "turn the voice on"),
            VoiceCommand.END_NAVIGATION to listOf("end navigation", "stop navigation", "exit navigation", "finish navigation", "end the navigation"),
            VoiceCommand.SHARE_START to listOf("share my position", "share position", "share my location", "share location", "start sharing", "share my position with the group", "start sharing my location", "start sharing my position"),
            VoiceCommand.SHARE_STOP to listOf("stop sharing", "stop sharing my position", "stop sharing position", "stop sharing my location", "don't share my position"),
        ),
        "it" to grammar(
            VoiceCommand.REPEAT to listOf("ripeti", "ripetere", "di nuovo", "ripeti istruzione"),
            VoiceCommand.NEXT_STOP to listOf("prossima tappa", "prossima fermata", "dov'è la prossima tappa"),
            VoiceCommand.HOW_FAR to listOf("quanto manca", "quanto dista", "quanto tempo", "a che ora arrivo", "orario di arrivo"),
            VoiceCommand.NEAREST_FUEL to listOf("distributore più vicino", "benzinaio più vicino", "prossimo distributore", "prossimo benzinaio", "distributore vicino", "dove faccio benzina", "dove posso fare benzina"),
            VoiceCommand.SKIP_STOP to listOf("salta tappa", "salta la tappa", "salta la prossima tappa", "salta prossima tappa", "salta fermata", "salta la fermata"),
            VoiceCommand.MUTE to listOf("silenzio", "muto", "muta", "zitto", "disattiva voce", "disattiva la voce"),
            VoiceCommand.UNMUTE to listOf("riattiva", "riattiva voce", "riattiva la voce", "attiva voce", "attiva la voce", "voce attiva"),
            VoiceCommand.END_NAVIGATION to listOf("termina navigazione", "termina la navigazione", "ferma navigazione", "ferma la navigazione", "fine navigazione", "chiudi navigazione"),
            VoiceCommand.SHARE_START to each(listOf("avvia", "attiva", "inizia"), listOf("condivisione", "la condivisione")) +
                each(listOf("avvia la condivisione", "attiva la condivisione"), listOf("della posizione", "della mia posizione")) +
                each(listOf("condividi", "inizia a condividere"), listOf("posizione", "la posizione", "la mia posizione")),
            VoiceCommand.SHARE_STOP to listOf("smetti di condividere", "ferma condivisione", "ferma la condivisione", "interrompi condivisione", "interrompi la condivisione", "disattiva condivisione", "disattiva la condivisione", "stop condivisione", "non condividere"),
        ),
        "de" to grammar(
            VoiceCommand.REPEAT to listOf("wiederhole", "wiederholen", "noch einmal", "nochmal"),
            VoiceCommand.NEXT_STOP to listOf("nächster halt", "nächster stopp", "nächste station", "wo ist der nächste halt"),
            VoiceCommand.HOW_FAR to listOf("wie weit", "wie lange", "restzeit", "ankunftszeit", "wann komme ich an"),
            VoiceCommand.NEAREST_FUEL to listOf("nächste tankstelle", "nächste tanke", "tankstelle in der nähe", "wo kann ich tanken", "wo tanken"),
            VoiceCommand.SKIP_STOP to listOf("halt überspringen", "stopp überspringen", "überspringe den halt", "überspringe den stopp", "nächsten halt überspringen"),
            VoiceCommand.MUTE to listOf("stumm", "ton aus", "sprachausgabe aus", "sei still", "ruhe"),
            VoiceCommand.UNMUTE to listOf("stumm aus", "ton an", "sprachausgabe an", "stummschaltung aus"),
            VoiceCommand.END_NAVIGATION to listOf("navigation beenden", "navigation stoppen", "beende die navigation", "navigation abbrechen"),
            VoiceCommand.SHARE_START to listOf("position teilen", "standort teilen", "meine position teilen", "meinen standort teilen", "teile meine position", "teile meinen standort", "teilen starten", "standort teilen starten", "position teilen starten"),
            VoiceCommand.SHARE_STOP to listOf("teilen beenden", "teilen stoppen", "nicht mehr teilen", "hör auf zu teilen", "freigabe beenden", "standort teilen aus"),
        ),
        "fr" to grammar(
            VoiceCommand.REPEAT to listOf("répète", "répéter", "encore une fois", "répète l'instruction"),
            VoiceCommand.NEXT_STOP to listOf("prochain arrêt", "prochaine étape", "où est le prochain arrêt"),
            VoiceCommand.HOW_FAR to listOf("combien reste", "combien de temps", "encore loin", "c'est encore loin", "heure d'arrivée", "à quelle heure j'arrive"),
            VoiceCommand.NEAREST_FUEL to listOf("station service la plus proche", "prochaine station service", "station service", "station essence", "où faire le plein", "où puis-je faire le plein"),
            VoiceCommand.SKIP_STOP to listOf("sauter l'arrêt", "saute l'arrêt", "passer l'arrêt", "ignorer l'arrêt", "sauter l'étape", "saute l'étape", "sauter la prochaine étape"),
            VoiceCommand.MUTE to listOf("silence", "muet", "coupe le son", "coupe la voix", "couper la voix", "tais-toi"),
            VoiceCommand.UNMUTE to listOf("réactive", "réactive la voix", "active la voix", "remets le son", "rétablis le son"),
            VoiceCommand.END_NAVIGATION to listOf("terminer la navigation", "termine la navigation", "arrêter la navigation", "arrête la navigation", "fin de la navigation", "quitter la navigation"),
            VoiceCommand.SHARE_START to each(listOf("partage", "partager", "partagez"), listOf("ma position", "la position")) +
                each(listOf("commence", "commencez", "active", "activez"), listOf("le partage", "le partage de ma position", "le partage de la position")),
            VoiceCommand.SHARE_STOP to listOf("arrête le partage", "arrêter le partage", "arrête de partager", "arrêter de partager", "désactive le partage", "stop partage", "ne partage plus", "arrêtez le partage", "arrêtez de partager", "désactivez le partage"),
        ),
        "es" to grammar(
            VoiceCommand.REPEAT to listOf("repite", "repetir", "otra vez", "repite la instrucción"),
            VoiceCommand.NEXT_STOP to listOf("siguiente parada", "próxima parada", "dónde está la siguiente parada"),
            VoiceCommand.HOW_FAR to listOf("cuánto falta", "a qué distancia", "cuánto tiempo", "a qué hora llego", "hora de llegada"),
            VoiceCommand.NEAREST_FUEL to listOf("gasolinera más cercana", "gasolinera cercana", "próxima gasolinera", "siguiente gasolinera", "dónde repostar", "dónde puedo repostar"),
            VoiceCommand.SKIP_STOP to listOf("saltar parada", "salta la parada", "saltar la parada", "salta parada", "omitir parada", "omite la parada", "salta la siguiente parada", "saltar la siguiente parada"),
            VoiceCommand.MUTE to listOf("silencio", "silenciar", "silencia", "mute", "cállate", "sin voz"),
            VoiceCommand.UNMUTE to listOf("quitar silencio", "quita el silencio", "activa la voz", "activar voz", "reactivar", "con voz"),
            VoiceCommand.END_NAVIGATION to listOf("terminar navegación", "termina la navegación", "detener navegación", "para la navegación", "finalizar navegación", "finaliza la navegación"),
            VoiceCommand.SHARE_START to each(listOf("comparte", "compartir"), listOf("mi posición", "mi ubicación", "posición", "ubicación")) +
                each(listOf("empieza a compartir", "activa compartir"), listOf("", "mi posición", "mi ubicación")),
            VoiceCommand.SHARE_STOP to listOf("deja de compartir", "dejar de compartir", "para de compartir", "no compartas", "desactiva compartir"),
        ),
    )

    private val yesNoPhrases: Map<String, Map<VoiceAnswer, List<String>>> = mapOf(
        "en" to yesNo(listOf("yes", "yeah", "yep", "confirm", "ok", "okay"), listOf("no", "nope", "cancel", "never mind")),
        "it" to yesNo(listOf("sì", "si", "conferma", "ok", "certo"), listOf("no", "annulla", "lascia stare")),
        "de" to yesNo(listOf("ja", "bestätigen", "ok", "klar"), listOf("nein", "abbrechen")),
        "fr" to yesNo(listOf("oui", "confirme", "ok", "d'accord"), listOf("non", "annule", "annuler")),
        "es" to yesNo(listOf("sí", "si", "confirmo", "confirmar", "vale", "ok"), listOf("no", "cancelar", "cancela")),
    )

    /** The phrases as the matcher compares them ([normalize]d). */
    private val commands: Map<String, Map<VoiceCommand, List<String>>> =
        phrases.mapValues { (_, grammar) -> grammar.mapValues { (_, list) -> list.map(::normalize) } }

    private val answers: Map<String, Map<VoiceAnswer, List<String>>> =
        yesNoPhrases.mapValues { (_, grammar) -> grammar.mapValues { (_, list) -> list.map(::normalize) } }
}
