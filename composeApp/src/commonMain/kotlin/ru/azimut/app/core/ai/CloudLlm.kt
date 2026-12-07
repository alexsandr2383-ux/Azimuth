package ru.azimut.app.core.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import ru.azimut.app.core.platform.PlatformHttp

/** Why the cloud answer was not used; the UI turns this into a short explanation. */
enum class CloudFailure {
    /** No key/model configured. */
    DISABLED,
    NO_NETWORK,
    UNAUTHORIZED,
    RATE_LIMIT,
    SERVER,
    EMPTY,

    /** The request did not finish in time (UI-side timeout). */
    TIMEOUT,
}

sealed interface CloudReply {
    data class Ok(
        val text: String,
    ) : CloudReply

    data class Failed(
        val reason: CloudFailure,
    ) : CloudReply
}

/** Minimal OpenAI-compatible chat client (works with YandexGPT, OpenAI, Groq, Mistral…). */
object CloudLlm {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * One completion. [baseUrl] is the provider base, e.g. `https://ai.api.cloud.yandex.net/v1`
     * (YandexGPT) or `https://api.openai.com/v1`. A failure carries the reason instead of a
     * silent null, so the advisor can say "no network" or "key rejected" instead of guessing.
     */
    suspend fun chat(
        baseUrl: String,
        apiKey: String,
        model: String,
        system: String,
        user: String,
    ): CloudReply {
        if (apiKey.isBlank() || model.isBlank()) return CloudReply.Failed(CloudFailure.DISABLED)
        val url = baseUrl.trimEnd('/') + "/chat/completions"
        val body =
            buildJsonObject {
                put("model", model)
                put("temperature", 0.4)
                put(
                    "messages",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", "system")
                                put("content", system)
                            },
                        )
                        add(
                            buildJsonObject {
                                put("role", "user")
                                put("content", user)
                            },
                        )
                    },
                )
            }
        val resp =
            PlatformHttp.request(
                "POST",
                url,
                headers =
                    mapOf(
                        "Content-Type" to "application/json",
                        "Authorization" to "Bearer $apiKey",
                    ),
                body = json.encodeToString(JsonObject.serializer(), body).toByteArray(Charsets.UTF_8),
            ) ?: return CloudReply.Failed(CloudFailure.NO_NETWORK)
        when {
            resp.status == 401 || resp.status == 403 -> return CloudReply.Failed(CloudFailure.UNAUTHORIZED)
            resp.status == 429 -> return CloudReply.Failed(CloudFailure.RATE_LIMIT)
            resp.status !in 200..299 -> return CloudReply.Failed(CloudFailure.SERVER)
        }
        val text =
            runCatching {
                val root = json.parseToJsonElement(resp.body.toString(Charsets.UTF_8)).jsonObject
                root["choices"]
                    ?.jsonArray
                    ?.firstOrNull()
                    ?.jsonObject
                    ?.get("message")
                    ?.jsonObject
                    ?.get("content")
                    ?.jsonPrimitive
                    ?.contentOrNull
            }.getOrNull()
        if (text.isNullOrBlank()) return CloudReply.Failed(CloudFailure.EMPTY)
        return CloudReply.Ok(text)
    }
}
