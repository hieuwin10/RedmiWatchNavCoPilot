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

rootProject.name = "RedmiWatchNavCoPilot"
include(
    ":app",
    ":core",
    ":data",
    ":map:engine",
    ":bridge",
    ":fusion",
    ":watch-render",
    ":voice",
    ":hud",
    ":lab"
)
