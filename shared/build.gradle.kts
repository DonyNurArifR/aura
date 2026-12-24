// Pure Kotlin: the settings, the store contract and the saved chats, shared by the phone app and the desktop app.
plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(21) }
dependencies {
    api(project(":core"))
    // The phone has its own org.json; the desktop app adds this one at run time.
    compileOnly("org.json:json:20261213")
}
