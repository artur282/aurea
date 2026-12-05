package com.artur282.aurea.ui.kit

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.artur282.aurea.ui.theme.coloresAurea
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Carátula con Coil: caché de memoria, `crossfade` y muestreo automático.
 * Si no hay portada (o el fichero no es una imagen que Coil pueda pintar) se
 * muestra la inicial del título sobre la superficie alta, como en la fase 4.
 */
@Composable
fun PortadaLibro(
    coverPath: String?,
    titulo: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    recorte: Int = 8,
) {
    val esquinas = RoundedCornerShape(recorte.dp)
    if (coverPath.isNullOrBlank()) {
        InicialDeTitulo(titulo, modifier, esquinas)
        return
    }
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, esquinas)
            .border(1.5.dp, MaterialTheme.coloresAurea.borde, esquinas),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = titulo.take(1).uppercase(),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val contexto = LocalContext.current
        AsyncImage(
            model = ImageRequest.Builder(contexto)
                .data(File(coverPath))
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun InicialDeTitulo(
    titulo: String,
    modifier: Modifier,
    esquinas: RoundedCornerShape,
) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, esquinas)
            .border(1.5.dp, MaterialTheme.coloresAurea.borde, esquinas),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = titulo.take(1).uppercase(),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Colores dominantes de una portada para el degradado del reproductor. */
@Immutable
data class PaletaPortada(
    val dominante: Color?,
    val vibrante: Color?,
)

/**
 * Extrae los colores dominante y vibrante de la portada en `Dispatchers.IO`.
 * Se muestrea a 1/8 del tamaño para que Palette no recorra megapíxeles de más.
 */
suspend fun calcularPaletaPortada(ruta: String?): PaletaPortada? = withContext(Dispatchers.IO) {
    val archivo = ruta?.let(::File)?.takeIf { it.isFile } ?: return@withContext null
    val opciones = BitmapFactory.Options().apply { inSampleSize = SAMPLEO_PALETA }
    val bitmap = BitmapFactory.decodeFile(archivo.absolutePath, opciones) ?: return@withContext null
    val paleta = Palette.from(bitmap).generate()
    val dominante = paleta.dominantSwatch?.rgb
        ?: paleta.mutedSwatch?.rgb
        ?: paleta.darkMutedSwatch?.rgb
    val vibrante = paleta.vibrantSwatch?.rgb
        ?: paleta.lightVibrantSwatch?.rgb
        ?: paleta.mutedSwatch?.rgb
    PaletaPortada(
        dominante = dominante?.let(::Color),
        vibrante = vibrante?.let(::Color),
    )
}

private const val SAMPLEO_PALETA = 8
