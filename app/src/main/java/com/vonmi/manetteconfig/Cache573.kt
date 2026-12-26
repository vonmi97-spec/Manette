package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.573 : NBA 2K26, les packs Meneur et Finisseur sont supprimés (3.574 : les Shooteurs aussi ; un seul pack, « Tous les postes », joué sur le profil 1). Les 3 profils portent le même pack ;
 * les deux que vous ne jouez pas servent de cache : chacun porte d'avance un tir, et la manette bascule dessus au lieu d'écrire.
 * Sans historique, le cache part sur les deux tirs les plus écrits dans vos journaux (fadeaway, step-back) au lieu d'attendre plusieurs tirs ;
 * ensuite vos tirs réels décident, finitions avec R2 comprises.
 * 3.610 : fadeaway et step-back ont la même courbe : un profil porte les tirs (Main Froide), l'autre les finitions (Attaque du Cercle).
 */
internal val CACHE_DEPART = listOf("tir_fadeaway", "tir_dunk", "tir_stepback").map { "nba2k26:${it}__fin" } +
    listOf("fc24:act_coursedir", "fc24:act_changement", "kcd2:tq_feinte__complet", "kcd2:tq_estoc__complet")   // 3.582 : FC 24, courses et changement de joueur ; 3.584 : KCD2, feinte et estoc

/** Premier tir de départ que ce pack peut porter, sinon null (fonction pure, testée). */
internal fun cacheParDefaut(possibles: Set<String>): String? = CACHE_DEPART.firstOrNull { it in possibles }

/** Jeux à pack unique : même pack sur les 3 profils, joué sur le profil 1, les deux autres en cache. */
internal val JEUX_PACK_UNIQUE = mapOf("nba2k26" to "postes574", "fc24" to "postes582") +
    listOf("dav", "w3", "swo", "horizon", "cp2077", "kcd2", "got", "wolong", "banishers").associateWith { "complet584" + it } + ("f1" to "complet585f1")   // 3.584, 3.585 : tous les jeux

/** Une fois par jeu : s'il est déjà actif, ses 3 profils sont refaits avec le pack « Tous les postes ». */
internal fun MainActivity.cacheUneFois(essai: Int = 0) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    for ((id, cle) in JEUX_PACK_UNIQUE) {
        if (prefs.getBoolean(cle, false)) continue
        val g = JEUX_REGLAGE.firstOrNull { it.id == id } ?: continue
        if ((0..2).none { jeuReglageActif(g, it) }) { oublierChoixPacks(g); prefs.edit().putBoolean(cle, true).apply(); continue }
        if (!layersReady(avertir = false) || jeuTousEnCours) { if (essai < 20) main.postDelayed({ cacheUneFois(essai + 1) }, 3000); return }
        prefs.edit().putBoolean(cle, true).apply()
        toast("${g.nom} : pack unique…")
        jeuSurTousProfils(g, true)
        return
    }
}

/**
 * Une fois : ce que l'appli a appris avec le Shooteur (NBA) et le Milieu (FC 24, votre pack habituel) passe au pack « Tous les postes ».
 * FC 24 : pas les habitudes de coups ni les essais de l'évolution, qui parlent de règles que le nouveau pack a changées.
 */
internal fun nouvelleCleApprise(cle: String): String? = when {
    Regex("nba2k26\\.nbashooteur(?![a-z])").containsMatchIn(cle) -> cle.replace("nba2k26.nbashooteur", "nba2k26.$PACK_COMPLET")
    Regex("fc24\\.milieu(?![a-z])").containsMatchIn(cle) && listOf("habit_", "chaine_", "evoCoupes_", "evoRefus_", "evoRef_", "evoEssai_", "evoHist_").none { cle.startsWith(it) } -> cle.replace("fc24.milieu", "fc24.$PACK_FC24")
    else -> null
}

internal fun MainActivity.apprisVersPostesUneFois() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (p.getBoolean("apprisPostes582", false)) return
    val ed = p.edit()
    for ((k, v) in p.all) {
        val n = nouvelleCleApprise(k) ?: continue
        if (p.contains(n)) continue
        when (v) { is String -> ed.putString(n, v); is Int -> ed.putInt(n, v); is Long -> ed.putLong(n, v); is Float -> ed.putFloat(n, v); is Boolean -> ed.putBoolean(n, v) }
    }
    ed.putBoolean("apprisPostes582", true).apply()
}
