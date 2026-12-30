package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 26.9 : NBA 2K26, une carte de stats du tir avec l'anneau sur le stick droit (sa demande) : l'anneau ralentit la course du stick, la carte dit de combien. Aucun réglage : elle mesure seulement.
 * Un tir : stick droit poussé en bas depuis le centre, tenu au moins 0,3 s, sans L2, puis lâché. « Sans l'anneau » : ses 129 tirs du 29/12. Au départ, ses 26 tirs du 30/12 avec l'anneau, jusqu'à 5 tirs vus par l'appli.
 */
internal class TirMesure(val mi: Int, val bas: Int, val haut: Int, val tenue: Int, val retour: Int, val bord: Boolean) { val l get() = listOf(mi, bas, haut, tenue, retour, if (bord) 1 else 0) }
internal class SuiviTir { private val r = ArrayList<Float>(); private val t = ArrayList<Long>(); private var en = false; private var fini = 0; private var centre = 0L
    /** À chaque position ; rend le tir quand le stick est revenu près du centre (classe pure, testée). */
    fun suivre(x: Float, y: Float, maintenant: Long, libre: Boolean): TirMesure? { val a = kotlin.math.hypot(x, y)
        if (!en) { if (a < CENTRE) { centre = maintenant; r.clear(); t.clear() }; r.add(a); t.add(maintenant); if (r.size > 400) { r.clear(); t.clear(); centre = 0L }
            if (a >= DEBUT) { if (-y > kotlin.math.abs(x) && libre && centre != 0L) { en = true; fini = 0; debut = r.size - 1 } else centre = 0L }; return null }
        r.add(a); t.add(maintenant); if (r.size > 6000) { pause(); return null }
        if (fini == 0) { if (a >= DEBUT) return null; if (maintenant - t[debut] < 300L) { pause(); if (a < CENTRE) { centre = maintenant; r.add(a); t.add(maintenant) }; return null }; fini = r.size - 1 }
        if (a >= 0.20f && maintenant - t[fini] < 400L) return null
        val h = r.subList(debut, fini); val total = t[fini] - t[debut]; var c = 0L; val haut = h.indices.sortedBy { h[it] }.first { c += t[debut + it + 1] - t[debut + it]; c * 2 >= total }.let { h[it] }
        val mi = t[r.indexOfFirst { it >= 0.5f }] - centre; val p = r.indexOfFirst { it >= 0.9f * haut }; val k = (debut until fini).last { r[it] >= 0.93f * haut }
        var d = 0L; var bord = false; for (i in debut..fini) if (r[i] > 0.95f) { if (d == 0L) d = t[i] } else { if (d != 0L && t[i] - d >= 200L) bord = true; d = 0L }
        val m = TirMesure(mi.toInt(), (t[p] - centre).toInt(), Math.round(haut * 100), (t[k] - t[p]).toInt(), (maintenant - t[k]).toInt(), bord); val bon = mi in 0..600 && a < 0.20f
        pause(); if (a < CENTRE) { centre = maintenant; r.add(a); t.add(maintenant) }; return if (bon) m else null }
    private var debut = 0
    fun pause() { en = false; centre = 0L; r.clear(); t.clear() }
    companion object { const val CENTRE = 0.16f; const val DEBUT = 0.60f } }
internal object StatsTir { const val CLE = "statsTirAnneau"; const val GARDES = 50; const val ASSEZ = 5; val suivi = SuiviTir(); val tirs = ArrayDeque<TirMesure>()
    /** Mi-course, arrivée en bas, hauteur, tenue, son écart, retour, tirs tenus au bord sur 100. */
    class Bilan(val n: Int, val mi: Int, val bas: Int, val haut: Int, val tenue: Int, val ecart: Int, val retour: Int, val bord: Int)
    val SANS = Bilan(129, 60, 115, 100, 714, 159, 74, 100); val DEPART = Bilan(26, 90, 257, 96, 711, 188, 84, 69)
    fun ecrire(l: Collection<TirMesure>) = l.joinToString(";") { it.l.joinToString(",") }
    fun lire(s: String?): List<TirMesure> = s?.split(";")?.mapNotNull { e -> val n = e.split(",").map { it.toIntOrNull() ?: return@mapNotNull null }; if (n.size != 6) null else TirMesure(n[0], n[1], n[2], n[3], n[4], n[5] == 1) } ?: emptyList()
    private fun milieu(l: List<Int>) = l.sorted()[l.size / 2]
    /** Le bilan de ces tirs, null avant 5 (fonction pure, testée). */
    fun bilan(l: Collection<TirMesure>): Bilan? { if (l.size < ASSEZ) return null; val m = milieu(l.map { it.tenue })
        return Bilan(l.size, milieu(l.map { it.mi }), milieu(l.map { it.bas }), milieu(l.map { it.haut }), m, milieu(l.map { kotlin.math.abs(it.tenue - m) }), milieu(l.map { it.retour }), l.count { it.bord } * 100 / l.size) }
    private fun s(ms: Int) = String.format(java.util.Locale.FRANCE, "%.2f s", ms / 1000f)
    /** Une ligne par stat, avec et sans l'anneau (fonction pure, testée). */
    fun lignes(a: Bilan, b: Bilan = SANS): List<Pair<String, String>> { val e = a.bas - b.bas
        return listOf("Le stick arrive en bas" to "${s(a.bas)} · sans : ${s(b.bas)} (${if (e >= 0) "+" else "−"}${s(kotlin.math.abs(e))})", "Il est à mi-course" to "${s(a.mi)} · sans : ${s(b.mi)}", "Il descend jusqu'à" to "${a.haut} % · sans : ${b.haut} %",
            "Tu le tiens" to "${s(a.tenue)}, à ${s(a.ecart)} près · sans : ${s(b.tenue)}, à ${s(b.ecart)} près", "Il revient au centre" to "${s(a.retour)} · sans : ${s(b.retour)}", "Tirs tenus tout au bord" to "${a.bord} sur 100 · sans : ${b.bord} sur 100") } }
private fun MainActivity.stP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireStatsTir() { StatsTir.tirs.clear(); StatsTir.tirs.addAll(StatsTir.lire(stP().getString(StatsTir.CLE, null))) }
/** À chaque position du stick droit, dans 2K26 seulement. */
internal fun MainActivity.suiviStatsTir(px: Float, py: Float) { val x = StatsTir; if (jeuAnticipation().substringBefore(".") != TirAPart.JEU) { x.suivi.pause(); return }
    val tir = x.suivi.suivre(px, py, System.currentTimeMillis(), !gachetteTenue[0]) ?: return
    x.tirs.addLast(tir); while (x.tirs.size > x.GARDES) x.tirs.removeFirst(); stP().edit().putString(x.CLE, x.ecrire(x.tirs)).apply(); if (auPremierPlan && !gachetteTenue[1]) rebuildKeepScroll() }
/** Dans Jouer, NBA 2K26. */
internal fun MainActivity.carteStatsTir(): View { val x = StatsTir; val b = x.bilan(x.tirs)
    val v = arrayListOf<View>(title("📊 Mes tirs avec l'anneau"), body(if (b == null) "Tes 26 tirs du 30 décembre. Encore ${x.ASSEZ - x.tirs.size} tirs et ce seront les nouveaux" else "Tes ${b.n} derniers tirs, comparés à tes 129 tirs sans l'anneau"))
    for ((nom, dit) in x.lignes(b ?: x.DEPART)) { v.add(label(nom)); v.add(body(dit)) }
    if (x.tirs.isNotEmpty()) v.add(button("Recommencer à compter") { x.tirs.clear(); stP().edit().remove(x.CLE).apply(); rebuildKeepScroll() }); return card(*v.toTypedArray()) }
