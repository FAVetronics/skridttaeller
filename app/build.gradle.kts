plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dk.favetronics.skridttaeller"
    compileSdk = 36

    defaultConfig {
        applicationId = "dk.favetronics.skridttaeller"
        minSdk = 26
        targetSdk = 36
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
        // Upload-nøgle til Play Butik. Filen er krypteret med en adgangskode,
        // der kun ligger som GitHub-hemmeligheden UPLOAD_KEYSTORE_PASSWORD.
        val uploadPassword = System.getenv("UPLOAD_KEYSTORE_PASSWORD")
        if (!uploadPassword.isNullOrBlank()) {
            create("upload") {
                storeFile = file("upload.keystore")
                storeType = "PKCS12"
                storePassword = uploadPassword
                keyAlias = "upload"
                keyPassword = uploadPassword
            }
        }
    }

    buildTypes {
        debug {
            // GitHub-versionen tjekker selv for opdateringer.
            buildConfigField("boolean", "SELF_UPDATE", "true")
        }
        release {
            isMinifyEnabled = false
            // Play Butik-versionen opdateres kun via Play (krav i Googles regler).
            buildConfigField("boolean", "SELF_UPDATE", "false")
            signingConfig = signingConfigs.findByName("upload")
        }
    }
    buildFeatures {
        buildConfig = true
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
    // Besked om nye versioner i Play Butik-versionen.
    implementation("com.google.android.play:app-update:2.1.0")
    testImplementation("junit:junit:4.13.2")
}
