import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val apiBaseUrl = (findProperty("matchday.apiBaseUrl") as String? ?: "http://10.0.2.2:8787").trimEnd('/')
val webBaseUrl = (findProperty("matchday.webBaseUrl") as String? ?: "https://matchday-tracker.pages.dev").trimEnd('/')

android {
    namespace = "com.matchday.tracker"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.matchday.tracker"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
        buildConfigField("String", "WEB_BASE_URL", "\"$webBaseUrl\"")
        // Lets the app offer to open tactics share links from the website.
        manifestPlaceholders["webHost"] = URI(webBaseUrl).host
    }

    // formations.json is shared with the website: bundle the shared/ folder as app assets.
    sourceSets["main"].assets.srcDir("../../shared")

    signingConfigs {
        // Release builds are signed with a key from environment variables when present (CI),
        // otherwise with the debug key so the APK can still be installed for testing.
        create("release") {
            val keystore = System.getenv("MATCHDAY_KEYSTORE")
            if (keystore != null && file(keystore).exists()) {
                storeFile = file(keystore)
                storePassword = System.getenv("MATCHDAY_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("MATCHDAY_KEY_ALIAS")
                keyPassword = System.getenv("MATCHDAY_KEY_PASSWORD")
            } else {
                initWith(getByName("debug"))
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
}
