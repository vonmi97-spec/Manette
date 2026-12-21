package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.548 : niveau 14, le lâcher ajusté pendant le tir. Vous tirez en tenant le stick droit à fond puis en le lâchant ; votre pouce met
 * environ 90 ms (de 62 à 130 ms) pour passer de 95 % à 20 %. Le jeu voit la sortie de la manette après la courbe : la courbe de la règle
 * de tir décide donc à quel moment de la descente le jeu « voit » le lâcher.
 *  - net : la sortie reste à 100 % au-dessus de 90 %, puis tombe d'un coup au niveau de 70 % dès que le pouce passe sous 90 % ;
 *  - net tard : même chose à 82 % (le lâcher est vu un peu plus tard) ;
 *  - net tôt : même chose à 94 % (le lâcher est vu un peu plus tôt).
 * Seules les règles de tir du stick droit (« à fond » et directions du tir, sauf celles déjà en place au repos) sont modifiées.
 * Automatique : l'appli change de variante à chaque pourcentage de match entré, jusqu'à 2 matchs par variante, puis garde la meilleure.
 */
internal val VARIANTES_LACHER = listOf("origine", "net", "nettard", "nettot")
internal fun nomVariante(v: String): String = when (v) { "net" -> "lâcher net (90 %)"; "nettard" -> "lâcher net tard (82 %)"; "nettot" -> "lâcher net tôt (94 %)"; else -> "courbe d'origine" }
private fun parametres(v: String): Pair<Int, Int>? = when (v) { "net" -> 90 to 20; "nettard" -> 82 to 20; "nettot" -> 94 to 14; else -> null }

/** Courbe « lâcher net » (fonction pure, testée) : même nombre de points, 100 au-dessus du seuil, palier au niveau de (seuil − largeur) juste en dessous. */
internal fun lacherNet(pts: List<Pair<Int, Int>>, seuil: Int, largeur: Int): List<Pair<Int, Int>> {
    val s = pts.sortedBy { it.first }; val bas = seuil - largeur
    val palier = Math.round(interpoler(s, bas))
    var prec = 0
    return s.map { (x, y) ->
        val yy = when { x >= seuil -> 100; x >= bas -> palier; else -> y }
        val m = maxOf(yy, prec); prec = m; x to m
    }
}

/** Mode choisi : une variante fixe, ou « auto ». */
internal fun MainActivity.modeLacher(): String = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("lacherMode_${jeuAnticipation()}", "origine") ?: "origine"
/** Variante en service maintenant. */
internal fun MainActivity.varianteLacher(): String {
    if (modePrudent()) return "origine"
    val m = modeLacher()
    return if (m == "auto") getSharedPreferences("etat", Context.MODE_PRIVATE).getString("lacherAuto_${jeuAnticipation()}", "origine") ?: "origine" else m
}

/** Règles de tir du stick droit dans ce profil (« à fond » et directions), sans celles déjà en place au repos. */
internal fun MainActivity.reglesDeTir(pr: Int = scufProfile): Set<String> {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val toutes = (listOfNotNull(p.getString("sFond_${pr}_1", null)) + (0..3).mapNotNull { p.getString("sDir_${pr}_${it}_1", null) }).toSet()
    val base = listOfNotNull(p.getString("sRepos_${pr}_1", null), p.getString("sPousse_${pr}_1", null), p.getString("sRelache_${pr}_0_1", null), p.getString("sRelache_${pr}_1_1", null)).toSet()
    return toutes - base
}

internal fun MainActivity.suffixeLacher(valeur: String): String { val v = varianteLacher(); return if (v != "origine" && valeur in reglesDeTir()) "|lacher:$v" else "" }

internal fun MainActivity.avecLacher(valeur: String, pts: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    if (suffixeLacher(valeur).isEmpty()) return pts
    val (s, l) = parametres(varianteLacher()) ?: return pts
    return lacherNet(pts, s, l)
}

/** Après un pourcentage de match : en automatique, passage à la variante suivante, puis choix de la meilleure. */
internal fun MainActivity.lacherApresMatch(matchs: List<Pair<String, Int>>) {
    if (modeLacher() != "auto") return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "lacherAuto_${jeuAnticipation()}"
    val choix = choisirVarianteLacher(matchs)
    val suivante = choix ?: VARIANTES_LACHER.minByOrNull { v -> matchs.count { it.first == v } } ?: "origine"
    if (suivante != p.getString(k, "origine")) {
        p.edit().putString(k, suivante).apply(); oublierTramesPretes(); planifierPrechauffe(2000L)
        noterJournal("Lâcher du tir", if (choix != null) "meilleure variante gardée" else "variante suivante", nomVariante(suivante), false)
    }
}

/** Choix de la meilleure variante (fonction pure, testée) : null tant qu'une variante a moins de 2 matchs. */
internal fun choisirVarianteLacher(matchs: List<Pair<String, Int>>): String? {
    if (VARIANTES_LACHER.any { v -> matchs.count { it.first == v } < 2 }) return null
    return VARIANTES_LACHER.maxByOrNull { v -> matchs.filter { it.first == v }.map { it.second }.average() }
}

internal fun MainActivity.texteLacher(): String {
    val m = modeLacher()
    return "Lâcher du tir : ${if (m == "auto") "automatique, en ce moment ${nomVariante(varianteLacher())}" else nomVariante(m)} · règles concernées : ${reglesDeTir().joinToString(", ") { nomCourt(it) }.ifEmpty { "aucune" }}"
}

internal fun MainActivity.changerModeLacher() {
    val modes = VARIANTES_LACHER + "auto"
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val suivant = modes[(modes.indexOf(modeLacher()) + 1) % modes.size]
    p.edit().putString("lacherMode_${jeuAnticipation()}", suivant).apply()
    oublierTramesPretes(); planifierPrechauffe(2000L)
    toast(if (suivant == "auto") "Lâcher : automatique (change à chaque match entré)" else "Lâcher : ${nomVariante(suivant)}")
}
