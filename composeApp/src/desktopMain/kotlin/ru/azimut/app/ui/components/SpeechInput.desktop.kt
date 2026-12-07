package ru.azimut.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberSpeechInput(
    onResult: (String) -> Unit,
    onError: () -> Unit,
): SpeechInput = remember { SpeechInput(available = false) {} }
