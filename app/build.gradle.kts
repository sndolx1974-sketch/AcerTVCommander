plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val signedTvLauncherApk = System.getenv("TVPILOT_SIGNED_TV_APK")
val stageTvLauncherDebugApk by tasks.registering(Copy::class) {
    if (!signedTvLauncherApk.isNullOrBlank()) {
        // CI supplies the exact APK after signing it with the permanent SmartTVPilot key.
        from(file(signedTvLauncherApk))
    } else {
        // Local builds retain the normal unsigned/debug launcher staging path.
        dependsOn(":tv-launcher:assembleDebug")
        from(project(":tv-launcher").layout.buildDirectory.dir("outputs/apk/debug")) {
            include("*.apk")
        }
    }
    into(layout.buildDirectory.dir("generated/smarttvpilot/debugAssets"))
    rename { "smarttvpilot-tv-launcher.apk" }
}

val persistentKeystorePath = System.getenv("TVPILOT_KEYSTORE_PATH")
val hasPersistentSigning = !persistentKeystorePath.isNullOrBlank()
val smartTvPilotBuildNumber = System.getenv("GITHUB_RUN_NUMBER") ?: "local"
val smartTvPilotVersionCode = smartTvPilotBuildNumber.toIntOrNull() ?: 1

android {
    sourceSets.getByName("debug").assets.srcDir(layout.buildDirectory.dir("generated/smarttvpilot/debugAssets"))
    // Internal Kotlin package is retained temporarily to keep the proven ADB code stable.
    namespace = "in.acertv.commander"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.smarttvpilot.app"
        minSdk = 26
        targetSdk = 35
        versionCode = smartTvPilotVersionCode
        versionName = "0.1.0"
        buildConfigField("String", "BUILD_NUMBER", "\"$smartTvPilotBuildNumber\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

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

    packaging {
        resources {
            excludes += "META-INF/versions/**/OSGI-INF/MANIFEST.MF"
            excludes += "META-INF/LICENSE.md"
            excludes += "META-INF/NOTICE.md"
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

tasks.matching { it.name == "preDebugBuild" }.configureEach {
    dependsOn(stageTvLauncherDebugApk)
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("com.github.rhythmcache:adb-kt:v1.0.13")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
