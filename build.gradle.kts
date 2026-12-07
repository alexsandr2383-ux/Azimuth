plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
}

// Dependency lockfiles are not enabled: Compose Desktop resolves an OS-specific artifact
// (desktop-jvm-<os>-<arch>), so one lockfile cannot cover Windows and Linux CI. Artifact
// checksums in gradle/verification-metadata.xml pin the supply chain on every platform instead.

