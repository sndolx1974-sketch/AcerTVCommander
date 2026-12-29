plugins {
    id("com.android.application")
}

android {
    namespace = "com.smarttvpilot.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.smarttvpilot.tv"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "0.2.0"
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

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
