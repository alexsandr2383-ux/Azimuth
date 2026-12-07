package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import ru.azimut.app.core.ai.AdvisorSource
import ru.azimut.app.core.ai.CloudFailure
import ru.azimut.app.core.platform.PlatformAssistant
import ru.azimut.app.ui.tr

@Composable
internal fun AdvisorDialog(
    text: String?,
    source: AdvisorSource?,
    failure: CloudFailure?,
    loading: Boolean,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Советник", "Advisor")) },
        text = {
            Column {
                val body =
                    when {
                        loading && text.isNullOrBlank() -> tr("Думаю…", "Thinking…")
                        text.isNullOrBlank() -> tr("Советник недоступен.", "Advisor unavailable.")
                        else -> text
                    }
                Text(
                    body,
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (loading && !text.isNullOrBlank()) {
                    Text(
                        tr("Облачный советник думает…", "Cloud advisor is thinking…"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!loading && source != null) {
                    Text(
                        if (source == AdvisorSource.CLOUD) {
                            tr("Источник: ИИ (облако)", "Source: AI (cloud)")
                        } else {
                            tr("Источник: офлайн-шаблон", "Source: offline template")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!loading && failure != null) {
                    Text(
                        when (failure) {
                            CloudFailure.NO_NETWORK ->
                                tr(
                                    "Облако: нет сети — офлайн-шаблон.",
                                    "Cloud: no network — offline template.",
                                )
                            CloudFailure.UNAUTHORIZED ->
                                tr(
                                    "Ключ не принят (401/403): проверьте ключ и folder ID.",
                                    "Key rejected (401/403): check the key and folder ID.",
                                )
                            CloudFailure.RATE_LIMIT ->
                                tr(
                                    "Лимит облака (429), попробуйте позже.",
                                    "Cloud rate limit (429), try later.",
                                )
                            CloudFailure.EMPTY ->
                                tr(
                                    "Пустой ответ облака — офлайн-шаблон.",
                                    "Empty cloud answer — offline template.",
                                )
                            CloudFailure.TIMEOUT ->
                                tr(
                                    "Облако не ответило вовремя — офлайн-шаблон.",
                                    "Cloud did not answer in time — offline template.",
                                )
                            CloudFailure.SERVER ->
                                tr(
                                    "Ошибка облака — офлайн-шаблон.",
                                    "Cloud error — offline template.",
                                )
                            CloudFailure.DISABLED ->
                                tr(
                                    "Ключ ИИ не задан — офлайн-шаблон.",
                                    "No AI key set — offline template.",
                                )
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            if (!loading && PlatformAssistant.available && !text.isNullOrBlank()) {
                TextButton(onClick = { PlatformAssistant.ask(text) }) {
                    Text(tr("Спросить у ассистента", "Ask an assistant"))
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Закрыть", "Close")) } },
    )
}
