plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Numéro de version fourni par GitHub Actions (1, 2, 3...). Sert à la mise à jour automatique.
val buildNumber = (System.getenv("BUILD_NUMBER") ?: "1").toInt()
// Dépôt GitHub "propriétaire/nom" où l'application cherche ses nouvelles versions.
val updateRepo = System.getenv("GITHUB_REPOSITORY") ?: ""

android {
    namespace = "com.perenoel.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.perenoel.app"
        minSdk = 26
        targetSdk = 34
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
    }

    // Toujours la même signature : indispensable pour que les mises à jour s'installent.
    signingConfigs {
        create("santa") {
            storeFile = file("perenoel.keystore")
            storePassword = "perenoel"
            keyAlias = "perenoel"
            keyPassword = "perenoel"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("santa")
        }
        getByName("debug") {
            signingConfig = signingConfigs.getByName("santa")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
