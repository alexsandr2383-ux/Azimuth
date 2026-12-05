package ru.azimut.app.core.platform

import android.Manifest
import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import ru.azimut.app.core.location.LocationFix
import ru.azimut.app.core.location.TrackRecorder

actual object PlatformLocation {
    actual val isSimulated: Boolean = false

    private val satelliteFlow = MutableStateFlow<Int?>(null)
    actual val satellites: StateFlow<Int?> = satelliteFlow
    private var gnssCallback: GnssStatus.Callback? = null

    actual fun canStart(): Boolean =
        ContextCompat.checkSelfPermission(
            AndroidApp.context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    actual fun start() {
        val context = AndroidApp.context
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val launch = ServiceHost.startRecordingService
        if (launch == null) {
            ru.azimut.app.core.log.AppLog
                .warn("LOCATION", "recording service host is not installed yet")
            return
        }
        launch(context)
        requestBatteryExemptionOnce(context)
    }

    /** OEM battery managers kill/throttle the service and cut the track into pieces; ask once. */
    private fun requestBatteryExemptionOnce(context: Context) {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            if (pm.isIgnoringBatteryOptimizations(context.packageName)) return
            val prefs = context.getSharedPreferences("azimut_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("battery_asked", false)) return
            prefs.edit().putBoolean("battery_asked", true).apply()
            context.startActivity(
                Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    actual fun stop() {
        ServiceHost.stopRecordingService?.invoke(AndroidApp.context)
    }

    /** Position for the visible map; while recording, TrackingService is the one that stores fixes. */
    private val previewListener =
        LocationListener { location: Location ->
            if (TrackRecorder.state.value.recording) return@LocationListener
            TrackRecorder.onPassiveFix(
                LocationFix(
                    lat = location.latitude,
                    lon = location.longitude,
                    altitude = location.mslOrNull(),
                    accuracy = if (location.hasAccuracy()) location.accuracy else null,
                    speed = if (location.hasSpeed()) location.speed else null,
                    bearing = if (location.hasBearing()) location.bearing else null,
                    timeMillis = if (location.time > 0) location.time else System.currentTimeMillis(),
                ),
            )
        }
    private var previewing = false

    actual fun startPreview() {
        val context = AndroidApp.context
        if (previewing) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        runCatching {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, previewIntervalMs, 0f, previewListener, Looper.getMainLooper())
            previewing = true
        }
        runCatching {
            GeoidNmea.register(manager)
            if (gnssCallback == null) {
                val callback =
                    object : GnssStatus.Callback() {
                        override fun onSatelliteStatusChanged(status: GnssStatus) {
                            var used = 0
                            for (i in 0 until status.satelliteCount) {
                                if (status.usedInFix(i)) used++
                            }
                            satelliteFlow.value = used
                        }
                    }
                manager.registerGnssStatusCallback(callback, Handler(Looper.getMainLooper()))
                gnssCallback = callback
            }
        }
    }

    actual fun externalPorts(): List<String>? = null

    actual fun configure(
        source: String,
        baud: Int,
    ) = Unit

    @Volatile var recordingIntervalMs: Long = 1_000L

    @Volatile var backgroundRecording: Boolean = true
    private var previewIntervalMs: Long = 1_000L

    actual fun applySettings(
        recordingIntervalSec: Int,
        batterySaver: Boolean,
        backgroundRecording: Boolean,
    ) {
        val interval = recordingIntervalSec.coerceIn(1, 3_600) * 1_000L
        recordingIntervalMs = if (batterySaver) maxOf(interval, 5_000L) else interval
        this.backgroundRecording = backgroundRecording
        previewIntervalMs = if (batterySaver) maxOf(recordingIntervalMs, 5_000L) else 1_000L
        if (previewing) {
            val manager = AndroidApp.context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            runCatching { manager.removeUpdates(previewListener) }
            if (ContextCompat.checkSelfPermission(AndroidApp.context, Manifest.permission.ACCESS_FINE_LOCATION) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            runCatching {
                manager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    previewIntervalMs,
                    0f,
                    previewListener,
                    Looper.getMainLooper(),
                )
            }
        }
    }

    actual fun stopPreview() {
        if (!previewing && gnssCallback == null) return
        val manager = AndroidApp.context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        runCatching { manager.removeUpdates(previewListener) }
        GeoidNmea.unregister(manager)
        gnssCallback?.let { callback ->
            runCatching { manager.unregisterGnssStatusCallback(callback) }
        }
        gnssCallback = null
        satelliteFlow.value = null
        previewing = false
    }
}

/**
 * Height above sea level. Location.altitude is above the WGS84 ellipsoid (10–40 m off);
 * Android 14+ exposes the MSL value. Older versions fall back to the ellipsoid height.
 */
fun Location.mslOrNull(): Double? =
    when {
        Build.VERSION.SDK_INT >= 34 && hasMslAltitude() -> mslAltitudeMeters
        hasAltitude() -> GeoidNmea.current()?.let { altitude - it } ?: altitude
        else -> null
    }
