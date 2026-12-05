package ru.azimut.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import ru.azimut.app.core.platform.AndroidApp
import ru.azimut.app.core.platform.PlatformFiles

actual object Share {
    actual fun shareText(text: String) {
        runCatching {
            val intent =
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
            AndroidApp.context.startActivity(
                Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    actual fun sharePoint(
        text: String,
        photos: List<String>,
    ) {
        val context = AndroidApp.context
        val photosDir = File(PlatformFiles.navDataRoot(), "photos")
        val uris =
            photos.mapNotNull { name ->
                val file = File(photosDir, name)
                if (!file.isFile) return@mapNotNull null
                runCatching {
                    FileProvider.getUriForFile(context, context.packageName + ".files", file)
                }.getOrNull()
            }
        if (uris.isEmpty()) {
            shareText(text)
            return
        }
        runCatching {
            val intent =
                if (uris.size == 1) {
                    Intent(Intent.ACTION_SEND).apply {
                        type = "image/*"
                        putExtra(Intent.EXTRA_TEXT, text)
                        putExtra(Intent.EXTRA_STREAM, uris.first())
                    }
                } else {
                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "image/*"
                        putExtra(Intent.EXTRA_TEXT, text)
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(uris))
                    }
                }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(
                Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
