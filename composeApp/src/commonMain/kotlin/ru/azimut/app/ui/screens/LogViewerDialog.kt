package ru.azimut.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.ui.tr

/**
 * In-app log viewer: shows the tail of `NavData/logs/azimut.log` (the same file on Android and on
 * the desktop), so a field problem can be looked at without a PC.
 */
@Composable
internal fun LogViewerDialog(onDismiss: () -> Unit) {
    var text by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        val tail =
            withContext(Dispatchers.Default) {
                PlatformFiles
                    .readText("logs/azimut.log")
                    .orEmpty()
                    .lines()
                    .takeLast(400)
                    .joinToString("\n")
            }
        text = tail.takeIf { it.isNotBlank() }
        loading = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Лог приложения", "App log")) },
        text = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState()),
            ) {
                when {
                    loading -> Text(tr("Чтение…", "Reading…"))
                    text == null -> Text(tr("Лог пуст.", "The log is empty."))
                    else ->
                        Text(
                            text.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Закрыть", "Close")) }
        },
        dismissButton = {
            Column {
                TextButton(
                    enabled = !text.isNullOrBlank(),
                    onClick = {
                        val body = text ?: return@TextButton
                        ru.azimut.app.ui.components.Share
                            .sharePoint(body, emptyList())
                    },
                ) { Text(tr("Поделиться", "Share")) }
            }
        },
    )
}
