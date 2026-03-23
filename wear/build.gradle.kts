/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// wear/build.gradle.kts
plugins {
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.chaosenze.fluidtrack"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.chaosenze.fluidtrack"
        minSdk = 30          // Wear OS 3.0+
        targetSdk = 35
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

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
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
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Wear OS
    implementation("androidx.wear:wear:1.3.0")

    // Wear Compose
    implementation("androidx.wear.compose:compose-material:1.3.1")
    implementation("androidx.wear.compose:compose-foundation:1.3.1")
    implementation("androidx.wear.compose:compose-navigation:1.3.1")

    // Wearable Data Layer (gleiche Version wie im phone-Modul!)
    implementation("com.google.android.gms:play-services-wearable:18.2.0")

    // Coroutines Play Services for .await()
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // Compose
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
