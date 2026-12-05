package ru.azimut.app

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import ru.azimut.app.core.location.TrackingService

/**
 * The foreground service must not publish a location notification without precise permission (it
 * would throw on a device and crash-loop on START_STICKY). With the permission it must go
 * foreground, which is what the recording notification relies on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrackingServiceTest {
    @Test
    fun `without fine location the service stops instead of going foreground`() {
        val controller = Robolectric.buildService(TrackingService::class.java).create()

        assertNull(
            "no foreground notification without precise location",
            shadowOf(controller.get()).lastForegroundNotification,
        )
    }

    @Test
    fun `with fine location the service goes foreground`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val controller = Robolectric.buildService(TrackingService::class.java).create()

        assertNotNull(
            "the recording notification must be posted",
            shadowOf(controller.get()).lastForegroundNotification,
        )
        assertTrue(
            "service stays alive while recording",
            !shadowOf(controller.get()).isStoppedBySelf,
        )
    }
}
