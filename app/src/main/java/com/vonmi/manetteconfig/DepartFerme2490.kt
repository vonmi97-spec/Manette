package com.vonmi.manetteconfig

/**
 * 24.9 : l'altitude et la longitude durcies (son idée), posées seules par les trois réglages. Le début et le milieu de la courbe se rapprochent du maximum, qui ne bouge pas : le stick résiste, puis donne tout.
 * Rejoué en Dosage, cran 2, stick gauche : gestes effleurés qui comptent, 2K26 9 sur 100 au lieu de 17, Horizon 9 au lieu de 14, FC 24 16 au lieu de 23 ; force à 80 % au même moment, première force 0,03 s plus tard.
 * Éteint en Nerveux et Éclair : le déclic y fait déjà ce travail, il ne reste plus de place. La latitude n'est pas durcie : elle ne ferait que retarder le maximum.
 */
internal object DepartFerme { val niveaux = java.util.concurrent.ConcurrentHashMap<String, Int>(); private val PARTS = listOf(0.0, 0.15, 0.30, 0.50, 0.70)
    fun cle(jeu: String, side: Int) = "departFerme_${jeu}_$side"
    fun de(jeu: String?, side: Int) = if (jeu == null || jeu == "f1") 0 else niveaux[cle(jeu, side)] ?: 0
    /** La même courbe, jusqu'aux trois quarts de la force plus près du maximum (fonction pure, testée). */
    fun courbe(c: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> { val f = PARTS.getOrElse(n) { 0.0 }; val h = c.indexOfFirst { it.second >= 98 }; if (f == 0.0 || h < 2) return c; val plein = c[h].first; val x = c.map { it.first }.toMutableList()
        for (i in 1 until h) if (c[i].second <= 75) x[i] = Math.round(x[i] + (plein - x[i]) * f).toInt()
        for (i in h - 1 downTo 1) x[i] = minOf(x[i], x[i + 1] - 1); for (i in 1 until h) x[i] = maxOf(x[i], x[i - 1] + 1)
        return c.indices.map { x[it] to c[it].second } }
    fun signature(jeu: String?, side: Int) = de(jeu, side).let { if (it == 0) "" else "|df$it" } }
internal fun MainActivity.lireDepartFerme() { val x = DepartFerme; val p = getSharedPreferences("etat", android.content.Context.MODE_PRIVATE); x.niveaux.clear(); for (g in JEUX_REGLAGE) for (s in 0..1) p.getInt(x.cle(g.id, s), 0).coerceIn(0, 4).let { if (it > 0) x.niveaux[x.cle(g.id, s)] = it } }
