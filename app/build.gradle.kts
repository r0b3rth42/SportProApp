import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    id("com.google.gms.google-services")
    //SUPABASE
    kotlin("plugin.serialization") version "2.0.0"
}

// Cargar variables de entorno desde el archivo .env o local.properties de forma segura
val envProperties = Properties()
val envFile = rootProject.file(".env")
if (envFile.exists()) {
    envProperties.load(envFile.inputStream())
}
val localFile = rootProject.file("local.properties")
if (localFile.exists()) {
    envProperties.load(localFile.inputStream())
}

val geminiKey = envProperties.getProperty("GEMINI_API_KEY") ?: ""

android {
    namespace = "com.example.sportproapp"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.sportproapp"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val properties = Properties()
        properties.load(project.rootProject.file("local.properties").inputStream())
        buildConfigField("String", "GEMINI_API_KEY", "\"${properties.getProperty("GEMINI_API_KEY")}\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.constraintlayout.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation("androidx.work:work-runtime-ktx:2.11.1")
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    //Navigation Compose
    implementation("androidx.navigation:navigation-compose:2.10.1")
    // Coil Compose
    implementation("io.coil-kt:coil-compose:2.7.0")
    //Material icons
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.androidx.material3)

    implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)

    //SUPABASE
    implementation(platform("io.github.jan-tennert.supabase:bom:3.0.0"))
    // Módulo de base de datos (Postgrest) y Autenticación (opcional)
    implementation("io.github.jan-tennert.supabase:postgrest-kt")
    implementation("io.github.jan-tennert.supabase:realtime-kt")
    implementation("io.github.jan-tennert.supabase:storage-kt")

    // Cliente HTTP (Ktor para Android)
    implementation("io.ktor:ktor-client-android:3.0.0")
    // Motor con WebSockets para Realtime de Supabase
    implementation("io.ktor:ktor-client-okhttp:3.0.0")

    // Kotlinx Serialization JSON
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")


    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))


    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
