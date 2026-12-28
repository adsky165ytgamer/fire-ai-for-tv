import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "Com.fire_AI.in"
    compileSdk = 37

    defaultConfig {
        applicationId = "Com.fire_AI.in"
        minSdk = 24
        targetSdk = 34
        versionCode = 3
        versionName = "0.3.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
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

    buildFeatures { compose = true }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            storeFile = file(System.getenv("FIRE_AI_KEYSTORE") ?: "/home/ubuntu/fire-ai-for-tv-keys/fire-ai-release.jks")
            storePassword = System.getenv("FIRE_AI_KEYSTORE_PASSWORD") ?: ""
            keyAlias = "fire-ai-release"
            keyPassword = System.getenv("FIRE_AI_KEYSTORE_PASSWORD") ?: ""
        }
    }

    buildTypes.getByName("debug") {
        signingConfig = signingConfigs.getByName("debugConfig")
    }

    val releaseKeystore = file(System.getenv("FIRE_AI_KEYSTORE") ?: "/home/ubuntu/fire-ai-for-tv-keys/fire-ai-release.jks")

    buildTypes.getByName("release") {
        signingConfig = if (releaseKeystore.exists()) {
            signingConfigs.getByName("release")
        } else {
            signingConfigs.getByName("debugConfig")
        }
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES")
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":tv-input"))

    implementation(platform("androidx.compose:compose-bom:2026.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.5.0-alpha26")

    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.14")
}
