package ru.azimut.app.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import ru.azimut.app.ui.tr

/** Desktop fallback for voice input: type the same command the speech recognizer would hear. */
@Composable
internal fun VoiceCommandTextDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Голосовая команда", "Voice command")) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(tr("Команда", "Command")) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = text
                    onDismiss()
                    if (value.isNotBlank()) onSubmit(value)
                },
            ) { Text(tr("Выполнить", "Run")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) } },
    )
}
