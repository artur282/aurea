// :app — UI Compose, navegación y wiring. Delgado a propósito: aquí no vive
// lógica de negocio (ARQUITECTURA.md §3).
//
// Nota: NO se aplica el plugin kotlin-android. AGP 9 trae Kotlin incorporado
// (ver build.gradle.kts de la raíz).
import java.util.Properties

// Credenciales de firma release fuera del repo (release-signing.txt está
// ignorado por git). Sin el archivo, el release queda sin firmar.
val releaseSigning = Properties().apply {
    val archivo = rootProject.file("release-signing.txt")
    if (archivo.isFile) archivo.inputStream().use { load(it) }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.artur282.aurea"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.artur282.aurea"
        minSdk = 26          // Android 8: techo real de candela y suelo razonable
        targetSdk = 36       // compilamos contra 37, pero declaramos comportamiento de Android 16
        versionCode = 11
        versionName = "1.5.5"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseSigning.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            ndk {
                // El AAR de sherpa-onnx trae 4 ABIs. Por defecto el debug es
                // solo arm64-v8a (teléfono): APK ~55 MB en vez de ~90 y las
                // instalaciones de test bajan a la mitad. Para el emulador:
                //   ./gradlew ... -Paurea.debugAbis=x86_64,arm64-v8a
                abiFilters += (providers.gradleProperty("aurea.debugAbis").orNull
                    ?: "arm64-v8a").split(",").map(String::trim)
            }
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            ndk {
                abiFilters += "arm64-v8a"
            }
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
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":data"))
    implementation(project(":tts"))

    implementation(libs.pdfbox.android)

    // Extracción tar.bz2 de las voces online (fase 7): BZip2 + Tar de
    // commons-compress, sin xz (opcional y no usado).
    implementation(libs.commons.compress)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.work.runtime.ktx)
    // AureaDatabase expone RoomDatabase en su API; el contenedor de la app
    // construye la base de datos, así que Room tiene que estar en el classpath.
    implementation(libs.androidx.room.runtime)
    // Reproductor Media3: ExoPlayer hace sonar el audio y MediaSession lo
    // publica al servicio en primer plano (fase 5).
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)

    androidTestImplementation(project(":tts"))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.androidx.room.runtime)
    androidTestImplementation(libs.androidx.datastore.preferences)
    androidTestImplementation(libs.androidx.media3.exoplayer)
    androidTestImplementation(libs.androidx.media3.session)
    androidTestImplementation(libs.commons.compress)
    androidTestImplementation(libs.kotlinx.coroutines.core)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.androidx.navigation.compose)
    // Rediseño UI (fase 8): portadas con caché/crossfade y color dinámico
    // desde la portada. Coil solo local; sin módulo de red.
    implementation(libs.coil.compose)
    implementation(libs.androidx.palette.ktx)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}
