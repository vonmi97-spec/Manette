package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.624 : F1, pédales élargies : une seule courbe pour le frein (L2), une seule pour l'accélérateur (R2).
 * Avant (calculé sur les courbes) : le frein ne sortait rien avant 44 % de course puis montait de 36 points en 5 % ; l'accélérateur rien avant 30 % ;
 * et chaque pédale changeait de courbe entre virage et ligne droite : doigt posé à 40 % de course, le frein passait de 0 à 93 %, l'accélérateur de 24 à 81 %.
 * Maintenant : réaction dès 6 % ; frein de 40 à 80 % étalé sur 36 % de la course ; accélérateur de 5 à 50 % étalé sur 54 %. Aucune écriture en roulant.
 * Piste mouillée : les pédales de pluie restent. Le plafond du frein (sans aides) s'ajoute comme avant.
 */
internal object PedalesF1 {
    @Volatile var actif = true
    const val PREF = "pedalesLarges_f1"
    val TECHNIQUES = listOf("tq_freinlarge", "tq_accellarge")
    val PLUIE = listOf("tq_freinpluielarge", "tq_accelpluielarge")   // 3.625
    fun reglage(side: Int, pluie: Boolean = false): String = "${(if (pluie) PLUIE else TECHNIQUES)[side]}__complet"
    /** Technique de base de la pédale (élément 2 L2, 3 R2), ou null si elle ne remplace rien (fonction pure, testée). */
    fun technique(jeu: String, element: Int, pluie: Boolean): String? = if (jeu == "f1" && element in 2..3 && actif) (if (pluie) PLUIE else TECHNIQUES)[element - 2] else null
}
internal val PEDALE_FREIN = CourbeParPoints(0f to 0f, 0.15f to 0.06f, 0.4f to 0.30f, 0.7f to 0.62f, 0.9f to 0.86f, 1f to 1f)
internal val PEDALE_ACCEL = CourbeParPoints(0f to 0f, 0.2f to 0.08f, 0.5f to 0.30f, 0.75f to 0.60f, 0.92f to 0.88f, 1f to 1f)

/** Objectif « équilibré » : aucune place ajoutée, la courbe est envoyée telle quelle. */
internal fun reglagesPedalesF1(): List<ReglageGachette> = listOf(
    ReglageGachette("f1", 0, PedalesF1.reglage(0), "Technique — Frein élargi", "frein", null, ProfilGachette(100, listOf(Curve.FREIN_LARGE)), true),
    ReglageGachette("f1", 1, PedalesF1.reglage(1), "Technique — Accélérateur élargi", "accel", null, ProfilGachette(100, listOf(Curve.ACCEL_LARGE)), true),
    ReglageGachette("f1", 0, PedalesF1.reglage(0, true), "Technique — Frein sous la pluie, élargi", "frein", null, ProfilGachette(100, listOf(Curve.FREIN_PLUIE)), true),
    ReglageGachette("f1", 1, PedalesF1.reglage(1, true), "Technique — Accélérateur sous la pluie, élargi", "accel", null, ProfilGachette(100, listOf(Curve.ACCEL_PLUIE)), true))

/** Tous les menus qui feraient changer une gâchette de réglage (fonction pure, testée). */
internal fun menusGachette(pr: Int, side: Int): List<String> = clesReglesGachette(pr, side) +
    listOf("relache_${pr}_${1 - side}", "gRepos_${pr}_0_$side", "gRepos_${pr}_1_$side", "gRetour_${pr}_$side", "gNet_${pr}_$side")

/** Après l'écriture des règles du pack : les deux pédales n'ont plus aucune règle, leur courbe ne change jamais en roulant. */
internal fun MainActivity.poserPedalesF1(jeu: String) {
    if (PedalesF1.technique(jeu, 2, EtatF1.pluie) == null) return
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    for (side in 0..1) for (k in menusGachette(scufProfile, side)) ed.remove(k)
    ed.apply()
}

internal fun MainActivity.pedalesF1Vues(g: JeuReglage): List<View> = listOfNotNull(
    switchRow("🦶 Frein et accélérateur élargis", PedalesF1.actif) { c -> changerPedalesF1(g, c) },
    body("Une seule courbe par gâchette : elle réagit dès le début et rien ne change en roulant. Appuie jusqu'au fond pour avoir 100 %. Éteint : les réglages par situation, comme avant. Sur piste mouillée, la même idée en plus doux."),
    if (echellesGachettes.any { it.courte }) body("⚠ Une gâchette est en course courte : elle n'a presque pas de niveaux à doser. Passe L2 et R2 en course longue sur la manette.") else null
)

internal fun MainActivity.changerPedalesF1(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean(PedalesF1.PREF, on).apply()
    PedalesF1.actif = on
    noterJournal("F1", "frein et accélérateur élargis", if (on) "allumés" else "coupés : un réglage par situation", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
