package com.artur282.aurea.actualizaciones

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.artur282.aurea.R
import com.artur282.aurea.core.update.ReleaseDeGitHub
import java.io.File

/** Notificación de actualización descargada; tocarla abre el instalador. */
object UpdateNotifier {

    private const val CHANNEL_ID = "actualizaciones"
    private const val NOTIFICATION_ID = 4001

    fun notificar(context: Context, release: ReleaseDeGitHub, apk: File) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        crearCanal(context)
        val instalar = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, InstallApkReceiver::class.java)
                .setAction(InstallApkReceiver.ACTION_INSTALL)
                .putExtra(InstallApkReceiver.EXTRA_APK, apk.absolutePath),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notificacion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cloud_download)
            .setContentTitle("Áurea " + release.tag + " disponible")
            .setContentText("Tocá para instalar la actualización descargada.")
            .setContentIntent(instalar)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(R.drawable.ic_download, "Instalar", instalar)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notificacion)
        }
    }

    private fun crearCanal(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val canal = NotificationChannel(
            CHANNEL_ID,
            "Actualizaciones",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Avisos de nuevas versiones de Áurea descargadas."
        }
        manager.createNotificationChannel(canal)
    }
}
