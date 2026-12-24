plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.aura.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.aura.app"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Phones are arm64; the other ABIs only serve emulators and double the download.
            ndk { abiFilters += "arm64-v8a" }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    flavorDimensions += "backend"
    productFlavors {
        // The mockup: scripted, no permissions, no network.
        create("demo") { dimension = "backend"; applicationIdSuffix = ".demo" }
        // Real model and real device tools.
        create("live") { dimension = "backend" }
    }
    sourceSets {
        // The checks every vector store must pass (the same file core runs), for the Charms store on a device.
        getByName("androidTestLive") { kotlin.directories.add("../core/src/contract/kotlin") }
    }
}
kotlin { jvmToolchain(21) }
dependencies {
    implementation(project(":core"))
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")

    // Charms: the embedded vector database (Apache-2.0), live flavor only. Checked against SHA256SUMS.txt of its v1.3.1 release.
    // It needs Android 13 (API 33); on older phones the live app keeps using the file store. See docs/VECTOR_STORE.md.
    "liveImplementation"(files("libs/charms-android-1.3.1.aar"))
    // Charms reaches its native library through JNA, and an .aar does not bring its dependencies along.
    "liveImplementation"("net.java.dev.jna:jna:5.16.0@aar")

    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
    // Android's own org.json is a stub in unit tests.
    testImplementation("org.json:json:20250517")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
