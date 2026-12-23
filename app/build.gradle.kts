plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.pianopro.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pianopro.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 145
        versionName = "0.15.2"
        // Solo móviles y tablets reales (la librería de videollamada trae código nativo por arquitectura)
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false; applicationIdSuffix = ".pianotest"
    lint { checkReleaseBuilds = false }
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    // El banco de muestras del modo orquesta se lee a trozos directamente del APK: sin comprimir
    androidResources { noCompress += listOf("pcm") }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2025.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    // Amigos y tocar a distancia: cuenta de Google + Firebase (Realtime Database)
    implementation(platform("com.google.firebase:firebase-bom:34.0.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-database")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.2")
    // Videollamada en Amigos (WebRTC)
    implementation("io.getstream:stream-webrtc-android:1.3.10")
    // Encuadre automático de la cara en la videollamada (detección en el propio móvil, sin internet)
    implementation("com.google.mlkit:face-detection:16.1.7")
    // Filtro de voz de la llamada (red DTLN, en assets/dtln)
    implementation("org.tensorflow:tensorflow-lite:2.16.1")
    // Exportar la partitura a PDF: las páginas SVG de OpenSheetMusicDisplay se dibujan en vectores en el PDF
    implementation("com.caverock:androidsvg-aar:1.4")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
