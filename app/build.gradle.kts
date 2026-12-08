plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "vn.thuchipro.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "vn.thuchipro.app"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    // Java và Kotlin phải cùng một phiên bản, nếu không Gradle báo "Inconsistent JVM-target compatibility"
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
