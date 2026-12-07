package ru.azimut.app.core.ai

/** A parsed command: either a fixed action or one carrying a place name. */
sealed interface VoiceIntent {
    data class Simple(
        val command: VoiceCommand,
    ) : VoiceIntent

    /** «Построй маршрут до …» — the place to route to. */
    data class RouteTo(
        val place: String,
    ) : VoiceIntent

    /** «Какое расстояние до …» — the place to measure. */
    data class DistanceTo(
        val place: String,
    ) : VoiceIntent

    /** «Покажи …» / «Найди точку …» — center the map on the place. */
    data class ShowPlace(
        val place: String,
    ) : VoiceIntent

    /** «Построй маршрут» / «Покажи маршрут» — open the route sheet, no destination yet. */
    data object OpenRoute : VoiceIntent
}

/**
 * Offline voice-command grammar: a phrase becomes one of the app's existing actions.
 *
 * Deliberately a parser, not a model: it must work in the field without network, and a wrong
 * guess must be cheap (the caller previews and confirms the action).
 */
enum class VoiceCommand {
    START_RECORDING,
    STOP_RECORDING,
    PAUSE_RECORDING,
    RESUME_RECORDING,
    ADD_POINT,
    GO_TO_BASE,
    GO_TO_RALLY,
    SHOW_JOURNAL,
    SHOW_MAP,
    OPEN_MENU,
    CANCEL,
}

object VoiceCommands {
    private val rules: List<Pair<VoiceCommand, List<String>>> =
        listOf(
            VoiceCommand.STOP_RECORDING to
                listOf("останови запись", "стоп запись", "закончи запись", "stop recording", "finish recording"),
            VoiceCommand.PAUSE_RECORDING to
                listOf("пауза", "приостанови запись", "pause recording", "pause"),
            VoiceCommand.RESUME_RECORDING to
                listOf("продолжи запись", "продолжай запись", "resume recording", "resume"),
            VoiceCommand.START_RECORDING to
                listOf("начни запись", "начни трек", "запиши трек", "старт записи", "start recording", "record track"),
            VoiceCommand.ADD_POINT to
                listOf("поставь точку", "добавь точку", "запомни место", "add point", "save this place"),
            VoiceCommand.GO_TO_BASE to
                listOf("к базе", "на базу", "веди к базе", "to base", "navigate to base"),
            VoiceCommand.GO_TO_RALLY to
                listOf("к точке сбора", "на точку сбора", "to rally", "rally point"),
            VoiceCommand.SHOW_JOURNAL to
                listOf("журнал", "открой журнал", "треки", "journal", "open journal"),
            VoiceCommand.SHOW_MAP to
                listOf("карта", "карту", "на карту", "map", "back to map"),
            VoiceCommand.OPEN_MENU to
                listOf("меню", "открой меню", "menu"),
            VoiceCommand.CANCEL to
                listOf("отмена", "отмени", "cancel"),
        )

    private val routePrefixes =
        listOf(
            "построй маршрут до",
            "покажи маршрут до",
            "маршрут до",
            "проложи маршрут до",
            "проложи до",
            "веди до",
            "маршрут в",
            "веди в",
            "построй до",
            "route to",
            "navigate to",
            "build route to",
            "show route to",
        )
    private val distancePrefixes =
        listOf(
            "какое расстояние до",
            "покажи расстояние до",
            "расстояние до",
            "сколько километров до",
            "сколько до",
            "далеко ли до",
            "как далеко до",
            "далеко до",
            "distance to",
            "how far to",
            "how far is",
        )
    private val openRoutePrefixes =
        listOf(
            "построй маршрут",
            "покажи маршрут",
            "новый маршрут",
            "проложи маршрут",
            "build route",
            "show route",
            "new route",
        )
    private val showPlacePrefixes =
        listOf(
            "покажи точку",
            "покажи место",
            "найди точку",
            "найди место",
            "покажи",
            "найди",
            "где",
            "show point",
            "show place",
            "find point",
            "find place",
            "show",
            "find",
            "where is",
        )

    /** Structured parse: fixed actions first, then route/distance/place intents. */
    fun parseIntent(phrase: String): VoiceIntent? {
        val lower = phrase.lowercase()
        if (lower.isBlank()) return null
        for (prefix in routePrefixes) {
            val index = wordIndex(lower, prefix)
            if (index >= 0) {
                val place = phrase.substring(index + prefix.length).trim().trimEnd('.', '!', '?')
                if (isPlace(place)) return VoiceIntent.RouteTo(place)
            }
        }
        for (prefix in distancePrefixes) {
            val index = wordIndex(lower, prefix)
            if (index >= 0) {
                val place = phrase.substring(index + prefix.length).trim().trimEnd('.', '!', '?')
                if (isPlace(place)) return VoiceIntent.DistanceTo(place)
            }
        }
        for (prefix in openRoutePrefixes) {
            if (wordIndex(lower, prefix) >= 0) return VoiceIntent.OpenRoute
        }
        // Fixed actions before place parsing: «покажи карту/журнал/меню» are actions, not names.
        parse(phrase)?.let { return VoiceIntent.Simple(it) }
        for (prefix in showPlacePrefixes) {
            val index = wordIndex(lower, prefix)
            if (index >= 0) {
                val place = phrase.substring(index + prefix.length).trim().trimEnd('.', '!', '?')
                if (isPlace(place) && !isServiceWord(place)) return VoiceIntent.ShowPlace(place)
            }
        }
        return null
    }

    /** Prefix at a word boundary, so «домой» is not matched by a prefix ending in «до». */
    private fun wordIndex(
        text: String,
        prefix: String,
    ): Int {
        var from = 0
        while (true) {
            val index = text.indexOf(prefix, from)
            if (index < 0) return -1
            val startsWord = index == 0 || !text[index - 1].isLetterOrDigit()
            val endsWord =
                index + prefix.length == text.length ||
                    !text[index + prefix.length].isLetterOrDigit()
            if (startsWord && endsWord) return index
            from = index + 1
        }
    }

    private fun isPlace(place: String): Boolean = place.trim().length >= 3

    private fun isServiceWord(place: String): Boolean =
        place.trim().lowercase() in
            setOf("карту", "карта", "журнал", "меню", "маршрут", "трек", "запись")

    /** Best fixed-action match for [phrase]; null when nothing fits. */
    fun parse(phrase: String): VoiceCommand? {
        val normalized = normalize(phrase)
        if (normalized.isEmpty()) return null
        for ((command, phrases) in rules) {
            if (phrases.any { normalized.contains(it) }) return command
        }
        return null
    }

    /** Everything that could be said for [command] (hints in the UI, tests, docs). */
    fun phrasesFor(command: VoiceCommand): List<String> = rules.firstOrNull { it.first == command }?.second.orEmpty()

    /** Same folding used by [PlaceMatcher] so phrase and stored name compare cleanly. */
    fun normalize(text: String): String =
        text
            .lowercase()
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N} ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
