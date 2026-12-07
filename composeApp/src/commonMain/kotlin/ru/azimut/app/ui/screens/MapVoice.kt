package ru.azimut.app.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import ru.azimut.app.core.ai.VoiceCommand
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

@Composable
internal fun voiceCommandLabel(command: VoiceCommand): String =
    when (command) {
        VoiceCommand.START_RECORDING -> tr("Начать запись", "Start recording")
        VoiceCommand.STOP_RECORDING -> tr("Остановить запись", "Stop recording")
        VoiceCommand.PAUSE_RECORDING -> tr("Пауза", "Pause")
        VoiceCommand.RESUME_RECORDING -> tr("Продолжить запись", "Resume recording")
        VoiceCommand.ADD_POINT -> tr("Поставить точку", "Add point")
        VoiceCommand.GO_TO_BASE -> tr("К базе", "To base")
        VoiceCommand.GO_TO_RALLY -> tr("К точке сбора", "To rally point")
        VoiceCommand.SHOW_JOURNAL -> tr("Журнал", "Journal")
        VoiceCommand.SHOW_MAP -> tr("Карта", "Map")
        VoiceCommand.OPEN_MENU -> tr("Меню", "Menu")
        VoiceCommand.CANCEL -> tr("Отмена", "Cancel")
    }

/**
 * Teaches a new phrase: type (or paste) what you say, pick what it should do.
 * Place-dependent commands («маршрут до …») are not taught here — those are parsed from the name.
 */
@Composable
internal fun VoiceTrainingDialog(
    onDismiss: () -> Unit,
    onSave: (phrase: String, command: VoiceCommand) -> Unit,
) {
    var phrase by remember { mutableStateOf("") }
    var command by remember { mutableStateOf(VoiceCommand.START_RECORDING) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Обучение команде", "Teach a command")) },
        text = {
            Column {
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it },
                    singleLine = true,
                    label = { Text(tr("Фраза", "Phrase")) },
                )
                LazyColumn(
                    Modifier
                        .heightIn(max = 300.dp)
                        .padding(bottom = 4.dp),
                ) {
                    items(VoiceCommand.entries.toList()) { item ->
                        Row(
                            Modifier.clickable { command = item },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = command == item, onClick = { command = item })
                            Text(voiceCommandLabel(item))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = phrase
                    onDismiss()
                    if (value.isNotBlank()) onSave(value, command)
                },
            ) { Text(tr("Сохранить", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) } },
    )
}
