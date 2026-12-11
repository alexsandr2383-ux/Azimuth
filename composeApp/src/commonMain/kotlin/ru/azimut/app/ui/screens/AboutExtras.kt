package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.azimut.app.AppInfo
import ru.azimut.app.core.platform.PlatformInfo
import ru.azimut.app.core.update.UpdateChecker
import ru.azimut.app.core.update.UpdateResult
import ru.azimut.app.ui.components.Share
import ru.azimut.app.ui.tr

private const val ISSUES_URL = "https://github.com/alexsandr2383-ux/Azimuth/issues/new/choose"
private const val DISCUSSIONS_URL = "https://github.com/alexsandr2383-ux/Azimuth/discussions"
private const val EMAIL = "alexsandr23.83@mail.ru"
private const val TELEGRAM_CHANNEL = "https://t.me/azimut_nav"
private const val TELEGRAM_CHAT = "https://t.me/+tFJrB0KicjxiOWIy"

/** Report composer and links; the system share sheet lets the user choose Telegram or mail. */
@Composable
internal fun FeedbackSection() {
    var showComposer by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    Text(tr("Обратная связь", "Feedback"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    Text(
        tr(
            "Ошибка, идея или полевой отчёт. Отчёт можно отправить в Telegram или на почту через «Поделиться».",
            "A bug, an idea or a field report. Send it to Telegram or email via the share sheet.",
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { showComposer = true }) {
            Text(tr("Отправить отчёт", "Send report"))
        }
        TextButton(onClick = { runCatching { uri.openUri(ISSUES_URL) } }) {
            Text(tr("GitHub Issues", "GitHub Issues"))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { runCatching { uri.openUri(TELEGRAM_CHAT) } }) {
            Text(tr("Telegram-чат", "Telegram chat"))
        }
        TextButton(onClick = { runCatching { uri.openUri(TELEGRAM_CHANNEL) } }) {
            Text(tr("Telegram-канал", "Telegram channel"))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { runCatching { uri.openUri(DISCUSSIONS_URL) } }) {
            Text(tr("Обсуждения", "Discussions"))
        }
        TextButton(onClick = { runCatching { uri.openUri("mailto:$EMAIL") } }) { Text(EMAIL) }
    }
    if (showComposer) {
        FeedbackComposer(onDismiss = { showComposer = false })
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun FeedbackComposer(onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val report =
        tr("Отчёт об «Азимуте»", "Azimuth report") + "\n" +
            tr("Версия: ", "Version: ") + AppInfo.VERSION + " (" + AppInfo.VERSION_CODE + ")\n" +
            tr("Платформа: ", "Platform: ") + PlatformInfo.name + "\n\n" +
            tr("Описание: ", "Description: ") + text.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Отчёт об ошибке или идее", "Bug or idea report")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(tr("Что случилось / что предложить", "What happened / what to suggest")) },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    tr(
                        "Версия и платформа добавятся автоматически. Ключи, пароли и точные домашние координаты не пишите.",
                        "Version and platform are added automatically. Do not include keys, passwords or exact home coordinates.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    runCatching { Share.shareText(report) }
                    onDismiss()
                },
            ) { Text(tr("Поделиться", "Share")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) }
        },
    )
}

/** Manual update check against GitHub Releases; opening the link is the download step. */
@Composable
internal fun UpdateSection() {
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UpdateResult?>(null) }
    val scope = rememberCoroutineScope()
    OutlinedButton(
        enabled = !busy,
        onClick = {
            if (busy) return@OutlinedButton
            busy = true
            scope.launch {
                result = UpdateChecker.check()
                busy = false
            }
        },
    ) {
        Text(
            if (busy) {
                tr("Проверяю…", "Checking…")
            } else {
                tr("Проверить обновления", "Check for updates")
            },
        )
    }
    result?.let { update -> UpdateDialog(update) { result = null } }
    Spacer(Modifier.height(16.dp))
}

@Composable
internal fun UpdateDialog(
    result: UpdateResult,
    onDismiss: () -> Unit,
) {
    val uri = LocalUriHandler.current
    when (result) {
        is UpdateResult.Available -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(tr("Доступна версия ", "Version available ") + result.version) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            result.notes.take(1200).ifBlank { tr("Список изменений — на странице релиза.", "See the release page for changes.") },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            tr(
                                "Скачивание откроется в браузере. Android спросит разрешение на установку APK.",
                                "The download opens in the browser. Android will ask permission to install the APK.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        runCatching { uri.openUri(result.downloadUrl) }
                        onDismiss()
                    }) { Text(tr("Скачать", "Download")) }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text(tr("Позже", "Later")) }
                },
            )
        }

        UpdateResult.Latest -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(tr("Обновлений нет", "Up to date")) },
                text = { Text(tr("Установлена последняя версия ", "Latest version is installed: ") + AppInfo.VERSION) },
                confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
            )
        }

        is UpdateResult.Failed -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(tr("Не удалось проверить обновления", "Could not check for updates")) },
                text = {
                    Text(
                        result.reason + ". " +
                            tr("Проверь интернет и повтори позже.", "Check the network and try later."),
                    )
                },
                confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
            )
        }
    }
}
