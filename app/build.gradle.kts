plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.azlan.soundmark"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.azlan.soundmark"
        minSdk = 26
        targetSdk = 35
        versionCode = 16
        versionName = "1.15"
    }

    // Fixed signing key so every cloud build can install over the previous one.
    signingConfigs {
        create("soundmark") {
            storeFile = rootProject.file("keystore/soundmark.jks")
            storePassword = "soundmark"
            keyAlias = "soundmark"
            keyPassword = "soundmark"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("soundmark")
        }
        release {
            signingConfig = signingConfigs.getByName("soundmark")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // In-app audio playback.
    implementation("androidx.media3:media3-exoplayer:1.4.1")
}
