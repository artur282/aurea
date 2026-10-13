package com.artur282.audilibros.crash

import java.io.File
import java.io.FileOutputStream

/**
 * Destinos donde se deja el informe, en orden: la carpeta interna y, si el
 * dispositivo la tiene montada, la externa (`getExternalFilesDir("crashes")`).
 * La externa no exige permisos y se puede extraer con `adb pull` aunque la
 * app instalada sea un release no depurable. Sin duplicados; la selección es
 * pura para poder probarla en JVM.
 */
internal fun crashDestinations(internalDir: File, externalDir: File?): List<File> =
    listOfNotNull(internalDir, externalDir).distinctBy { it.absolutePath }

/**
 * Manejador global de excepciones no capturadas: escribe el informe
 * `crash-<timestamp>.txt` en **todos** los destinos de [crashDestinations] y
 * **delega** en el manejador anterior para no cambiar lo que hace el sistema
 * (en Android, cerrar el proceso).
 *
 * La escritura es síncrona y con `fd.sync()`: el proceso puede morir justo
 * después de delegar y el fichero tiene que estar ya en disco. Cada destino es
 * best-effort e independiente: un fallo al escribir en uno no evita el otro ni
 * la delegación, y sin manejador anterior la excepción se relanza: en ningún
 * caso se traga.
 */
class CrashRecorder(
    private val crashesDirs: List<File>,
    private val contextFactory: (timestampMillis: Long, threadName: String) -> CrashContext,
    private val previous: Thread.UncaughtExceptionHandler?,
    private val logTail: () -> String? = { null },
    private val clock: () -> Long = System::currentTimeMillis,
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, error: Throwable) {
        runCatching { write(thread, error) }
        val delegate = previous ?: throw error
        delegate.uncaughtException(thread, error)
    }

    private fun write(thread: Thread, error: Throwable) {
        val timestamp = clock()
        val report = CrashReport.format(
            context = contextFactory(timestamp, thread.name),
            error = error,
            logTail = logTail(),
        ).toByteArray(Charsets.UTF_8)
        val name = CrashReport.fileName(timestamp)
        crashesDirs.forEach { dir -> runCatching { writeTo(dir, name, report) } }
    }

    private fun writeTo(dir: File, name: String, report: ByteArray) {
        dir.mkdirs()
        FileOutputStream(File(dir, name)).use { output ->
            output.write(report)
            output.flush()
            output.fd.sync()
        }
    }
}
