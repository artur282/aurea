package com.artur282.aurea.conversion

import androidx.work.WorkInfo

/**
 * Traduce el código de parada de WorkManager (`WorkInfo.STOP_REASON_*`) a un
 * nombre legible para el log de conversión.
 *
 * **Por qué:** cuando el sistema detiene un capítulo (cuota de JobScheduler,
 * timeout del servicio en primer plano, standby, OEM) el Worker sólo recibe un
 * entero. Sin este nombre, un reporte de «la conversión se detiene» no se puede
 * atribuir a ninguna causa. Puro y sin estado para probarlo en JVM.
 */
internal object StopReason {

    /** Nombre legible de [reason]; deja el número crudo si la versión es nueva. */
    fun describe(reason: Int): String = when (reason) {
        WorkInfo.STOP_REASON_NOT_STOPPED -> "no detenido"
        WorkInfo.STOP_REASON_UNKNOWN -> "desconocido"
        WorkInfo.STOP_REASON_CANCELLED_BY_APP -> "cancelado por la app"
        WorkInfo.STOP_REASON_PREEMPT -> "aplazado por el sistema (preempt)"
        WorkInfo.STOP_REASON_TIMEOUT -> "timeout del sistema"
        WorkInfo.STOP_REASON_FOREGROUND_SERVICE_TIMEOUT -> "timeout del servicio en primer plano"
        WorkInfo.STOP_REASON_DEVICE_STATE -> "estado del dispositivo"
        WorkInfo.STOP_REASON_CONSTRAINT_BATTERY_NOT_LOW -> "restricción: batería no baja"
        WorkInfo.STOP_REASON_CONSTRAINT_CHARGING -> "restricción: carga"
        WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY -> "restricción: conectividad"
        WorkInfo.STOP_REASON_CONSTRAINT_DEVICE_IDLE -> "restricción: equipo inactivo"
        WorkInfo.STOP_REASON_CONSTRAINT_STORAGE_NOT_LOW -> "restricción: almacenamiento no bajo"
        WorkInfo.STOP_REASON_QUOTA -> "cuota de ejecución agotada"
        WorkInfo.STOP_REASON_BACKGROUND_RESTRICTION -> "restricción de segundo plano"
        WorkInfo.STOP_REASON_APP_STANDBY -> "app en standby"
        WorkInfo.STOP_REASON_USER -> "detenido por el usuario"
        WorkInfo.STOP_REASON_SYSTEM_PROCESSING -> "procesamiento del sistema"
        WorkInfo.STOP_REASON_ESTIMATED_APP_LAUNCH_TIME_CHANGED ->
            "cambio de hora estimada de arranque"
        else -> "motivo $reason"
    }
}
