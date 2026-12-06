package ru.azimut.app.core.platform

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

actual object PlatformSpeech {
    actual val available: Boolean = true

    private var recognizer: SpeechRecognizer? = null

    actual fun start(
        language: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        val context = AndroidApp.context
        recognizer?.destroy()
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        sr.setRecognitionListener(
            object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val matches =
                        results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            .orEmpty()
                    val best = matches.firstOrNull()
                    if (best.isNullOrBlank()) {
                        onError("Не разобрал команду, повторите.")
                    } else {
                        onResult(best)
                    }
                    release()
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit

                override fun onReadyForSpeech(params: Bundle?) = Unit

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) = Unit

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    Log.w("PlatformSpeech", "recognition error $error")
                    onError(
                        when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "Не разобрал команду, повторите."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Ничего не услышал."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нет доступа к микрофону."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                            -> "Голос офлайн недоступен — нужен языковой пакет или сеть."
                            else -> "Ошибка распознавания ($error)."
                        },
                    )
                    release()
                }

                override fun onEvent(
                    eventType: Int,
                    params: Bundle?,
                ) = Unit

                private fun release() {
                    sr.destroy()
                    if (recognizer === sr) recognizer = null
                }
            },
        )
        val intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
        sr.startListening(intent)
    }

    actual fun stop() {
        recognizer?.let {
            runCatching { it.stopListening() }
        }
    }
}
