package ru.azimut.app.ui.components

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import ru.azimut.app.core.text.UiLanguage

/** Desktop: no system share sheet — copy to the clipboard and say so, otherwise nothing visible happens. */
actual object Share {
    private fun copy(text: String): Boolean =
        runCatching {
            Toolkit
                .getDefaultToolkit()
                .systemClipboard
                .setContents(StringSelection(text), null)
        }.isSuccess

    private fun notice(
        copied: Boolean,
        photosSkipped: Boolean,
    ) {
        val en = UiLanguage.code == "en"
        val text =
            when {
                !copied -> if (en) "Could not copy to the clipboard" else "Не удалось скопировать в буфер обмена"
                photosSkipped ->
                    if (en) {
                        "Text copied; photos stay on this PC"
                    } else {
                        "Текст скопирован, фото на ПК не прикрепляются"
                    }
                en -> "Copied to the clipboard"
                else -> "Скопировано в буфер обмена"
            }
        ShareFeedback.show(text)
    }

    actual fun shareText(text: String) {
        notice(copy(text), photosSkipped = false)
    }

    /** Photos cannot be pasted into the clipboard together with the text: copy the text and say so. */
    actual fun sharePoint(
        text: String,
        photos: List<String>,
    ) {
        notice(copy(text), photosSkipped = photos.isNotEmpty())
    }
}
