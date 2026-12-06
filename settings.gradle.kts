pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "KrishnaAndroidSuite"
include(
    ":shared-webview",
    ":caller-compass",
    ":omnipost-app",
    ":jarvis-app",
    ":xray-mirror-app",
    ":moneyprinter-app",
)
