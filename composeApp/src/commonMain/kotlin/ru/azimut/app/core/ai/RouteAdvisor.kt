package ru.azimut.app.core.ai

import ru.azimut.app.core.routing.RouteResult
import ru.azimut.app.core.model.formatDistance
import ru.azimut.app.core.routing.formatRouteDuration
import ru.azimut.app.core.text.UiLanguage

/** SecretStore slot for the cloud advisor API key (never written to settings.json). */
const val AI_API_KEY_SECRET = "ai-key"

/** Configuration for the optional cloud advisor. */
data class AiConfig(
    val enabled: Boolean = false,
    val apiKey: String = "",
    val baseUrl: String = "https://ai.api.cloud.yandex.net/v1",
    val model: String = "yandexgpt/latest",
    val folderId: String = "",
) {
    /**
     * YandexGPT (OpenAI-compatible endpoint) expects the folder inside the model URI:
     * `gpt://<folder>/yandexgpt/latest`. Other providers keep the bare model name.
     */
    val resolvedModel: String
        get() =
            if (folderId.isNotBlank() && !model.startsWith("gpt://")) {
                "gpt://$folderId/$model"
            } else {
                model
            }
}

enum class AdvisorSource { OFFLINE, CLOUD }

data class AdvisorAnswer(
    val text: String,
    val source: AdvisorSource,
    /** Set when the cloud answer could not be used; the offline brief is shown instead. */
    val failure: CloudFailure? = null,
)

/**
 * Route advisor: a deterministic offline brief (always works) plus an optional cloud LLM answer.
 * The LLM only comments on metrics the router already computed — it never invents roads or numbers.
 */
object RouteAdvisor {
    private val SYSTEM: String
        get() =
            if (UiLanguage.en) {
                "You are an advisor for offline navigation on enduro rides and hikes. Answer briefly " +
                    "(3–6 lines), in English, only about the facts you were given. Do not invent " +
                    "coordinates, roads or numbers."
            } else {
                "Ты — советник офлайн-навигации для эндуро/пеших походов. Отвечай кратко (3–6 строк), " +
                    "по-русски, только по фактам, которые тебе дали. Не выдумывай координаты, дороги и числа."
            }

    suspend fun advise(
        route: RouteResult,
        profileLabel: String,
        config: AiConfig?,
    ): AdvisorAnswer {
        val brief = offlineBrief(route, profileLabel)
        if (config != null && config.enabled && config.apiKey.isNotBlank()) {
            val cloud =
                CloudLlm.chat(
                    baseUrl = config.baseUrl,
                    apiKey = config.apiKey,
                    model = config.resolvedModel,
                    system = SYSTEM,
                    user =
                        brief +
                            if (UiLanguage.en) {
                                "\n\nExplain the risks of this route and what to take."
                            } else {
                                "\n\nОбъясни риски этого маршрута и что взять с собой."
                            },
                )
            return when (cloud) {
                is CloudReply.Ok -> AdvisorAnswer(cloud.text.trim(), AdvisorSource.CLOUD)
                is CloudReply.Failed -> AdvisorAnswer(brief, AdvisorSource.OFFLINE, cloud.reason)
            }
        }
        return AdvisorAnswer(brief, AdvisorSource.OFFLINE)
    }

    fun offlineBrief(
        route: RouteResult,
        profileLabel: String,
    ): String {
        val en = UiLanguage.en
        val dist = formatDistance(route.distanceMeters.toDouble())
        val time = formatRouteDuration(route.timeSeconds)
        val parts = mutableListOf<String>()
        if (route.trailCount > 0) {
            parts +=
                if (en) {
                    "trail ${route.trailCount} (${formatDistance(route.trailMeters.toDouble())})"
                } else {
                    "тропа ${route.trailCount} (${formatDistance(route.trailMeters.toDouble())})"
                }
        }
        if (route.restrictedMeters > 0) {
            parts +=
                if (en) {
                    "motor restriction ${formatDistance(route.restrictedMeters.toDouble())}"
                } else {
                    "запрет для мото ${formatDistance(route.restrictedMeters.toDouble())}"
                }
        }
        if (route.fordCount > 0) parts += if (en) "fords ${route.fordCount}" else "броды ${route.fordCount}"
        if (route.maxGradePercent >= 20) {
            parts += if (en) "steep up to ${route.maxGradePercent}%" else "уклон до ${route.maxGradePercent}%"
        }
        val risk = parts.joinToString("; ")
        val header =
            if (en) {
                "Route $dist · $time · $profileLabel"
            } else {
                "Маршрут $dist · $time · $profileLabel"
            }
        val risks = if (risk.isEmpty()) (if (en) "no notable hazards." else "особых препятствий нет.") else risk + "."
        val gear =
            if (en) {
                "Take: water, power bank, offline maps (already on board), first aid."
            } else {
                "Взять: воду, power bank, аптечку; карты уже офлайн."
            }
        return "$header.\n$risks\n$gear"
    }
}
