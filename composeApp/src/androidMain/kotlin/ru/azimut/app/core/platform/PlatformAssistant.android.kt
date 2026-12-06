package ru.azimut.app.core.platform

import android.content.Intent

actual object PlatformAssistant {
    actual val available: Boolean
        get() {
            val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
            return intent.resolveActivity(AndroidApp.context.packageManager) != null
        }

    actual fun ask(question: String): Boolean {
        val context = AndroidApp.context
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, question)
            }
        val chooser =
            Intent.createChooser(intent, "Спросить у ИИ").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        if (chooser.resolveActivity(context.packageManager) == null) return false
        context.startActivity(chooser)
        return true
    }
}
