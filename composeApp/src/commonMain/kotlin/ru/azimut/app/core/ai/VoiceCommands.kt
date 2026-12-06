package ru.azimut.app.core.ai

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
    /**
     * Russian and English phrases, checked in order: the first matching keyword wins, so
     * "останови запись" must be checked before "запись".
     */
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
                listOf("карта", "на карту", "map", "back to map"),
            VoiceCommand.OPEN_MENU to
                listOf("меню", "открой меню", "menu"),
            VoiceCommand.CANCEL to
                listOf("отмена", "отмени", "cancel"),
        )

    /** Best match for [phrase]; null when nothing fits. Case and punctuation are ignored. */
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

    private fun normalize(text: String): String =
        text
            .lowercase()
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N} ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
