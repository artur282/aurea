package com.artur282.aurea.voz

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Progreso de una importación de voz, contado en ficheros y en bytes. */
data class VoiceImportProgress(
    val copiedFiles: Int,
    val totalFiles: Int,
    val copiedBytes: Long,
    val totalBytes: Long,
)

/**
 * Copia a `filesDir/voices/<nombre>/` un árbol elegido con
 * `ActivityResultContracts.OpenDocumentTree`.
 *
 * La app no descarga voces: el usuario elige una carpeta ya presente en el
 * dispositivo (descargada por él o copiada con `adb push` a `Download/`) y esta
 * clase la duplica al almacenamiento privado, que es el único sitio donde la
 * voz sobrevive a reinicios sin volver a pedir permiso.
 *
 * **Validación previa:** antes de copiar nada se comprueba que la raíz elegida
 * o uno de sus subdirectorios directos contiene las piezas comunes de una voz
 * (`.onnx`, `tokens.txt` y `espeak-ng-data/`). Un paquete Kokoro 82M —el que
 * trae `voices.bin`— ya no se soporta y se rechaza con un mensaje propio. Si
 * faltan piezas, falla con un mensaje que las nombra en vez de copiar una
 * carpeta enorme y equivocada. Si la voz está un nivel más abajo (p. ej. se eligió
 * `Download/`), se importa esa subcarpeta para que el destino sea directamente
 * una voz resoluble por [com.artur282.aurea.tts.VoiceFiles].
 *
 * **Escritura segura:** la copia va a un directorio temporal dentro de
 * `voices/.import/` y sólo al completarse se intercambia por el destino con
 * renames atómicos ([replaceDirectory]); si algo falla, la voz anterior queda
 * intacta. Los nombres de cada entrada SAF se validan antes de construir rutas
 * (ni `.`, ni `..`, ni separadores) y la ruta final se comprueba contra la raíz.
 *
 * **Cancelación:** corre en [Dispatchers.IO]; si la corrutina se cancela o
 * falla a mitad, borra el directorio temporal para no dejar una voz a medias
 * que [com.artur282.aurea.tts.VoiceFiles] podría confundir con una válida.
 *
 * @param context para resolver `content://`; se usa `contentResolver`.
 * @param voicesRoot directorio de voces de la app (`filesDir/voices`).
 */
class VoiceImporter(
    private val context: Context,
    private val voicesRoot: File,
) {

    /** Serializa limpieza e importación: una limpieza nunca pisa una copia en curso. */
    private val ioMutex = Mutex()

    /**
     * Borra temporales y copias de seguridad de importaciones interrumpidas.
     * Barato si no hay restos (un `listFiles` de una carpeta inexistente).
     */
    suspend fun cleanStaleImports() = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            cleanStaleImportDirectories(voicesRoot)
        }
    }

    /**
     * Importa la voz de [treeUri] y devuelve la carpeta creada.
     *
     * @param onProgress se invoca por cada fichero copiado, en el hilo de E/S.
     * @throws IOException si el árbol no es accesible, no contiene una voz
     *   válida, está vacío o falla una copia.
     */
    suspend fun import(
        treeUri: Uri,
        onProgress: (VoiceImportProgress) -> Unit = {},
    ): File = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            val tree = DocumentFile.fromTreeUri(context, treeUri)
                ?: throw IOException("La carpeta elegida ya no es accesible: $treeUri")
            val voiceRoot = locateVoiceDirectory(tree)
                ?: throw IOException(missingVoiceMessage(tree))
            val sources = listSourceFiles(voiceRoot, prefix = "")
            if (sources.isEmpty()) {
                throw IOException("La carpeta elegida no contiene ningún fichero")
            }

            cleanStaleImportDirectories(voicesRoot)
            val destination = File(voicesRoot, safeDirectoryName(voiceRoot.name ?: tree.name))
            val staging = createStagingDirectory()
            try {
                copySources(sources, staging, onProgress)
                replaceDirectory(staging, destination)
                destination
            } finally {
                staging.deleteRecursively()
            }
        }
    }

    /**
     * Carpeta que contiene las piezas de una voz VITS/Piper: la raíz elegida o,
     * si la voz está un nivel más abajo, la primera subcarpeta directa que las
     * tiene.
     */
    private fun locateVoiceDirectory(tree: DocumentFile): DocumentFile? {
        if (isVoicePackage(entriesOf(tree))) return tree
        return tree.listFiles()
            .filter { it.isDirectory }
            .firstOrNull { isVoicePackage(entriesOf(it)) }
    }

    private fun missingVoiceMessage(tree: DocumentFile): String {
        val candidates = listOf(tree) + tree.listFiles().filter { it.isDirectory }
        if (candidates.any { hasKokoroMarker(entriesOf(it)) }) {
            return "Esa carpeta contiene un paquete Kokoro 82M, que ya no se " +
                "soporta. Descarga una voz Piper desde el catálogo en línea."
        }
        val missing = candidates
            .minByOrNull { missingVoicePieces(entriesOf(it)).size }
            ?.let { missingVoicePieces(entriesOf(it)) }
            .orEmpty()
        return "La carpeta elegida no contiene una voz válida " +
            "(ni en su raíz ni en sus subcarpetas): falta ${missing.joinToString(", ")}"
    }

    private fun entriesOf(directory: DocumentFile): List<VoiceEntry> =
        directory.listFiles().mapNotNull { child ->
            child.name?.let { name -> VoiceEntry(name = name, isDirectory = child.isDirectory) }
        }

    private fun createStagingDirectory(): File {
        val staging = File(File(voicesRoot, STAGING_DIR_NAME), "$STAGING_PREFIX${UUID.randomUUID()}")
        if (!staging.mkdirs()) {
            throw IOException("No se pudo crear el directorio temporal de importación: $staging")
        }
        return staging
    }

    private suspend fun copySources(
        sources: List<SourceFile>,
        destinationRoot: File,
        onProgress: (VoiceImportProgress) -> Unit,
    ) {
        val totalBytes = sources.sumOf { it.size }
        var copiedFiles = 0
        var copiedBytes = 0L
        sources.forEach { source ->
            coroutineContext.ensureActive()
            copyFile(source, destinationRoot)
            copiedFiles++
            copiedBytes += source.size
            onProgress(
                VoiceImportProgress(
                    copiedFiles = copiedFiles,
                    totalFiles = sources.size,
                    copiedBytes = copiedBytes,
                    totalBytes = totalBytes,
                ),
            )
        }
    }

    private suspend fun copyFile(source: SourceFile, destinationRoot: File) {
        val destination = File(destinationRoot, source.relativePath)
        ensureInsideRoot(destinationRoot, destination, source.relativePath)
        destination.parentFile?.mkdirs()
        val input = openInput(source)
        input.use { sourceStream ->
            destination.outputStream().use { targetStream ->
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                while (true) {
                    coroutineContext.ensureActive()
                    val read = sourceStream.read(buffer)
                    if (read == -1) break
                    targetStream.write(buffer, 0, read)
                }
            }
        }
    }

    private fun openInput(source: SourceFile) =
        try {
            context.contentResolver.openInputStream(source.document.uri)
                ?: throw IOException("No se pudo abrir «${source.relativePath}»")
        } catch (error: SecurityException) {
            throw IOException("Sin permiso para leer «${source.relativePath}»", error)
        }

    private fun listSourceFiles(directory: DocumentFile, prefix: String): List<SourceFile> =
        directory.listFiles().flatMap { child ->
            val name = child.name ?: return@flatMap emptyList()
            if (!isSafePathSegment(name)) {
                Log.w(TAG, "Se omite «$name»: nombre no seguro en la carpeta elegida")
                return@flatMap emptyList()
            }
            val relativePath = if (prefix.isEmpty()) name else "$prefix/$name"
            when {
                child.isDirectory -> listSourceFiles(child, relativePath)
                child.isFile -> listOf(SourceFile(child, relativePath, child.length()))
                else -> emptyList()
            }
        }

    private data class SourceFile(
        val document: DocumentFile,
        val relativePath: String,
        val size: Long,
    )

    private companion object {
        const val COPY_BUFFER_BYTES = 64 * 1024
    }
}

/** Nombre de voz por defecto si el elegido no es utilizable. */
internal const val DEFAULT_VOICE_NAME = "voz"

private const val TAG = "VoiceImporter"

/** Subcarpeta de la raíz de voces para temporales y copias de seguridad. */
private const val STAGING_DIR_NAME = ".import"
private const val STAGING_PREFIX = "tmp-"
private const val BACKUP_PREFIX = "old-"
private val INVALID_NAME_CHARS = Regex("[\\\\/:*?\"<>|]")

/** Piezas de la voz y sus etiquetas en los mensajes de error. */
private const val MODEL_EXTENSION = ".onnx"
private const val VOICES_FILE_NAME = "voices.bin"
private const val TOKENS_FILE_NAME = "tokens.txt"
private const val ESPEAK_DIR_NAME = "espeak-ng-data"
private const val MODEL_PIECE_LABEL = "el modelo .onnx"
private const val TOKENS_PIECE_LABEL = "tokens.txt"
private const val ESPEAK_PIECE_LABEL = "espeak-ng-data/"

/**
 * Sanea el nombre de la carpeta elegida: sin caracteres prohibidos, sin
 * nombres ocultos ni `.`/`..`; si no queda nada usable, [DEFAULT_VOICE_NAME].
 */
internal fun safeDirectoryName(rawName: String?): String =
    rawName.orEmpty()
        .trim()
        .replace(INVALID_NAME_CHARS, "_")
        .takeIf { it.isNotEmpty() && !it.startsWith(".") }
        ?: DEFAULT_VOICE_NAME

/**
 * `true` sólo si [segment] es un nombre de fichero simple: ni vacío, ni `.`/`..`,
 * ni contiene separadores de ruta ni el terminador NUL.
 */
internal fun isSafePathSegment(segment: String): Boolean =
    segment.isNotEmpty() &&
        segment != "." &&
        segment != ".." &&
        segment.none { it == '/' || it == '\\' || it == '\u0000' }

/** Entrada de un directorio de voz, sin `DocumentFile`, para validar en JVM. */
internal data class VoiceEntry(val name: String, val isDirectory: Boolean)

/**
 * Piezas comunes que le faltan a [entries] para ser un paquete TTS completo;
 * lista vacía si están el modelo `.onnx`, `tokens.txt` y
 * `espeak-ng-data/`. Los nombres deben coincidir en tipo (`tokens.txt` como
 * directorio no cuenta) y las entradas ocultas se ignoran, igual que en
 * `VoiceFiles`.
 */
internal fun missingVoicePieces(entries: List<VoiceEntry>): List<String> {
    val visible = entries.filterNot { it.name.startsWith(".") }
    return buildList {
        if (visible.none { !it.isDirectory && it.name.endsWith(MODEL_EXTENSION, true) }) {
            add(MODEL_PIECE_LABEL)
        }
        if (visible.none { !it.isDirectory && it.name == TOKENS_FILE_NAME }) {
            add(TOKENS_PIECE_LABEL)
        }
        if (visible.none { it.isDirectory && it.name == ESPEAK_DIR_NAME }) {
            add(ESPEAK_PIECE_LABEL)
        }
    }
}

/**
 * ¿[entries] es un paquete VITS/Piper completo y soportado? Rechaza el layout
 * Kokoro (`voices.bin`), igual que `VoiceFiles`.
 */
internal fun isVoicePackage(entries: List<VoiceEntry>): Boolean =
    missingVoicePieces(entries).isEmpty() && !hasKokoroMarker(entries)

/** ¿[entries] trae el marcador del paquete Kokoro 82M, ya no soportado? */
internal fun hasKokoroMarker(entries: List<VoiceEntry>): Boolean =
    entries.filterNot { it.name.startsWith(".") }
        .any { !it.isDirectory && it.name == VOICES_FILE_NAME }

/**
 * Limpia `voices/.import/`: borra temporales y restaura la copia de seguridad
 * huérfana cuando el destino no existe (proceso muerto a mitad del intercambio).
 */
internal fun cleanStaleImportDirectories(voicesRoot: File) {
    val stagingRoot = File(voicesRoot, STAGING_DIR_NAME)
    val leftovers = stagingRoot.listFiles() ?: return
    leftovers.forEach { entry ->
        if (entry.name.startsWith(BACKUP_PREFIX)) {
            restoreStaleBackup(voicesRoot, entry)
        } else {
            entry.deleteRecursively()
        }
    }
    stagingRoot.delete()
}

/**
 * Sustituye [destination] por [staging] sin dejar una voz a medias: mueve la
 * voz previa a una copia de seguridad, mueve el temporal al destino y sólo
 * entonces borra la copia. Si el segundo movimiento falla, restaura la copia.
 */
internal fun replaceDirectory(staging: File, destination: File) {
    val backupRoot = requireNotNull(staging.parentFile) { "El temporal no tiene carpeta padre" }
    val backup = File(backupRoot, "$BACKUP_PREFIX${destination.name}")
    val existed = destination.exists()
    if (existed) {
        moveDirectory(destination, backup)
    }
    try {
        moveDirectory(staging, destination)
    } catch (error: IOException) {
        if (existed) restoreDirectory(backup, destination)
        throw error
    }
    if (existed) backup.deleteRecursively()
}

private fun restoreStaleBackup(voicesRoot: File, backup: File) {
    val destination = File(voicesRoot, backup.name.removePrefix(BACKUP_PREFIX))
    if (destination.exists()) {
        backup.deleteRecursively()
        return
    }
    try {
        moveDirectory(backup, destination)
    } catch (error: IOException) {
        Log.w(TAG, "No se pudo restaurar la copia de seguridad ${backup.name}", error)
    }
}

private fun restoreDirectory(backup: File, destination: File) {
    if (!backup.exists()) return
    try {
        destination.deleteRecursively()
        moveDirectory(backup, destination)
    } catch (error: IOException) {
        Log.e(TAG, "No se pudo restaurar la voz previa desde ${backup.name}", error)
    }
}

private fun moveDirectory(source: File, target: File) {
    try {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
    } catch (error: AtomicMoveNotSupportedException) {
        Files.move(source.toPath(), target.toPath())
    }
}

private fun ensureInsideRoot(root: File, destination: File, relativePath: String) {
    val rootPrefix = root.canonicalFile.path + File.separator
    if (!destination.canonicalFile.path.startsWith(rootPrefix)) {
        throw IOException("Ruta de destino no permitida: «$relativePath»")
    }
}
