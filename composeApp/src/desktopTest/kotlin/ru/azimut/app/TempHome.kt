package ru.azimut.app

import java.io.File
import java.nio.file.Files

/**
 * Runs [block] with `user.home` pointed at a temporary directory, so [PlatformFiles] resolves
 * NavData inside it instead of the real Documents/Azimut folder.
 */
internal fun withTempHome(block: (File) -> Unit) {
    val oldHome = System.getProperty("user.home")
    val temp = Files.createTempDirectory("azimuth-sync").toFile()
    System.setProperty("user.home", temp.absolutePath)
    try {
        block(temp)
    } finally {
        System.setProperty("user.home", oldHome)
        temp.deleteRecursively()
    }
}
