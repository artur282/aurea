package com.artur282.audilibros.biblioteca

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.artur282.audilibros.R
import com.artur282.audilibros.ui.kit.HojaBase

/** Tag de la hoja de importación para los tests instrumentados. */
const val TAG_HOJA_IMPORTAR = "hoja-importar"

/**
 * Hoja de importación de la Biblioteca: ficheros sueltos, una carpeta entera o
 * el buscador de Project Gutenberg. El dueño del estado (abierta/cerrada) es
 * [ContenidoBiblioteca]; aquí sólo se pintan las opciones.
 */
@Composable
internal fun HojaImportar(
    onDismiss: () -> Unit,
    onElegirArchivos: () -> Unit,
    onEscanearCarpeta: () -> Unit,
    onBuscarGutenberg: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HojaBase(onDismiss = onDismiss, modifier = modifier.testTag(TAG_HOJA_IMPORTAR)) {
        Text(
            text = "Importar libros",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        OpcionDeImportacion(
            icono = R.drawable.ic_file_open,
            titulo = "Elegir archivos",
            descripcion = "Uno o varios EPUB o PDF sueltos",
            onClick = onElegirArchivos,
        )
        OpcionDeImportacion(
            icono = R.drawable.ic_folder_open,
            titulo = "Escanear carpeta",
            descripcion = "Todos los EPUB y PDF de la carpeta y sus subcarpetas",
            onClick = onEscanearCarpeta,
        )
        OpcionDeImportacion(
            icono = R.drawable.ic_explore,
            titulo = "Buscar en Gutenberg",
            descripcion = "Libros de dominio público de Project Gutenberg",
            onClick = onBuscarGutenberg,
        )
        Box(modifier = Modifier.padding(bottom = 24.dp))
    }
}

@Composable
private fun OpcionDeImportacion(
    icono: Int,
    titulo: String,
    descripcion: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(icono),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp),
                )
            }
        }
        Column {
            Text(text = titulo, style = MaterialTheme.typography.titleSmall)
            Text(
                text = descripcion,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
