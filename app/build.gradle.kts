// :app — UI Compose, navegación y wiring. Delgado a propósito: aquí no vive
// lógica de negocio (ARQUITECTURA.md §3).
//
// Nota: NO se aplica el plugin kotlin-android. AGP 9 trae Kotlin incorporado
// (ver build.gradle.kts de la raíz).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.artur282.audilibros"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.artur282.audilibros"
        minSdk = 26          // Android 8: techo real de candela y suelo razonable
        targetSdk = 36       // compilamos contra 37, pero declaramos comportamiento de Android 16
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":data"))
    implementation(project(":tts"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
}
