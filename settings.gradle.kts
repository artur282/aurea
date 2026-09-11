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
        // JitPack sólo cuando llegue el plan B de voces (VoxSherpa-TTS 2.10.0).
        // No se declara un repositorio sin una dependencia que lo use.
    }
}

rootProject.name = "Audilibros"

include(":app")
include(":core")
include(":data")
include(":tts")
