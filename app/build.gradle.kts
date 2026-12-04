plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.kjota.ritmo"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kjota.ritmo"
        minSdk = 29
        targetSdk = 35
        val build = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionCode = build
        versionName = "1.0.$build"
    }

    // Llave fija: cada APK nuevo se instala como actualización encima del anterior.
    signingConfigs {
        getByName("debug") {
            // Llave privada: en GitHub Actions viene de los secretos (RITMO_KS_FILE / RITMO_KS_PASS).
            // Si no están, se usa la llave antigua del repo (solo mientras se completa el cambio de llave).
            val ksFile = System.getenv("RITMO_KS_FILE")
            if (ksFile != null && file(ksFile).exists()) {
                storeFile = file(ksFile)
                storePassword = System.getenv("RITMO_KS_PASS")
                keyAlias = "ritmo"
                keyPassword = System.getenv("RITMO_KS_PASS")
            } else {
                storeFile = file("ritmo.keystore")
                storePassword = "bajalo123"
                keyAlias = "bajalo"
                keyPassword = "bajalo123"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Un APK por tipo de procesador: cada teléfono baja solo el suyo.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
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
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    // Motor yt-dlp para Android (buscar en YouTube, obtener el audio y descargarlo)
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    // ffmpeg: une imagen + sonido al descargar video
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")

    // Reproductor en segundo plano con notificación y controles de pantalla bloqueada
    implementation("androidx.media3:media3-exoplayer:1.5.0")
    implementation("androidx.media3:media3-session:1.5.0")
    implementation("androidx.media3:media3-datasource:1.5.0")
    implementation("androidx.media3:media3-ui:1.5.0")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
}
