import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.5.0"
    id("org.jetbrains.compose") version "1.13.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-opt-in=kotlin.time.ExperimentalTime")
        freeCompilerArgs.add("-opt-in=kotlinx.serialization.ExperimentalSerializationApi")
    }
}

repositories {
    google()
    mavenCentral()
}

dependencies {
    implementation(compose.desktop.currentOs)
    @Suppress("DEPRECATION")
    implementation(compose.material3)

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-datetime-jvm:0.9.1")
    implementation("org.apache.pdfbox:pdfbox:2.0.37")
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("io.modelcontextprotocol:kotlin-sdk-server:0.17.0")
    // The system's own dialog to choose a folder, which Java only has on macOS
    implementation("io.github.vinceglb:filekit-dialogs-jvm:0.17.1")

    testImplementation(kotlin("test"))
    testImplementation("io.mockk:mockk:1.13.16")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("io.modelcontextprotocol:kotlin-sdk-client:0.17.1")
    testImplementation("io.modelcontextprotocol:kotlin-sdk-testing:0.17.0")
}

// The version the app shows in its sidebar
tasks.processResources {
    val version = mapOf("appVersion" to project.property("appVersion"))
    inputs.properties(version)
    filesMatching("version.txt") { expand(version) }
}

tasks.test { useJUnitPlatform { excludeTags("integration") } }

// Tests clear and save settings, which must not touch the developer's own preferences. Only Linux can move them to
// another directory, so on other systems tests keep them in memory.
tasks.withType<Test>().configureEach {
    systemProperty("java.util.prefs.userRoot", temporaryDir.path)
    if (System.getProperty("os.name") != "Linux") {
        systemProperty("java.util.prefs.PreferencesFactory", "com.timewgui.InMemoryPreferencesFactory")
    }
}

tasks.register<Test>("integrationTest") {
    group = "verification"
    description = "Runs the tests that need the real timew."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("integration") }
    // The locale in which Java can't pass accents to another program by itself.
    environment("LC_ALL", "C")
    // The installed timew is not a declared input, so an earlier result proves nothing.
    outputs.upToDateWhen { false }
}

compose.desktop {
    application {
        mainClass = "com.timewgui.MainKt"

        // macOS: set app name and dock icon so notifications show "TimewGUI" instead of "java"
        if (System.getProperty("os.name").lowercase().contains("mac")) {
            jvmArgs += "-Xdock:name=TimewGUI"
            jvmArgs += "-Xdock:icon=${project.file("src/main/resources/icon.png").absolutePath}"
            jvmArgs += "-Dapple.awt.application.name=TimewGUI"
        }

        val instanceId = project.findProperty("instanceId") as? String
        if (instanceId != null) {
            jvmArgs += "-Dtimewgui.instanceId=$instanceId"
        }

        nativeDistributions {
            // jdk.accessibility lets Windows screen readers read the app
            // jdk.security.auth lets the folder dialog on Linux use D-Bus
            modules("java.net.http", "jdk.accessibility", "jdk.security.auth")
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "TimewGUI"
            packageVersion = project.findProperty("appVersion") as String
            description = "A modern desktop GUI for Timewarrior"

            macOS {
                iconFile.set(project.file("src/main/resources/icon.icns"))
                bundleID = "com.timewgui"
            }

            linux {
                iconFile.set(project.file("src/main/resources/icon.png"))
                debMaintainer = "abuhamza@users.noreply.github.com"
                menuGroup = "Utility"
                appCategory = "utils"
                shortcut = true
            }

            windows {
                iconFile.set(project.file("src/main/resources/icon.ico"))
            }
        }
    }
}
