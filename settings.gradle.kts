// Root project layout.
//   :logic  plain Kotlin (no Android). Parsers, voice phrases, policy checks, security rules.
//           Builds and tests on any computer with Java 17, even without the Android SDK.
//   :app    the Android app (needs the Android SDK; CI builds it).
//
// Set LOGIC_ONLY=1 to build/test just :logic on a machine without the Android SDK:
//   LOGIC_ONLY=1 ./gradlew :logic:test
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
rootProject.name = "Kiosk"
include(":logic")
if (System.getenv("LOGIC_ONLY") == null) include(":app")
