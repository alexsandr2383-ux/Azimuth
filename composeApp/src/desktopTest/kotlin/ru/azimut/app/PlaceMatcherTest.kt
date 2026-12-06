package ru.azimut.app

import ru.azimut.app.core.ai.NamedPlace
import ru.azimut.app.core.ai.PlaceMatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceMatcherTest {
    private val places =
        listOf(
            NamedPlace("Поляна Богушева", 44.6, 38.1),
            NamedPlace("Гора Ламбина", 44.7, 38.2),
            NamedPlace("База", 44.8, 38.3),
        )

    @Test
    fun exactMatchWins() {
        assertEquals("База", PlaceMatcher.find("База", places)?.name)
        assertEquals("Гора Ламбина", PlaceMatcher.find("гора ламбина", places)?.name)
    }

    @Test
    fun findsBySubstring() {
        // "поляны Богушева" is a substring of "Поляна Богушева" after ё/ё folding and case.
        assertEquals("Поляна Богушева", PlaceMatcher.find("поляны Богушева", places)?.name)
    }

    @Test
    fun queryContainingNameWorks() {
        // "горы" and "гора" share the stem; the rest must all match the candidate.
        assertEquals("Гора Ламбина", PlaceMatcher.find("горы Ламбина", places)?.name)
    }

    @Test
    fun unknownQueryGivesNull() {
        assertNull(PlaceMatcher.find("водопад", places))
        assertNull(PlaceMatcher.find("", places))
    }
}
