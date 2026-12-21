package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.573 : NBA 2K26, les packs Meneur et Finisseur sont supprimés (3.574 : les Shooteurs aussi ; un seul pack, « Tous les postes », joué sur le profil 1). Les 3 profils portent le même pack ;
 * les deux que vous ne jouez pas servent de cache : chacun porte d'avance un tir, et la manette bascule dessus au lieu d'écrire.
 * Sans historique, le cache part sur les deux tirs les plus écrits dans vos journaux (fadeaway, step-back) au lieu d'attendre plusieurs tirs ;
 * ensuite vos tirs réels décident, finitions avec R2 comprises.
 */
internal val CACHE_DEPART = listOf("tir_fadeaway", "tir_stepback").map { "nba2k26:${it}__fin" }

/** Premier tir de départ que ce pack peut porter, sinon null (fonction pure, testée). */
internal fun cacheParDefaut(possibles: Set<String>): String? = CACHE_DEPART.firstOrNull { it in possibles }

/** Une fois : si NBA 2K26 est déjà actif, ses 3 profils sont refaits avec le pack « Tous les postes ». */
internal fun MainActivity.cacheUneFois(essai: Int = 0) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (prefs.getBoolean("postes574", false)) return
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" } ?: return
    if ((0..2).none { jeuReglageActif(g, it) }) { oublierChoixPacks(g); prefs.edit().putBoolean("postes574", true).apply(); return }
    if (!layersReady(avertir = false) || jeuTousEnCours) { if (essai < 20) main.postDelayed({ cacheUneFois(essai + 1) }, 3000); return }
    prefs.edit().putBoolean("postes574", true).apply()
    toast("NBA 2K26 : pack Tous les postes sur les 3 profils…")
    jeuSurTousProfils(g, true)
}

/** Une fois : ce que l'appli a appris avec le Shooteur (tirs, délais, IA, évolution) passe au pack « Tous les postes ». */
internal fun nouvelleCleApprise(cle: String): String? = if (Regex("nba2k26\\.nbashooteur(?![a-z])").containsMatchIn(cle)) cle.replace("nba2k26.nbashooteur", "nba2k26.$PACK_COMPLET") else null

internal fun MainActivity.apprisVersPostesUneFois() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (p.getBoolean("apprisPostes574", false)) return
    val ed = p.edit()
    for ((k, v) in p.all) {
        val n = nouvelleCleApprise(k) ?: continue
        if (p.contains(n)) continue
        when (v) { is String -> ed.putString(n, v); is Int -> ed.putInt(n, v); is Long -> ed.putLong(n, v); is Float -> ed.putFloat(n, v); is Boolean -> ed.putBoolean(n, v) }
    }
    ed.putBoolean("apprisPostes574", true).apply()
}
