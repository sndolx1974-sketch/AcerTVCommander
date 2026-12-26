plugins {
    id("com.android.application")
}

val cleanYourTvGenerated = layout.buildDirectory.dir("generated/cleanyourtv")

val stageCleanYourTvSources by tasks.registering(Sync::class) {
    from("../cleanyourtv/launcher/app/src/main/java") { into("java") }
    from("../cleanyourtv/launcher/app/src/main/res") { into("res") }
    into(cleanYourTvGenerated)

    // Keep upstream's source intact. Apply Stimulus-specific safety restrictions to the generated build copy.
    doLast {
        val configFile = cleanYourTvGenerated.get()
            .file("java/com/gathin/tvhome/Config.java").asFile
        val source = configFile.readText()
        val anchor = """        }
        // A top-bar app is moved there, not copied: it leaves the grid."""
        val replacement = """        }

        // Stimulus safety profile: this build is an app-list launcher, not a system Home replacement.
        // Ignore theme overrides that could request HOME routing, privileged service restoration,
        // or registration of a system input-switcher handler.
        homeSettings = false;
        restoreKeyServices = false;
        handleViewInputs = false;
        stockHomeRedirect = "";
        powerOnHome = false;
        homeLongPressHome = false;
        powerOnHomeAlways = false;

        // A top-bar app is moved there, not copied: it leaves the grid."""
        check(source.contains(anchor)) { "CleanYourTV Config.java safety patch anchor changed; refusing an unsafe build." }
        configFile.writeText(source.replace(anchor, replacement))

        val stringsFile = cleanYourTvGenerated.get()
            .file("res/values/strings.xml").asFile
        val stringsSource = stringsFile.readText()
        val oldAppName = """<string name="app_name">Home</string>"""
        check(stringsSource.contains(oldAppName)) { "CleanYourTV app_name resource changed; refusing an unexpected branding patch." }
        stringsFile.writeText(stringsSource.replace(oldAppName, """<string name="app_name">Stimulus</string>"""))
    }
}

android {
    // Keep upstream source package names while retaining Stimulus' installed package identity.
    namespace = "com.gathin.tvhome"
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

    sourceSets {
        getByName("main") {
            java.srcDir(cleanYourTvGenerated.map { it.dir("java") })
            res.srcDir(cleanYourTvGenerated.map { it.dir("res") })
        }
        getByName("test") {
            java.srcDir("../cleanyourtv/launcher/app/src/test/java")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = false
    }
}

tasks.named("preBuild").configure {
    dependsOn(stageCleanYourTvSources)
}

dependencies {
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
    testImplementation("junit:junit:4.13.2")
}
