package com.artur282.aurea

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NombreVisibleTest {
    @Test fun appNameEsAureaConTilde() {
        val strings = File("src/main/res/values/strings.xml").readText()
        assertEquals("Áurea", Regex("<string name=\"app_name\">([^<]*)</string>")
            .find(strings)?.groupValues?.get(1))
    }

    @Test fun ningunTextoVisibleEscribeAureaSinTilde() {
        val asciiPermitido = setOf("src/main/kotlin/com/artur282/aurea/red/DescargadorHttp.kt")
        val literal = Regex("\"[^\"\\n]*\\bAurea\\b[^\"\\n]*\"")
        val culpables = File("src/main/kotlin").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { it.path.replace('\\', '/') in asciiPermitido }
            .flatMap { f -> literal.findAll(f.readText()).map { f.path to it.value } }
            .toList()
        assertTrue("Nombre sin tilde en textos: $culpables", culpables.isEmpty())
    }

    @Test fun applicationIdYNamespaceSonAurea() {
        val gradle = File("build.gradle.kts").readText()
        assertTrue("namespace", gradle.contains("namespace = \"com.artur282.aurea\""))
        assertTrue("applicationId", gradle.contains("applicationId = \"com.artur282.aurea\""))
        val raiz = File("..").canonicalFile
        val obsoletos = raiz.walkTopDown()
            .onEnter { it.name !in setOf("build", ".gradle", ".kotlin", ".git", "pantallas", "odd", ".ruff_cache", ".atl") }
            .filter { it.isFile && it.extension in setOf("kt", "kts", "xml", "md", "py", "json") }
            .filterNot { it.name == "NombreVisibleTest.kt" }
            .filter { it.readText().contains("com.artur282.audilibros") }
            .map { it.relativeTo(raiz).path }.toList()
        assertTrue("Paquete viejo referenciado: $obsoletos", obsoletos.isEmpty())
    }
}