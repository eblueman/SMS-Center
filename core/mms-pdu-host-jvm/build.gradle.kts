plugins {
    id("java-library")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

val androidSdk = System.getenv("ANDROID_HOME")
    ?: System.getenv("ANDROID_SDK_ROOT")
    ?: throw GradleException("ANDROID_HOME or ANDROID_SDK_ROOT is required to compile against the Android SDK API surface")
val androidJar = file("$androidSdk/platforms/android-36/android.jar")
if (!androidJar.isFile) {
    throw GradleException("Android API 36 android.jar not found at: $androidJar")
}

sourceSets {
    main {
        java {
            // Compile the actual production sources; do not copy parser classes into this module.
            srcDir("../mms-pdu/src/main/java")
            include("com/eblueman/smscenter/mms/**/*.java")
            // Composer is Android-runtime-only and is not reachable from either parser entry point.
            exclude("com/eblueman/smscenter/mms/pdu/PduComposer.java")
        }
    }
}

dependencies {
    // Compile-only: the host runtime and tests must not receive Android framework classes.
    compileOnly(files(androidJar))
    testCompileOnly(files(androidJar))
    testImplementation(libs.junit)
}

tasks.test {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
    }
}
