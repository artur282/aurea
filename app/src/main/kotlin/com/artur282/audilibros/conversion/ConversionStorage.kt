package com.artur282.audilibros.conversion

import com.artur282.audilibros.tts.audio.EncoderFormat
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Rutas de la conversión dentro del almacenamiento privado de la app.
 *
 * - Audio publicado y sidecar: `<root>/audio/<bookId>/<capítulo><ext>`, con la
 *   extensión que decide [EncoderFormat.choose] (`.ogg` en API 29+, `.m4a` de
 *   reserva); el sidecar lo publica [com.artur282.audilibros.tts.ChapterConverter]
 *   como `<capítulo>.json` junto al audio (ARQUITECTURA.md §9).
 * - Origen copiado al importar: `<root>/sources/<bookId>.<ext>`, con la
 *   extensión del formato (`.epub`, `.pdf`); es la fuente que leen los
 *   `ChapterSource` y sobrevive al permiso de SAF.
 * - Texto preparado por la pantalla: `<root>/conversion/<bookId>/<capítulo>.txt`
 *   (camino heredado de [StagedChapterSource]).
 *
 * Las rutas son deterministas a partir de `(bookId, capítulo)`: reconvertir un
 * capítulo escribe sobre las mismas rutas, y así la reanudación no acumula
 * ficheros huérfanos.
 */
class ConversionStorage(private val root: File) {

    /** Raíz del audio publicado (`filesDir/audio`). */
    val audioRoot: File = File(root, AUDIO_DIR)

    /** Raíz de los orígenes copiados al importar (`filesDir/sources`). */
    val sourcesRoot: File = File(root, SOURCES_DIR)

    /** Raíz de los capítulos preparados (`filesDir/conversion`). */
    val stagedRoot: File = File(root, STAGED_DIR)

    /** Raíz del texto de lectura cacheado (`filesDir/read`). */
    val readRoot: File = File(root, READ_DIR)

    /** EPUB de origen de [bookId]: `sources/<bookId>.epub` (compatibilidad). */
    fun sourceFile(bookId: String): File = sourceFile(bookId, EPUB_EXTENSION)

    /** Origen de [bookId] para [extension] (sin punto): `sources/<bookId>.<ext>`. */
    fun sourceFile(bookId: String, extension: String): File =
        File(sourcesRoot, "$bookId.$extension")

    /**
     * Fichero de lectura cacheado de [bookId]/[chapterIndex], bajo [readRoot].
     * [com.artur282.audilibros.lector.LectorTextCache] es su único escritor.
     */
    fun readFile(bookId: String, chapterIndex: Int): File =
        archivoDeLectura(readRoot, bookId, chapterIndex)

    /**
     * Copia [bytes] al origen de [bookId] de forma atómica: escribe
     * `<bookId>.<ext>.part` y lo renombra. Si el fichero existente ya tiene el
     * tamaño esperado no se reescribe; si estaba truncado, se repara.
     */
    fun writeSource(bookId: String, extension: String, bytes: ByteArray): File {
        val target = sourceFile(bookId, extension)
        if (target.isFile && target.length() == bytes.size.toLong()) return target
        target.parentFile?.mkdirs()
        val partial = File(target.parentFile, "${target.name}$PARTIAL_SUFFIX")
        partial.writeBytes(bytes)
        Files.move(
            partial.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
        return target
    }

    /** Fichero final del capítulo (sin publicar: `.part` lo gestiona el encoder). */
    fun audioFile(bookId: String, chapterIndex: Int, sampleRate: Int): File =
        File(
            File(audioRoot, bookId),
            "$chapterIndex${EncoderFormat.choose(sampleRate).container.extension}",
        )

    /** Texto normalizado que la pantalla deja para que el Worker lo convierta. */
    fun stagedFile(bookId: String, chapterIndex: Int): File =
        File(File(stagedRoot, bookId), "$chapterIndex$TEXT_EXTENSION")

    private companion object {
        const val AUDIO_DIR = "audio"
        const val SOURCES_DIR = "sources"
        const val STAGED_DIR = "conversion"
        const val READ_DIR = "read"
        const val TEXT_EXTENSION = ".txt"
        const val EPUB_EXTENSION = "epub"
        const val PARTIAL_SUFFIX = ".part"
    }
}

/**
 * Única definición del camino del texto de lectura: `<root>/<bookId>/<cap>.json`.
 * La comparten [ConversionStorage.readFile] y
 * [com.artur282.audilibros.lector.LectorTextCache] para que no haya dos
 * convenciones que puedan divergir.
 */
fun archivoDeLectura(root: File, bookId: String, chapterIndex: Int): File =
    File(File(root, bookId), "$chapterIndex.json")
