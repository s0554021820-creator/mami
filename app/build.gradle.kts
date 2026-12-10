plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val groqKey: String = System.getenv("GROQ_API_KEY") ?: ""

android {
    namespace = "com.mami.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mami.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.5"
        buildConfigField("String", "GROQ_API_KEY", "\"$groqKey\"")
    }

    signingConfigs {
        create("mami") {
            storeFile = rootProject.file("mami.keystore")
            storePassword = "mamikey123"
            keyAlias = "mami"
            keyPassword = "mamikey123"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("mami")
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
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-transformer:1.4.1")
    implementation("androidx.media3:media3-effect:1.4.1")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
}
