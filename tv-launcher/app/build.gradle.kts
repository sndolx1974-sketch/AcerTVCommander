plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val persistentKeystorePath = System.getenv("TVPILOT_KEYSTORE_PATH")
val hasPersistentSigning = !persistentKeystorePath.isNullOrBlank()
val smartTvPilotBuildNumber = System.getenv("GITHUB_RUN_NUMBER") ?: "local"
val smartTvPilotVersionCode = smartTvPilotBuildNumber.toIntOrNull() ?: 1

android {
    namespace = "com.smarttvpilot.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.smarttvpilot.tv"
        minSdk = 26
        targetSdk = 35
        versionCode = smartTvPilotVersionCode
        versionName = "0.1.0"
    }

    buildFeatures { compose = true }

    if (hasPersistentSigning) {
        signingConfigs {
            create("persistent") {
                storeFile = file(persistentKeystorePath!!)
                storePassword = System.getenv("TVPILOT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TVPILOT_KEY_ALIAS")
                keyPassword = System.getenv("TVPILOT_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (hasPersistentSigning) signingConfig = signingConfigs.getByName("persistent")
        }
        getByName("release") {
            if (hasPersistentSigning) signingConfig = signingConfigs.getByName("persistent")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
