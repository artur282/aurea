package com.artur282.audilibros.biblioteca

/**
 * Una entrada del árbol elegido con SAF (`OPEN_DOCUMENT_TREE`): nombre visible,
 * ruta informativa, si es directorio y el URI que la identifica.
 */
data class EntradaDeCarpeta(
    val nombre: String,
    val ruta: String,
    val esDirectorio: Boolean,
    val uri: String,
)

/** Lista las entradas hijas de una carpeta SAF. En JVM se sustituye por dobles. */
fun interface ListadorDeCarpeta {
    fun entradasDe(uri: String): List<EntradaDeCarpeta>
}

/**
 * Barrido puro de un árbol de carpetas: selecciona los EPUB/PDF por extensión
 * (sin distinguir mayúsculas) y recorre los directorios una sola vez por URI
 * para no quedar atrapado en ciclos.
 */
object CarpetaScanner {

    /** ¿El nombre es un EPUB/PDF visible? Los ficheros ocultos (`.`…) no lo son. */
    fun esDocumentoDeLibro(nombre: String): Boolean =
        !nombre.startsWith(".") && extensionDe(nombre) in EXTENSIONES

    /** Documentos del árbol, en orden de aparición y sin repetir carpetas. */
    fun documentosDe(raiz: String, listar: ListadorDeCarpeta): List<EntradaDeCarpeta> {
        val documentos = mutableListOf<EntradaDeCarpeta>()
        val pendientes = ArrayDeque<String>().apply { addLast(raiz) }
        val visitadas = mutableSetOf<String>()
        while (pendientes.isNotEmpty()) {
            val carpeta = pendientes.removeFirst()
            if (!visitadas.add(carpeta)) continue
            listar.entradasDe(carpeta).forEach { entrada ->
                if (entrada.esDirectorio) {
                    pendientes.addLast(entrada.uri)
                } else if (esDocumentoDeLibro(entrada.nombre)) {
                    documentos += entrada
                }
            }
        }
        return documentos
    }

    private fun extensionDe(nombre: String): String =
        nombre.substringAfterLast('.', "").lowercase()

    private val EXTENSIONES = setOf("epub", "pdf")
}
