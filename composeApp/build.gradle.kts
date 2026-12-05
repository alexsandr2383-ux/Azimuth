import java.security.MessageDigest
import java.util.Properties

import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

fun appInfo(name: String): String {
    val text = file("src/commonMain/kotlin/ru/azimut/app/AppInfo.kt").readText()
    val match = Regex("""const val $name\s*=\s*"?([^"\s]+)"?""").find(text)
        ?: error("AppInfo.$name not found in src/commonMain/kotlin/ru/azimut/app/AppInfo.kt")
    return match.groupValues[1]
}

val brouterJar = file("libs/brouter-1.7.10-ro.jar")
val brouterChecksum = file("libs/brouter-1.7.10-ro.jar.sha256")
val verifyBrouterJar by tasks.registering {
    inputs.file(brouterJar)
    inputs.file(brouterChecksum)
    doLast {
        val expected = brouterChecksum.readText().trim().substringBefore(' ').lowercase()
        val actual = MessageDigest.getInstance("SHA-256").digest(brouterJar.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(expected == actual) { "BRouter jar checksum mismatch: expected $expected, got $actual" }
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    dependsOn(verifyBrouterJar)
}

kotlin {
    // expect/actual classes are still marked Beta by Kotlin; the project relies on them on purpose.
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // iOS is not a target: the owner does not need it, and no iosMain sources exist.

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                // The Compose Multiplatform accessor is deprecated (pinned to 1.7.3 and no longer updated); the icon set itself is a standalone vector artifact.
                implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
                implementation(compose.ui)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.datetime)
            }
        }
        // Both targets are JVM: actual implementations that only use java.* live here once instead
        // of two byte-identical copies (Backup, ZipKml, ZipKmlWriter, SegmentDownloader, PlatformText).
        val jvmMain by creating {
            dependsOn(commonMain)
        }
        val androidMain by getting {
            dependsOn(jvmMain)
            dependencies {
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.core.ktx)
                implementation(libs.kotlinx.coroutines.android)
                implementation(libs.maplibre.android.sdk)
                implementation(files(brouterJar))
            }
        }
        val desktopMain by getting {
            dependsOn(jvmMain)
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.sqlite.jdbc)
                implementation(libs.jserialcomm)
                implementation(files(brouterJar))
            }
        }
        val desktopTest by getting {
            @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
            dependencies {
                implementation(kotlin("test"))
                // Compose UI tests for the map dialogs (runComposeUiTest).
                implementation(compose.uiTest)
                implementation(compose.desktop.currentOs)
            }
        }
    }
    // KMP Android library target (AGP 9): the application shell lives in :androidApp.
    androidLibrary {
        namespace = "ru.azimut.app.shared"
        compileSdk = 37
        minSdk = 26
    }
}


compose.desktop {
    application {
        mainClass = "ru.azimut.app.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Azimuth"
            packageVersion = appInfo("VERSION")
            description = "Azimuth - offline navigation for enduro and hiking"
            vendor = "Sklyarov Aleksandr Mikhailovich"
            // java.sql is needed by sqlite-jdbc (.mbtiles); jlink drops it otherwise.
            modules("java.sql")
            windows {
                iconFile.set(project.file("src/desktopMain/resources/icon.ico"))
            }
        }
    }
}


detekt {
    config.setFrom(rootProject.file("config/detekt.yml"))
    source.setFrom(
        "src/commonMain/kotlin",
        "src/androidMain/kotlin",
        "src/desktopMain/kotlin",
        "src/desktopTest/kotlin",
    )
    parallel = true
}

ktlint {
    // The Gradle plugin's default engine (1.0.1) cannot parse Kotlin 2.1 sources.
    version.set("1.5.0")
    filter {
        exclude { it.file.path.contains("build") }
    }
}

// KMP JVM resources do not always reach the desktop jar through the source set alone; put the
// shared BRouter profiles next to the classes explicitly.
tasks.named<Jar>("desktopJar") {
    from("src/sharedAssets")
}

// The routing tests read BRouter profiles from src/sharedAssets; Gradle does not put that
// directory on the test runtime classpath by itself.
tasks.named<Test>("desktopTest") {
    classpath += files("src/sharedAssets")
    // Keep test logging out of the real NavData/logs/azimut.log.
    systemProperty("azimut.logDir", layout.buildDirectory.dir("test-logs").get().asFile.absolutePath)
}
