package ru.azimut.app

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import ru.azimut.app.widget.RecordingWidgetProvider

/**
 * The widget must only auto-start a recording when precise location is granted. On Android 12 a
 * coarse-only grant is common ("Approximate"), and starting then produced a recorder that never
 * received fixes — this pins the guard.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RecordingWidgetProviderTest {
    private val action = "ru.azimut.app.widget.RECORD"
    private val extra = "ru.azimut.app.widget.START_RECORDING"

    @Test
    fun `fine location opens the app and asks for recording`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(Looper.getMainLooper()).idle()

        RecordingWidgetProvider().onReceive(app, intent(app))

        val started = shadowOf(app).nextStartedActivity
        assertNotNull("the widget must open the app", started)
        assertTrue("recording extra must be set", started.getBooleanExtra(extra, false))
    }

    @Test
    fun `coarse location only opens the app without recording`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(Looper.getMainLooper()).idle()

        RecordingWidgetProvider().onReceive(app, intent(app))

        val started = shadowOf(app).nextStartedActivity
        assertNotNull("the widget still opens the app", started)
        assertFalse("no recording without precise location", started.getBooleanExtra(extra, false))
    }

    private fun intent(context: Context): Intent =
        Intent(action).setClass(context, RecordingWidgetProvider::class.java)
}
