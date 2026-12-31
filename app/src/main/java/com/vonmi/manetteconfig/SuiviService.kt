package com.vonmi.manetteconfig

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

/** Garde l'appli vivante, écran éteint, tant que la manette est connectée et qu'un changement automatique est actif. Démarré et arrêté par MainActivity. */
class SuiviService : Service() {
    private var verrou: PowerManager.WakeLock? = null
    private var veille = false
    private var avecMicro = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == BoutonsRapides.ACTION) BoutonsRapides.recevoir?.invoke(intent.getIntExtra("sens", 0))   // 4.1
        if (intent?.hasExtra("veille") == true) veille = intent.getBooleanExtra("veille", false)   // 20.1
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("suivi", "Suivi de la manette", NotificationManager.IMPORTANCE_LOW))
        val ouvrir = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(this, "suivi")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(if (veille) "ManetteConfig attend ta manette" else "ManetteConfig suit ta manette")
            .setContentText(if (veille) "Elle se reconnectera toute seule" else "Tes réglages sont en place")
            .setContentIntent(ouvrir)
            .setOngoing(true)
            .also { BoutonsRapides.ajouter(this, it) }   // 4.1
            .build()
        // 27.8 : le micro n'est permis en arrière-plan que si le service l'a demandé pendant que l'appli était à l'écran
        val appareil = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0; val micro = Build.VERSION.SDK_INT >= 30 && EcouteMachine.permise(this)
        if (Build.VERSION.SDK_INT < 29) startForeground(7, n)
        else if (!micro) { startForeground(7, n, appareil); avecMicro = false }
        else try { startForeground(7, n, appareil or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE); avecMicro = true } catch (_: Exception) { if (avecMicro) nm.notify(7, n) else startForeground(7, n, appareil) }
        if (veille) { try { verrou?.let { if (it.isHeld) it.release() } } catch (_: Throwable) { }; verrou = null }   // le processeur peut dormir
        else if (verrou?.isHeld != true) {   // 6.0 : renouvelé après 6 heures
            verrou = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "manetteconfig:suivi")
                .apply { acquire(6 * 60 * 60 * 1000L) }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try { verrou?.let { if (it.isHeld) it.release() } } catch (_: Throwable) { }
        verrou = null
        super.onDestroy()
    }
}
