package ru.azimut.app

import ru.azimut.app.core.ai.AI_API_KEY_SECRET
import ru.azimut.app.core.model.PoiTypes
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.storage.SettingsStore
import ru.azimut.app.core.sync.SecretStore
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Old settings.json files keep a saved poiTypes set, so new POI types stay invisible
 * after an update unless load() bumps the version. These tests pin the migrations
 * (v1 cache, v2 competition, v3 food/fuel/transport) and their idempotency.
 */
class SettingsStoreTest {
    private var oldHome: String? = null
    private var temp: java.io.File? = null

    @BeforeTest
    fun setUp() {
        oldHome = System.getProperty("user.home")
        temp = Files.createTempDirectory("azimuth-settings").toFile()
        System.setProperty("user.home", temp!!.absolutePath)
        PlatformFiles.ensureDirs()
    }

    @AfterTest
    fun tearDown() {
        System.setProperty("user.home", oldHome)
        temp?.deleteRecursively()
    }

    @Test
    fun plaintextAiKeyIsMigratedToSecretStore() {
        PlatformFiles.writeText(
            "settings.json",
            """{"language":"ru","aiApiKey":"AQVN-secret","poiTypesVersion":4}""",
        )
        val loaded = SettingsStore().load()
        assertTrue(loaded.aiKeySet)
        assertEquals("", loaded.aiApiKey)
        assertEquals("AQVN-secret", SecretStore.loadSecret(AI_API_KEY_SECRET))
        // The rewritten settings.json must not keep the key.
        assertFalse(PlatformFiles.readText("settings.json")!!.contains("AQVN-secret"))
    }

    @Test
    fun versionZeroGetsCacheCompetitionAndCategoryTypes() {
        PlatformFiles.writeText(
            "settings.json",
            """{"language":"ru","poiTypes":["water","shelter"],"poiTypesVersion":0}""",
        )
        val loaded = SettingsStore().load()
        assertTrue(PoiTypes.CACHE in loaded.poiTypes)
        assertTrue(PoiTypes.COMPETITION in loaded.poiTypes)
        assertTrue(PoiTypes.SHOP in loaded.poiTypes)
        assertTrue(PoiTypes.WATER in loaded.poiTypes)
        // v3: these existed as types but were missing from saved sets, hiding imported POIs.
        assertTrue(PoiTypes.FOOD in loaded.poiTypes)
        assertTrue(PoiTypes.FUEL in loaded.poiTypes)
        assertTrue(PoiTypes.TRANSPORT in loaded.poiTypes)
        assertEquals(4, loaded.poiTypesVersion)
    }

    @Test
    fun versionOneGetsCompetitionAndCategoryTypes() {
        PlatformFiles.writeText(
            "settings.json",
            """{"poiTypes":["water","${PoiTypes.CACHE}"],"poiTypesVersion":1}""",
        )
        val loaded = SettingsStore().load()
        assertTrue(PoiTypes.COMPETITION in loaded.poiTypes)
        assertTrue(PoiTypes.CACHE in loaded.poiTypes)
        assertTrue(PoiTypes.FOOD in loaded.poiTypes)
        assertEquals(4, loaded.poiTypesVersion)
    }

    @Test
    fun versionTwoGetsOnlyTheV3Types() {
        PlatformFiles.writeText(
            "settings.json",
            """{"language":"en","poiTypes":["water","shelter"],"poiTypesVersion":2}""",
        )
        val loaded = SettingsStore().load()
        assertEquals(
            setOf("water", "shelter", PoiTypes.FOOD, PoiTypes.SHOP, PoiTypes.FUEL, PoiTypes.TRANSPORT),
            loaded.poiTypes,
        )
        assertEquals(4, loaded.poiTypesVersion)
    }

    @Test
    fun currentVersionIsNotChangedAndSurvivesRoundTrip() {
        val raw = """{"language":"en","poiTypes":["water","shelter"],"poiTypesVersion":4}"""
        PlatformFiles.writeText("settings.json", raw)

        val first = SettingsStore().load()
        val second = SettingsStore().load()
        assertEquals(first, second)
        assertEquals(setOf("water", "shelter"), first.poiTypes)
        assertEquals(4, first.poiTypesVersion)
        // load() must not rewrite the file: no migration happened.
        assertEquals(raw, PlatformFiles.readText("settings.json"))

        // Saving a migrated file keeps its content stable on the next load.
        SettingsStore().save(first)
        assertEquals(first, SettingsStore().load())
    }

    @Test
    fun emptyPoiTypesBecomeDefaults() {
        PlatformFiles.writeText("settings.json", """{"poiTypes":[],"poiTypesVersion":0}""")
        val loaded = SettingsStore().load()
        assertEquals(PoiTypes.defaults, loaded.poiTypes)
        assertEquals(4, loaded.poiTypesVersion)
    }
}
