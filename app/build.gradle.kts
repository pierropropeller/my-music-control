import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Fixed signing keys live OUTSIDE the repository (default /workspace/mollymusic-signing).
// Override with env MOLLYMUSIC_SIGNING_DIR. Passwords are never stored in this project.
val signingDir = File(System.getenv("MOLLYMUSIC_SIGNING_DIR") ?: "/workspace/mollymusic-signing")
val signingProps = Properties().apply {
    val f = File(signingDir, "signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "io.molly.music"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.molly.music"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "0.1.12"
    }

    signingConfigs {
        val dbg = File(signingDir, "mollymusic-debug.keystore")
        if (dbg.exists()) {
            getByName("debug") {
                storeFile = dbg
                storePassword = signingProps.getProperty("debug.storePassword")
                keyAlias = signingProps.getProperty("debug.keyAlias")
                keyPassword = signingProps.getProperty("debug.keyPassword")
            }
        }
        val rel = File(signingDir, "mollymusic-release.keystore")
        if (rel.exists()) {
            create("release") {
                storeFile = rel
                storePassword = signingProps.getProperty("release.storePassword")
                keyAlias = signingProps.getProperty("release.keyAlias")
                keyPassword = signingProps.getProperty("release.keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("dev.chrisbanes.haze:haze:1.3.0")
}
