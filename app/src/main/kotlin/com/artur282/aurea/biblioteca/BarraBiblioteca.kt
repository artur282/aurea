package com.artur282.aurea.biblioteca

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.artur282.aurea.R
import com.artur282.aurea.data.BookSort
import com.artur282.aurea.data.LibraryFilter
import com.artur282.aurea.ui.kit.ChipFiltro

/** Etiqueta del campo de búsqueda, usada también por los tests. */
const val ETIQUETA_BUSQUEDA = "Buscar por título, autor o serie"

/** Tag del campo de búsqueda para los tests instrumentados. */
const val TAG_CAMPO_BUSQUEDA = "campo-busqueda"

/**
 * Campo de búsqueda de la Biblioteca; la lupa de la cabecera decide cuándo se
 * enseña. Cada tecla sube al ViewModel (el debounce vive allí).
 */
@Composable
fun CampoBusquedaBiblioteca(
    query: String,
    onQuery: (String) -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    TextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(foco)
            .testTag(TAG_CAMPO_BUSQUEDA),
        placeholder = { Text(ETIQUETA_BUSQUEDA) },
        leadingIcon = {
            Icon(painterResource(R.drawable.ic_search), contentDescription = null)
        },
        trailingIcon = {
            IconButton(onClick = { onQuery(""); onCerrar() }) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = "Cerrar búsqueda")
            }
        },
        singleLine = true,
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {}),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = MaterialTheme.colorScheme.primary,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

/** Fila de chips de filtro con su icono, como en la lámina. */
@Composable
fun ChipsDeFiltroBiblioteca(
    filter: LibraryFilter,
    onFilter: (LibraryFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LibraryFilter.entries.forEach { opcion ->
            ChipFiltro(
                texto = etiquetaDe(opcion),
                seleccionado = filter == opcion,
                onClick = { onFilter(opcion) },
                icono = painterResource(iconoDe(opcion)),
            )
        }
    }
}

@Composable
internal fun MenuDeOrden(sort: BookSort, onSort: (BookSort) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { abierto = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.testTag(TAG_MENU_ORDEN),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_swap_vert),
                    contentDescription = "Orden",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 2.dp),
                )
                Text(
                    text = etiquetaDe(sort),
                    style = MaterialTheme.typography.labelMedium,
                )
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_drop_down),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                )
            }
        }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            BookSort.entries.forEach { opcion ->
                DropdownMenuItem(
                    text = { Text(etiquetaDe(opcion)) },
                    onClick = {
                        abierto = false
                        onSort(opcion)
                    },
                )
            }
        }
    }
}

/** Tag del menú de orden para los tests instrumentados. */
const val TAG_MENU_ORDEN = "menu-orden"

private fun iconoDe(filter: LibraryFilter): Int = when (filter) {
    LibraryFilter.TODOS -> R.drawable.ic_library_books
    LibraryFilter.CONVIRTIENDO -> R.drawable.ic_progress_activity
    LibraryFilter.SIN_CONVERTIR -> R.drawable.ic_radio_button_unchecked
    LibraryFilter.LISTO -> R.drawable.ic_check_circle
    LibraryFilter.ESCUCHADOS -> R.drawable.ic_done_all
    LibraryFilter.EN_CURSO -> R.drawable.ic_play_arrow
    LibraryFilter.POR_EMPEZAR -> R.drawable.ic_autoplay
    LibraryFilter.TERMINADOS -> R.drawable.ic_check
    LibraryFilter.FAVORITOS -> R.drawable.ic_star
    LibraryFilter.ANCLADOS -> R.drawable.ic_push_pin
}

private fun etiquetaDe(sort: BookSort): String = when (sort) {
    BookSort.RECENT -> "Reciente"
    BookSort.TITLE -> "Título"
    BookSort.AUTHOR -> "Autor"
    BookSort.SERIES -> "Serie"
}

internal fun etiquetaDe(filter: LibraryFilter): String = when (filter) {
    LibraryFilter.TODOS -> "Todos"
    LibraryFilter.CONVIRTIENDO -> "Convirtiendo"
    LibraryFilter.SIN_CONVERTIR -> "Sin convertir"
    LibraryFilter.LISTO -> "Listo"
    LibraryFilter.ESCUCHADOS -> "Escuchados"
    LibraryFilter.EN_CURSO -> "En curso"
    LibraryFilter.POR_EMPEZAR -> "Por empezar"
    LibraryFilter.TERMINADOS -> "Terminados"
    LibraryFilter.FAVORITOS -> "Favoritos"
    LibraryFilter.ANCLADOS -> "Anclados"
}
