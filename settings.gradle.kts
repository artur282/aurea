// Audilibros — configuración raíz de Gradle.
// Los 4 módulos están definidos en ARQUITECTURA.md §3.
// Regla del proyecto: ninguna versión entra aquí sin comprobar antes que existe
// en su repositorio real (androidx vive en Google Maven, NO en Maven Central).

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()        // androidx.*, com.android.*, Media3, Room, WorkManager
        mavenCentral()  // kotlin, pdfbox-android, org.mp4parser, readium
        // JitPack sirve el AAR oficial de sherpa-onnx v1.13.8 (Apache-2.0).
        // Verificado 2026-09-11: mismo binario que el release de GitHub (50.129.134 B).
        maven("https://jitpack.io")
    }
}

rootProject.name = "Audilibros"

include(":app")
include(":core")
include(":data")
include(":tts")
