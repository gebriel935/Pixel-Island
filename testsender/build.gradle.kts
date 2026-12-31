// Aplikacja tylko do testów na emulatorze: udaje komunikator, telefon, nawigację i odtwarzacz.
// Nie wchodzi w skład APK Pixel Island.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.pixelisland.testsender"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pixelisland.testsender"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
