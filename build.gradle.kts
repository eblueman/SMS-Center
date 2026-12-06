plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.androidx.room) apply false
    id("org.cyclonedx.bom") version "3.6.1"
}

// Keep the published app identity explicit in every project component emitted by CycloneDX.
val sbomScope = providers.gradleProperty("sbomScope").orElse("runtime").get()
if (sbomScope !in setOf("runtime", "full")) {
    throw GradleException("Unsupported sbomScope '$sbomScope'; expected 'runtime' or 'full'")
}

allprojects {
    group = "com.eblueman.smscenter"
    version = "0.1.0-alpha01"

    dependencyLocking {
        lockAllConfigurations()
    }

    tasks.withType<org.cyclonedx.gradle.CyclonedxDirectTask>().configureEach {
        // Runtime SBOM models the Release artifact boundary. The full SBOM is a
        // separate inventory that deliberately includes tests and build tooling.
        includeConfigs = if (sbomScope == "runtime") {
            listOf("releaseRuntimeClasspath", "runtimeClasspath")
        } else {
            emptyList()
        }
        skipConfigs = if (sbomScope == "runtime") {
            listOf("(?i).*test.*")
        } else {
            emptyList()
        }
        includeBuildEnvironment = sbomScope == "full"
        includeMetadataResolution = true
        includeLicenseText = true
        failOnUnresolvedDependencies = true

        jsonOutput.set(project.layout.buildDirectory.file("reports/cyclonedx-$sbomScope/bom.json"))
        xmlOutput.set(project.layout.buildDirectory.file("reports/cyclonedx-$sbomScope/bom.xml"))
    }
}

// :core is only the implicit parent of :core:* projects; it has no build artifact
// or dependency configurations of its own and must not become an aggregate component.
project(":core") {
    tasks.named("cyclonedxDirectBom") {
        enabled = false
    }
}
