import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePropsFile = rootProject.file("keystore.properties")
val appVersionName = "1.1.9"
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "io.github.qinwuse.milinkbridge"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.github.qinwuse.milinkbridge"
        minSdk = 34
        targetSdk = 36
        versionCode = 47
        versionName = "1.1.9"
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
        debug {
            if (keystorePropsFile.isFile) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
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

androidComponents {
    onVariants { variant ->
        val apkName = "MiLinkBridge-v$appVersionName.apk"
        variant.outputs.forEach { output ->
            output.outputFileName.set(apkName)
        }
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:101.0.1")
    compileOnly("androidx.compose.ui:ui-tooling-preview:1.13.0")

    val miuixVersion = "0.9.5-rc06"
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-material-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-squircle-android:$miuixVersion")

    debugImplementation("androidx.compose.ui:ui-tooling-preview:1.13.0")
    debugImplementation("androidx.compose.ui:ui-tooling:1.13.0")
}

