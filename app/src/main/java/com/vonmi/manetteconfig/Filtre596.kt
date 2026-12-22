package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.596 : le filtre. Trois tris, chacun mesuré sur les enregistrements (1 244 gestes) et les journaux (4 746 écritures) du joueur.
 * 1. Faux gestes : l'IA confirme un départ vif avant d'annoncer un coup (3.595), et plus aucune rotation n'est annoncée pendant un tir reconnu.
 * 2. Envois inutiles : une courbe qui diffère de 2 % au plus de celle déjà en place n'est pas envoyée. (Attendre avant d'envoyer a été écarté : 200 ms d'attente
 *    n'évitaient que 112 écritures sur 4 746 et en retardaient 3 647.)
 * 3. Tremblements : stick gauche tenu au bord, le pouce mollit souvent un court instant (556 creux sur 2 206 tenues, 481 restent à 90 % ou plus). 100 % est donc
 *    donné dès 90 % de course. Pas en F1, où le bord du stick sert à doser. Au centre, rien à faire : le bruit mesuré est sous les zones mortes des jeux.
 */
internal const val FILTRE_ECART = 2
internal const val FILTRE_BORD_CRAN = 2   // hautDecale : 100 % dès 100 − 5 × 2 = 90 % de course

internal object StatsFiltre { var envois = 0; var rotations = 0 }

private fun MainActivity.prefFiltre(cle: String) = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean(cle, true)
internal fun MainActivity.filtreEnvois(): Boolean = prefFiltre("filtreEnvois")
internal fun MainActivity.filtreBordActif(): Boolean = prefFiltre("filtreBord")

/** Le bord stable vaut pour le stick gauche de tous les jeux, sauf F1 (fonction pure, testée). */
internal fun bordStablePour(side: Int, jeuId: String?): Boolean = side == 0 && jeuId != null && jeuId != "f1"
internal fun bordStable(pts: List<Pair<Int, Int>>): List<Pair<Int, Int>> = hautDecale(pts, FILTRE_BORD_CRAN)

/** Ce qui s'ajoute à la signature d'un réglage de stick : sans lui, l'appli croirait l'ancienne courbe déjà en place. */
internal fun MainActivity.suffixeFiltre(side: Int, jeuId: String?): String = if (bordStablePour(side, jeuId) && filtreBordActif()) "|bord90" else ""

private fun pointsBloc(d: ByteArray): List<Pair<Int, Int>>? {
    val n = d.firstOrNull()?.toInt()?.and(0xFF) ?: return null
    if (n < 2 || d.size < 1 + 2 * n) return null
    return (0 until n).map { (d[1 + 2 * it].toInt() and 0xFF) to (d[2 + 2 * it].toInt() and 0xFF) }
}

/** Plus grand écart entre deux courbes envoyées, en % de sortie, sur toute la course ; null si illisible (fonction pure, testée). */
internal fun ecartCourbes(a: ByteArray, b: ByteArray): Double? {
    val p = pointsBloc(a) ?: return null; val q = pointsBloc(b) ?: return null
    return (0..100).maxOf { kotlin.math.abs(CurvePoints.atD(p, it.toDouble()) - CurvePoints.atD(q, it.toDouble())) }
}

/** Vrai si ce réglage ne changerait rien de sensible : mêmes zones et mêmes options, courbe à 2 % près. */
internal fun MainActivity.ecartImperceptible(stick: Boolean, side: Int, id: String): Boolean {
    if (!filtreEnvois()) return false
    val pr = scufProfile
    val l = tramesListe(cleTrames(stick, side, id + (if (stick) (if (side == 1) suffixeBord(id) else "") else suffixeGachette(side, id)), pr)) ?: return false
    if (l.isEmpty()) return false
    for (t in l) {
        val code = t.cle.substringBefore(":").toIntOrNull() ?: return false
        val la = donneesBloc(code, pr, side) ?: return false
        if (la.contentEquals(t.attendu)) continue
        if (code != 0x63 && code != 0x65) return false
        if ((ecartCourbes(la, t.attendu) ?: return false) > FILTRE_ECART) return false
    }
    StatsFiltre.envois++
    return true
}

internal fun MainActivity.changerFiltreBord(on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu se règle sur les 3 profils"); rebuildKeepScroll(); return }
    val g = JEUX_REGLAGE.firstOrNull { j -> (0..2).any { jeuReglageActif(j, it) } }
    if (g != null && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("filtreBord", on).apply()
    noterJournal("Filtre", "bord stable du stick gauche", if (on) "allumé" else "coupé", false)
    if (g != null) jeuSurTousProfils(g, true) else toast(if (on) "Bord stable : prêt" else "Bord stable coupé")
}

/** Une fois : le jeu actif est refait avec le bord stable. Attend la fin d'un réglage en cours. */
internal fun MainActivity.filtreUneFois(essai: Int = 0) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (p.getBoolean("filtre596", false)) return
    val g = JEUX_REGLAGE.firstOrNull { j -> j.id != "f1" && (0..2).any { jeuReglageActif(j, it) } }
    if (g != null && (jeuTousEnCours || !layersReady(avertir = false))) { if (essai < 60) main.postDelayed({ filtreUneFois(essai + 1) }, 3000L); return }
    p.edit().putBoolean("filtre596", true).apply()
    if (g == null) return
    toast("${g.nom} : filtre appliqué sur les 3 profils…")
    jeuSurTousProfils(g, true)
}

internal fun MainActivity.texteFiltre(): String =
    "Filtre · faux gestes : ${if (fusionCoupActive()) "allumé, ${CoupIA.refuses} départs refusés, ${CoupIA.coupesParTir} coups arrêtés par un tir, ${StatsFiltre.rotations} rotations écartées" else "coupé"}" +
        " · envois inutiles : ${if (filtreEnvois()) "allumé, ${StatsFiltre.envois} évités" else "coupé"} · bord stable du stick gauche : ${if (filtreBordActif()) "allumé (sauf F1)" else "coupé"}"
