package com.artur282.aurea.ui.ajustes

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.artur282.aurea.AureaApp
import com.artur282.aurea.R
import com.artur282.aurea.actualizaciones.FaseActualizacion
import com.artur282.aurea.actualizaciones.UpdateViewModel
import com.artur282.aurea.data.settings.AjustesDeAudio
import com.artur282.aurea.data.settings.AjustesDeCache
import com.artur282.aurea.data.settings.AjustesDeLectura
import com.artur282.aurea.data.settings.AjustesDeReproduccion
import com.artur282.aurea.data.settings.ThemeMode
import com.artur282.aurea.playback.DoubleTapSeek
import com.artur282.aurea.playback.EffectsState
import com.artur282.aurea.player.formatearVelocidad
import com.artur282.aurea.ui.kit.BotonContorno
import com.artur282.aurea.ui.kit.BotonPrimario
import com.artur282.aurea.ui.kit.BotonTonal
import com.artur282.aurea.ui.kit.ChipFiltro
import com.artur282.aurea.ui.kit.RadioTarjeta
import kotlin.math.roundToInt

/** Aviso honesto cuando el dispositivo no ofrece el motor de efectos. */
const val AVISO_SIN_EFECTOS =
    "Este dispositivo no ofrece efectos de audio; el ecualizador queda " +
        "deshabilitado y la reproducción no se ve afectada."

/**
 * Ajustes de la fase 8 según la lámina `ajustes_y_diccionario`: cabecera de
 * configuración y secciones agrupadas en tarjetas con icono (reproducción,
 * lectura acompañada, diccionario, almacenamiento, sistema y avanzado).
 *
 * Los parámetros con valor por defecto (velocidad, rebobinado y doble toque
 * del auricular) nacen con el valor por defecto del plan para que el shell
 * siga compilando sin cablearlos; `AureaAppShell` los conecta a
 * `SettingsRepository`.
 */
@Composable
fun PantallaAjustes(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    saltarSilencios: Boolean,
    onSaltarSilenciosChange: (Boolean) -> Unit,
    efectos: EffectsState,
    ecualizadorActivo: Boolean,
    onEcualizadorActivoChange: (Boolean) -> Unit,
    onEcualizadorPresetChange: (Int) -> Unit,
    bassPercent: Int,
    onBassPercentChange: (Int) -> Unit,
    tamanoTextoSp: Int,
    onTamanoTextoChange: (Int) -> Unit,
    interlineado: Float,
    onInterlineadoChange: (Float) -> Unit,
    onAbrirDiccionario: () -> Unit,
    onAbrirAlmacenamiento: () -> Unit,
    onRepetirOnboarding: () -> Unit = {},
    onBorrarTodosLosDatos: () -> Unit = {},
    velocidadPorDefecto: Float = AjustesDeReproduccion.VELOCIDAD_POR_DEFECTO,
    onVelocidadPorDefectoChange: (Float) -> Unit = {},
    rebobinadoSegundos: Int = AjustesDeReproduccion.REBOBINADO_POR_DEFECTO,
    onRebobinadoSegundosChange: (Int) -> Unit = {},
    dobleToqueBluetooth: Boolean = AjustesDeReproduccion.DOBLE_TOQUE_POR_DEFECTO,
    onDobleToqueBluetoothChange: (Boolean) -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        CabeceraDePagina()

        SeccionDeAjustes(
            icono = painterResource(R.drawable.ic_play_circle_fill1),
            titulo = "REPRODUCCIÓN Y SÍNTESIS",
        ) {
            SelectorDeVelocidad(velocidadPorDefecto, onVelocidadPorDefectoChange)
            SelectorDeRebobinado(rebobinadoSegundos, onRebobinadoSegundosChange)
            FilaDeConmutador(
                titulo = "Doble toque del auricular",
                descripcion = "Un toque sigue cambiando de capítulo; el doble toque " +
                    "retrocede ${DoubleTapSeek.REWIND_MS / 1_000} s o avanza " +
                    "${DoubleTapSeek.FORWARD_MS / 1_000} s.",
                checked = dobleToqueBluetooth,
                onCheckedChange = onDobleToqueBluetoothChange,
            )
            FilaDeConmutador(
                titulo = "Saltar silencios",
                descripcion = "Recorta las pausas largas del audio para no cortar el ritmo.",
                checked = saltarSilencios,
                onCheckedChange = onSaltarSilenciosChange,
            )
            FilaDeConmutador(
                titulo = "Ecualizador",
                descripcion = if (efectos.available) {
                    "Perfiles de sonido y realce de graves para la voz."
                } else {
                    AVISO_SIN_EFECTOS
                },
                checked = ecualizadorActivo && efectos.available,
                enabled = efectos.available,
                onCheckedChange = onEcualizadorActivoChange,
            )
            if (efectos.available && efectos.presetNames.isNotEmpty()) {
                PerfilesDeEcualizador(
                    nombres = efectos.presetNames,
                    seleccionado = efectos.presetIndex,
                    habilitado = ecualizadorActivo,
                    onSeleccionar = onEcualizadorPresetChange,
                )
            }
            if (efectos.available) {
                RealceDeGraves(
                    porcentaje = bassPercent,
                    habilitado = ecualizadorActivo,
                    onCambiar = onBassPercentChange,
                )
            }
        }

        SeccionDeAjustes(
            icono = painterResource(R.drawable.ic_auto_stories),
            titulo = "LECTURA ACOMPAÑADA",
        ) {
            SelectorDeTema(themeMode, onThemeModeChange)
            SelectorDeTamanoTexto(
                tamanoTextoSp = tamanoTextoSp,
                onTamanoTextoChange = onTamanoTextoChange,
                interlineado = interlineado,
            )
            SelectorDeInterlineado(interlineado, onInterlineadoChange)
        }

        SeccionDeAjustes(
            icono = painterResource(R.drawable.ic_spellcheck),
            titulo = "DICCIONARIO DE PRONUNCIACIÓN",
        ) {
            Text(
                text = "El diccionario es local y manual: reglas de texto a texto " +
                    "que se aplican al reconvertir un capítulo. Los ya convertidos " +
                    "conservan su audio.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BotonTonal(
                texto = "Abrir diccionario",
                onClick = onAbrirDiccionario,
                icono = painterResource(R.drawable.ic_spellcheck),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SeccionDeAjustes(
            icono = painterResource(R.drawable.ic_storage),
            titulo = "ALMACENAMIENTO Y DESCARGAS",
        ) {
            Text(
                text = "Caché de audio con límite de " +
                    "${AjustesDeCache.LIMITE_POR_DEFECTO / AjustesDeCache.GIB} GB, " +
                    "anclado de libros y liberación de capítulos escuchados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "El audio convertido se exporta a la carpeta pública " +
                    "«Audiobooks» del dispositivo. La red solo se usa para el " +
                    "catálogo manual de voces.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BotonTonal(
                texto = "Almacenamiento y caché",
                onClick = onAbrirAlmacenamiento,
                icono = painterResource(R.drawable.ic_storage),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SeccionDeAjustes(
            icono = painterResource(R.drawable.ic_info),
            titulo = "ACERCA DEL SISTEMA",
        ) {
            FilaDeInfo(titulo = "Versión de Áurea", valor = versionDeLaApp())
            FilaDeInfo(titulo = "Licencia", valor = "GPL-3.0")
        }

        SeccionDeAjustes(
            icono = painterResource(R.drawable.ic_cloud_download),
            titulo = "ACTUALIZACIONES",
        ) {
            ActualizacionesContenido()
        }

        SeccionDeAjustes(
            icono = painterResource(R.drawable.ic_settings),
            titulo = "DATOS Y PERMISOS",
        ) {
            val context = LocalContext.current
            var confirmandoBorrado by remember { mutableStateOf(false) }
            BotonContorno(
                texto = "Repetir la introducción",
                onClick = onRepetirOnboarding,
                icono = painterResource(R.drawable.ic_play_arrow_fill1),
                modifier = Modifier.fillMaxWidth(),
            )
            BotonContorno(
                texto = "Permisos de la app",
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    context.startActivity(intent)
                },
                icono = painterResource(R.drawable.ic_settings),
                modifier = Modifier.fillMaxWidth(),
            )
            BotonContorno(
                texto = "Borrar todos los datos",
                onClick = { confirmandoBorrado = true },
                icono = painterResource(R.drawable.ic_delete),
                modifier = Modifier.fillMaxWidth(),
            )
            if (confirmandoBorrado) {
                AlertDialog(
                    onDismissRequest = { confirmandoBorrado = false },
                    title = { Text("¿Borrar todos los datos?") },
                    text = {
                        Text(
                            "Se borrarán los libros, el audio convertido, el progreso " +
                                "y los marcadores. Esta acción no se puede deshacer.",
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirmandoBorrado = false
                                onBorrarTodosLosDatos()
                            },
                        ) { Text("Borrar todo") }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmandoBorrado = false }) { Text("Cancelar") }
                    },
                )
            }
        }
    }
}

@Composable
private fun ActualizacionesContenido() {
    val app = LocalContext.current.applicationContext as? AureaApp ?: return
    val vm: UpdateViewModel = viewModel(factory = UpdateViewModel.factory(app))
    val state by vm.uiState.collectAsState()
    val ocupado = state.fase == FaseActualizacion.COMPROBANDO ||
        state.fase == FaseActualizacion.DESCARGANDO ||
        state.fase == FaseActualizacion.INSTALANDO

    FilaDeInfo(titulo = "Versión actual", valor = state.versionActual)
    Text(
        text = "Busca la última release de GitHub. La descarga usa Wi-Fi y Android " +
            "siempre pide confirmar la instalación: ninguna app normal puede " +
            "instalar un APK en silencio.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FilaDeConmutador(
        titulo = "Buscar actualizaciones automáticamente",
        descripcion = "Una revisión diaria con red no medida; si hay versión nueva, " +
            "la descarga y deja una notificación para instalar.",
        checked = state.automaticas,
        onCheckedChange = vm::setAutomaticas,
    )
    BotonTonal(
        texto = "Buscar ahora",
        onClick = vm::buscar,
        icono = painterResource(R.drawable.ic_refresh),
        habilitado = !ocupado,
        modifier = Modifier.fillMaxWidth(),
    )

    when (state.fase) {
        FaseActualizacion.INACTIVA -> Unit
        FaseActualizacion.COMPROBANDO -> Text(
            text = "Buscando la última release...",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FaseActualizacion.AL_DIA -> Text(
            text = state.mensaje ?: "Ya tenés la última versión.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FaseActualizacion.DISPONIBLE -> {
            Text(
                text = state.mensaje ?: "Hay una versión nueva.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
            BotonPrimario(
                texto = "Descargar e instalar",
                onClick = vm::descargarEInstalar,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        FaseActualizacion.DESCARGANDO -> {
            val progreso = state.progreso
            if (progreso == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(
                    progress = { progreso },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = (progreso * 100).roundToInt().toString() + " % descargado",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FaseActualizacion.INSTALANDO -> Text(
            text = state.mensaje ?: "Android abrió la confirmación de instalación.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FaseActualizacion.ERROR -> {
            Text(
                text = state.mensaje ?: "No se pudo actualizar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            BotonContorno(
                texto = "Abrir ajustes de instalación",
                onClick = vm::abrirAjustesDeInstalacion,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CabeceraDePagina() {
    Column {
        Text(
            text = "CONFIGURACIÓN",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Text("Preferencias y Motor", style = MaterialTheme.typography.headlineSmall)
    }
}

/** Sección de la lámina: título con icono fuera y tarjeta con el contenido. */
@Composable
private fun SeccionDeAjustes(
    icono: Painter,
    titulo: String,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = icono,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = titulo,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Surface(
            shape = RoundedCornerShape(RadioTarjeta),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = contenido,
            )
        }
    }
}

@Composable
private fun FilaDeEtiquetaYValor(titulo: String, valor: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(titulo, style = MaterialTheme.typography.titleSmall)
        Text(
            text = valor,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectorDeVelocidad(
    velocidad: Float,
    onCambiar: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilaDeEtiquetaYValor("Velocidad por defecto", formatearVelocidad(velocidad))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VELOCIDADES_OFRECIDAS.forEach { opcion ->
                ChipFiltro(
                    texto = formatearVelocidad(opcion),
                    seleccionado = velocidad == opcion,
                    onClick = { onCambiar(opcion) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectorDeRebobinado(
    segundosActuales: Int,
    onCambiar: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilaDeEtiquetaYValor("Rebobinar al reanudar", "$segundosActuales s")
        Text(
            text = "Vuelve atrás unos segundos tras pausar para recuperar el hilo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AjustesDeReproduccion.REBOBINADOS_VALIDOS.sorted().forEach { segundos ->
                ChipFiltro(
                    texto = "$segundos s",
                    seleccionado = segundosActuales == segundos,
                    onClick = { onCambiar(segundos) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectorDeTema(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tema de lectura", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemeMode.entries.forEach { modo ->
                ChipFiltro(
                    texto = etiquetaDe(modo),
                    seleccionado = themeMode == modo,
                    onClick = { onThemeModeChange(modo) },
                    icono = painterResource(iconoDe(modo)),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectorDeTamanoTexto(
    tamanoTextoSp: Int,
    onTamanoTextoChange: (Int) -> Unit,
    interlineado: Float,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilaDeEtiquetaYValor("Tamaño de tipografía", "$tamanoTextoSp sp")
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Muestra de texto sincronizado:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = TEXTO_DE_MUESTRA,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = tamanoTextoSp.sp,
                        lineHeight = (tamanoTextoSp * interlineado).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AjustesDeLectura.TAMANOS_OFRECIDOS.forEach { sp ->
                ChipFiltro(
                    texto = "$sp sp",
                    seleccionado = tamanoTextoSp == sp,
                    onClick = { onTamanoTextoChange(sp) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectorDeInterlineado(
    interlineado: Float,
    onInterlineadoChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Interlineado", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AjustesDeLectura.INTERLINEADOS_OFRECIDOS.forEach { valor ->
                ChipFiltro(
                    texto = valor.toString().replace('.', ','),
                    seleccionado = interlineado == valor,
                    onClick = { onInterlineadoChange(valor) },
                )
            }
        }
    }
}

@Composable
private fun FilaDeConmutador(
    titulo: String,
    descripcion: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleSmall)
            Text(
                text = descripcion,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PerfilesDeEcualizador(
    nombres: List<String>,
    seleccionado: Int,
    habilitado: Boolean,
    onSeleccionar: (Int) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        nombres.forEachIndexed { indice, nombre ->
            FilterChip(
                selected = indice == seleccionado,
                onClick = { onSeleccionar(indice) },
                enabled = habilitado,
                label = { Text(nombre) },
            )
        }
    }
}

@Composable
private fun RealceDeGraves(
    porcentaje: Int,
    habilitado: Boolean,
    onCambiar: (Int) -> Unit,
) {
    var valor by remember(porcentaje) { mutableFloatStateOf(porcentaje.toFloat()) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Realce de graves", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "${valor.roundToInt() / 10} %",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = valor,
            onValueChange = { nuevo -> valor = nuevo },
            onValueChangeFinished = { onCambiar(valor.roundToInt()) },
            valueRange = AjustesDeAudio.BASS_MINIMO.toFloat()..AjustesDeAudio.BASS_MAXIMO.toFloat(),
            enabled = habilitado,
        )
    }
}

@Composable
private fun FilaDeInfo(titulo: String, valor: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(titulo, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = valor,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun versionDeLaApp(): String {
    val context = LocalContext.current
    return remember(context) { context.versionName() }
}

private fun Context.versionName(): String {
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0)
    }
    return info.versionName.orEmpty()
}

private fun etiquetaDe(modo: ThemeMode): String = when (modo) {
    ThemeMode.OSCURO -> "Oscuro"
    ThemeMode.CLARO -> "Claro"
    ThemeMode.SISTEMA -> "Sistema"
}

private fun iconoDe(modo: ThemeMode): Int = when (modo) {
    ThemeMode.OSCURO -> R.drawable.ic_dark_mode
    ThemeMode.CLARO -> R.drawable.ic_light_mode
    ThemeMode.SISTEMA -> R.drawable.ic_brightness_auto
}

/** Velocidades de los chips de la lámina, con los extremos 0,5× y 3×. */
private val VELOCIDADES_OFRECIDAS = listOf(0.5f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f)

private const val TEXTO_DE_MUESTRA =
    "Así se verá el texto mientras sigues la narración con la voz."
