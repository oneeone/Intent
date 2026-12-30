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

rootProject.name = "IntentAndroid"

include(":app")
include(":core:model")
include(":core:rule")
include(":core:safety")
include(":core:decision")
include(":core:notification")
include(":core:processing")
include(":core:system")
include(":core:data")
include(":core:network")
include(":feature:common")
include(":feature:onboarding")
include(":feature:health")
include(":feature:rules")
include(":feature:inbox")
