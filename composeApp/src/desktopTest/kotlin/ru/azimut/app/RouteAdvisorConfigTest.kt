package ru.azimut.app

import ru.azimut.app.core.ai.AiConfig
import kotlin.test.Test
import kotlin.test.assertEquals

class RouteAdvisorConfigTest {
    @Test
    fun yandexModelGetsFolderPrefix() {
        val config =
            AiConfig(
                enabled = true,
                apiKey = "secret",
                folderId = "b1g123",
                model = "yandexgpt/latest",
            )
        assertEquals("gpt://b1g123/yandexgpt/latest", config.resolvedModel)
    }

    @Test
    fun explicitModelUriIsKept() {
        val config =
            AiConfig(
                model = "gpt://b1g123/yandexgpt/latest",
                folderId = "other",
            )
        assertEquals("gpt://b1g123/yandexgpt/latest", config.resolvedModel)
    }

    @Test
    fun noFolderKeepsBareModel() {
        assertEquals("yandexgpt/latest", AiConfig().resolvedModel)
    }
}
