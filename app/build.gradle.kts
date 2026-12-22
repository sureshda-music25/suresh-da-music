plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.sureshda.musicplayer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sureshda.musicplayer"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
}
