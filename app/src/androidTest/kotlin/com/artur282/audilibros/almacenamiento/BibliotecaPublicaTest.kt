package com.artur282.audilibros.almacenamiento

import android.os.Build
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test instrumentado (escrito, se ejecuta en la oleada de dispositivos de T8)
 * de [BibliotecaPublicaMediaStore]: el fichero aparece en
 * `Download/Audilibros/`, se puede leer y queda visible tras quitar
 * `IS_PENDING`; en API 26–28 el guardado devuelve `null` porque la plataforma
 * no admite `RELATIVE_PATH`.
 */
@RunWith(AndroidJUnit4::class)
class BibliotecaPublicaTest {

    @Test
    fun guardaYPublicaEnDownloadAudilibros() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val publica = BibliotecaPublicaMediaStore(context)
        val nombre = "audilibros-prueba-${UUID.randomUUID()}.txt"
        val bytes = "copia pública de prueba".toByteArray()

        val uri = publica.guardar(nombre, "text/plain", bytes)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            assertNull(uri)
            return@runBlocking
        }
        assertNotNull(uri)
        val publico = requireNotNull(uri)
        try {
            context.contentResolver.query(
                publico,
                arrayOf(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    MediaStore.MediaColumns.IS_PENDING,
                    MediaStore.MediaColumns.MIME_TYPE,
                ),
                null,
                null,
                null,
            )!!.use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(AUDILIBROS_DIR, cursor.getString(0))
                assertEquals(0, cursor.getInt(1))
                assertEquals("text/plain", cursor.getString(2))
            }
            val leidos = context.contentResolver.openInputStream(publico)!!.use { it.readBytes() }
            assertArrayEquals(bytes, leidos)
        } finally {
            context.contentResolver.delete(publico, null, null)
        }
    }

    private companion object {
        const val AUDILIBROS_DIR = "Download/Audilibros/"
    }
}
