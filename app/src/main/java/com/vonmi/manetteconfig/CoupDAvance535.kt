package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.535 : « le coup d'avance », étape 1 (diagnostic, rien ne change en jeu). L'appli retient vos enchaînements, par pack : pour chaque suite de deux actions
 * (gâchette tenue ou lâchée, stick gauche poussé ou relâché, stick droit poussé, tir maintenu et sa direction, coup rapide), elle compte l'action qui suit
 * et le temps qui les sépare. Le journal donne les enchaînements les plus prévisibles : ce sont eux que l'étape 2 préparera d'avance.
 */
internal const val AVANCE_MIN = 10
private const val AVANCE_ECART_MAX_MS = 2500L
private val derniersEvenements = ArrayDeque<Pair<String, Long>>()

/** Statistique d'un contexte : nombre de fois, action suivante la plus fréquente, sa part et le temps médian avant elle (fonction pure, testée). */
internal class PrevisionAvance(val contexte: String, val total: Int, val suivante: String, val part: Int, val delaiMs: Long)
internal fun previsionDe(contexte: String, suites: Map<String, List<Long>>): PrevisionAvance? {
    val total = suites.values.sumOf { it.size }; if (total == 0) return null
    val (s, d) = suites.maxByOrNull { it.value.size } ?: return null
    val trie = d.sorted()
    return PrevisionAvance(contexte, total, s, d.size * 100 / total, trie[trie.size / 2])
}

/** Compteurs « contexte → suivante : délais » lus depuis les préférences (« s=d,d,d;s2=d »). */
private fun lireSuites(t: String?): MutableMap<String, MutableList<Long>> {
    val m = LinkedHashMap<String, MutableList<Long>>()
    t?.split(";")?.forEach { e -> val kv = e.split("="); if (kv.size == 2) m[kv[0]] = kv[1].split(",").mapNotNull { it.toLongOrNull() }.toMutableList() }
    return m
}
private fun ecrireSuites(m: Map<String, List<Long>>): String = m.entries.joinToString(";") { "${it.key}=${it.value.takeLast(30).joinToString(",")}" }

/** Une action vient d'avoir lieu : elle complète l'enchaînement en cours. */
internal fun MainActivity.noterEvenement(action: String) {
    enregistrerEvenementRejeu(action)   // 3.540 : rejeu
    reseauEvenement(action)   // 3.542
    evoUtilisation(action)   // 3.549
    iaFigeeEvenement(action)   // 3.561
    if (action.startsWith("TIR")) tirsJeu++   // 3.544 : bilan de session
    if (!reglageAutoActif()) return
    val t = System.currentTimeMillis()
    while (derniersEvenements.isNotEmpty() && t - derniersEvenements.last().second > AVANCE_ECART_MAX_MS) derniersEvenements.clear()
    if (derniersEvenements.lastOrNull()?.first == action) return
    // 3.536 : seuls les enchaînements qui mènent à un geste utile sont comptés (tir maintenu, coup rapide, gâchette tenue, stick droit poussé)
    if (derniersEvenements.size >= 2 && actionUtile(action)) {
        val ctx = derniersEvenements.takeLast(2).joinToString(">") { it.first }
        val ecart = t - derniersEvenements.last().second
        val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = "avance_${jeuAnticipation()}_$ctx"
        val m = lireSuites(p.getString(k, null)); m.getOrPut(action) { ArrayList() }.add(ecart)
        val ed = p.edit().putString(k, ecrireSuites(m))
        val kl = "avanceCtx_${jeuAnticipation()}"; val l = (p.getString(kl, "") ?: "").split("|").filter { it.isNotEmpty() }.toMutableSet()
        if (l.add(ctx) && l.size <= 120) ed.putString(kl, l.joinToString("|"))
        ed.apply()
    }
    derniersEvenements.addLast(action to t)
    while (derniersEvenements.size > 2) derniersEvenements.removeFirst()
}

/** Action qui vaut la peine d'être préparée d'avance (fonction pure, testée). */
internal fun actionUtile(a: String): Boolean = a.startsWith("TIR") || a == "COUP" || a == "L2t" || a == "R2t" || a == "SDp"

internal fun nomEvenement(a: String): String = when {
    a == "L2t" -> "L2 tenue"; a == "L2r" -> "L2 lâchée"; a == "R2t" -> "R2 tenue"; a == "R2r" -> "R2 lâchée"
    a == "SGp" -> "stick gauche poussé"; a == "SGr" -> "stick gauche relâché"; a == "SDp" -> "stick droit poussé"; a == "SDr" -> "stick droit relâché"
    a.startsWith("TIR") -> "tir maintenu" + (a.substringAfter("TIR").toIntOrNull()?.let { " " + DIRECTIONS[it] } ?: "")
    a == "COUP" -> "coup rapide"; else -> a
}

/** Journal : les enchaînements les plus prévisibles du pack (au moins 10 fois). */
internal fun MainActivity.texteCoupDAvance(): String {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val j = jeuAnticipation()
    val ctxs = (p.getString("avanceCtx_$j", "") ?: "").split("|").filter { it.isNotEmpty() }
    val prev = ctxs.mapNotNull { c -> previsionDe(c, lireSuites(p.getString("avance_${j}_$c", null)).filterKeys { actionUtile(it) }) }.filter { it.total >= AVANCE_MIN }
        .sortedWith(compareByDescending<PrevisionAvance> { it.part }.thenByDescending { it.total })
    if (prev.isEmpty()) return "Coup d'avance ($j) : pas encore assez d'enchaînements (il en faut $AVANCE_MIN par suite)"
    return "Coup d'avance ($j), enchaînements les plus prévisibles :\n" + prev.take(12).joinToString("\n") { v ->
        "  ${v.contexte.split(">").joinToString(" puis ") { nomEvenement(it) }} → ${nomEvenement(v.suivante)} : ${v.part} % sur ${v.total} fois, ${v.delaiMs} ms avant"
    }
}
