package com.vonmi.manetteconfig

import android.content.Context

/**
 * 19.9 : mode stable, à sa demande (une touche ne répondait plus et rebrancher la manette la débloquait ; ce n'était pas la première fois).
 * Pendant le jeu : aucun changement de profil, aucune touche réécrite. Les courbes changent encore, mais chaque écriture attend la réponse de la manette
 * et un même réglage n'est pas réécrit avant [ESPACE_MS]. Fermeté, anti-rebond, altitude, longitude et latitude ne changent pas.
 */
internal object ModeStable { const val CLE = "modeStable1990"; const val ESPACE_MS = 150L
    @Volatile var actif = false
    /** Temps à attendre avant de réécrire ce réglage ; 0 : tout de suite (fonction pure, testée). */
    fun attente(stable: Boolean, dernier: Long?, maintenant: Long): Long = if (!stable || dernier == null) 0L else (ESPACE_MS - (maintenant - dernier)).coerceIn(0L, ESPACE_MS)
}
private fun MainActivity.msP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireModeStable() { ModeStable.actif = msP().getBoolean(ModeStable.CLE, false); scuf.stable = ModeStable.actif }
internal fun MainActivity.basculerModeStable() { val x = ModeStable
    if (jeuTousEnCours || bancActif || PalettesJeu.enCours || ReparerTouches.enCours) { toast("Patiente : l'appli prépare la manette"); return }
    if (gachetteTenue[0] || gachetteTenue[1] || ToucheL2.enPlace) { toast("Lâche L2 et R2, puis recommence"); return }
    val on = !x.actif; msP().edit().putBoolean(x.CLE, on).apply(); x.actif = on; scuf.stable = on; oublierTramesPretes()
    if (on) { if (msP().contains("toucheL2Sale")) toucheL2Remettre() else ToucheL2.toutLacher(); restaurerMiroir("mode stable") } else if (scuf.ready) planifierMiroir(1000L)
    noterJournal("Liaison", "mode stable", if (on) "allumé" else "éteint", false); toast(if (on) "Mode stable allumé : lâche tout 10 secondes" else "Mode stable éteint : lâche tout 10 secondes"); rebuildKeepScroll() }
internal fun detailModeStable() = if (ModeStable.actif) "Allumé : tes palettes ne changent plus avec L2 et R2. Touche pour éteindre." else "Éteint. Allumé : plus aucun changement de profil ni de touche en jeu"
