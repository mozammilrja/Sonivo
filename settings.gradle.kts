pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Sonivo"

include(":app")
include(":core:model", ":core:ui")
include(":data")
include(":provider:oshoworld", ":provider:mock")
include(":service:playback", ":service:widget")
include(":feature:browse", ":feature:player", ":feature:library", ":feature:settings")
