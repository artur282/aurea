package com.artur282.aurea.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private val Context.ajustesDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Ajustes de reproducción que la pantalla del reproductor persiste en
 * DataStore: la velocidad por defecto (0,5×–3×), el rebobinado al reanudar
 * (5/10/15/30 s) y el doble toque del auricular Bluetooth. El contrato existe
 * para que los tests JVM del ViewModel inyecten un doble sin montar un
 * DataStore.
 */
interface AjustesDeReproduccion {

    /** Velocidad con la que arranca cada escucha. */
    val velocidadPorDefecto: Flow<Float>

    /** Segundos que se retrocede al reanudar un libro a medias. */
    val rebobinadoSegundos: Flow<Int>

    /**
     * Si el doble toque de los botones del auricular Bluetooth busca ±15/30 s
     * en lugar de cambiar de capítulo. Activo por defecto; el valor por
     * defecto de la interfaz deja compilando los dobles de JVM que no tocan el
     * auricular.
     */
    val dobleToqueBluetooth: Flow<Boolean>
        get() = flowOf(DOBLE_TOQUE_POR_DEFECTO)

    /** Persiste la velocidad elegida; debe caer en el rango soportado. */
    suspend fun setVelocidadPorDefecto(velocidad: Float)

    /** Persiste el rebobinado elegido; debe estar en [REBOBINADOS_VALIDOS]. */
    suspend fun setRebobinadoSegundos(segundos: Int)

    /** Persiste el interruptor del doble toque Bluetooth. */
    suspend fun setDobleToqueBluetooth(activo: Boolean) = Unit

    companion object {
        const val VELOCIDAD_POR_DEFECTO = 1.0f
        const val VELOCIDAD_MINIMA = 0.5f
        const val VELOCIDAD_MAXIMA = 3.0f
        const val REBOBINADO_POR_DEFECTO = 10
        val REBOBINADOS_VALIDOS = setOf(5, 10, 15, 30)

        /** El doble toque del auricular queda activo salvo que se apague. */
        const val DOBLE_TOQUE_POR_DEFECTO = true
    }
}

/**
 * Diccionario de pronunciación global que la pantalla de Ajustes persiste en
 * DataStore como JSON. El contrato existe para que los tests JVM del ViewModel
 * inyecten un doble sin montar un DataStore.
 */
interface AjustesDeDiccionario {

    /**
     * JSON del diccionario (`[{"pattern":"…","replacement":"…"}]`); emite
     * [DICCIONARIO_VACIO] mientras no haya valor guardado.
     */
    val diccionarioPronunciacion: Flow<String>

    /** Persiste el JSON que la pantalla ya validó regla a regla. */
    suspend fun setDiccionarioPronunciacion(json: String)

    companion object {
        /** JSON de un diccionario sin reglas. */
        const val DICCIONARIO_VACIO = "[]"
    }
}

/**
 * Ajustes de audio de la fase 6 que el `AudioEffectsController` del servicio de
 * reproducción aplica sobre su `ExoPlayer`: saltar silencios y el bloque de
 * ecualizador + realce de graves. El contrato existe para que el controlador y
 * los tests JVM no monten un DataStore.
 */
interface AjustesDeAudio {

    /** Si el reproductor recorta las pausas largas durante la escucha. */
    val saltarSilencios: Flow<Boolean>

    /** Si el ecualizador y el realce de graves están aplicándose. */
    val ecualizadorActivo: Flow<Boolean>

    /** Índice del preset de ecualizador elegido; el dispositivo acota. */
    val ecualizadorPreset: Flow<Int>

    /** Intensidad del realce de graves en la escala del efecto (0..1000). */
    val bassBoost: Flow<Int>

    /** Persiste el interruptor de saltar silencios. */
    suspend fun setSaltarSilencios(activo: Boolean)

    /** Persiste el interruptor del ecualizador y los graves. */
    suspend fun setEcualizadorActivo(activo: Boolean)

    /** Persiste el índice de preset elegido; no admite negativos. */
    suspend fun setEcualizadorPreset(indice: Int)

    /** Persiste el realce de graves; debe caer en [BASS_MINIMO]..[BASS_MAXIMO]. */
    suspend fun setBassBoost(porcentaje: Int)

    companion object {
        const val SALTAR_SILENCIOS_POR_DEFECTO = false
        const val ECUALIZADOR_ACTIVO_POR_DEFECTO = false
        const val PRESET_POR_DEFECTO = 0
        const val BASS_POR_DEFECTO = 0
        const val BASS_MINIMO = 0
        const val BASS_MAXIMO = 1000
    }
}

/**
 * Límite de la caché de audio configurable desde Ajustes. El contrato existe
 * para que el ViewModel de almacenamiento y sus tests JVM no monten un
 * DataStore.
 */
interface AjustesDeCache {

    /** Bytes de audio evictable que la app puede conservar como máximo. */
    val cacheLimitBytes: Flow<Long>

    /** Persiste el límite elegido; debe ser positivo. */
    suspend fun setCacheLimitBytes(bytes: Long)

    companion object {
        /** Un gibibyte en bytes, la unidad de los chips de la pantalla. */
        const val GIB: Long = 1024L * 1024 * 1024

        /** Límite por defecto: 4 GB (decisión de la fase 6). */
        const val LIMITE_POR_DEFECTO: Long = 4 * GIB

        /** Límites ofrecidos como chips en Ajustes: 2, 4 y 8 GB. */
        val LIMITES_GB: List<Long> = listOf(2 * GIB, 4 * GIB, 8 * GIB)
    }
}

/**
 * Paleta del modo lectura: el fondo y la tinta con la que se pinta el texto.
 *
 * `PAPEL` es la dirección cálida de la app; `OLED` usa negro puro para gastar
 * menos en paneles OLED; `SEPIA` imita el papel viejo y `ALTO_CONTRASTE` lleva
 * blanco y negro sin matices. El color concreto de cada paleta lo resuelve la
 * capa de UI: aquí solo se persiste el nombre.
 */
enum class PaletaLectura {
    PAPEL,
    OLED,
    SEPIA,
    ALTO_CONTRASTE;

    companion object {

        /** El valor guardado si se reconoce; si falta o no, [PAPEL]. */
        fun desdeGuardado(nombre: String?): PaletaLectura =
            entries.firstOrNull { it.name == nombre } ?: PAPEL
    }
}

/**
 * Ajustes de tipografía del modo lectura: tamaño en sp (14–30, por defecto 18),
 * interlineado como múltiplo del tamaño (1,2–2,0; por defecto 1,6), margen
 * lateral en dp (8–32, por defecto 16) y paleta de lectura (por defecto
 * [PaletaLectura.PAPEL]). El contrato existe para que el ViewModel del lector y
 * sus tests JVM inyecten un doble sin montar un DataStore.
 */
interface AjustesDeLectura {

    /** Tamaño del texto del lector en sp. */
    val tamanoTextoSp: Flow<Int>

    /** Múltiplo del tamaño que usa el lector como alto de línea. */
    val interlineado: Flow<Float>

    /**
     * Margen lateral del texto en dp. Tiene valor por defecto para que los
     * dobles JVM que no lo tocan sigan compilando.
     */
    val margenLateralDp: Flow<Int>
        get() = flowOf(MARGEN_POR_DEFECTO)

    /**
     * Paleta con la que se pinta el texto. Tiene valor por defecto para que los
     * dobles JVM que no la tocan sigan compilando.
     */
    val paletaLectura: Flow<PaletaLectura>
        get() = flowOf(PALETA_POR_DEFECTO)

    /** Persiste el tamaño elegido; debe caer en [TAMANO_MINIMO]..[TAMANO_MAXIMO]. */
    suspend fun setTamanoTextoSp(sp: Int)

    /** Persiste el interlineado elegido; debe caer en [INTERLINEADO_MINIMO]..[INTERLINEADO_MAXIMO]. */
    suspend fun setInterlineado(valor: Float)

    /** Persiste el margen elegido; debe caer en [MARGEN_MINIMO]..[MARGEN_MAXIMO]. */
    suspend fun setMargenLateral(dp: Int) = Unit

    /** Persiste la paleta elegida. */
    suspend fun setPaletaLectura(paleta: PaletaLectura) = Unit

    companion object {
        const val TAMANO_POR_DEFECTO = 18
        const val TAMANO_MINIMO = 14
        const val TAMANO_MAXIMO = 30

        /** Tamaños que ofrece la hoja «Lectura». */
        val TAMANOS_OFRECIDOS = listOf(14, 16, 18, 20, 24)

        const val INTERLINEADO_POR_DEFECTO = 1.6f
        const val INTERLINEADO_MINIMO = 1.2f
        const val INTERLINEADO_MAXIMO = 2.0f

        /** Interlineados que ofrece la hoja «Lectura». */
        val INTERLINEADOS_OFRECIDOS = listOf(1.2f, 1.5f, 1.8f)

        const val MARGEN_POR_DEFECTO = 16
        const val MARGEN_MINIMO = 8
        const val MARGEN_MAXIMO = 32

        /** Márgenes laterales que ofrece la hoja «Lectura». */
        val MARGENES_OFRECIDOS = listOf(8, 16, 24, 32)

        /** Paleta con la que arranca el lector. */
        val PALETA_POR_DEFECTO = PaletaLectura.PAPEL
    }
}

/**
 * Ajustes que solo se tocan desde la UI y que no merecen una tabla Room
 * (ARQUITECTURA.md §10): tema, voz por defecto, velocidad por defecto,
 * rebobinado al reanudar, doble toque del auricular, diccionario de
 * pronunciación, efectos de audio, límite de la caché de audio y tipografía
 * (tamaño, interlineado, margen y paleta) del modo lectura.
 *
 * El constructor con [DataStore] existe para los tests instrumentados, que
 * montan su propio fichero temporal sin tocar el singleton de la app.
 */
/** Ajustes de la búsqueda de actualizaciones. */
interface AjustesDeActualizacion {

    /** Buscar releases nuevas en segundo plano; activo por defecto. */
    val actualizacionesAutomaticas: Flow<Boolean>
        get() = flowOf(ACTUALIZACIONES_POR_DEFECTO)

    /** Persiste el interruptor de búsqueda automática. */
    suspend fun setActualizacionesAutomaticas(activo: Boolean) = Unit

    companion object {
        const val ACTUALIZACIONES_POR_DEFECTO = true
    }
}

class SettingsRepository(private val dataStore: DataStore<Preferences>) :
    AjustesDeReproduccion,
    AjustesDeActualizacion,
    AjustesDeDiccionario,
    AjustesDeAudio,
    AjustesDeCache,
    AjustesDeLectura {

    constructor(context: Context) : this(context.applicationContext.ajustesDataStore)

    /** Tema elegido; emite [ThemeMode.POR_DEFECTO] mientras no haya valor. */
    val themeMode: Flow<ThemeMode> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias -> ThemeMode.fromStored(preferencias[CLAVE_TEMA]) }

    /** Id de la voz por defecto del catálogo, o `null` si aún no se eligió. */
    val vozPorDefecto: Flow<String?> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias -> preferencias[CLAVE_VOZ] }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferencias -> preferencias[CLAVE_TEMA] = mode.name }
    }

    /** Si el primer arranque ya se completó (pantalla de bienvenida, fase 8). */
    val primerArranqueCompletado: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias -> preferencias[CLAVE_PRIMER_ARRANQUE] ?: false }

    /** Marca el primer arranque como completado; ya no se deshace. */
    suspend fun setPrimerArranqueCompletado(completado: Boolean) {
        dataStore.edit { preferencias -> preferencias[CLAVE_PRIMER_ARRANQUE] = completado }
    }

    /** Fija (o limpia con `null`) la voz por defecto del catálogo de voces. */
    suspend fun setVozPorDefecto(id: String?) {
        dataStore.edit { preferencias ->
            if (id == null) {
                preferencias.remove(CLAVE_VOZ)
            } else {
                preferencias[CLAVE_VOZ] = id
            }
        }
    }

    /** Velocidad por defecto; un valor ausente cae a 1,0×. */
    override val velocidadPorDefecto: Flow<Float> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_VELOCIDAD] ?: AjustesDeReproduccion.VELOCIDAD_POR_DEFECTO
        }

    /** Rebobinado al reanudar; un valor corrupto cae al de por defecto. */
    override val rebobinadoSegundos: Flow<Int> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_REBOBINADO]
                ?.takeIf { segundos -> segundos in AjustesDeReproduccion.REBOBINADOS_VALIDOS }
                ?: AjustesDeReproduccion.REBOBINADO_POR_DEFECTO
        }

    override suspend fun setVelocidadPorDefecto(velocidad: Float) {
        val rango = AjustesDeReproduccion.VELOCIDAD_MINIMA..AjustesDeReproduccion.VELOCIDAD_MAXIMA
        require(velocidad in rango) {
            "La velocidad por defecto debe estar entre " +
                "${AjustesDeReproduccion.VELOCIDAD_MINIMA}× y " +
                "${AjustesDeReproduccion.VELOCIDAD_MAXIMA}×: $velocidad"
        }
        dataStore.edit { preferencias -> preferencias[CLAVE_VELOCIDAD] = velocidad }
    }

    override suspend fun setRebobinadoSegundos(segundos: Int) {
        require(segundos in AjustesDeReproduccion.REBOBINADOS_VALIDOS) {
            "El rebobinado al reanudar debe ser uno de " +
                "${AjustesDeReproduccion.REBOBINADOS_VALIDOS}: $segundos"
        }
        dataStore.edit { preferencias -> preferencias[CLAVE_REBOBINADO] = segundos }
    }

    /** Doble toque del auricular activo salvo que el usuario lo apague. */
    override val dobleToqueBluetooth: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_DOBLE_TOQUE_BLUETOOTH]
                ?: AjustesDeReproduccion.DOBLE_TOQUE_POR_DEFECTO
        }

    override suspend fun setDobleToqueBluetooth(activo: Boolean) {
        dataStore.edit { preferencias -> preferencias[CLAVE_DOBLE_TOQUE_BLUETOOTH] = activo }
    }

    /** Búsqueda automática activa salvo que el usuario la apague. */
    override val actualizacionesAutomaticas: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_ACTUALIZACIONES]
                ?: AjustesDeActualizacion.ACTUALIZACIONES_POR_DEFECTO
        }

    override suspend fun setActualizacionesAutomaticas(activo: Boolean) {
        dataStore.edit { preferencias -> preferencias[CLAVE_ACTUALIZACIONES] = activo }
    }

    /** Diccionario global en JSON; sin valor guardado emite `[]`. */
    override val diccionarioPronunciacion: Flow<String> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_DICCIONARIO] ?: AjustesDeDiccionario.DICCIONARIO_VACIO
        }

    override suspend fun setDiccionarioPronunciacion(json: String) {
        dataStore.edit { preferencias -> preferencias[CLAVE_DICCIONARIO] = json }
    }

    /** Saltar silencios; sin valor guardado el reproductor no recorta nada. */
    override val saltarSilencios: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_SALTAR_SILENCIOS] ?: AjustesDeAudio.SALTAR_SILENCIOS_POR_DEFECTO
        }

    /** Ecualizador apagado salvo que el usuario lo encienda. */
    override val ecualizadorActivo: Flow<Boolean> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_ECUALIZADOR_ACTIVO] ?: AjustesDeAudio.ECUALIZADOR_ACTIVO_POR_DEFECTO
        }

    /** Preset elegido; un valor corrupto cae al de por defecto. */
    override val ecualizadorPreset: Flow<Int> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_ECUALIZADOR_PRESET]
                ?.takeIf { indice -> indice >= 0 }
                ?: AjustesDeAudio.PRESET_POR_DEFECTO
        }

    /** Realce de graves; un valor corrupto cae al de por defecto. */
    override val bassBoost: Flow<Int> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_BASS_BOOST]
                ?.takeIf { valor -> valor in AjustesDeAudio.BASS_MINIMO..AjustesDeAudio.BASS_MAXIMO }
                ?: AjustesDeAudio.BASS_POR_DEFECTO
        }

    override suspend fun setSaltarSilencios(activo: Boolean) {
        dataStore.edit { preferencias -> preferencias[CLAVE_SALTAR_SILENCIOS] = activo }
    }

    override suspend fun setEcualizadorActivo(activo: Boolean) {
        dataStore.edit { preferencias -> preferencias[CLAVE_ECUALIZADOR_ACTIVO] = activo }
    }

    override suspend fun setEcualizadorPreset(indice: Int) {
        require(indice >= 0) { "El preset del ecualizador no puede ser negativo: $indice" }
        dataStore.edit { preferencias -> preferencias[CLAVE_ECUALIZADOR_PRESET] = indice }
    }

    override suspend fun setBassBoost(porcentaje: Int) {
        val rango = AjustesDeAudio.BASS_MINIMO..AjustesDeAudio.BASS_MAXIMO
        require(porcentaje in rango) {
            "El realce de graves debe estar entre ${AjustesDeAudio.BASS_MINIMO} y " +
                "${AjustesDeAudio.BASS_MAXIMO}: $porcentaje"
        }
        dataStore.edit { preferencias -> preferencias[CLAVE_BASS_BOOST] = porcentaje }
    }

    /** Límite de caché en bytes; sin valor o corrupto cae a los 4 GB por defecto. */
    override val cacheLimitBytes: Flow<Long> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_CACHE_LIMIT]
                ?.takeIf { bytes -> bytes > 0 }
                ?: AjustesDeCache.LIMITE_POR_DEFECTO
        }

    override suspend fun setCacheLimitBytes(bytes: Long) {
        require(bytes > 0) { "El límite de caché debe ser positivo: $bytes" }
        dataStore.edit { preferencias -> preferencias[CLAVE_CACHE_LIMIT] = bytes }
    }

    /** Tamaño del lector; sin valor o corrupto cae a los 18 sp por defecto. */
    override val tamanoTextoSp: Flow<Int> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_LECTURA_TAMANO]
                ?.takeIf { sp -> sp in AjustesDeLectura.TAMANO_MINIMO..AjustesDeLectura.TAMANO_MAXIMO }
                ?: AjustesDeLectura.TAMANO_POR_DEFECTO
        }

    /** Interlineado del lector; sin valor o corrupto cae al 1,6 por defecto. */
    override val interlineado: Flow<Float> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_LECTURA_INTERLINEADO]
                ?.takeIf { valor ->
                    valor in AjustesDeLectura.INTERLINEADO_MINIMO..AjustesDeLectura.INTERLINEADO_MAXIMO
                }
                ?: AjustesDeLectura.INTERLINEADO_POR_DEFECTO
        }

    override suspend fun setTamanoTextoSp(sp: Int) {
        val rango = AjustesDeLectura.TAMANO_MINIMO..AjustesDeLectura.TAMANO_MAXIMO
        require(sp in rango) {
            "El tamaño del lector debe estar entre ${AjustesDeLectura.TAMANO_MINIMO} y " +
                "${AjustesDeLectura.TAMANO_MAXIMO} sp: $sp"
        }
        dataStore.edit { preferencias -> preferencias[CLAVE_LECTURA_TAMANO] = sp }
    }

    override suspend fun setInterlineado(valor: Float) {
        val rango = AjustesDeLectura.INTERLINEADO_MINIMO..AjustesDeLectura.INTERLINEADO_MAXIMO
        require(valor in rango) {
            "El interlineado debe estar entre ${AjustesDeLectura.INTERLINEADO_MINIMO} y " +
                "${AjustesDeLectura.INTERLINEADO_MAXIMO}: $valor"
        }
        dataStore.edit { preferencias -> preferencias[CLAVE_LECTURA_INTERLINEADO] = valor }
    }

    /** Margen lateral del lector; sin valor o corrupto cae a los 16 dp por defecto. */
    override val margenLateralDp: Flow<Int> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            preferencias[CLAVE_LECTURA_MARGEN]
                ?.takeIf { dp -> dp in AjustesDeLectura.MARGEN_MINIMO..AjustesDeLectura.MARGEN_MAXIMO }
                ?: AjustesDeLectura.MARGEN_POR_DEFECTO
        }

    /** Paleta del lector; sin valor o con un nombre desconocido emite Papel. */
    override val paletaLectura: Flow<PaletaLectura> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferencias ->
            PaletaLectura.desdeGuardado(preferencias[CLAVE_LECTURA_PALETA])
        }

    override suspend fun setMargenLateral(dp: Int) {
        val rango = AjustesDeLectura.MARGEN_MINIMO..AjustesDeLectura.MARGEN_MAXIMO
        require(dp in rango) {
            "El margen del lector debe estar entre ${AjustesDeLectura.MARGEN_MINIMO} y " +
                "${AjustesDeLectura.MARGEN_MAXIMO} dp: $dp"
        }
        dataStore.edit { preferencias -> preferencias[CLAVE_LECTURA_MARGEN] = dp }
    }

    override suspend fun setPaletaLectura(paleta: PaletaLectura) {
        dataStore.edit { preferencias -> preferencias[CLAVE_LECTURA_PALETA] = paleta.name }
    }

    private companion object {
        val CLAVE_TEMA = stringPreferencesKey("tema")
        val CLAVE_VOZ = stringPreferencesKey("voz_por_defecto")
        val CLAVE_VELOCIDAD = floatPreferencesKey("velocidad_por_defecto")
        val CLAVE_REBOBINADO = intPreferencesKey("rebobinado_segundos")
        val CLAVE_DOBLE_TOQUE_BLUETOOTH = booleanPreferencesKey("doble_toque_bluetooth")
        val CLAVE_DICCIONARIO = stringPreferencesKey("diccionario_pronunciacion")
        val CLAVE_SALTAR_SILENCIOS = booleanPreferencesKey("saltar_silencios")
        val CLAVE_ECUALIZADOR_ACTIVO = booleanPreferencesKey("ecualizador_activo")
        val CLAVE_ECUALIZADOR_PRESET = intPreferencesKey("ecualizador_preset")
        val CLAVE_BASS_BOOST = intPreferencesKey("bass_boost")
        val CLAVE_CACHE_LIMIT = longPreferencesKey("cache_limit_bytes")
        val CLAVE_LECTURA_TAMANO = intPreferencesKey("lectura_tamano_sp")
        val CLAVE_LECTURA_INTERLINEADO = floatPreferencesKey("lectura_interlineado")
        val CLAVE_LECTURA_MARGEN = intPreferencesKey("lectura_margen_dp")
        val CLAVE_LECTURA_PALETA = stringPreferencesKey("lectura_paleta")
        val CLAVE_PRIMER_ARRANQUE = booleanPreferencesKey("primer_arranque_completado")
        val CLAVE_ACTUALIZACIONES = booleanPreferencesKey("actualizaciones_automaticas")
    }
}
