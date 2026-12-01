plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.akram.coloros13themer"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.akram.coloros13themer"
        minSdk = 33
        targetSdk = 37
        // versionCode grows with every GitHub Actions run, so a new build always installs over the old one
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        // the version is set in gradle.properties (appVersion=1.0)
        versionName = providers.gradleProperty("appVersion").get()
    }

    // The same key signs every build: that is what allows updating the app without uninstalling it.
    signingConfigs {
        create("release") {
            storeFile = file("coloros-themer.keystore")
            storePassword = "coloros13"
            keyAlias = "themer"
            keyPassword = "coloros13"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += arrayOf(
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
                "kotlin/**",
                "META-INF/*.version",
                "META-INF/**/LICENSE.txt"
            )
        }
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(project(":themer"))
}
