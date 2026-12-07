package ru.azimut.app

import ru.azimut.app.core.ai.VoiceCommand
import ru.azimut.app.core.ai.VoiceCommands
import ru.azimut.app.core.ai.VoiceIntent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoiceCommandsTest {
    @Test
    fun recognizesRussianRecordingPhrases() {
        assertEquals(VoiceCommand.START_RECORDING, VoiceCommands.parse("Начни запись!"))
        assertEquals(VoiceCommand.START_RECORDING, VoiceCommands.parse("запиши трек"))
        assertEquals(VoiceCommand.STOP_RECORDING, VoiceCommands.parse("останови запись"))
        assertEquals(VoiceCommand.PAUSE_RECORDING, VoiceCommands.parse("Пауза"))
        assertEquals(VoiceCommand.RESUME_RECORDING, VoiceCommands.parse("продолжи запись"))
    }

    @Test
    fun stopIsNotConfusedWithStart() {
        // "останови запись" contains "запись"; the stop rule must win.
        assertEquals(VoiceCommand.STOP_RECORDING, VoiceCommands.parse("Останови запись, хватит"))
        assertEquals(VoiceCommand.STOP_RECORDING, VoiceCommands.parse("stop recording"))
    }

    @Test
    fun recognizesPlacesAndNavigation() {
        assertEquals(VoiceCommand.ADD_POINT, VoiceCommands.parse("Поставь точку здесь"))
        assertEquals(VoiceCommand.GO_TO_BASE, VoiceCommands.parse("веди к базе"))
        assertEquals(VoiceCommand.GO_TO_RALLY, VoiceCommands.parse("на точку сбора"))
    }

    @Test
    fun recognizesJournalAndMenu() {
        assertEquals(VoiceCommand.SHOW_JOURNAL, VoiceCommands.parse("открой журнал"))
        assertEquals(VoiceCommand.SHOW_MAP, VoiceCommands.parse("на карту"))
        assertEquals(VoiceCommand.OPEN_MENU, VoiceCommands.parse("Меню"))
        assertEquals(VoiceCommand.CANCEL, VoiceCommands.parse("отмена"))
    }

    @Test
    fun ignoresPunctuationAndCase() {
        assertEquals(VoiceCommand.START_RECORDING, VoiceCommands.parse("  НАЧНИ, ЗАПИСЬ! "))
        assertEquals(VoiceCommand.ADD_POINT, VoiceCommands.parse("Поставь-точку."))
    }

    @Test
    fun unknownPhrasesGiveNull() {
        assertNull(VoiceCommands.parse(""))
        assertNull(VoiceCommands.parse("погода на завтра"))
        assertNull(VoiceCommands.parse("!!!"))
    }

    @Test
    fun everyCommandHasPhrases() {
        for (command in VoiceCommand.entries) {
            assertTrue(VoiceCommands.phrasesFor(command).isNotEmpty(), "no phrases for $command")
        }
    }

    @Test
    fun parsesRouteIntentWithPlaceName() {
        assertEquals(
            VoiceIntent.RouteTo("поляны Богушева"),
            VoiceCommands.parseIntent("построй маршрут до поляны Богушева"),
        )
        assertEquals(VoiceIntent.RouteTo("base"), VoiceCommands.parseIntent("route to base"))
    }

    @Test
    fun parsesDistanceIntentWithPlaceName() {
        assertEquals(
            VoiceIntent.DistanceTo("горы Ламбина"),
            VoiceCommands.parseIntent("какое расстояние до горы Ламбина"),
        )
        assertEquals(VoiceIntent.DistanceTo("Falls"), VoiceCommands.parseIntent("how far to Falls"))
    }

    @Test
    fun placeIntentNeedsAName() {
        // No place after the keyword → falls back to a simple command or null.
        assertNull(VoiceCommands.parseIntent("маршрут до"))
    }

    @Test
    fun parsesShowPlaceAndOpenRoute() {
        assertEquals(VoiceIntent.ShowPlace("гору Ламбина"), VoiceCommands.parseIntent("покажи гору Ламбина"))
        assertEquals(VoiceIntent.ShowPlace("поляны"), VoiceCommands.parseIntent("найди точку поляны"))
        assertEquals(VoiceIntent.OpenRoute, VoiceCommands.parseIntent("построй маршрут"))
        assertEquals(VoiceIntent.OpenRoute, VoiceCommands.parseIntent("покажи маршрут"))
    }

    @Test
    fun routeWithDestinationWinsOverOpenRoute() {
        assertEquals(
            VoiceIntent.RouteTo("поляны"),
            VoiceCommands.parseIntent("построй маршрут до поляны"),
        )
        assertEquals(
            VoiceIntent.RouteTo("поляны"),
            VoiceCommands.parseIntent("покажи маршрут до поляны"),
        )
    }

    @Test
    fun servicePhrasesAreActionsNotPlaces() {
        assertEquals(VoiceIntent.Simple(VoiceCommand.SHOW_MAP), VoiceCommands.parseIntent("покажи карту"))
        assertEquals(VoiceIntent.Simple(VoiceCommand.SHOW_JOURNAL), VoiceCommands.parseIntent("покажи журнал"))
        assertEquals(VoiceIntent.Simple(VoiceCommand.OPEN_MENU), VoiceCommands.parseIntent("покажи меню"))
    }

    @Test
    fun prefixesDoNotMatchInsideWords() {
        // "построй маршрут домой" must not become RouteTo("мой").
        assertEquals(VoiceIntent.OpenRoute, VoiceCommands.parseIntent("построй маршрут домой"))
        assertNull(VoiceCommands.parseIntent("веди вокруг"))
    }
}
