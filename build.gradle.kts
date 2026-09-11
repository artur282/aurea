// ⚠️ AGP 9 trae Kotlin incorporado (android.builtInKotlin=true por defecto) y su
// KGP embebido es 2.2.10. Para usar el 2.4.20 verificado en ARQUITECTURA.md §2 hay
// que declararlo aquí, en el classpath del build, no con el plugin kotlin-android
// (aplicarlo ahora es un error). Fuente: AGP 9.0 release notes §"Built-in Kotlin".
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    }
}

// Plugins declarados para que los módulos los pidan sin repetir versiones.
// `apply false` = aquí sólo se fija la versión; cada módulo decide si lo aplica.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
