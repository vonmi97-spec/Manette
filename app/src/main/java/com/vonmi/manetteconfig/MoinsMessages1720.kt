package com.vonmi.manetteconfig

import android.content.Context

/**
 * 17.2 : moins de messages à la manette. Après 10 s sans toucher, L2 et R2 revenaient à la base du pack, alors que l'appli a déjà une règle « stick relâché » pour elles :
 * dès que le jeu reprenait, elle réécrivait la règle d'avant. Journal du 27/12/2026 (FC 24, 27 min) : 33 remises, dont 28 défaites juste après, soit 61 messages pour rien sur 832.
 * Allumé : pendant la pause, L2 et R2 gardent la règle du stick relâché ; la base sert encore quand il n'y en a pas.
 */
internal object MoinsMessages {
    const val CLE = "moinsMessages"
    @Volatile var actif = false; @Volatile var evites = 0
    /** Règle à poser pendant la pause (fonction pure, testée). */
    fun pause(actif: Boolean, base: String, repos: String?): String = if (actif) repos ?: base else base
}
private fun MainActivity.mmP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.reglePause(c: Int, base: String): String { val x = MoinsMessages; x.actif = mmP().getBoolean(x.CLE, false)
    val r = x.pause(x.actif, base, if (x.actif) retourGachette(c) else null)
    if (r != base && mmP().getString("valeurGachette_${scufProfile}_$c", null) == r) x.evites++
    return r }
internal fun MainActivity.detailMoinsMessages(): String = if (mmP().getBoolean(MoinsMessages.CLE, false)) "Allumé : L2 et R2 gardent leur réglage pendant une pause" else "Éteint : L2 et R2 reviennent à la base pendant une pause, puis repartent"
internal fun MainActivity.basculerMoinsMessages() { val on = !mmP().getBoolean(MoinsMessages.CLE, false)
    mmP().edit().putBoolean(MoinsMessages.CLE, on).apply(); MoinsMessages.actif = on
    noterJournal("L2 et R2", "moins de messages", if (on) "allumé" else "éteint", false); toast(if (on) "Moins de messages : allumé" else "Moins de messages : éteint"); rebuildKeepScroll() }
