package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.573 : NBA 2K26, les packs Meneur et Finisseur sont supprimés (leurs techniques sont dans le Shooteur complet). Les 3 profils portent le même pack ;
 * les deux que vous ne jouez pas servent de cache : chacun porte d'avance un tir, et la manette bascule dessus au lieu d'écrire.
 * Sans historique, le cache part sur les deux tirs les plus écrits dans vos journaux (fadeaway, step-back) au lieu d'attendre plusieurs tirs ;
 * ensuite vos tirs réels décident, finitions avec R2 comprises.
 */
internal val CACHE_DEPART = listOf("tir_fadeaway", "tir_stepback").map { "nba2k26:${it}__fin" }

/** Premier tir de départ que ce pack peut porter, sinon null (fonction pure, testée). */
internal fun cacheParDefaut(possibles: Set<String>): String? = CACHE_DEPART.firstOrNull { it in possibles }

/** Une fois : si NBA 2K26 est déjà actif, ses 3 profils sont refaits avec le Shooteur complet. */
internal fun MainActivity.cacheUneFois(essai: Int = 0) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (prefs.getBoolean("cache573", false)) return
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" } ?: return
    if ((0..2).none { jeuReglageActif(g, it) }) { oublierChoixPacks(g); prefs.edit().putBoolean("cache573", true).apply(); return }
    if (!layersReady(avertir = false) || jeuTousEnCours) { if (essai < 20) main.postDelayed({ cacheUneFois(essai + 1) }, 3000); return }
    prefs.edit().putBoolean("cache573", true).apply()
    toast("NBA 2K26 : Shooteur complet sur les 3 profils…")
    jeuSurTousProfils(g, true)
}
