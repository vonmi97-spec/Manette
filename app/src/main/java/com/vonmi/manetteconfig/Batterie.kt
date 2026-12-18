package com.vonmi.manetteconfig

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Exclusion de l'appli de l'optimisation de batterie d'Android : écran verrouillé, le système peut mettre l'appli en veille et la lecture du jeu
 * (toutes les 30 secondes) s'arrête. L'appli ne peut pas se l'accorder seule : elle ouvre la fenêtre d'Android où tu acceptes.
 */
internal object Batterie {
    /** Vrai entre l'ouverture de la fenêtre d'Android et le retour dans l'appli : l'écran se redessine alors pour montrer le nouvel état. */
    @Volatile var retour = false

    fun statut(exclue: Boolean): String =
        if (exclue) "Batterie : l'appli est exclue de l'optimisation, la détection du jeu continue écran verrouillé."
        else "Batterie : Android peut mettre l'appli en veille écran verrouillé, la détection du jeu peut alors s'arrêter."

    const val AIDE_XIAOMI = "Sur Xiaomi, règle aussi Réglages › Applis › ManetteConfig › Économie de batterie sur « Aucune restriction » et active le démarrage automatique."
}

internal fun MainActivity.batterieExclue(): Boolean =
    try { (getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName) } catch (_: Throwable) { false }

/** Ouvre la fenêtre d'Android qui propose d'exclure l'appli de l'optimisation de batterie ; à défaut la liste des applis concernées. */
internal fun MainActivity.demanderExclusionBatterie() {
    if (batterieExclue()) { toast("L'appli est déjà exclue de l'optimisation de batterie"); return }
    Batterie.retour = true
    try {
        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    } catch (_: Throwable) {
        try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        catch (_: Throwable) { Batterie.retour = false; toast("Ouvre Réglages › Applis › ManetteConfig › Batterie et choisis « Sans restriction »") }
    }
}
