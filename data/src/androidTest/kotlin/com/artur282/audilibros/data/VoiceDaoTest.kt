package com.artur282.audilibros.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contrato de [VoiceDao] contra una base de datos en memoria: `upsert`
 * reemplaza por `id`, la lista va ordenada por nombre sin mayúsculas y
 * `delete` cuenta lo borrado. Escrito, no ejecutado en esta tarea (la oleada
 * final corre los instrumentados).
 */
@RunWith(AndroidJUnit4::class)
class VoiceDaoTest {

    private lateinit var database: AudilibrosDatabase
    private lateinit var voiceDao: VoiceDao

    @Before
    fun openInMemoryDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AudilibrosDatabase::class.java).build()
        voiceDao = database.voiceDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun upsertReemplazaPorIdYLaListaOrdenaPorNombreSinMayusculas() = runBlocking {
        voiceDao.upsert(voice(id = "voz-b", name = "Zeta"))
        voiceDao.upsert(voice(id = "voz-a", name = "alfa"))
        voiceDao.upsert(voice(id = "voz-b", name = "Beta"))

        val voces = voiceDao.observeAll().first()

        assertEquals(listOf("voz-a", "voz-b"), voces.map { it.id })
        assertEquals("Beta", voces.last().name)
    }

    @Test
    fun findDevuelveLaFilaYDeleteCuentaLasBorradas() = runBlocking {
        voiceDao.upsert(voice(id = "voz-a", name = "Alfa"))

        assertEquals("Alfa", voiceDao.find("voz-a")?.name)

        assertEquals(1, voiceDao.delete("voz-a"))
        assertEquals(0, voiceDao.delete("voz-a"))
        assertNull(voiceDao.find("voz-a"))
    }

    private fun voice(id: String, name: String) = VoiceEntity(
        id = id,
        name = name,
        language = "es-ES",
        sizeBytes = 1024,
        installedAt = 1,
    )
}
