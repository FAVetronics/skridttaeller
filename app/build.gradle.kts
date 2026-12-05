plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dk.favetronics.skridttaeller"
    compileSdk = 35

    defaultConfig {
        applicationId = "dk.favetronics.skridttaeller"
        minSdk = 26
        targetSdk = 35
        // GitHub Actions sætter byggenummeret, så hver ny bygning får et højere versionsnummer.
        val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = buildNumber
        versionName = "0.$buildNumber"
    }

    // Fast debug-nøgle i repoet, så nye versioner kan installeres oven på de gamle.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Google Play-betaling til "Giv en kop kaffe".
    implementation("com.android.billingclient:billing:8.0.0")
}
