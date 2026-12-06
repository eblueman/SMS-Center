buildscript {
    // The full-project SBOM includes the root plugin classpath. Keep overrides
    // limited to this buildscript classpath; do not alter app runtime resolution.
    configurations.classpath {
        // Project dependencyLocking does not cover buildscript configurations.
        // Lock the root script/plugin classpath separately in buildscript-gradle.lockfile.
        resolutionStrategy.activateDependencyLocking()
        resolutionStrategy.eachDependency {
            val patchedVersion = when ("${requested.group}:${requested.name}") {
                "com.google.guava:guava" -> "33.7.2-jre"
                "org.apache.commons:commons-lang3" -> "3.18.0"
                "org.apache.httpcomponents:httpclient" ->
                    if (requested.version == "4.5.6") "4.5.14" else null
                "org.bouncycastle:bcpkix-jdk18on",
                "org.bouncycastle:bcprov-jdk18on" -> "1.85"
                "org.jdom:jdom2" -> "2.0.6.1"
                "org.bitbucket.b_c:jose4j" -> "0.9.6"
                else -> null
            }
            if (patchedVersion != null) {
                useVersion(patchedVersion)
                because("Use patched versions for build-tool advisories tracked in Issue #66")
            }
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.androidx.room) apply false
    id("org.cyclonedx.bom") version "3.6.1"
}

// Apply patched versions only to the configurations proven to contain the
// vulnerable tool dependencies. Runtime and ordinary application classpaths
// are intentionally excluded.
subprojects {
    configurations.configureEach {
        if (name in setOf(
                "androidLintTool",
                "kspDebugKotlinProcessorClasspath",
                "kspReleaseKotlinProcessorClasspath",
                "_agp_internal_debug_kspClasspath",
                "_agp_internal_release_kspClasspath"
            )
        ) {
            resolutionStrategy.eachDependency {
                val patchedVersion = when ("${requested.group}:${requested.name}") {
                    "com.google.guava:guava" -> "33.7.2-jre"
                    "org.apache.commons:commons-lang3" -> "3.18.0"
                    "org.apache.httpcomponents:httpclient" ->
                    if (requested.version == "4.5.6") "4.5.14" else null
                    "org.bouncycastle:bcpkix-jdk18on",
                    "org.bouncycastle:bcprov-jdk18on" -> "1.85"
                    "org.jdom:jdom2" -> "2.0.6.1"
                    "org.bitbucket.b_c:jose4j" -> "0.9.6"
                    else -> null
                }
                if (patchedVersion != null) {
                    useVersion(patchedVersion)
                    because("Use patched versions for build-tool advisories tracked in Issue #66")
                }
            }
        }
    }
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
