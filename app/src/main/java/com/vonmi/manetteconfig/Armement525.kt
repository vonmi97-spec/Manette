package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.525 : pas d'anticipation des coups simples dans un pack où l'armement suffit : au moins 17 des 20 derniers coups simples armés d'avance,
 * et moins de 20 % d'anticipations justes (10 au moins). Elle revient d'elle-même dès que l'armement couvre moins bien les coups.
 */
/** Fonction pure, testée. */
internal fun armementSuffit(historiqueArmes: String, justes: Int, total: Int): Boolean =
    historiqueArmes.length >= 20 && historiqueArmes.takeLast(20).count { it == '1' } >= 17 && total >= 10 && justes * 100 < total * 20

/** Historique de départ tiré du bilan (armés d'avance contre écrits au moment ou après le coup) : fonction pure, testée. */
internal fun historiqueArmesDepart(armes: Long, autres: Long): String {
    val n = armes + autres; if (n < 20) return ""
    val uns = Math.round(20.0 * armes / n).toInt().coerceIn(0, 20)
    return "0".repeat(20 - uns) + "1".repeat(uns)
}

private var cacheArme: Pair<String, Boolean>? = null

private fun MainActivity.historiqueArmes(): String {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = jeuAnticipation()
    p.getString("antArmeH_$k", null)?.let { return it }
    val h = historiqueArmesDepart(p.getLong("antArrArme_$k", 0L), p.getLong("antArrAvant_$k", 0L) + p.getLong("antArrApres_$k", 0L) + p.getLong("antArrPlace_$k", 0L))
    p.edit().putString("antArmeH_$k", h).apply()
    return h
}

internal fun MainActivity.armementSuffitIci(): Boolean {
    if (modePrudent() || !reglageAutoActif()) return false
    val k = jeuAnticipation()
    cacheArme?.let { if (it.first == k) return it.second }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val j = p.getInt("antJ_$k", 0); val t = j + p.getInt("antC_$k", 0) + p.getInt("antA_$k", 0)
    val r = armementSuffit(historiqueArmes(), j, t)
    cacheArme = k to r
    return r
}

/** Coup simple confirmé : armé d'avance (« A ») ou non. */
internal fun MainActivity.noterCoupArme(res: String) {
    if (!reglageAutoActif()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = jeuAnticipation()
    val avant = armementSuffitIci()
    p.edit().putString("antArmeH_$k", (historiqueArmes() + if (res == "A") "1" else "0").takeLast(20)).apply()
    cacheArme = null
    val apres = armementSuffitIci()
    if (avant != apres) noterJournal("Réglage auto", "coups simples armés d'avance : ${historiqueArmes().count { it == '1' }} sur 20",
        if (apres) "anticipation coupée dans ce pack (l'armement suffit)" else "anticipation de nouveau active dans ce pack", false)
}

internal fun MainActivity.anticipationCoupeeTexte(): String = if (armementSuffitIci()) "\nAnticipation des coups simples coupée : l'armement suffit (${historiqueArmes().count { it == '1' }} coups armés sur 20)" else ""
