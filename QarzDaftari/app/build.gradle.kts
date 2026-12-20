import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Imzo ma'lumotlari keystore.properties faylidan o'qiladi (u GitHub'ga yuklanmaydi).
val ksFile: File = rootProject.file("keystore.properties")
val ks = Properties().also { p -> if (ksFile.exists()) ksFile.inputStream().use { p.load(it) } }

android {
    namespace = "uz.qarzdaftari"
    compileSdk = 35

    defaultConfig {
        applicationId = "uz.qarzdaftari"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        create("release") {
            if (ksFile.exists()) {
                storeFile = rootProject.file(ks.getProperty("storeFile"))
                storePassword = ks.getProperty("storePassword")
                keyAlias = ks.getProperty("keyAlias")
                keyPassword = ks.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (ksFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

android { testOptions { unitTests.isIncludeAndroidResources = true } }
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.11.1")
}
