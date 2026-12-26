plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.panirsomoy.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.panirsomoy.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"
        resourceConfigurations += listOf("en", "bn")
    }
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        // The small build to install. Same key as the debug build, so it installs over it.
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    packaging {
        // Compressed, for a smaller download.
        dex { useLegacyPackaging = true }
        jniLibs { useLegacyPackaging = true }
        resources { excludes += listOf("META-INF/**", "kotlin/**", "DebugProbesKt.bin") }
    }
    dependenciesInfo { includeInApk = false }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    testImplementation("junit:junit:4.13.2")
}
