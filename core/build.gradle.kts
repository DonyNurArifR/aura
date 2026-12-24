// Pure Kotlin. No Android imports: this module is the portable agent core.
plugins { id("org.jetbrains.kotlin.jvm") }
kotlin {
    jvmToolchain(21)
    // Checks every vector store must pass. No test framework, so the app module runs them on a device too.
    sourceSets.test { kotlin.srcDir("src/contract/kotlin") }
}
dependencies {
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
}
tasks.test { useJUnitPlatform() }
