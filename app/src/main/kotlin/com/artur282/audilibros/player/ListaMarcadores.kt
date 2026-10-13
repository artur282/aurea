package com.artur282.audilibros.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.R
import com.artur282.audilibros.data.BookmarkEntity
import com.artur282.audilibros.ui.kit.EstadoVacio
import com.artur282.audilibros.ui.kit.RadioTarjeta

/** Tag de la lista de marcadores para los tests instrumentados. */
const val TAG_LISTA_MARCADORES = "lista-marcadores"

/** Tag del campo de nota del diálogo de edición. */
const val TAG_NOTA_EDICION = "nota-edicion-marcador"

/** Tag de la fila de un marcador concreto. */
fun tagMarcadorFila(id: Long) = "marcador-fila-$id"

/** Tag del botón de editar la nota de un marcador concreto. */
fun tagBotonEditarMarcador(id: Long) = "marcador-editar-$id"

/** Tag del botón de borrar un marcador concreto. */
fun tagBotonBorrarMarcador(id: Long) = "marcador-borrar-$id"

/**
 * Lista de marcadores del libro: cada tarjeta enseña su capítulo, su tiempo y su
 * nota; tocarla salta al punto marcado, el lápiz edita la nota y la papelera
 * pide confirmación antes de borrar.
 */
@Composable
fun ListaMarcadores(
    marcadores: List<BookmarkEntity>,
    onIrA: (BookmarkEntity) -> Unit,
    onBorrar: (Long) -> Unit,
    onActualizarNota: (Long, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editando by remember { mutableStateOf<BookmarkEntity?>(null) }
    var borrando by remember { mutableStateOf<BookmarkEntity?>(null) }

    if (marcadores.isEmpty()) {
        EstadoVacio(
            icono = painterResource(R.drawable.ic_bookmark_add),
            titulo = "Sin marcadores",
            texto = "Todavía no hay marcadores en este libro.",
            modifier = modifier,
        )
    } else {
        LazyColumn(
            modifier = modifier
                .heightIn(max = 360.dp)
                .testTag(TAG_LISTA_MARCADORES),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(marcadores, key = { it.id }) { marcador ->
                TarjetaMarcador(
                    marcador = marcador,
                    onClick = { onIrA(marcador) },
                    onEditar = { editando = marcador },
                    onBorrar = { borrando = marcador },
                )
            }
        }
    }

    editando?.let { marcador ->
        DialogoNota(
            marcador = marcador,
            onGuardar = { nota ->
                onActualizarNota(marcador.id, nota)
                editando = null
            },
            onCancelar = { editando = null },
        )
    }
    borrando?.let {
        DialogoBorrar(
            onConfirmar = {
                onBorrar(it.id)
                borrando = null
            },
            onCancelar = { borrando = null },
        )
    }
}

@Composable
private fun TarjetaMarcador(
    marcador: BookmarkEntity,
    onClick: () -> Unit,
    onEditar: () -> Unit,
    onBorrar: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(RadioTarjeta),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tagMarcadorFila(marcador.id))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PildoraDeTiempo(marcador)
                Text(
                    text = etiquetaCuando(marcador.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                AccionDeFila(
                    icono = R.drawable.ic_edit,
                    descripcion = "Editar nota",
                    tag = tagBotonEditarMarcador(marcador.id),
                    onClick = onEditar,
                )
                AccionDeFila(
                    icono = R.drawable.ic_delete,
                    descripcion = "Borrar marcador",
                    tag = tagBotonBorrarMarcador(marcador.id),
                    onClick = onBorrar,
                )
            }
            val nota = marcador.note
            if (nota.isNullOrBlank()) {
                TextButton(onClick = onEditar) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add_comment),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text("Añadir nota personal", modifier = Modifier.padding(start = 6.dp))
                }
            } else {
                BloqueDeNota(nota)
            }
        }
    }
}

@Composable
private fun PildoraDeTiempo(marcador: BookmarkEntity) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_headphones),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Capítulo ${marcador.chapterIndex + 1} · " +
                    formatearTiempo(marcador.positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun AccionDeFila(
    icono: Int,
    descripcion: String,
    tag: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(tag),
    ) {
        Icon(
            painter = painterResource(icono),
            contentDescription = descripcion,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun BloqueDeNota(nota: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
                shape = RoundedCornerShape(RadioTarjeta),
            ),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit_note),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Nota personal",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = nota,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DialogoNota(
    marcador: BookmarkEntity,
    onGuardar: (String?) -> Unit,
    onCancelar: () -> Unit,
) {
    var nota by remember { mutableStateOf(marcador.note.orEmpty()) }

    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Nota del marcador") },
        text = {
            OutlinedTextField(
                value = nota,
                onValueChange = { texto ->
                    if (texto.length <= MarcadoresViewModel.MAX_CARACTERES_NOTA) nota = texto
                },
                label = { Text("Nota personal") },
                supportingText = {
                    Text("${nota.length}/${MarcadoresViewModel.MAX_CARACTERES_NOTA}")
                },
                minLines = 2,
                modifier = Modifier.testTag(TAG_NOTA_EDICION),
            )
        },
        confirmButton = {
            TextButton(onClick = { onGuardar(nota) }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("Cancelar") }
        },
    )
}

@Composable
private fun DialogoBorrar(onConfirmar: () -> Unit, onCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Borrar marcador") },
        text = {
            Text("Se borrará el marcador y su nota. Esta acción no se puede deshacer.")
        },
        confirmButton = {
            TextButton(onClick = onConfirmar) { Text("Borrar") }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text("Cancelar") }
        },
    )
}

private const val MINUTO_MS = 60_000L
private const val HORA_MS = 60 * MINUTO_MS
private const val DIA_MS = 24 * HORA_MS
private const val MES_MS = 30 * DIA_MS

private fun etiquetaCuando(creadoEn: Long): String {
    val transcurrido = (System.currentTimeMillis() - creadoEn).coerceAtLeast(0L)
    return when {
        transcurrido < MINUTO_MS -> "Ahora mismo"
        transcurrido < HORA_MS -> "Hace ${transcurrido / MINUTO_MS} min"
        transcurrido < DIA_MS -> "Hace ${transcurrido / HORA_MS} h"
        transcurrido < MES_MS -> "Hace ${transcurrido / DIA_MS} d"
        else -> "Hace más de un mes"
    }
}
