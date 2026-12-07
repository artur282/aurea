package com.artur282.aurea.actualizaciones

import android.content.pm.PackageInstaller

/**
 * Nombres legibles de los estados que entrega `PackageInstaller` al
 * `PendingIntent` del commit. Puro y sin estado para probarlo en JVM.
 *
 * **Por qué importa:** `STATUS_PENDING_USER_ACTION` (-1) no es un fallo: es la
 * señal de que Android espera que la app lance el Intent de confirmación. Sin
 * distinguirlo, un estado -1 se lee como error y el diálogo nunca aparece.
 */
internal object InstallStatus {

    fun describe(status: Int): String = when (status) {
        PackageInstaller.STATUS_PENDING_USER_ACTION -> "pendiente de confirmación"
        PackageInstaller.STATUS_SUCCESS -> "instalada"
        PackageInstaller.STATUS_FAILURE -> "falló"
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "bloqueada por el sistema"
        PackageInstaller.STATUS_FAILURE_ABORTED -> "cancelada"
        PackageInstaller.STATUS_FAILURE_INVALID -> "APK inválido"
        PackageInstaller.STATUS_FAILURE_CONFLICT -> "conflicto de paquete"
        PackageInstaller.STATUS_FAILURE_STORAGE -> "sin almacenamiento"
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "incompatible"
        else -> "estado $status"
    }
}
