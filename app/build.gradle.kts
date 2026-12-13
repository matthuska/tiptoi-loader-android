plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

// Release signing, see docs/signing.md. CI decodes the key from the repository secrets and passes
// its path and password here. Without them, release builds are signed with the debug key, so
// local builds keep working.
val keystoreFile = providers.environmentVariable("KEYSTORE_FILE").orNull
val keystorePassword = providers.environmentVariable("KEYSTORE_PASSWORD").orNull

android {
    namespace = "io.github.matthuska.tiptoiloader"
    // Current Compose libraries need the Android 17 (API 37.1+) SDK at compile time.
    // This doesn't change which devices the app runs on (minSdk) or its runtime behaviour (targetSdk).
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.matthuska.tiptoiloader"
        // Android 10: needed for StorageVolume.createOpenDocumentTreeIntent(), which opens the
        // folder picker directly at the pen. The Xiaomi 13 runs a much newer version.
        minSdk = 29
        targetSdk = 36
        // CI sets these: from the workflow's run number, so every build is newer than the last.
        versionCode = providers.environmentVariable("VERSION_CODE").orNull?.toInt() ?: 1
        versionName = providers.environmentVariable("VERSION_NAME").orNull ?: "0.2.0-dev"
    }

    signingConfigs {
        if (keystoreFile != null && keystorePassword != null) {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = keystorePassword
                keyAlias = "tiptoi-loader"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // The unit tests read the catalogue excerpt and other data in tools/fixtures.
    sourceSets["test"].resources.directories.add("../tools/fixtures")

    // Screenshot tests render with Robolectric, which needs the app's resources.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.okhttp)
    // Google's barcode scanner (Play Services): opens Google's scanning screen, no camera permission needed.
    implementation(libs.play.services.code.scanner)

    testImplementation(libs.junit)
    // Screenshot tests: see docs/DEVELOPMENT.md.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    // An empty activity for compose tests; only in debug builds.
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
