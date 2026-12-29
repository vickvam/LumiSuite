pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral(); maven("https://jitpack.io") { content { includeGroupByRegex("com\\.github\\..*") } } }
}
rootProject.name = "LumiWindows"
// one build for both apps: they share the window, the player and the bridge to Android's sources
include(":dasar", ":tube")
if (file("../../LumiMusic/windows/build.gradle.kts").exists()) { include(":music"); project(":music").projectDir = file("../../LumiMusic/windows") }
