/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// wear/build.gradle.kts
plugins {
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.android.application")
}

android {
    namespace = "com.chaosenze.fluidtrack"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.chaosenze.fluidtrack"
        minSdk = 30          // Wear OS 3.0+
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    // Splash Screen (wird vom generierten Wear-Theme benötigt)
    implementation("androidx.core:core-splashscreen:1.2.0")

    // Wear OS
    implementation("androidx.wear:wear:1.4.0")

    // Wear Compose
    implementation("androidx.wear.compose:compose-material:1.6.1")
    implementation("androidx.wear.compose:compose-foundation:1.6.1")
    implementation("androidx.wear.compose:compose-navigation:1.6.1")

    // Wearable Data Layer (gleiche Version wie im phone-Modul!)
    implementation("com.google.android.gms:play-services-wearable:20.0.1")

    // Coroutines Play Services for .await()
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")

    // Compose
    implementation(platform("androidx.compose:compose-bom:2026.05.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
