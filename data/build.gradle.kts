// :data — Room + DataStore. Esquema, DAOs y repositorios. Vacío en la fase 0:
// existe para que el mapa de módulos sea el definitivo desde el principio
// (ARQUITECTURA.md §3) y no haya que reestructurar a mitad de camino.
//
// Nota: NO se aplica el plugin kotlin-android. AGP 9 trae Kotlin incorporado
// (ver build.gradle.kts de la raíz).
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.artur282.audilibros.data"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
