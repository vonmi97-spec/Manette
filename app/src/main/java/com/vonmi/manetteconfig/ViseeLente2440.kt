package com.vonmi.manetteconfig

import android.content.Context

/**
 * 24.4 : « ralentir la visée avec le stick droit ». Les sept vitesses de visée ne changeaient que le début et le milieu : au bord du stick, le viseur allait toujours à fond.
 * Trois niveaux de plus, 8, 9 et 10 : la forme de la 7, mais toute la course est ralentie, le bord compris. Le déclic, le frein et l'effet gyroscope suivent la même limite.
 * Il était à 7, la plus lente, quand il l'a demandé : les jeux réglés à 7 passent une seule fois à 8.
 */
internal object ViseeLente { val PARTS = listOf(100, 75, 55, 35); const val COMBIEN = 3; val niveaux = java.util.concurrent.ConcurrentHashMap<String, Int>()
    val NOMS = listOf("ralentie", "au ralenti", "la plus lente")
    fun cle(jeu: String) = "viseeLente_$jeu"
    fun de(jeu: String?) = if (!DeclicVisee.possible(jeu) || ViseeSeule.cran(jeu) != ViseeSeule.CRANS - 1) 0 else niveaux[jeu!!] ?: 0
    /** Toutes les forces réduites, le bord compris (fonction pure, testée). */
    fun courbe(c: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> = if (n !in 1..COMBIEN) c else c.map { (x, y) -> x to if (y == 0) 0 else maxOf(1, Math.round(y * PARTS[n] / 100f)) }
    fun pour(c: List<Pair<Int, Int>>, jeu: String?) = courbe(c, de(jeu))
    /** Ce qui s'affiche : « 8 sur 10 ». */
    fun texte(jeu: String?): String = if (!DeclicVisee.possible(jeu)) ViseeSeule.texte(jeu, ViseeSeule.cran(jeu)) else "${ViseeSeule.cran(jeu) - ViseeSeule.mini(jeu) + 1 + de(jeu)} sur ${ViseeSeule.CRANS - ViseeSeule.mini(jeu) + COMBIEN}"
    fun signature() = niveaux.entries.sortedBy { it.key }.joinToString("", "|vl") { "${it.key}${it.value}" } }
private fun MainActivity.vlP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireViseeLente() { val x = ViseeLente; x.niveaux.clear(); val e = vlP().edit()
    for (j in TripleCamera.VISEE.keys) if (DeclicVisee.possible(j)) { val k = x.cle(j); if (vlP().contains(k)) x.niveaux[j] = vlP().getInt(k, 0).coerceIn(0, x.COMBIEN) else if (ViseeSeule.cran(j) == ViseeSeule.CRANS - 1 && !viseeAuto(j)) { x.niveaux[j] = 1; e.putInt(k, 1) } }; e.apply() }
internal fun MainActivity.garderViseeLente(jeu: String, n: Int) { ViseeLente.niveaux[jeu] = n; vlP().edit().putInt(ViseeLente.cle(jeu), n).apply() }
