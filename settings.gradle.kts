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

rootProject.name = "lexicon-quest-android"

include(":app")
include(":core")
include(":data")
include(":designsystem")
include(":feature-components")
include(":feature-vocab")
include(":feature-rewards")
include(":pronunciation")
