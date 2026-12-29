package com.vonmi.manetteconfig

import android.content.Context

/**
 * 22.8 : un score à côté de chaque vitesse de visée (son choix). Une recherche de cible : tous les gestes du stick droit qui se suivent à moins de 0,6 s, en visant. Posée d'un coup : un seul geste a suffi.
 * Le score dépend aussi du combat : il n'est montré qu'à partir de 40 recherches. Au-delà de 400, l'ancien compte pour moitié. Classe pure, testée.
 */
internal class MesureScore { private var en = false; private var debut = 0L; private var fin = 0L; private var gestes = 0; var n = 0; private set; var unCoup = 0; private set
    fun noter(r: Float, t: Long) { if (!en) { if (r < 0.16f) return; if (gestes > 0 && t - fin >= 600L) clore(); en = true; debut = t; return }
        if (r >= 0.10f) return; en = false; if (t - debut >= 30L) { gestes++; fin = t } }
    private fun clore() { if (gestes > 0) { n++; if (gestes == 1) unCoup++ }; gestes = 0 }
    /** La visée s'arrête. */
    fun coupure(t: Long) { if (en && t - debut >= 30L) gestes++; en = false; clore() }
    fun prendre(): Pair<Int, Int> { val p = n to unCoup; n = 0; unCoup = 0; return p } }
internal object ScoreVitesse { const val MINIMUM = 40; val mesure = MesureScore(); val comptes = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Int>>()
    fun cle(jeu: String, cran: Int) = "score2280_${jeu}_$cran"
    fun ajouter(a: Pair<Int, Int>?, p: Pair<Int, Int>): Pair<Int, Int> { val s = ((a?.first ?: 0) + p.first) to ((a?.second ?: 0) + p.second); return if (s.first > 400) s.first / 2 to s.second / 2 else s }
    fun texte(p: Pair<Int, Int>?): String = if (p == null || p.first == 0) "" else if (p.first < MINIMUM) "\nPas encore de score : ${p.first} cibles sur $MINIMUM" else "\n🎯 ${Math.round(100f * p.second / p.first)} % des cibles posées d'un coup, sur ${p.first}"
    fun lire(s: String?): Pair<Int, Int>? = s?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 && it[0] >= it[1] && it[1] >= 0 }?.let { it[0] to it[1] } }
private fun MainActivity.svP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireScores() { val x = ScoreVitesse; x.comptes.clear(); for (j in TripleCamera.VISEE.keys) for (c in ViseeGyro.MIN until ViseeSeule.CRANS) x.cle(j, c).let { k -> x.lire(svP().getString(k, null))?.let { x.comptes[k] = it } } }
/** Une visée vient de finir. */
internal fun MainActivity.garderScore(jeu: String) { val x = ScoreVitesse; x.mesure.coupure(System.currentTimeMillis()); val p = x.mesure.prendre(); if (p.first == 0) return
    val k = x.cle(jeu, ViseeSeule.cran(jeu)); val s = x.ajouter(x.comptes[k], p); x.comptes[k] = s; svP().edit().putString(k, "${s.first},${s.second}").apply() }
internal fun journalScores(): String = ScoreVitesse.comptes.entries.sortedBy { it.key }.joinToString(" · ") { (k, p) -> k.split("_").let { "${it[1]} vitesse ${(it[2].toIntOrNull() ?: 0) + 1}" } + " ${p.second} d'un coup sur ${p.first}" }.ifEmpty { "aucun" }
