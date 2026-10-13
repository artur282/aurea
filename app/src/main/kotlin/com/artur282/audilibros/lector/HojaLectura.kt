package com.artur282.audilibros.lector

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.data.settings.AjustesDeLectura

/** Tag de la hoja «Lectura» para los tests instrumentados. */
const val TAG_HOJA_LECTURA = "lector_hoja_lectura"

/** Tag del chip de tamaño [sp] para los tests instrumentados. */
fun tagChipTamano(sp: Int): String = "lector_tamano_$sp"

/** Tag del chip de interlineado [valor] para los tests instrumentados. */
fun tagChipInterlineado(valor: Float): String = "lector_interlineado_$valor"

/**
 * Hoja «Lectura»: tamaño de texto (14/16/18/20/24 sp) e interlineado
 * (1,2/1,5/1,8) persistidos en DataStore; cada chip aplica el valor al
 * instante y la selección refleja el guardado.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun HojaLectura(
    tamanoSp: Int,
    interlineado: Float,
    onTamano: (Int) -> Unit,
    onInterlineado: (Float) -> Unit,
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
        }
    }
}

private fun etiquetaInterlineado(valor: Float): String =
    valor.toString().replace('.', ',')
