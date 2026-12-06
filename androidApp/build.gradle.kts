import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

/**
 * The Android application shell: manifest, resources, assets, signing and R8. All code lives in
 * `:composeApp` (Kotlin Multiplatform library); AGP 9 does not allow the KMP plugin and
 * `com.android.application` in one module.
 */
fun appInfo(name: String): String {
    val text = file("../composeApp/src/commonMain/kotlin/ru/azimut/app/AppInfo.kt").readText()
    val match =
        Regex("""const val $name\s*=\s*"?([^"\s]+)"?""").find(text)
            ?: error("AppInfo.$name not found")
    return match.groupValues[1]
}

android {
    namespace = "ru.azimut.app"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "ru.azimut.app"
        minSdk = 26
        targetSdk = 37
        versionCode = appInfo("VERSION_CODE").toInt()
        versionName = appInfo("VERSION")
        // Phones only: x86/x86_64 MapLibre natives are ~27 MB of the APK.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // BRouter profiles are shared with the desktop build of :composeApp.
    sourceSets["main"].assets.srcDirs(file("../composeApp/src/sharedAssets"))

    // MapLibre reads glyph PBFs through the asset file descriptor: keep them uncompressed.
    androidResources {
        noCompress += "pbf"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Release signing: keystore.properties (local, git-ignored) or env vars (CI secrets).
    //   storeFile=..\azimut-release.jks  storePassword=...  keyAlias=azimut  keyPassword=...
    val signingProps =
        Properties().apply {
            val f = rootProject.file("keystore.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }

    fun signing(
        key: String,
        env: String,
    ): String? =
        signingProps.getProperty(key) ?: System.getenv(env)
    val releaseStore = signing("storeFile", "KEYSTORE_FILE")
    signingConfigs {
        if (releaseStore != null) {
            create("release") {
                storeFile = rootProject.file(releaseStore)
                storePassword = signing("storePassword", "KEYSTORE_PASSWORD")
                keyAlias = signing("keyAlias", "KEY_ALIAS")
                keyPassword = signing("keyPassword", "KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                rootProject.file("composeApp/proguard-rules.pro"),
            )
            if (releaseStore != null) signingConfig = signingConfigs.getByName("release")
        }
        // Debug uses the release key, so a test build installs over the release one and vice versa.
        getByName("debug") {
            if (releaseStore != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    testOptions {
        unitTests {
            // Robolectric needs the merged resources/manifest of this module.
            isIncludeAndroidResources = true
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":composeApp"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.maplibre.android.sdk)
    // Robolectric covers the Android-only paths: widget guard, foreground service.
    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.7.0")
}
detekt {
    config.setFrom(rootProject.file("config/detekt.yml"))
    source.setFrom("src/main/kotlin", "src/test/kotlin")
    parallel = true
}
