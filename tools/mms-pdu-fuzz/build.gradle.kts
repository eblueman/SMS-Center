plugins {
    java
}

group = "com.eblueman.smscenter"
version = "0.1.0-SNAPSHOT"

val androidSdkRoot = System.getenv("ANDROID_HOME")
    ?: System.getenv("ANDROID_SDK_ROOT")
    ?: throw GradleException("ANDROID_HOME or ANDROID_SDK_ROOT must point to Android SDK 36")

val androidJar = file("$androidSdkRoot/platforms/android-36/android.jar")
if (!androidJar.isFile) {
    throw GradleException("Android API 36 compile SDK not found: $androidJar")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

sourceSets {
    main {
        // Compile the production parser sources directly; never maintain a fuzz-only copy.
        java.srcDir(file("../../core/mms-pdu/src/main/java"))
    }
    test {
        resources.srcDir(layout.buildDirectory.dir("generated/junit-config"))
    }
}

repositories {
    // Robolectric's AndroidX Test dependencies are published to Google's Maven repository.
    google()
    mavenCentral()
}

// The Java plugin does not unpack Android AAR artifacts like the Android Gradle Plugin.
// Robolectric's API 36 sandbox requires AndroidX Test Monitor and its tracing runtime.
val androidXTestMonitorAar by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
val androidXTracingAar by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
val androidXTestMonitorJar = layout.buildDirectory.file(
    "robolectric-aar/androidx-test-monitor-1.8.0.jar"
)
val androidXTracingJar = layout.buildDirectory.file(
    "robolectric-aar/androidx-tracing-1.1.0.jar"
)
val extractAndroidXTestRuntimeAars = tasks.register<Copy>("extractAndroidXTestRuntimeAars") {
    from({ zipTree(androidXTestMonitorAar.singleFile) }) {
        include("classes.jar")
        rename { androidXTestMonitorJar.get().asFile.name }
    }
    from({ zipTree(androidXTracingAar.singleFile) }) {
        include("classes.jar")
        rename { androidXTracingJar.get().asFile.name }
    }
    into(layout.buildDirectory.dir("robolectric-aar"))
}

dependencies {
    add(androidXTestMonitorAar.name, "androidx.test:monitor:1.8.0@aar")
    add(androidXTracingAar.name, "androidx.tracing:tracing:1.1.0@aar")
    testRuntimeOnly(files(androidXTestMonitorJar, androidXTracingJar))

    // Compile-only SDK stubs. Runtime Android classes are supplied by Robolectric's
    // instrumented framework jar inside its sandbox, not by this mockable android.jar.
    compileOnly(files(androidJar))
    testCompileOnly(files(androidJar))
    // Robolectric's JUnit Platform discovery resolves @Config's Android type defaults
    // in the host classloader. Actual tests still run with Robolectric's instrumented jar.
    testRuntimeOnly("org.robolectric:android-all:16-robolectric-13921718-2")

    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.robolectric:robolectric:4.19-beta-1")
    testImplementation("org.robolectric:junit-platform:4.19-beta-1")
    // Robolectric JUnit Platform startup resolves InstrumentationRegistry from AndroidX Test Monitor.
    testRuntimeOnly("androidx.test:monitor:1.8.0")
    testImplementation("com.code-intelligence:jazzer-junit:0.30.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.14.4")
}

val fuzzArtifactDir = System.getenv("MMS_FUZZ_ARTIFACT_DIR")
    ?: layout.buildDirectory.dir("jazzer").get().asFile.absolutePath

tasks.test {
    dependsOn(extractAndroidXTestRuntimeAars)
    useJUnitPlatform()
    workingDir = projectDir
    maxHeapSize = "1024m"
    environment("MMS_FUZZ_ARTIFACT_DIR", fuzzArtifactDir)
    systemProperty("mms.fuzz.corpus", file("corpus").absolutePath)
    testLogging {
        events("passed", "failed", "skipped", "standardOut", "standardError")
        showStandardStreams = true
    }
}
