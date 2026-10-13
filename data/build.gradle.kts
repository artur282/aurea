// :data — Room + DataStore. Esquema, DAOs, migraciones y repositorios: aquí
// vive la cola de conversión que el Worker (fase 3) lee y actualiza, para que
// el estado sobreviva a muertes del proceso (ARQUITECTURA.md §3/§7).
//
// Nota: NO se aplica el plugin kotlin-android. AGP 9 trae Kotlin incorporado
// (ver build.gradle.kts de la raíz).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.artur282.audilibros.data"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // El esquema exportado viaja como asset de los tests instrumentados: es lo
    // que lee `MigrationTestHelper` para abrir la v1 y validar la v2.
    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

// El esquema versionado se escribe en data/schemas: es la referencia con la que
// se probarán las migraciones cuando la v2 añada tablas.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore.preferences)
    ksp(libs.androidx.room.compiler)

    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.core)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.core)
}

tasks.withType<Test>().configureEach {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
    }
}
