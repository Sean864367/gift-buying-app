plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ca.seansarrasin.giftbuying"
    compileSdk = 35

    defaultConfig {
        applicationId = "ca.seansarrasin.giftbuying"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("GIFT_KEYSTORE_PATH")
            if (ksPath != null) {
                storeFile = file(ksPath)
                storePassword = System.getenv("GIFT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("GIFT_KEY_ALIAS")
                keyPassword = System.getenv("GIFT_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (System.getenv("GIFT_KEYSTORE_PATH") != null) {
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
}

dependencies {
    // Back-navigation rule (v1.1): OnBackPressedDispatcher via ComponentActivity.
    implementation("androidx.activity:activity:1.9.3")
    testImplementation("junit:junit:4.13.2")
}
