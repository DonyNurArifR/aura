// Pure Kotlin. No Android imports: this module is the portable agent core.
plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(21) }
dependencies {
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    testImplementation(kotlin("test"))
}
tasks.test { useJUnitPlatform() }
