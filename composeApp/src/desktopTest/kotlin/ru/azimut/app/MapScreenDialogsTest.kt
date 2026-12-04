package ru.azimut.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.ui.screens.ExitHereDialog
import ru.azimut.app.ui.screens.PoiTypesDialog
import ru.azimut.app.ui.screens.RenameTrackDialog
import ru.azimut.app.ui.screens.TrailWarningDialog

/**
 * Compose UI tests for the dialogs moved out of MapScreen. They pin the wiring that the
 * refactor had to preserve: a tap must reach exactly one callback, and the shown numbers/text
 * must come from the passed state, not from anything global.
 */
@OptIn(ExperimentalTestApi::class)
class MapScreenDialogsTest {
    @Test
    fun poiTypesDialogShowsCountsAndReportsTaps() =
        runComposeUiTest {
            val toggled = mutableListOf<String>()
            var all = false
            var none = false
            var dismissed = false
            setContent {
                PoiTypesDialog(
                    selected = setOf(PoiTypes.WATER),
                    counts = mapOf(PoiTypes.WATER to 7),
                    onToggle = { toggled += it },
                    onAll = { all = true },
                    onNone = { none = true },
                    onDismiss = { dismissed = true },
                )
            }

            onNodeWithText("Типы POI").assertExists()
            onNodeWithText("7").assertExists()

            onNodeWithText("Вода").performClick()
            assertEquals("a row tap must report its POI type", listOf(PoiTypes.WATER), toggled)

            onNodeWithText("Все").performClick()
            onNodeWithText("Ничего").performClick()
            onNodeWithText("Готово").performClick()
            assertTrue("All", all)
            assertTrue("None", none)
            assertTrue("Done dismisses the dialog", dismissed)
        }

    @Test
    fun renameTrackDialogSavesTrimmedNameAndDismisses() =
        runComposeUiTest {
            var saved: String? = null
            var dismissed = false
            setContent {
                RenameTrackDialog(
                    text = "  Поездка  ",
                    onTextChange = {},
                    onSave = { saved = it },
                    onDismiss = { dismissed = true },
                )
            }

            onNodeWithText("Переименовать трек").assertExists()
            onNodeWithText("Сохранить").performClick()
            assertEquals("Поездка", saved)
            assertTrue("Save closes the dialog", dismissed)
        }

    @Test
    fun renameTrackDialogRejectsBlankName() =
        runComposeUiTest {
            var saved: String? = null
            setContent {
                RenameTrackDialog(
                    text = "   ",
                    onTextChange = {},
                    onSave = { saved = it },
                    onDismiss = {},
                )
            }

            onNodeWithText("Сохранить").performClick()
            assertNull("A blank name must not be saved", saved)
        }

    @Test
    fun trailWarningDialogListsWarnings() =
        runComposeUiTest {
            val result =
                RouteResult(
                    distanceMeters = 1000,
                    ascendMeters = 10,
                    points =
                        listOf(
                            ru.azimut.app.core.model
                                .GeoPoint(44.5, 39.2),
                            ru.azimut.app.core.model
                                .GeoPoint(44.6, 39.3),
                        ),
                    trailCount = 1,
                    trailMeters = 500,
                )
            var dismissed = false
            setContent {
                TrailWarningDialog(result = result, onDismiss = { dismissed = true })
            }

            onNodeWithText("На маршруте есть тропы").assertExists()
            onNodeWithText("Понятно").performClick()
            assertTrue(dismissed)
        }

    @Test
    fun exitDialogWithoutTargetsSaysSo() =
        runComposeUiTest {
            setContent {
                ExitHereDialog(targets = emptyList(), onPick = {}, onDismiss = {})
            }

            onNodeWithText("Выйти отсюда").assertExists()
            onNodeWithText("Нет сохранённых целей.").assertExists()
        }

    @Test
    fun exitDialogPicksTheTappedTarget() =
        runComposeUiTest {
            val target =
                ru.azimut.app.core.model
                    .GeoPoint(44.5, 39.2)
            var picked: ru.azimut.app.core.model.GeoPoint? = null
            var dismissed = false
            setContent {
                ExitHereDialog(
                    targets = listOf(Triple("База", target, "1,2 км")),
                    onPick = { picked = it },
                    onDismiss = { dismissed = true },
                )
            }

            onNodeWithText("База · 1,2 км").performClick()
            assertEquals(target, picked)
            assertTrue("picking a target closes the dialog", dismissed)
        }
}
