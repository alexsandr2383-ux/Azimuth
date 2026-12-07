package ru.azimut.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ru.azimut.app.core.ai.AiProvider
import ru.azimut.app.core.ai.AiProviders
import ru.azimut.app.core.model.AppSettings
import ru.azimut.app.core.sync.SecretStore
import ru.azimut.app.ui.components.DropdownRow
import ru.azimut.app.ui.components.SwitchRow
import ru.azimut.app.ui.tr

/** Cloud AI settings, moved out of the regular Settings screen into Developer tools. */
@Composable
internal fun AiSettingsSection(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
) {
    val provider = AiProviders.byId(settings.aiProvider)
    var keyDialogProvider by remember { mutableStateOf<AiProvider?>(null) }
    DropdownRow(
        tr("Сервис", "Provider"),
        AiProviders.all.map { it.id to it.title(settings.language) },
        provider.id,
    ) { id ->
        val next = AiProviders.byId(id)
        onSettingsChange(
            settings.copy(
                aiProvider = id,
                aiBaseUrl = next.baseUrl,
                aiModel = next.model,
                aiFolderId = if (next.needsFolder) settings.aiFolderId else "",
            ),
        )
        // First connection: ask for the key right away instead of leaving the user
        // to guess where it goes. Ollama needs no key.
        if (next.id != AiProviders.ollama.id && SecretStore.loadSecret(next.secretSlot()).isNullOrBlank()) {
            keyDialogProvider = next
        }
    }
    SwitchRow(
        tr("Облачный советник", "Cloud advisor"),
        settings.aiEnabled,
        { onSettingsChange(settings.copy(aiEnabled = it)) },
        tr("облако по ключу; без ключа — офлайн-шаблон", "cloud via key; else offline template"),
    )
    Text(
        provider.keyHint(settings.language),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val uriHandler = LocalUriHandler.current
    if (provider.keyUrl.isNotBlank()) {
        TextButton(onClick = { runCatching { uriHandler.openUri(provider.keyUrl) } }) {
            Text(tr("Получить ключ →", "Get key →"))
        }
    }
    var keyDraft by remember(provider.id) { mutableStateOf("") }
    var keyVersion by remember { mutableStateOf(0) }
    var keySetForProvider by remember(provider.id, keyVersion) {
        mutableStateOf(!SecretStore.loadSecret(provider.secretSlot()).isNullOrBlank())
    }
    if (provider.id == AiProviders.ollama.id) {
        Text(
            tr("Локальной Ollama ключ не нужен — только адрес ПК.", "Local Ollama needs no key, only the PC address."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        OutlinedTextField(
            value = keyDraft,
            onValueChange = { keyDraft = it },
            label = { Text(tr("API-ключ (${provider.title(settings.language)})", "API key (${provider.title(settings.language)})")) },
            placeholder = {
                if (keySetForProvider) Text(tr("ключ уже задан", "a key is already set"))
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = {
                    SecretStore.saveSecret(provider.secretSlot(), keyDraft.trim())
                    keyDraft = ""
                    keyVersion++
                    keySetForProvider = true
                    onSettingsChange(settings.copy(aiKeySet = true))
                },
                enabled = keyDraft.isNotBlank(),
            ) { Text(tr("Сохранить ключ", "Save key")) }
            if (keySetForProvider) {
                TextButton(
                    onClick = {
                        SecretStore.deleteSecret(provider.secretSlot())
                        keyVersion++
                        keySetForProvider = false
                        onSettingsChange(settings.copy(aiKeySet = false))
                    },
                ) { Text(tr("Удалить ключ", "Delete key")) }
            }
        }
    }
    OutlinedTextField(
        value = settings.aiBaseUrl,
        onValueChange = { onSettingsChange(settings.copy(aiBaseUrl = it)) },
        label = { Text(tr("Base URL (OpenAI-совместимый)", "Base URL (OpenAI-compatible)")) },
        singleLine = true,
    )
    OutlinedTextField(
        value = settings.aiModel,
        onValueChange = { onSettingsChange(settings.copy(aiModel = it)) },
        label = { Text(tr("Модель", "Model")) },
        singleLine = true,
    )
    if (provider.needsFolder) {
        OutlinedTextField(
            value = settings.aiFolderId,
            onValueChange = { onSettingsChange(settings.copy(aiFolderId = it)) },
            label = { Text(tr("Folder ID (Yandex Cloud)", "Folder ID (Yandex Cloud)")) },
            singleLine = true,
        )
    }
    Text(
        tr(
            "Бесплатные пресеты выбраны по умолчанию: Gemini, Groq, OpenRouter, GitHub Models. " +
                "Ключ хранится отдельно для каждого сервиса, так что можно переключаться и пробовать. " +
                "Без ключа советник работает офлайн-шаблоном.",
            "Free presets are selected by default: Gemini, Groq, OpenRouter, GitHub Models. " +
                "The key is stored per service, so you can switch and try. Without a key the " +
                "advisor uses the offline template.",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    keyDialogProvider?.let { pending ->
        ProviderKeyDialog(
            provider = pending,
            language = settings.language,
            onSave = { key ->
                SecretStore.saveSecret(pending.secretSlot(), key)
                keyVersion++
                keyDialogProvider = null
                onSettingsChange(settings.copy(aiKeySet = true, aiEnabled = true))
            },
            onDismiss = { keyDialogProvider = null },
        )
    }
}

/** Full-screen dialog used by Developer tools; scrolls because the provider list is long. */
@Composable
internal fun AiSettingsDialog(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("ИИ / Советник", "AI advisor")) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                AiSettingsSection(settings, onSettingsChange)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Закрыть", "Close")) }
        },
    )
}

/** First-connection prompt: link to the provider's key page, key field and save in one place. */
@Composable
private fun ProviderKeyDialog(
    provider: AiProvider,
    language: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(provider.id) { mutableStateOf("") }
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Ключ для ", "Key for ") + provider.title(language)) },
        text = {
            Column {
                Text(
                    provider.keyHint(language),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (provider.keyUrl.isNotBlank()) {
                    TextButton(onClick = { runCatching { uriHandler.openUri(provider.keyUrl) } }) {
                        Text(tr("Открыть сайт с ключом →", "Open the key page →"))
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text(tr("API-ключ", "API key")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                Text(
                    tr(
                        "Ключ сохранится только на этом устройстве.",
                        "The key is stored on this device only.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = draft.isNotBlank(), onClick = { onSave(draft.trim()) }) {
                Text(tr("Сохранить", "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Позже", "Later")) }
        },
    )
}
