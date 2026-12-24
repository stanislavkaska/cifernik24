plugins {
    id("com.android.application")
}

android {
    namespace = "cz.stanislav.cifernik"
    compileSdk = 35

    defaultConfig {
        applicationId = "cz.stanislav.cifernik"
        minSdk = 34
        targetSdk = 35
        versionCode = 14
        versionName = "2.3"
    }

    buildFeatures {
        buildConfig = false
        resValues = false
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            isMinifyEnabled = false
        }
    }
}
