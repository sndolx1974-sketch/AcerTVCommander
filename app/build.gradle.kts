plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val stageTvLauncherDebugApk by tasks.registering(Copy::class) {
    dependsOn(":tv-launcher:assembleDebug")
    from(project(":tv-launcher").layout.buildDirectory.dir("outputs/apk/debug")) {
        include("*.apk")
    }
    into(layout.buildDirectory.dir("generated/smarttvpilot/debugAssets"))
    rename { "smarttvpilot-tv-launcher.apk" }
}

val stageTvLauncherReleaseApk by tasks.registering(Copy::class) {
    dependsOn(":tv-launcher:assembleRelease")
    from(project(":tv-launcher").layout.buildDirectory.dir("outputs/apk/release")) {
        include("*.apk")
    }
    into(layout.buildDirectory.dir("generated/smarttvpilot/releaseAssets"))
    rename { "smarttvpilot-tv-launcher.apk" }
}

android {
    sourceSets.getByName("debug").assets.srcDir(layout.buildDirectory.dir("generated/smarttvpilot/debugAssets"))
    sourceSets.getByName("release").assets.srcDir(layout.buildDirectory.dir("generated/smarttvpilot/releaseAssets"))

    // Internal Kotlin package is retained temporarily to keep the proven ADB code stable.
    namespace = "in.acertv.commander"
    compileSdk = 35

    defaultConfig {
        // New product identity: intentionally separate from legacy TVPilot installations.
        applicationId = "com.smarttvpilot.app"
        minSdk = 26
        targetSdk = 35
        // Keep Android upgrade ordering aligned with the CI build sequence.
        // Local builds fall back to 1; CI builds use the unique GitHub Actions run number.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    defaultConfig {
        val buildNumber = System.getenv("GITHUB_RUN_NUMBER") ?: "local"
        buildConfigField("String", "BUILD_NUMBER", "\"$buildNumber\"")
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("TVPILOT_KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("TVPILOT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TVPILOT_KEY_ALIAS")
                keyPassword = System.getenv("TVPILOT_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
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

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(stageTvLauncherReleaseApk)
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
