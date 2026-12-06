package com.artur282.aurea.tts

import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock

/**
 * Pool de motores TTS para convertir un capítulo con varias sesiones en
 * paralelo y reutilizarlas entre capítulos.
 *
 * **Por qué:** VITS no escala con hilos intra-op (1 nucleo 0.184 de RTF, 4
 * nucleos 0.221 en un bench externo), asi que un solo motor deja la mayor parte
 * de la CPU ociosa. Varias sesiones independientes con `numThreads = 1` si
 * aprovechan los nucleos.
 *
 * **Reutilizacion:** el motor se crea una vez por voz y sobrevive a los
 * capítulos; [close] lo libera cuando la cola queda vacia o muere el proceso.
 * Un paquete de otra voz invalida los motores guardados (cada uno recuerda la
 * config con la que se creo).
 *
 * **Hilos:** [withEngine] presta un motor en exclusiva; el bloque corre en el
 * hilo del llamador y no debe suspender. Como maximo [size] motores a la vez.
 *
 * @param maxEngines motores simultaneos; el llamador lo deriva de la RAM del
 *   dispositivo. Siempre >= 1.
 * @param factory construye el motor nativo; los tests lo sustituyen.
 */
class TtsEnginePool(
    maxEngines: Int,
    private val factory: (TtsConfig) -> TtsEngine,
) : AutoCloseable {

    /** Motores simultaneos del pool. */
    val size: Int = maxEngines.coerceAtLeast(1)

    private val permisos = Semaphore(size)
    private val mutex = Mutex()
    private val libres = ConcurrentLinkedDeque<Motor>()
    private val creados = AtomicInteger(0)

    /** Nanosegundos de sintesis nativa y de construccion, solo diagnostico. */
    private val nanosSintesis = AtomicLong(0L)
    private val nanosCreacion = AtomicLong(0L)
    @Volatile
    private var configVigente: TtsConfig? = null

    @Volatile
    private var cerrado = false

    /**
     * Deja al menos un motor listo para [config] y devuelve su frecuencia de
     * muestreo. Se llama antes de elegir el formato del encoder.
     */
    suspend fun prepare(config: TtsConfig): Int {
        mutex.withLock {
            // close() solo libera recursos: el pool vuelve a usarse en la
            // siguiente conversión.
            cerrado = false
            adoptar(config)
            libres.firstOrNull()?.let { return it.engine.sampleRate }
            val motor = crear(config)
            libres.addFirst(motor)
            return motor.engine.sampleRate
        }
    }

    /** Presta un motor en exclusiva mientras corre [block]. */
    suspend fun <T> withEngine(block: (TtsEngine) -> T): T {
        permisos.acquire()
        val motor = try {
            obtener()
        } catch (error: Throwable) {
            permisos.release()
            throw error
        }
        var devuelto = false
        try {
            val inicio = System.nanoTime()
            val valor = block(motor.engine)
            nanosSintesis.addAndGet(System.nanoTime() - inicio)
            devolver(motor)
            devuelto = true
            return valor
        } finally {
            if (!devuelto) descartar(motor)
        }
    }

    /** Libera los motores guardados; los prestados se cierran al devolverse. */
    override fun close() {
        val pendientes = mutableListOf<Motor>()
        while (true) pendientes += libres.pollFirst() ?: break
        pendientes.forEach { it.engine.close() }
        creados.addAndGet(-pendientes.size)
        cerrado = true
        configVigente = null
    }

    private suspend fun obtener(): Motor {
        libres.pollFirst()?.let { return it }
        return mutex.withLock {
            check(!cerrado) { "El pool de motores ya se cerro" }
            val config = configVigente ?: error("withEngine sin prepare")
            crear(config)
        }
    }

    private suspend fun devolver(motor: Motor) {
        val vigente = synchronized(this) { !cerrado && motor.config == configVigente }
        if (vigente) {
            libres.addFirst(motor)
        } else {
            motor.engine.close()
            creados.decrementAndGet()
        }
        permisos.release()
    }

    private suspend fun descartar(motor: Motor) {
        motor.engine.close()
        creados.decrementAndGet()
        permisos.release()
    }

    /** Cierra los motores guardados si la voz cambio; adoptar la nueva. */
    private fun adoptar(config: TtsConfig) {
        if (configVigente == config) return
        while (true) {
            val motor = libres.pollFirst() ?: break
            motor.engine.close()
            creados.decrementAndGet()
        }
        configVigente = config
    }

    private fun crear(config: TtsConfig): Motor {
        check(creados.get() < size) { "El pool ya creo sus $size motores" }
        val inicio = System.nanoTime()
        val motor = Motor(config, factory(config))
        nanosCreacion.addAndGet(System.nanoTime() - inicio)
        creados.incrementAndGet()
        return motor
    }

    /**
     * Nanosegundos de sintesis nativa acumulados desde la ultima lectura, sin
     * contar la espera por un motor libre. Es el numero que va a la metrica.
     */
    fun consumirNanosSintesis(): Long = nanosSintesis.getAndSet(0L)

    /** Nanosegundos de construccion de motores acumulados desde la ultima lectura. */
    fun consumirNanosCreacion(): Long = nanosCreacion.getAndSet(0L)

    private data class Motor(val config: TtsConfig, val engine: TtsEngine)
}
