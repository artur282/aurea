package com.artur282.audilibros.conversion

import com.artur282.audilibros.data.ConversionJobEntity
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.FakeConversionJobDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Contrato del cerrojo de primer plano de [ConversionQueue]: con la app en
 * segundo plano no se encola ningún capítulo (Android 12+ no deja arrancar el
 * FGS así) y al volver a primer plano la cola reanuda el pendiente más antiguo.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ConversionQueueForegroundTest {

    private val dao = FakeConversionJobDao()
    private val repository = ConversionJobRepository(dao) { INSTANT }
    private val scheduler = RecordingScheduler()
    private var foreground = false
    private val queue = ConversionQueue(
        repository = repository,
        scheduler = scheduler,
        scope = CoroutineScope(Job()),
        isAppForeground = { foreground },
    )

    @Test
    fun `en segundo plano la cola no programa el siguiente capítulo`() = runTest {
        dao.seed(listOf(pendiente("libro", 0)))

        assertNull(queue.enqueueNext())

        assertEquals(emptyList<String>(), scheduler.enqueuedNames)
    }

    @Test
    fun `al volver al primer plano la cola reanuda el pendiente`() = runTest {
        dao.seed(listOf(pendiente("libro", 0)))
        assertNull(queue.enqueueNext())

        foreground = true
        queue.onAppForegrounded().join()

        assertEquals(listOf("book-libro-ch-0"), scheduler.enqueuedNames)
    }

    @Test
    fun `en primer plano la cola encola con normalidad`() = runTest {
        foreground = true
        dao.seed(listOf(pendiente("libro", 0)))

        assertEquals("book-libro-ch-0", queue.enqueueNext())
    }

    private fun pendiente(bookId: String, chapterIndex: Int) = ConversionJobEntity(
        bookId = bookId,
        chapterIndex = chapterIndex,
        updatedAt = 1,
    )

    private companion object {
        const val INSTANT = 1_700_000_000_000L
    }
}
