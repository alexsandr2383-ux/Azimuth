package ru.azimut.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import org.maplibre.android.MapLibre
import ru.azimut.app.core.location.TrackingService
import ru.azimut.app.core.platform.AndroidApp
import ru.azimut.app.core.platform.AppCommands
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.platform.PlatformLocation
import ru.azimut.app.core.platform.ScanFolderPicker
import ru.azimut.app.core.platform.ServiceHost
import ru.azimut.app.core.platform.SystemBars
import ru.azimut.app.core.platform.applyBarIcons
import ru.azimut.app.core.platform.applySystemBars

class MainActivity : ComponentActivity() {
    private val backgroundPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { }

    /** Folder picked for the whole-phone scan: the grant is persisted, then the scan re-runs. */
    private val scanFolderLauncher =
        registerForActivityResult(
            ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            if (uri != null) {
                PlatformFiles.addScanTree(uri)
                AppCommands.requestRescan()
            }
        }

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { result ->
            if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) PlatformLocation.startPreview()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                result[Manifest.permission.ACCESS_FINE_LOCATION] == true &&
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // Android 11+: a second runtime dialog for background location is never
                    // shown — the grant lives only in app settings ("Allow all the time").
                    runCatching {
                        startActivity(
                            Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", packageName, null),
                            ),
                        )
                    }
                } else {
                    backgroundPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SystemBars.activity = this
        AndroidApp.context = applicationContext
        ScanFolderPicker.request = { runCatching { scanFolderLauncher.launch(null) } }
        // The recording foreground service lives in this module; the shared code starts it here.
        ServiceHost.startRecordingService = { ctx ->
            ContextCompat.startForegroundService(ctx, Intent(ctx, TrackingService::class.java))
        }
        ServiceHost.stopRecordingService = { ctx ->
            ctx.stopService(Intent(ctx, TrackingService::class.java))
        }
        MapLibre.getInstance(this)
        requestPermissions()
        handleIntent(intent)
        setAzimutContent()
        applySystemBars(SystemBars.hide)
        applyBarIcons(SystemBars.dark)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(AppCommands.EXTRA_WHERE_AM_I, false) == true) {
            AppCommands.requestWhereAmI()
        }
        // Widget "REC": recording is started here, in the foreground, because Android 12+
        // does not allow a foreground service to be started from a widget broadcast.
        if (intent?.getBooleanExtra(ru.azimut.app.widget.RecordingWidgetProvider.EXTRA_START_RECORDING, false) == true) {
            if (!ru.azimut.app.core.location.TrackRecorder.state.value.recording) {
                runCatching {
                    ru.azimut.app.core.location.RecordingControl
                        .startWithSavedSettings()
                }
            }
            intent.removeExtra(ru.azimut.app.widget.RecordingWidgetProvider.EXTRA_START_RECORDING)
        }
        // "Share" from OsmAnd/Guru/etc: the file is copied into NavData/import and the
        // activity restarts, so the normal startup scan imports it.
        val uri =
            when (intent?.action) {
                Intent.ACTION_SEND ->
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
                Intent.ACTION_VIEW -> intent.data
                else -> null
            }
        if (uri != null && importShared(uri, intent?.type)) {
            setIntent(Intent(Intent.ACTION_MAIN))
            // No recreate(): the app asks the scan to run again, so an open screen or
            // active track following is not torn down by a shared file.
            AppCommands.requestRescan()
        }
    }

    /** Copies a shared/opened file into NavData/import; true when something was written. */
    private fun importShared(
        uri: android.net.Uri,
        mime: String?,
    ): Boolean {
        return try {
            val dir = java.io.File(getExternalFilesDir(null), "NavData/import").apply { mkdirs() }
            val name = displayName(uri, mime)
            val target = uniqueTarget(dir, name)
            val tmp = java.io.File(dir, ".incoming-${System.currentTimeMillis()}")
            val limit = 64L * 1024 * 1024
            var copied = 0L
            contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        copied += read
                        if (copied > limit) break
                        out.write(buffer, 0, read)
                    }
                }
            } ?: return false
            if (copied > limit) {
                tmp.delete()
                return false
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            android.util.Log.i("AzimutShare", "shared file saved as ${target.name} (${target.length()} B, mime=$mime)")
            target.length() > 0
        } catch (e: Exception) {
            android.util.Log.e("AzimutShare", "cannot copy shared file: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    /** Provider display name (lastPathSegment is often just a numeric id). */
    private fun displayName(
        uri: android.net.Uri,
        mime: String?,
    ): String {
        val fromProvider =
            runCatching {
                contentResolver
                    .query(
                        uri,
                        arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            }.getOrNull()
        var name =
            (fromProvider ?: uri.lastPathSegment ?: "shared")
                .substringAfterLast('/')
                .substringAfterLast(':')
        if (name.isBlank()) name = "shared"
        if (!name.contains('.')) {
            name +=
                when {
                    mime?.contains("gpx") == true -> ".gpx"
                    mime?.contains("kml") == true -> ".kml"
                    mime?.contains("kmz") == true -> ".kmz"
                    mime?.contains("zip") == true -> ".osf"
                    else -> ".gpx"
                }
        }
        return name
    }

    private fun uniqueTarget(
        dir: java.io.File,
        name: String,
    ): java.io.File {
        var candidate = java.io.File(dir, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        var index = 2
        while (candidate.exists()) {
            val suffix = if (ext.isEmpty()) " ($index)" else " ($index).$ext"
            candidate = java.io.File(dir, base + suffix)
            index++
        }
        return candidate
    }

    override fun onStart() {
        super.onStart()
        PlatformLocation.startPreview()
    }

    override fun onResume() {
        super.onResume()
        applySystemBars(SystemBars.hide)
        applyBarIcons(SystemBars.dark)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applySystemBars(SystemBars.hide)
    }

    override fun onStop() {
        PlatformLocation.stopPreview()
        super.onStop()
    }

    private fun requestPermissions() {
        val permissions =
            mutableListOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                // Voice commands and voice notes need the microphone; without it PTT always
                // answers "No microphone access" on a fresh install.
                Manifest.permission.RECORD_AUDIO,
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }
}
