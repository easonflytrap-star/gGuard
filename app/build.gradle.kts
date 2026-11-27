plugins {
    id("com.android.application")
}

android {
    namespace = "com.igguard.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.igguard.app"
        minSdk = 28          // Android 9 以上
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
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
}

// 不需要任何第三方套件，只用 Android 系統 API
