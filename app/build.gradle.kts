plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.oguz.cevapasistani"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.oguz.cevapasistani"
        minSdk = 28
        targetSdk = 35
        versionCode = 2
        versionName = "2.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // llama-server ayrı süreç olarak çalıştırıldığı için diske açılmış olmalı.
    packaging { jniLibs.useLegacyPackaging = true }
    lint { checkReleaseBuilds = false }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
