plugins {
    id("com.android.application") version "8.3.2"
}

android {
    namespace = "com.autoeditor.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.autoeditor.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
