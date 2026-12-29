import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// AURA for Windows, macOS and Linux. The screens are the phone app's own: they are copied in by `shareScreens` at build time,
// so there is one version of each, and only the parts that need a platform (windows, files, the model engine) are written here.
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

val appVersion = "2.0.0"
// The model engine's desktop library is built for Java 25 or newer, so the app runs on one. Our own code is compiled for 21.
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21) } }
java { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
// `AURA_DESKTOP_JDK` points at that JDK (Java 25+). Without it, the JDK running Gradle is used.
val desktopJdk: String? = providers.environmentVariable("AURA_DESKTOP_JDK").orNull

val phone = layout.projectDirectory.dir("../app/src/main/kotlin")
val sharedScreens = layout.buildDirectory.dir("shared-screens")

val shareScreens by tasks.registering(Sync::class) {
    from(phone) {
        include(
            "com/aura/app/ui/**", "com/aura/app/llm/LiteRtEngine.kt", "com/aura/app/llm/LiteRtEmbedder.kt",
            "com/aura/app/tools/NoteTools.kt", "com/aura/app/tools/MeaningSearch.kt",
        )
        // The app-icon and phone-only parts stay on the phone.
        exclude(
            "com/aura/app/ui/AndroidHost.kt", "com/aura/app/ui/AppIcons.kt", "com/aura/app/ui/AppIconList.kt",
            "com/aura/app/ui/CustomIconStore.kt", "com/aura/app/ui/theme/ThemeAndroid.kt",
            "com/aura/app/ui/screens/IconScreen.kt", "com/aura/app/ui/screens/CustomIconScreen.kt",
            "com/aura/app/ui/screens/ClipEntryAndroid.kt",
        )
    }
    from(layout.projectDirectory.dir("../app/src/live/kotlin")) { include("com/aura/app/live/Persisted.kt") }
    into(sharedScreens)
}

val writeVersion by tasks.registering {
    val out = layout.buildDirectory.file("generated-version/AuraVersion.kt")
    inputs.property("version", appVersion)
    outputs.file(out)
    doLast {
        out.get().asFile.also { it.parentFile.mkdirs() }.writeText("package com.aura.desktop\n\nconst val AURA_VERSION = \"$appVersion\"\n")
    }
}

kotlin.sourceSets.main {
    kotlin.srcDir(shareScreens.map { it.destinationDir })
    kotlin.srcDir(layout.buildDirectory.dir("generated-version"))
}
tasks.matching { it.name.startsWith("compileKotlin") || it.name == "kotlinSourcesJar" }.configureEach { dependsOn(shareScreens, writeVersion) }

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    implementation("org.jetbrains.androidx.navigation:navigation-compose:2.10.0")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("com.google.ai.edge.litertlm:litertlm-jvm:0.21.0")
    implementation("org.json:json:20261213")
    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
}

tasks.test {
    useJUnitPlatform()
    desktopJdk?.let { executable = "$it/bin/java" }
    // `-Pintegration=/some/folder` also runs the test that downloads a small model into that folder and chats with it.
    providers.gradleProperty("integration").orNull?.let { systemProperty("aura.integration", it) }
    // `-PliveUpdateCheck` also runs the update check against the real GitHub address (one read-only GET, nothing is downloaded).
    if (providers.gradleProperty("liveUpdateCheck").isPresent) systemProperty("aura.liveUpdateCheck", "true")
    // `-PdryRunDir=<folder>` runs the signed-release dry run against files made outside the repository (see SignedReleaseDryRunTest).
    providers.gradleProperty("dryRunDir").orNull?.let { systemProperty("aura.dryRunDir", it) }
    providers.gradleProperty("shotsDir").orNull?.let { systemProperty("aura.shotsDir", it) }
    testLogging { showStandardStreams = true }
}

compose.desktop {
    application {
        mainClass = "com.aura.desktop.MainKt"
        desktopJdk?.let { javaHome = it }
        // The model engine loads its own native library; this says so once instead of warning on every start.
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        // `-PauraData=/some/folder` runs the app against another data folder, for testing.
        providers.gradleProperty("auraData").orNull?.let { jvmArgs("-Daura.data.dir=$it") }
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "AURA"
            packageVersion = appVersion
            description = "Your intelligence. Your device. Your rules."
            vendor = "AURA"
            // Only what AURA needs, so the installer stays smaller and nothing unused ships.
            modules("java.sql", "jdk.unsupported")
            macOS { bundleID = "com.aura.desktop" }
            windows { menuGroup = "AURA"; upgradeUuid = "3d2b6a5e-9d0a-4a3c-8f55-4f6a0c1b7e21" }
            linux { packageName = "aura"; menuGroup = "Utility" }
        }
    }
}
