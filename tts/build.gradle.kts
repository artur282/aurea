// :tts — el motor de voz (sherpa-onnx, AAR nativo) y el encoder de audio.
// Aislado a propósito: aquí es donde `abiFilters` y las reglas de R8 se
// complican, y así no contaminan al resto (ARQUITECTURA.md §3).
//
// Nota: NO se aplica el plugin kotlin-android. AGP 9 trae Kotlin incorporado
// (ver build.gradle.kts de la raíz).
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.artur282.audilibros.tts"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
