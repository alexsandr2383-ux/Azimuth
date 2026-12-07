package ru.azimut.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.azimut.app.core.platform.PlatformFiles
import ru.azimut.app.core.storage.Backup
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Backup round-trip on the desktop implementation: a snapshot must restore the files it captured,
 * and a malicious archive must not write outside the NavData root (zip-slip).
 */
class BackupRestoreTest {
    private fun withTempHome(block: (File) -> Unit) {
        val oldHome = System.getProperty("user.home")
        val temp = Files.createTempDirectory("azimuth-backup").toFile()
        System.setProperty("user.home", temp.absolutePath)
        try {
            block(temp)
        } finally {
            System.setProperty("user.home", oldHome)
            temp.deleteRecursively()
        }
    }

    @Test
    fun `backup captures files and restore brings them back`() {
        withTempHome {
            PlatformFiles.ensureDirs()
            val points = """[{"id":"a"}]"""
            PlatformFiles.writeText("points.json", points)
            PlatformFiles.writeText("settings.json", """{"language":"en"}""")
            PlatformFiles.writeText("tracks/index.json", "[]")

            val name = Backup.create()
            assertNotNull("backup must be created", name)
            assertTrue("snapshot listed", Backup.list().any { it.name == name })

            assertTrue(PlatformFiles.delete("points.json"))
            assertTrue(PlatformFiles.writeText("settings.json", "changed").let { true })

            assertTrue("restore must succeed", Backup.restore(name!!))
            assertEquals(points, PlatformFiles.readText("points.json"))
            assertEquals("""{"language":"en"}""", PlatformFiles.readText("settings.json"))
        }
    }

    @Test
    fun `broken or partial archives are not listed`() {
        withTempHome {
            PlatformFiles.ensureDirs()
            val backups = File(PlatformFiles.navDataRoot(), "backups").apply { mkdirs() }
            File(backups, "half.zip.tmp").writeText("interrupted")
            File(backups, "half.zip").writeText("not a zip")
            assertTrue(Backup.list().isEmpty())
            assertFalse(Backup.restore("half.zip"))
        }
    }

    @Test
    fun `restore rejects path traversal entries`() {
        withTempHome { temp ->
            PlatformFiles.ensureDirs()
            PlatformFiles.writeText("points.json", "[]")
            val outside = File(temp, "Documents/Azimut/evil.txt")
            val root = File(PlatformFiles.navDataRoot())

            val evil = File(root, "backups/evil.zip")
            evil.parentFile.mkdirs()
            ZipOutputStream(evil.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("../evil.txt"))
                zip.write("pwned".toByteArray())
                zip.closeEntry()
            }

            assertTrue("restore itself succeeds", Backup.restore("evil.zip"))
            assertFalse("zip-slip entry must not escape NavData", outside.exists())
        }
    }
}
