package ru.azimut.app

import ru.azimut.app.core.export.ExportCleanup
import kotlin.test.Test
import kotlin.test.assertEquals

class ExportCleanupTest {
    private val sizes = mapOf("export/a.mbtiles" to 100L, "maps/a.mbtiles" to 100L, "export/b.mbtiles" to 50L, "maps/b.mbtiles" to 50L)
    private val hashes = mapOf("export/a.mbtiles" to "same", "maps/a.mbtiles" to "same", "export/b.mbtiles" to "one", "maps/b.mbtiles" to "two")

    @Test
    fun findsOnlyExactDuplicates() {
        val result =
            ExportCleanup.duplicatesByName(
                exports = listOf("export/a.mbtiles", "export/b.mbtiles", "export/c.mbtiles"),
                maps = listOf("maps/a.mbtiles", "maps/b.mbtiles"),
                sizeOf = { sizes[it] ?: 0L },
                hashOf = { hashes[it] },
            )
        assertEquals(1, result.size)
        assertEquals("a.mbtiles", result.single().name)
        assertEquals(100L, result.single().bytes)
    }

    @Test
    fun ignoresMissingMapAndDifferentSize() {
        val result =
            ExportCleanup.duplicatesByName(
                exports = listOf("export/missing.mbtiles", "export/size.mbtiles"),
                maps = listOf("maps/size.mbtiles"),
                sizeOf = { path -> if (path == "export/size.mbtiles") 10L else 20L },
                hashOf = { "same" },
            )
        assertEquals(emptyList(), result)
    }
}
