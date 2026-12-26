package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 14.1 : réglages fixes, dans tous les jeux. La manette garde la courbe de base de chaque stick et de chaque gâchette ; plus rien n'est écrit pendant qu'on joue, même téléphone connecté.
 * Fermeté, latitude, hauteur, ambiance et changement de jeu s'écrivent toujours, une fois, quand le joueur les choisit. Niveau 1 : L2 et R2 changent encore les palettes.
 */
internal object Fixe {
    const val CLE = "reglagesFixes1410"; const val AUTO = 0; const val COURBES = 1; const val TOUT = 2
    val NOMS = listOf("automatique", "sticks et gâchettes fixes", "tout fixe")
    @Volatile var niveau = AUTO
    val actif get() = niveau != AUTO
    val touches get() = niveau != TOUT
    /** Aucun changement pendant le jeu : ici, ou par le réglage en ligne. */
    val gele get() = actif || EnLigne.actif
    /** Réglage de base d'un stick ou d'une gâchette, sans tenir compte du geste en cours (fonction pure, testée). */
    fun base(lire: (String) -> String?, profil: Int, stick: Boolean, side: Int): String? =
        (if (stick) listOf("sRetour_${profil}_$side", "sRepos_${profil}_$side", "sRelache_${profil}_0_$side", "sRelache_${profil}_1_$side") else listOf("gRetour_${profil}_$side", "gRepos_${profil}_0_$side", "gRepos_${profil}_1_$side", "relache_${profil}_${1 - side}")).firstNotNullOfOrNull(lire)
    /** Une gâchette passe à tenue (1), à lâchée (-1), ou ne change pas (0) (fonction pure, testée). */
    fun passage(tenue: Boolean, v: Float): Int = if (!tenue && v > 0.35f) 1 else if (tenue && v < 0.10f) -1 else 0
}
private fun MainActivity.fxP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireFixe() { Fixe.niveau = fxP().getInt(Fixe.CLE, Fixe.AUTO).coerceIn(0, 2) }
internal fun MainActivity.baseFixe(stick: Boolean, side: Int): String? = Fixe.base({ fxP().getString(it, null) }, scufProfile, stick, side)

/** Sticks : la position est seulement mesurée. */
internal fun MainActivity.sticksFixes(x0: Float, y0: Float, x1: Float, y1: Float) {
    noterFlux(); stickAmplitude[0] = kotlin.math.hypot(x0, y0); stickAmplitude[1] = kotlin.math.hypot(x1, y1)
    enregistrerEchantillon(x0, y0, x1, y1, gachetteVal[0], gachetteVal[1]); suiviMonPouce(0, stickAmplitude[0]); suiviCentre(0, x0, y0); suiviCentre(1, x1, y1) }
/** Gâchettes : seules les palettes de L2 et R2 suivent, au niveau 1. */
internal fun MainActivity.gachettesFixes() { for (s in 0..1) when (Fixe.passage(gachetteTenue[s], gachetteVal[s])) {
    1 -> { lacheeDepuis[s] = 0L; gachetteTenue[s] = true; if (Fixe.touches) toucheL2Appui(s) }
    -1 -> { val ici = System.currentTimeMillis(); val courte = echellesGachettes[s].petite; val delai = delaiLacher(s in ToucheL2.tenues || ToucheL2.gachette(s) in ToucheL2.posees)
        if (courte && lacheeDepuis[s] == 0L) { lacheeDepuis[s] = ici; main.postDelayed({ if (Fixe.actif) gachettesFixes() }, delai + 5L) }
        if (lacherConfirme(courte, lacheeDepuis[s], ici, delai)) { lacheeDepuis[s] = 0L; gachetteTenue[s] = false; toucheL2Lachee(s) } }
    else -> if (gachetteVal[s] >= 0.10f) lacheeDepuis[s] = 0L } }

internal fun MainActivity.choisirFixe() { val x = Fixe
    dialogue().setTitle("Réglages fixes").setSingleChoiceItems(arrayOf(
        "Automatique\nles courbes suivent tes gestes pendant que tu joues",
        "Sticks et gâchettes fixes\nune seule courbe par stick et par gâchette, plus rien ne bouge en jouant. L2 et R2 changent encore tes palettes",
        "Tout fixe\nles palettes aussi : L2 et R2 restent normales. Tu peux couper le téléphone"), x.niveau) { d, i -> d.dismiss(); poserFixe(i) }.setNegativeButton("Fermer", null).show() }

internal fun MainActivity.poserFixe(n: Int) { val x = Fixe; if (n == x.niveau) return
    if (scuf.ready && (jeuTousEnCours || bancActif || prechauffeEnCours || EnLigne.enCours)) { toast("La manette se règle : attends quelques secondes et recommence"); return }
    if (scuf.ready && (ToucheL2.enPlace || fxP().contains("toucheL2Sale") || stickAmplitude.any { it > 0.2f } || gachetteTenue.any { it })) { toast("Lâche tout, attends 2 secondes et recommence"); return }
    x.niveau = n; fxP().edit().putInt(x.CLE, n).apply(); fileAuto.vider(); if (x.actif && MonPouce.baisse != 0) { MonPouce.baisse = 0 }
    for (s in 0..1) { gachetteTenue[s] = false; lacheeDepuis[s] = 0L; stickAFond[s] = false }
    noterJournal("Réglages", "fixes", x.NOMS[n], false)
    if (scuf.ready && !EnLigne.actif) { restaurerMiroir("réglages : ${x.NOMS[n]}"); reecrireRepos("réglages : ${x.NOMS[n]}"); if (!x.actif) planifierMiroir(12_000L) }
    toast(if (!x.actif) "Automatique : les courbes suivent tes gestes" else if (scuf.ready) "C'est écrit : plus rien ne changera en jouant" else "Ce sera écrit à la connexion de la manette"); rebuildKeepScroll() }

internal fun MainActivity.vueFixe(): View = ligne("📌", "Réglages fixes : ${Fixe.NOMS[Fixe.niveau]}", when (Fixe.niveau) { Fixe.AUTO -> "Garder les mêmes réglages dans la manette pendant tout le jeu"; Fixe.COURBES -> "Les courbes ne bougent plus. L2 et R2 changent encore tes palettes"; else -> "Plus rien ne change en jouant, même téléphone connecté" }) { choisirFixe() }
