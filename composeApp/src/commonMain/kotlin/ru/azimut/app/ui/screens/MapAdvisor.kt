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
import ru.azimut.app.core.platform.PlatformAssistant
import ru.azimut.app.ui.tr

@Composable
internal fun AdvisorDialog(
    text: String?,
    source: AdvisorSource?,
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
