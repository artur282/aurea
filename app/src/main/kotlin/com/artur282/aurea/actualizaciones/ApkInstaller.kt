package com.artur282.aurea.actualizaciones

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import java.io.File

/** El sistema no permite instalar sin la autorización del usuario. */
class InstalacionNoPermitidaException(mensaje: String) : IllegalStateException(mensaje)

/** Instala un APK con PackageInstaller; Android muestra su confirmación. */
class ApkInstaller(private val context: Context) {

    fun instalar(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL,
        ).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
        }
        val sessionId = try {
            installer.createSession(params)
        } catch (error: SecurityException) {
            throw InstalacionNoPermitidaException(
                "Android necesita permiso para instalar apps desconocidas desde Áurea.",
            )
        }
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("aurea-update.apk", 0, apk.length()).use { salida ->
                    apk.inputStream().use { entrada -> entrada.copyTo(salida) }
                    session.fsync(salida)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PendingIntent.FLAG_MUTABLE
                    } else {
                        0
                    }
                val resultado = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    Intent(context, InstallResultReceiver::class.java)
                        .setAction(InstallResultReceiver.ACTION_RESULT),
                    flags,
                )
                session.commit(resultado.intentSender)
            }
        } catch (error: Exception) {
            runCatching { installer.abandonSession(sessionId) }
            if (error is SecurityException) {
                throw InstalacionNoPermitidaException(
                    "Android necesita permiso para instalar apps desconocidas desde Áurea.",
                )
            }
            throw error
        }
    }

    fun abrirAjustesDeInstalacion() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:" + context.packageName),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}

/**
 * Recibe el desenlace del instalador.
 *
 * **Confirmación:** con `PackageInstaller` + un `PendingIntent` de broadcast,
 * Android **no** abre el diálogo por su cuenta: manda
 * `STATUS_PENDING_USER_ACTION` (-1) con el Intent de confirmación en
 * `Intent.EXTRA_INTENT` y espera que la app lo lance. Si se descarta, el
 * usuario ve "Android abrió la confirmación" pero no aparece nada.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val estado = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE,
        )
        if (estado == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirmacion = intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
            if (confirmacion == null) {
                Log.w(TAG, "Instalación pendiente de confirmación sin Intent de confirmación")
                return
            }
            confirmacion.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(confirmacion) }
                .onFailure { error ->
                    Log.w(TAG, "No se pudo abrir la confirmación de instalación", error)
                }
            return
        }
        val mensaje = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        Log.i(
            TAG,
            "Instalación de Áurea: " + InstallStatus.describe(estado) + " (" + estado + ") " +
                "mensaje=" + mensaje,
        )
    }

    companion object {
        const val ACTION_RESULT = "com.artur282.aurea.INSTALL_RESULT"
        private const val TAG = "AureaUpdate"
    }
}

/** Acción de la notificación: abre la confirmación de instalación. */
class InstallApkReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val ruta = intent.getStringExtra(EXTRA_APK) ?: return
        val pendiente = goAsync()
        Thread {
            try {
                ApkInstaller(context.applicationContext).instalar(File(ruta))
            } catch (error: Exception) {
                Log.w(TAG, "No se pudo abrir el instalador", error)
            } finally {
                pendiente.finish()
            }
        }.start()
    }

    companion object {
        const val ACTION_INSTALL = "com.artur282.aurea.INSTALL_APK"
        const val EXTRA_APK = "apk"
        private const val TAG = "AureaUpdate"
    }
}
