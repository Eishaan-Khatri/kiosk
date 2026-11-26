plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Public key that checks remote policy / update files. Public = safe to commit. If the file is
// missing, remote management and self-update are simply switched off. See docs/REMOTE_MANAGEMENT.md.
val policyKeyFile = rootProject.file("keys/policy_public.pem")
val policyKey: String = if (policyKeyFile.exists()) policyKeyFile.readText().trim() else ""

// Where phones look for a signed update.json. CI publishes it to the "latest" release.
val repo = System.getenv("GITHUB_REPOSITORY") ?: "Eishaan-Khatri/kiosk"
val defaultUpdateUrl = "https://github.com/$repo/releases/download/latest/update.json"

// versionCode MUST go up with every release or phones refuse the update. CI uses its run number.
val ciRun = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()

fun String.asJavaString() = "\"" + this.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

android {
    namespace = "mobos.kiosk"
    compileSdk = 34

    defaultConfig {
        // NEVER CHANGE: phones set up by QR are bound to this id. A new id = factory reset every phone.
        applicationId = "in.mobos.kiosk"
        minSdk = 24
        targetSdk = 34
        versionCode = ciRun?.plus(100) ?: 1
        versionName = "1.0." + (ciRun ?: 0)
        buildConfigField("String", "POLICY_PUBLIC_KEY", policyKey.asJavaString())
        buildConfigField("String", "DEFAULT_UPDATE_URL", defaultUpdateUrl.asJavaString())
    }

    buildFeatures {
        buildConfig = true
    }

    // In CI the keystore comes from repo secrets. Without them, release falls back to the debug key
    // (fine for testing, but phones can't update in place to a build signed with a different key).
    val ksFile = System.getenv("KEYSTORE_FILE")
    signingConfigs {
        create("release") {
            if (ksFile != null) {
                storeFile = file(ksFile)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "kiosk"
                keyPassword = System.getenv("KEY_PASSWORD") ?: System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Kept off: no ProGuard surprises, and stack traces in the event log stay readable.
            isMinifyEnabled = false
            signingConfig = if (ksFile != null) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        // Old-phone kiosk: we deliberately use some deprecated APIs for Android 7 support.
        abortOnError = false
    }
}

dependencies {
    implementation(project(":logic"))
    // Pure-Java QR code generator (no Google services needed). Used by the customer display.
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
}
