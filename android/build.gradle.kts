import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val releaseKeystoreFile = layout.projectDirectory.file("keystore/release.keystore").asFile
val releaseStorePassword = providers.environmentVariable("KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("KEY_PASSWORD").orNull

android {
    namespace = "app.htcbuds"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.htcbuds"
        minSdk = 26
        targetSdk = 36
        versionCode = 100
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            storeFile = releaseKeystoreFile
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
    }
}

tasks.configureEach {
    if (name == "validateSigningRelease" || name == "packageRelease") {
        doFirst {
            val missing = buildList {
                if (!releaseKeystoreFile.isFile) add("KEYSTORE_BASE64 (keystore file not decoded)")
                if (releaseStorePassword.isNullOrBlank()) add("KEYSTORE_PASSWORD")
                if (releaseKeyAlias.isNullOrBlank()) add("KEY_ALIAS")
                if (releaseKeyPassword.isNullOrBlank()) add("KEY_PASSWORD")
            }
            check(missing.isEmpty()) {
                "Release signing is not configured. Missing: ${missing.joinToString()}"
            }
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.coroutines.core)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
}
