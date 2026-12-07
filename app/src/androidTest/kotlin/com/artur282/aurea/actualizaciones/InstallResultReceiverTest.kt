package com.artur282.aurea.actualizaciones

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artur282.aurea.MainActivity
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El instalador entrega `STATUS_PENDING_USER_ACTION` con el Intent de
 * confirmación: la app debe lanzarlo o el usuario no ve ningún diálogo.
 */
@RunWith(AndroidJUnit4::class)
class InstallResultReceiverTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    @Test
    fun elPendienteDeConfirmacionLanzaElIntentDelSistema() {
        val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
        try {
            InstallResultReceiver().onReceive(
                context,
                intent(PackageInstaller.STATUS_PENDING_USER_ACTION),
            )
            val activity = monitor.waitForActivityWithTimeout(TIMEOUT_MS)
            assertNotNull("Debe abrir la activity de confirmación", activity)
            activity?.finish()
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun unEstadoFinalNoLanzaNada() {
        val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
        try {
            InstallResultReceiver().onReceive(context, intent(PackageInstaller.STATUS_SUCCESS))
            assertNull(
                "Un estado final no debe abrir nada",
                monitor.waitForActivityWithTimeout(1_000),
            )
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    private fun intent(status: Int): Intent = Intent(context, InstallResultReceiver::class.java)
        .putExtra(PackageInstaller.EXTRA_STATUS, status)
        .putExtra(
            Intent.EXTRA_INTENT,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
