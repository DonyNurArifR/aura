pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "aura"
// `-PdesktopOnly` skips the Android app, so the desktop installers build on machines without the Android SDK.
if (providers.gradleProperty("desktopOnly").isPresent) include(":core", ":shared", ":desktop") else include(":core", ":shared", ":app", ":desktop")
