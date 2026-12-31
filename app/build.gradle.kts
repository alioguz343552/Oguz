import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.oguz.lafasistani"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.oguz.lafasistani"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    // İmza anahtarı depoda değildir; imza/ klasörü yoksa APK imzasız çıkar.
    val imza = rootProject.file("imza/imza.properties")
    if (imza.exists()) signingConfigs.create("kisisel") {
        val p = Properties().apply { imza.inputStream().use { load(it) } }
        storeFile = rootProject.file("imza/laf-asistani.jks")
        storePassword = p.getProperty("storePassword")
        keyAlias = "laf"
        keyPassword = p.getProperty("storePassword")
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("kisisel")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { testImplementation("junit:junit:4.13.2") }
