import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
}

android {
    namespace = "com.rokiddiy.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.rokiddiy.app"
        minSdk = 28
        targetSdk = 36
        versionCode = 11
        versionName = "0.11"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}
