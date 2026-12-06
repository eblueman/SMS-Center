plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.androidx.room) apply false
    id("org.cyclonedx.bom") version "3.6.1"
}

// Lock every resolvable project configuration when --write-locks is used.
// Lock state is committed per project after the first reviewed CI generation.
allprojects {
    dependencyLocking {
        lockAllConfigurations()
    }

    tasks.withType<org.cyclonedx.gradle.CyclonedxDirectTask>().configureEach {
        // Include app, test and buildscript dependencies in the inventory.
        includeBuildEnvironment = true
        includeMetadataResolution = true
        includeLicenseText = true
        failOnUnresolvedDependencies = true
    }
}
