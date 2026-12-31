pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "LumiAssistantWindows"
// the app, and the program that works in the cloud: both are made of the same core
include(":pc", ":mesin")
project(":mesin").projectDir = file("../mesin")
