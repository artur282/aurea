// :tts — el motor de voz (sherpa-onnx, AAR nativo vía JitPack) y el encoder de audio.
// Aislado a propósito: aquí es donde `abiFilters` y las reglas de R8 se
// complican, y así no contaminan al resto (ARQUITECTURA.md §3).
//
// ABIs: arm64-v8a en release (S23); x86_64 además en debug (emulador). El AAR
// oficial de sherpa-onnx trae ambas; JitPack sólo lo reempaqueta tal cual.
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
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            ndk {
                abiFilters += listOf("arm64-v8a", "x86_64")
            }
        }
        release {
            ndk {
                abiFilters += "arm64-v8a"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    implementation(libs.sherpa.onnx)
    // `Utterance` (frases ya segmentadas) es JVM puro y vive en :core, pero es
    // parte de la API pública de SpeechPipeline: por eso `api`, no `implementation`.
    api(project(":core"))

    // ChapterConverter es `suspend` y usa ensureActive() para cancelar limpio
    // entre frases; el Worker lo ejecutará en su dispatcher de fondo.
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.kotlinx.coroutines.core)
}

tasks.withType<Test>().configureEach {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
    }
}
