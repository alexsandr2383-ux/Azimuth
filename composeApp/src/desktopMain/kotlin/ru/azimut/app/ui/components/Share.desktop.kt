package ru.azimut.app.ui.components

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import ru.azimut.app.core.text.UiLanguage

/** Desktop: no system share sheet — copy to the clipboard and say so, otherwise nothing visible happens. */
actual object Share {
    actual fun shareText(text: String) {
        val copied =
            runCatching {
                Toolkit
                    .getDefaultToolkit()
                    .systemClipboard
                    .setContents(StringSelection(text), null)
            }.isSuccess
        val en = UiLanguage.code == "en"
        ShareFeedback.show(
            when {
                !copied -> if (en) "Could not copy to the clipboard" else "Не удалось скопировать в буфер обмена"
                en -> "Copied to the clipboard"
                else -> "Скопировано в буфер обмена"
            },
        )
    }
}
