package ru.azimut.app

import ru.azimut.app.core.update.UpdateChecker
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateCheckerTest {
    @Test
    fun comparesVersionsNumerically() {
        assertTrue(UpdateChecker.isNewer("0.10.3", "0.10.2"))
        assertTrue(UpdateChecker.isNewer("0.11.0", "0.10.9"))
        assertTrue(UpdateChecker.isNewer("1.0.0", "0.99.99"))
        assertFalse(UpdateChecker.isNewer("0.10.2", "0.10.2"))
        assertFalse(UpdateChecker.isNewer("0.9.9", "0.10.0"))
    }
}
