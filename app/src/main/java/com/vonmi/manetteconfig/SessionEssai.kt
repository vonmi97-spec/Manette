package com.vonmi.manetteconfig

import android.app.AlertDialog
import android.content.Context

/*
 * 3.521 : session d'essai en un bouton : sauvegarde (dans l'appli), banc d'essai manette posée, compteurs de la session remis à zéro,
 * puis, après 15 minutes de jeu, l'appli propose d'exporter le journal au retour dans l'appli.
 */
internal const val SESSION_ESSAI_MS = 15 * 60_000L
private const val FICHIER_SAUVEGARDE_ESSAI = "sauvegarde-session-essai.json"

internal fun MainActivity.lancerSessionEssai() {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (bancActif || prechauffeEnCours) { toast("Un essai est déjà en cours"); return }
    if (stickAmplitude[0] > 0.2f || stickAmplitude[1] > 0.2f || gachetteTenue[0] || gachetteTenue[1]) { toast("Pose la manette (sticks et gâchettes lâchés), puis recommence"); return }
    try { openFileOutput(FICHIER_SAUVEGARDE_ESSAI, Context.MODE_PRIVATE).use { it.write(texteSauvegarde().toByteArray(Charsets.UTF_8)) } }
    catch (_: Throwable) { toast("Sauvegarde impossible : session annulée"); return }
    noterJournal("Réglage auto", "session d'essai lancée", "sauvegarde faite, banc d'essai", false)
    lancerBanc()
    if (!bancActif) return
    fun attendreBanc(n: Int) {
        if (bancActif && n < 120) { main.postDelayed({ attendreBanc(n + 1) }, 1000L); return }
        remettreCompteursSession()
        val fin = System.currentTimeMillis() + SESSION_ESSAI_MS
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putLong("sessionEssaiFin", fin).apply()
        toast("Banc fini : joue 15 minutes, puis reviens dans l'appli pour exporter le journal")
        rebuildKeepScroll()
    }
    attendreBanc(0)
}

/** Remet à zéro les compteurs de la session et repart de zéro pour la comparaison entre journaux. */
internal fun MainActivity.remettreCompteursSession() {
    coupsCouverts = 0; gachettesCouvertes = 0; directesAutres = 0; relecturesSautees = 0; calculsDifferes = 0; scuf.tramesRetirees = 0
    photographierCompteurs()
    noterJournal("Réglage auto", "session d'essai", "compteurs remis à zéro, 15 minutes de jeu", false)
}

/** Au retour dans l'appli : la session d'essai est finie → proposer l'export du journal. */
internal fun MainActivity.verifierFinSessionEssai() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val fin = p.getLong("sessionEssaiFin", 0L)
    if (fin == 0L || System.currentTimeMillis() < fin) return
    p.edit().remove("sessionEssaiFin").apply()
    try {
        AlertDialog.Builder(this).setTitle("Session d'essai terminée")
            .setMessage("Les 15 minutes de jeu sont passées. Exporter le journal maintenant ?")
            .setPositiveButton("Exporter") { _, _ -> enregistrerJournal() }
            .setNegativeButton("Plus tard", null).show()
    } catch (_: Throwable) { }
}

internal fun MainActivity.texteSessionEssai(): String? {
    val fin = getSharedPreferences("etat", Context.MODE_PRIVATE).getLong("sessionEssaiFin", 0L)
    if (fin == 0L) return null
    val reste = (fin - System.currentTimeMillis()) / 60_000L
    return if (reste > 0) "Session d'essai en cours : encore environ $reste min de jeu" else "Session d'essai terminée : exporte le journal"
}

/** Remet la sauvegarde faite au début de la session d'essai. */
internal fun MainActivity.restaurerSauvegardeEssai() {
    try {
        val t = openFileInput(FICHIER_SAUVEGARDE_ESSAI).use { it.readBytes().toString(Charsets.UTF_8) }
        val n = lireSauvegarde(t)
        oublierTramesPretes()
        noterJournal("Réglage auto", "sauvegarde de la session d'essai remise", "$n éléments", false)
        toast("Sauvegarde remise ($n éléments) : l'appli redémarre")
        main.postDelayed({ recreate() }, 800L)
    } catch (_: Throwable) { toast("Aucune sauvegarde de session d'essai") }
}
