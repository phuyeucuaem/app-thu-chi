plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Số lần chạy của GitHub Actions: mỗi bản build mới có versionCode lớn hơn bản trước nên cài đè được lên bản cũ.
// Build trên máy cá nhân (không có biến này) dùng 1.
val buildNumber: Int = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toIntOrNull() ?: 1

// Số phiên bản lấy từ AppInfo.kt (nơi duy nhất ghi số phiên bản) để app, tên file zip và tin nhắn luôn khớp nhau.
val appVersion: String = Regex("const val VERSION = \"([^\"]+)\"")
    .find(file("src/main/java/vn/thuchipro/app/AppInfo.kt").readText())?.groupValues?.get(1) ?: "1.0"

android {
    namespace = "vn.thuchipro.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "vn.thuchipro.app"
        minSdk = 23
        targetSdk = 35
        versionCode = buildNumber
        versionName = appVersion
    }

    // Khóa ký CỐ ĐỊNH (tệp thuchi-signing.jks nằm cạnh tệp này).
    // Trước đây mỗi lần build trên GitHub Actions tự sinh một khóa debug mới, nên Android coi mỗi bản là
    // "một người ký khác" và không cho cài đè. Giờ mọi bản đều ký bằng cùng một khóa nên cài đè được, giữ nguyên dữ liệu.
    // ĐỪNG xóa hay thay tệp thuchi-signing.jks, nếu không sẽ lại không cài đè được.
    signingConfigs {
        create("thuchi") {
            storeFile = file("thuchi-signing.jks")
            storePassword = "thuchi2026"
            keyAlias = "thuchi"
            keyPassword = "thuchi2026"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("thuchi") }
        getByName("release") { signingConfig = signingConfigs.getByName("thuchi") }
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
