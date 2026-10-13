import org.gradle.api.tasks.testing.Test
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// :core — Kotlin/JVM puro. NADA de android.* aquí: por eso sus tests corren en el
// PC en segundos, sin teléfono y sin emulador (PLAN.md, fase 1).
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.jsoup)
    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
}

tasks.withType<Test>().configureEach {
    useJUnit()
    inputs.property("epubCorpus", System.getenv("AUDILIBROS_EPUB_CORPUS").orEmpty())
    testLogging {
        events("passed", "failed", "skipped")
    }
}
