package com.artur282.audilibros.conversion

import android.Manifest
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.Configuration
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.impl.foreground.SystemForegroundService
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.artur282.audilibros.data.AudilibrosDatabase
import com.artur282.audilibros.data.ConversionJobRepository
import com.artur282.audilibros.data.JobState
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Servicio en primer plano de verdad: un [ChapterWorker] programado en un
 * `WorkManager` de prueba arranca `SystemForegroundService` al entrar en
 * conversión y WorkManager lo retira cuando el capítulo falla. El capítulo se
 * mantiene vivo a propósito (latch) para poder observar el servicio arriba.
 *
 * El tipo declarado es `mediaProcessing` (con su permiso): sin él, Android 14+
 * tumba el proceso con `InvalidForegroundServiceTypeException`.
 */
@RunWith(AndroidJUnit4::class)
class ChapterWorkerForegroundServiceTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: AudilibrosDatabase
    private lateinit var repository: ConversionJobRepository
    private lateinit var storage: ConversionStorage
    private lateinit var workManager: WorkManager
    private val chapterStarted = CountDownLatch(1)
    private val releaseChapter = CountDownLatch(1)

    @Before
    fun setUp() {
        val (openedDatabase, openedRepository) = ConversionTestSupport.openRepository(context)
        database = openedDatabase
        repository = openedRepository
        storage = ConversionTestSupport.storage(context, TEST_STORAGE)
        File(context.filesDir, TEST_STORAGE).deleteRecursively()
        val configuration = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setWorkerFactory(ChapterWorkerFactory(dependencies()))
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, configuration)
        workManager = WorkManager.getInstance(context)
    }

    @After
    fun tearDown() {
        releaseChapter.countDown()
        runBlocking { workManager.cancelAllWorkByTag(ChapterWorker.TAG).await() }
        database.close()
        File(context.filesDir, TEST_STORAGE).deleteRecursively()
    }

    @Test
    fun elServicioArrancaAlConvertirYSeRetiraAlFallarElCapitulo() = runBlocking {
        val bookId = ConversionTestSupport.BOOK_ID
        repository.enqueue(bookId, ConversionTestSupport.CHAPTER_INDEX)
        val request = OneTimeWorkRequestBuilder<ChapterWorker>()
            .setInputData(
                workDataOf(
                    ChapterWorker.KEY_BOOK_ID to bookId,
                    ChapterWorker.KEY_CHAPTER_INDEX to ConversionTestSupport.CHAPTER_INDEX,
                ),
            )
            .addTag(ChapterWorker.TAG)
            .build()

        workManager.enqueue(request).await()
        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(request.id)

        assertTrue(
            "La conversión no llegó a leer el capítulo (¿no arrancó el FGS?)",
            chapterStarted.await(WORK_TIMEOUT_MS, TimeUnit.MILLISECONDS),
        )
        assertTrue(
            "No hay servicio en primer plano durante la conversión",
            awaitCondition { SystemForegroundService.getInstance() != null },
        )
        assertTrue(
            "El servicio de WorkManager no consta en ejecución como primer plano",
            awaitCondition { isForegroundServiceRunning() },
        )

        releaseChapter.countDown()
        val finished = withTimeout(WORK_TIMEOUT_MS) {
            workManager.getWorkInfoByIdFlow(request.id)
                .first { it?.state?.isFinished == true }!!
        }
        assertEquals(WorkInfo.State.FAILED, finished.state)
        assertEquals(
            "El capítulo debe quedar FAILED con el motivo de la fuente",
            JobState.FAILED,
            repository.find(bookId, ConversionTestSupport.CHAPTER_INDEX)!!.state,
        )
        assertTrue(
            "El servicio en primer plano no se retiró al terminar el trabajo",
            awaitCondition { SystemForegroundService.getInstance() == null },
        )
    }

    @Test
    fun elServicioDeConversionDeclaraMediaProcessingYSuPermiso() {
        assertEquals(
            "En esta API el Worker debe pedir mediaProcessing",
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING,
            ForegroundStartPolicy.mediaProcessingType(Build.VERSION.SDK_INT),
        )
        val component = ComponentName(context, SystemForegroundService::class.java)
        val info = context.packageManager.getServiceInfo(component, 0)
        assertTrue(
            "SystemForegroundService debe declarar mediaProcessing en el manifiesto",
            info.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING != 0,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            assertEquals(
                PackageManager.PERMISSION_GRANTED,
                context.packageManager.checkPermission(
                    Manifest.permission.FOREGROUND_SERVICE_MEDIA_PROCESSING,
                    context.packageName,
                ),
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun isForegroundServiceRunning(): Boolean {
        val component = ComponentName(context, SystemForegroundService::class.java)
        return context.getSystemService(ActivityManager::class.java)
            .getRunningServices(Int.MAX_VALUE)
            .any { it.service == component && it.foreground }
    }

    private suspend fun awaitCondition(condition: () -> Boolean): Boolean =
        try {
            withTimeout(WORK_TIMEOUT_MS) {
                while (!condition()) delay(POLL_MS)
            }
            true
        } catch (_: TimeoutCancellationException) {
            false
        }

    private fun dependencies() = ConversionDependencies(
        jobs = repository,
        chapters = { _, _ ->
            chapterStarted.countDown()
            releaseChapter.await()
            emptyList()
        },
        storage = storage,
        engineFactory = { _ -> error("Sin frases no debe crearse el motor") },
    )

    private companion object {
        const val TEST_STORAGE = "conversion-fgs-test"
        const val WORK_TIMEOUT_MS = 30_000L
        const val POLL_MS = 50L
    }
}
