package ru.azimut.app.ui.components

import androidx.compose.runtime.Composable

/** Platform dictation for text fields. Microphone is hidden when recognition is unavailable. */
class SpeechInput(
    val available: Boolean,
    val listen: () -> Unit,
)

@Composable
expect fun rememberSpeechInput(
    onResult: (String) -> Unit,
    onError: () -> Unit,
): SpeechInput
