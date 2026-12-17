import java.util.Properties

plugins {
    id("com.android.application")
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "io.github.qinwuse.milinkbridge"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.qinwuse.milinkbridge"
        minSdk = 34
        targetSdk = 36
        versionCode = 16
        versionName = "0.12.0"
    }

    signingConfigs {
        create("release") {
            if (keystorePropsFile.isFile) {
                val path = keystoreProps.getProperty("storeFile")
                if (!path.isNullOrBlank()) {
                    storeFile = rootProject.file(path)
                }
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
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
            if (keystorePropsFile.isFile) {
                signingConfig = signingConfigs.getByName("release")
            }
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
