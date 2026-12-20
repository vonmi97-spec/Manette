package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.523 : direction jamais juste, toutes situations confondues. Une direction qui compte au moins 5 coups anticipés et au plus 1 juste
 * (libre, en course, L2 ou R2 tenue réunis) n'est plus anticipée dans ce pack ; l'armement et le bord de la courbe ne changent pas.
 * Elle se rouvre après 3 vrais coups rapides de suite dans cette direction. Au départ, l'historique reprend le bilan par direction déjà compté.
 */
internal const val DIRG_FENETRE = 10
internal const val DIRG_MIN = 5

/** Direction à ne plus anticiper d'après son historique toutes situations (« 1 » juste, « 0 » annulé) : fonction pure, testée. */
internal fun directionJamaisJuste(h: String): Boolean = h.length >= DIRG_MIN && h.takeLast(DIRG_FENETRE).count { it == '1' } <= 1

/** Historique de départ tiré du bilan par direction (justes puis annulés, les plus récents à la fin) : fonction pure, testée. */
internal fun historiqueDepart(justes: Int, annules: Int): String = ("1".repeat(justes.coerceAtMost(DIRG_FENETRE)) + "0".repeat(annules.coerceAtMost(DIRG_FENETRE))).takeLast(DIRG_FENETRE)

private fun cleDirG(jeu: String, d: Int) = "antDirG_${jeu}_$d"

private fun MainActivity.historiqueGlobal(d: Int): String {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val j = jeuAnticipation()
    p.getString(cleDirG(j, d), null)?.let { return it }
    val h = historiqueDepart(p.getInt("antDJ_${j}_$d", 0), p.getInt("antDA_${j}_$d", 0))
    p.edit().putString(cleDirG(j, d), h).apply()
    return h
}

internal fun MainActivity.directionEviteePartout(d: Int): Boolean = d >= 0 && reglageAutoActif() && !modePrudent() && directionJamaisJuste(historiqueGlobal(d))

internal fun MainActivity.noterDirectionGlobale(d: Int, confirme: Boolean) {
    if (d < 0 || !reglageAutoActif()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val j = jeuAnticipation()
    val avant = historiqueGlobal(d); val apres = (avant + if (confirme) "1" else "0").takeLast(DIRG_FENETRE)
    p.edit().putString(cleDirG(j, d), apres).putInt("antDirGRe_${j}_$d", 0).apply()
    if (directionJamaisJuste(apres) && !directionJamaisJuste(avant))
        noterJournal("Réglage auto", "coup anticipé ${DIRECTIONS[d]} : ${apres.count { it == '1' }} juste sur ${apres.length}, toutes situations", "direction plus anticipée dans ce pack", false)
}

/** Vrai coup rapide dans une direction non anticipée partout : 3 de suite la rouvrent. */
internal fun MainActivity.coupDansDirectionGlobale(d: Int) {
    if (d < 0 || !reglageAutoActif() || !directionJamaisJuste(historiqueGlobal(d))) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val j = jeuAnticipation(); val k = "antDirGRe_${j}_$d"
    val n = p.getInt(k, 0) + 1
    if (n >= 3) {
        p.edit().putString(cleDirG(j, d), "111").putInt(k, 0).apply()
        noterJournal("Réglage auto", "coup rapide ${DIRECTIONS[d]} : 3 vrais coups de suite", "direction de nouveau anticipée dans ce pack", false)
    } else p.edit().putInt(k, n).apply()
}

/** Bilan : directions plus anticipées dans ce pack, toutes situations confondues. */
internal fun MainActivity.directionsPartoutTexte(cle: String): String {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val l = (0..7).filter { d -> directionJamaisJuste(p.getString(cleDirG(cle, d), "") ?: "") }.map { DIRECTIONS[it] }
    return if (l.isEmpty()) "" else "\nPas anticipé (toutes situations) : " + l.joinToString(", ")
}
