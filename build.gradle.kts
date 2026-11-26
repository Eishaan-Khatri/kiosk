// The Android and Kotlin Gradle plugins are put on the ROOT classpath so both modules share one
// copy (the Kotlin plugin must be able to see the Android plugin). Versions live here only.
buildscript {
    val logicOnly = System.getenv("LOGIC_ONLY") != null
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        if (!logicOnly) classpath("com.android.tools.build:gradle:8.5.2")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.0.21")
    }
}
