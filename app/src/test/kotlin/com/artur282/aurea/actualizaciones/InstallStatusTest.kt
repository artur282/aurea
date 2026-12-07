package com.artur282.aurea.actualizaciones

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallStatusTest {

    @Test
    fun elPendienteDeConfirmacionNoEsUnFallo() {
        assertEquals(
            "pendiente de confirmación",
            InstallStatus.describe(PackageInstaller.STATUS_PENDING_USER_ACTION),
        )
        assertEquals("instalada", InstallStatus.describe(PackageInstaller.STATUS_SUCCESS))
    }

    @Test
    fun unEstadoNuevoConservaElNumero() {
        val texto = InstallStatus.describe(99)
        assertTrue("Debe conservar el código: $texto", texto.contains("99"))
    }
}
