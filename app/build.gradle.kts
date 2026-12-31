plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val rymKeystorePath = System.getenv("RYM_KEYSTORE_PATH")
val rymStorePass = System.getenv("RYM_STORE_PASS")
val rymKeyAlias = System.getenv("RYM_KEY_ALIAS")
val rymKeyPass = System.getenv("RYM_KEY_PASS")
val hasReleaseSigning = !rymKeystorePath.isNullOrBlank() &&
    !rymStorePass.isNullOrBlank() &&
    !rymKeyAlias.isNullOrBlank() &&
    !rymKeyPass.isNullOrBlank() &&
    file(rymKeystorePath).exists()

android {
    namespace = "com.rymbuds.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.rymbuds.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 10
        versionName = "1.0.9"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(rymKeystorePath!!)
                storePassword = rymStorePass
                keyAlias = rymKeyAlias
                keyPassword = rymKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")
    implementation("androidx.activity:activity-compose:1.9.0")

    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
