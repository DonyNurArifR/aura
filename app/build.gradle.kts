plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.aura.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.aura.app"
        minSdk = 33
        targetSdk = 37
        versionCode = 16
        versionName = "2.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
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
        // Real model and real device tools. Also the only flavor with the web tools' native code (libaura_web, over libmarauders_ffi).
        create("live") {
            dimension = "backend"
            // The prebuilt libraries are arm64 only (see scripts/build-web-lib.sh), so the bridge is too.
            ndk { abiFilters += "arm64-v8a" }
            externalNativeBuild { cmake { arguments += "-DAURA_WEB=ON" } }
        }
    }
    sourceSets {
        // The checks every vector store must pass (the same file core runs), for the Charms store on a device.
        getByName("androidTestLive") { kotlin.directories.add("../core/src/contract/kotlin") }
    }
}
kotlin { jvmToolchain(21) }
dependencies {
    // Guava arrives through other libraries at 33.5.0-android, which has an advisory (GHSA-xxph-c9ww-hj94: memory allocation when
    // deserialising Java objects from untrusted bytes; AURA never does that). Raise it anyway.
    constraints { implementation("com.google.guava:guava:33.7.2-android") { because("GHSA-xxph-c9ww-hj94") } }
    implementation(project(":core"))
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
    api(project(":shared"))
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")

    // Charms: the embedded vector database (Apache-2.0), live flavor only. Checked against SHA256SUMS.txt of its v1.6.2 release.
    // It needs Android 13 (API 33), which is the app's minimum. See docs/VECTOR_STORE.md.
    "liveImplementation"(files("libs/charms-android-1.6.2.aar"))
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
