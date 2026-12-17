plugins {
    id("com.android.application")
}

android {
    namespace = "com.qinwuse.milinkbridge"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.qinwuse.milinkbridge"
        minSdk = 34
        targetSdk = 36
        versionCode = 14
        versionName = "0.10.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    lint {
        abortOnError = false
        warningsAsErrors = false
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:101.0.1")
}
