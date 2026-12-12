plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// GitHub Actions passes -PbuildNumber=<run number>, so every build gets a higher versionCode
// and the in-app updater can tell which build is newer.
val buildNumber = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 1

android {
    namespace = "lk.thisara.s50control"
    compileSdk = 35

    defaultConfig {
        applicationId = "lk.thisara.s50control"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.2.$buildNumber"
        buildConfigField("String", "UPDATE_REPO", "\"gamaethigethisara/s50-control\"")
    }

    // One fixed key for every build: Android only installs an update when it is signed
    // with the same key as the installed app. The key is never stored in the repository;
    // GitHub Actions decodes it from the S50_KEYSTORE_B64 / S50_KEYSTORE_PASSWORD secrets.
    val keystorePath = System.getenv("S50_KEYSTORE_FILE")
    val keystorePassword = System.getenv("S50_KEYSTORE_PASSWORD")
    val hasStableKey = !keystorePath.isNullOrBlank() && !keystorePassword.isNullOrBlank() && file(keystorePath).exists()
    signingConfigs {
        if (hasStableKey) {
            create("stable") {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = "s50"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        debug {
            // Without the secret (for example a local build) the normal debug key is used.
            if (hasStableKey) signingConfig = signingConfigs.getByName("stable")
        }
        release {
            // Not debuggable; signed with the same stable key, so it updates the installed app.
            // R8 shrinks and optimises the code; unused resources are dropped too.
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            if (hasStableKey) signingConfig = signingConfigs.getByName("stable")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        // Lint still reports in Android Studio; it doesn't block the CI release build.
        checkReleaseBuilds = false
        abortOnError = false
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // Installs the baseline profiles shipped with Compose, so screens open and scroll smoothly
    // from the first launch even though the app isn't installed from Play.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
