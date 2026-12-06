package com.artur282.aurea.lector

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.artur282.aurea.data.settings.AjustesDeLectura
import com.artur282.aurea.data.settings.PaletaLectura
import com.artur282.aurea.ui.theme.coloresAurea

/** Tag de la hoja «Lectura» para los tests instrumentados. */
const val TAG_HOJA_LECTURA = "lector_hoja_lectura"

/** Tag del chip de tamaño [sp] para los tests instrumentados. */
fun tagChipTamano(sp: Int): String = "lector_tamano_$sp"

/** Tag del chip de interlineado [valor] para los tests instrumentados. */
fun tagChipInterlineado(valor: Float): String = "lector_interlineado_$valor"

/** Tag del chip de margen lateral [dp] para los tests instrumentados. */
fun tagChipMargen(dp: Int): String = "lector_margen_$dp"

/** Tag del chip de paleta [paleta] para los tests instrumentados. */
fun tagChipPaleta(paleta: PaletaLectura): String = "lector_paleta_${paleta.name}"

/**
 * Fondo y tinta con la que el lector pinta la página: dos colores por paleta,
 * sin depender del tema claro/oscuro de la app.
 */
@Immutable
data class ColoresDeLectura(val fondo: Color, val texto: Color)

/**
 * Mapea la paleta persistida a sus colores. `OLED` usa negro puro de fondo;
 * `ALTO_CONTRASTE`, blanco y negro sin matices; `PAPEL` reutiliza el papel
 * cálido de la dirección de la app y `SEPIA` lo lleva al papel viejo.
 */
internal fun coloresDeLectura(paleta: PaletaLectura): ColoresDeLectura = when (paleta) {
    PaletaLectura.PAPEL -> ColoresDeLectura(
        fondo = Color(0xFFEFE6D6),
        texto = Color(0xFF1B1712),
    )

    PaletaLectura.OLED -> ColoresDeLectura(
        fondo = Color(0xFF000000),
        texto = Color(0xFFE8E4DC),
    )

    PaletaLectura.SEPIA -> ColoresDeLectura(
        fondo = Color(0xFFF4ECD8),
        texto = Color(0xFF5B4636),
    )

    PaletaLectura.ALTO_CONTRASTE -> ColoresDeLectura(
        fondo = Color(0xFFFFFFFF),
        texto = Color(0xFF000000),
    )
}

/** Nombre visible de cada paleta en la hoja «Lectura». */
internal fun etiquetaPaleta(paleta: PaletaLectura): String = when (paleta) {
    PaletaLectura.PAPEL -> "Papel"
    PaletaLectura.OLED -> "OLED puro"
    PaletaLectura.SEPIA -> "Sepia"
    PaletaLectura.ALTO_CONTRASTE -> "Alto contraste"
}

/**
 * Hoja «Lectura»: tamaño de texto (14/16/18/20/24 sp), interlineado
 * (1,2/1,5/1,8), margen lateral (8/16/24/32 dp) y paleta (Papel, OLED puro,
 * Sepia, Alto contraste), persistidos en DataStore; cada chip aplica el valor
 * al instante y la selección refleja el guardado.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun HojaLectura(
    tamanoSp: Int,
    interlineado: Float,
    margenDp: Int = AjustesDeLectura.MARGEN_POR_DEFECTO,
    paleta: PaletaLectura = AjustesDeLectura.PALETA_POR_DEFECTO,
    onTamano: (Int) -> Unit,
    onInterlineado: (Float) -> Unit,
    onMargen: (Int) -> Unit = {},
    onPaleta: (PaletaLectura) -> Unit = {},
    onCerrar: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onCerrar,
        modifier = Modifier.testTag(TAG_HOJA_LECTURA),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Lectura", style = MaterialTheme.typography.titleLarge)
            Text("Tamaño del texto", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AjustesDeLectura.TAMANOS_OFRECIDOS.forEach { sp ->
                    FilterChip(
                        selected = tamanoSp == sp,
                        onClick = { onTamano(sp) },
                        label = { Text("$sp sp") },
                        modifier = Modifier.testTag(tagChipTamano(sp)),
                    )
                }
            }
            Text("Interlineado", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AjustesDeLectura.INTERLINEADOS_OFRECIDOS.forEach { valor ->
                    FilterChip(
                        selected = interlineado == valor,
                        onClick = { onInterlineado(valor) },
                        label = { Text(etiquetaInterlineado(valor)) },
                        modifier = Modifier.testTag(tagChipInterlineado(valor)),
                    )
                }
            }
            Text("Margen lateral", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AjustesDeLectura.MARGENES_OFRECIDOS.forEach { dp ->
                    FilterChip(
                        selected = margenDp == dp,
                        onClick = { onMargen(dp) },
                        label = { Text("$dp dp") },
                        modifier = Modifier.testTag(tagChipMargen(dp)),
                    )
                }
            }
            Text("Paleta", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PaletaLectura.entries.forEach { opcion ->
                    FilterChip(
                        selected = paleta == opcion,
                        onClick = { onPaleta(opcion) },
                        label = { Text(etiquetaPaleta(opcion)) },
                        leadingIcon = { MuestraDePaleta(opcion) },
                        modifier = Modifier.testTag(tagChipPaleta(opcion)),
                    )
                }
            }
        }
    }
}

/** Círculo con el fondo real de la paleta, con borde para que se vea siempre. */
@Composable
private fun MuestraDePaleta(paleta: PaletaLectura) {
    Box(
        modifier = Modifier
            .size(14.dp)
            .background(coloresDeLectura(paleta).fondo, CircleShape)
            .border(1.dp, MaterialTheme.coloresAurea.borde.copy(alpha = 0.6f), CircleShape),
    )
}

private fun etiquetaInterlineado(valor: Float): String =
    valor.toString().replace('.', ',')
