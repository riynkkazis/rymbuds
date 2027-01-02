import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.blazify.buds"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.blazify.buds"
        minSdk = 26
        targetSdk = 36
        versionCode = 10300
        versionName = "1.3.0"
    }

    // Release signing supports either android/keystore.properties or GitHub Actions RYM_* env secrets.
    val keys = rootProject.file("android/keystore.properties").takeIf { it.exists() }?.let { file ->
        Properties().apply { file.inputStream().use { load(it) } }
    }
    val envStoreFile = System.getenv("RYM_STORE_FILE")
    val envStorePass = System.getenv("RYM_STORE_PASS")
    val envKeyAlias = System.getenv("RYM_KEY_ALIAS")
    val envKeyPass = System.getenv("RYM_KEY_PASS")
    signingConfigs {
        when {
            !envStoreFile.isNullOrBlank() && !envStorePass.isNullOrBlank() && !envKeyAlias.isNullOrBlank() && !envKeyPass.isNullOrBlank() -> {
                create("release") {
                    storeFile = file(envStoreFile)
                    storePassword = envStorePass
                    keyAlias = envKeyAlias
                    keyPassword = envKeyPass
                }
            }
            keys != null -> {
                create("release") {
                    storeFile = file(keys.getProperty("storeFile"))
                    storePassword = keys.getProperty("storePassword")
                    keyAlias = keys.getProperty("keyAlias")
                    keyPassword = keys.getProperty("keyPassword")
                }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    implementation(project(":ui"))
    implementation(libs.coroutines.core)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.settings)
    implementation(libs.settings.no.arg)
}
