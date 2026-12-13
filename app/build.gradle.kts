plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// GitHub Actions passes -PbuildNumber=<run number>, so every build gets a higher versionCode
// and the in-app updater can tell which build is newer.
val buildNumber = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 1

// AdMob IDs for the Play build come from the ADMOB_APP_ID / ADMOB_BANNER_ID repository variables.
// Until they are set, the Play build carries Google's sample app ID and shows no ads at all.
fun prop(name: String) = (project.findProperty(name) as String?)?.trim().orEmpty()
val admobAppId = prop("admobAppId").ifBlank { "ca-app-pub-3940256099942544~3347511713" }
val admobBannerId = prop("admobBannerId")

android {
    namespace = "lk.thisara.s50control"
    compileSdk = 36

    defaultConfig {
        applicationId = "lk.thisara.s50control"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNumber
        versionName = "1.2.$buildNumber"
        buildConfigField("String", "UPDATE_REPO", "\"gamaethigethisara/s50-control\"")
        buildConfigField("String", "PRIVACY_URL", "\"https://gamaethigethisara.github.io/s50-control/privacy-policy.html\"")
    }

    // Two versions of the same app:
    //  github - installed from GitHub releases; updates itself from there.
    //  play   - for Google Play: no self-updater (Play updates it), AdMob banners.
    flavorDimensions += "store"
    productFlavors {
        create("github") {
            dimension = "store"
            buildConfigField("boolean", "SELF_UPDATE", "true")
            buildConfigField("String", "ADMOB_BANNER_ID", "\"\"")
        }
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "SELF_UPDATE", "false")
            buildConfigField("String", "ADMOB_BANNER_ID", "\"$admobBannerId\"")
            manifestPlaceholders["admobAppId"] = admobAppId
        }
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
            // Debug builds always show Google's test banner, never real ads.
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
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

    // Ads and the consent form, in the Play build only.
    "playImplementation"("com.google.android.gms:play-services-ads:24.4.0")
    "playImplementation"("com.google.android.ump:user-messaging-platform:3.2.0")
}
