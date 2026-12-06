package ru.azimut.app.core.ai

/**
 * Matches a spoken place name against saved points and imported POIs.
 * No model, no network. Matching is token-based and tolerant to Russian word endings:
 * «поляны Богушева» matches «Поляна Богушева» because the token stems coincide.
 */
object PlaceMatcher {
    fun find(
        query: String,
        places: List<NamedPlace>,
    ): NamedPlace? {
        val q = VoiceCommands.normalize(query)
        if (q.isEmpty() || places.isEmpty()) return null
        val named = places.filter { it.name.isNotBlank() }
        named.firstOrNull { VoiceCommands.normalize(it.name) == q }?.let { return it }

        val queryTokens = tokens(q)
        return named
            .filter { candidate ->
                val candidateTokens = tokens(VoiceCommands.normalize(candidate.name))
                queryTokens.all { qt -> candidateTokens.any { ct -> tokenMatch(qt, ct) } }
            }.maxWithOrNull(
                compareBy(
                    { it.name.length },
                    { candidatesTokens(it).sumOf { t -> t.length } },
                ),
            )
    }

    private fun candidatesTokens(place: NamedPlace): List<String> = tokens(VoiceCommands.normalize(place.name))

    private fun tokens(text: String): List<String> = text.split(' ').filter { it.isNotBlank() }

    /** Two words match when equal, one starts the other, or they share a word stem. */
    private fun tokenMatch(
        a: String,
        b: String,
    ): Boolean {
        if (a == b) return true
        val stemLength = if (minOf(a.length, b.length) <= 4) 3 else 4
        return a.take(stemLength) == b.take(stemLength) ||
            (a.length >= stemLength && b.startsWith(a.take(stemLength))) ||
            (b.length >= stemLength && a.startsWith(b.take(stemLength)))
    }
}
