package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 27.0 : NBA 2K26, le tir avec un anneau sur le stick droit (sa demande) : l'anneau ralentit la course du stick, l'appli rattrape.
 * Ses 26 tirs avec l'anneau contre 129 sans : le stick arrive en bas en 0,26 s au lieu de 0,12, et s'arrête à 96 % au lieu de 100, parfois à 73. L'appli attendait 95 % : 8 tirs sur 26 n'étaient pas reconnus.
 * Le cran : toute la force arrive plus tôt dans la course du stick droit, dribbles compris (l'appli ne sait pas encore si c'est un tir). Rejoué, toute la force reçue après 312 ms sans rattrapage, 187, 148, 105, 90 et 74 aux crans 1 à 5 ; sans anneau 105.
 * Le tir est reconnu dès 72 % vers le bas (26 sur 26, aucun dribble pris pour un tir), et sa courbe donne toute la force dès 66 % au plus : tenu moins loin, il n'est pas coupé. Le moment du lâcher reste celui de son pouce.
 */
internal class TirMesure(val mi: Int, val bas: Int, val haut: Int, val tenue: Int, val retour: Int, val vu: Boolean) { val l get() = listOf(mi, bas, haut, tenue, retour, if (vu) 1 else 0) }
internal class SuiviTir { private val r = ArrayList<Float>(); private val t = ArrayList<Long>(); private var en = false; private var fini = 0; private var centre = 0L
    /** À chaque position ; rend le tir quand le stick est revenu près du centre (classe pure, testée). */
    fun suivre(x: Float, y: Float, maintenant: Long, libre: Boolean, seuil: Float, plein: Float): TirMesure? { val a = kotlin.math.hypot(x, y)
        if (!en) { if (a < CENTRE) { centre = maintenant; r.clear(); t.clear() }; r.add(a); t.add(maintenant); if (r.size > 400) { r.clear(); t.clear(); centre = 0L }
            if (a >= DEBUT) { if (-y > kotlin.math.abs(x) && libre && centre != 0L) { en = true; fini = 0; debut = r.size - 1 } else centre = 0L }; return null }
        r.add(a); t.add(maintenant); if (r.size > 6000) { pause(); return null }
        if (fini == 0) { if (a >= DEBUT) return null; if (maintenant - t[debut] < 300L) { pause(); if (a < CENTRE) { centre = maintenant; r.add(a); t.add(maintenant) }; return null }; fini = r.size - 1 }
        if (a >= 0.20f && maintenant - t[fini] < 400L) return null
        val h = r.subList(debut, fini); val total = t[fini] - t[debut]; var c = 0L; val haut = h.indices.sortedBy { h[it] }.first { c += t[debut + it + 1] - t[debut + it]; c * 2 >= total }.let { h[it] }
        val mi = r.indexOfFirst { it >= plein }.let { if (it < 0) 600L else t[it] - centre }; val p = r.indexOfFirst { it >= 0.9f * haut }; val k = (debut until fini).last { r[it] >= 0.93f * haut }
        var d = 0L; var bord = false; for (i in debut..fini) if (r[i] > seuil) { if (d == 0L) d = t[i] } else { if (d != 0L && t[i] - d >= 200L) bord = true; d = 0L }
        val m = TirMesure(mi.toInt(), (t[p] - centre).toInt(), Math.round(haut * 100), (t[k] - t[p]).toInt(), (maintenant - t[k]).toInt(), bord); val bon = mi in 0..600 && a < 0.20f
        pause(); if (a < CENTRE) { centre = maintenant; r.add(a); t.add(maintenant) }; return if (bon) m else null }
    private var debut = 0
    fun pause() { en = false; centre = 0L; r.clear(); t.clear() }
    companion object { const val CENTRE = 0.16f; const val DEBUT = 0.60f } }
internal object TirAnneau { const val CLE = "tirAnneauCran"; const val CLE_TIRS = "tirAnneauStats"; const val DEPART = 3; const val GARDES = 50; const val ASSEZ = 5; const val RECONNU = 0.72f; const val SORTIE = 0.55f; const val LIMITE = 66
    @Volatile var cran = DEPART; private val PARTS = listOf(1f, 0.90f, 0.80f, 0.67f, 0.58f, 0.48f); val suivi = SuiviTir(); val tirs = ArrayDeque<TirMesure>()
    val AIDES = listOf("pas d'anneau : le stick droit normal", "un peu plus tôt", "plus tôt", "comme sans l'anneau", "plus vif que sans l'anneau", "le plus vif : un petit geste suffit")
    /** Course où la courbe des dribbles donne toute la force, d'après la dernière calculée. */
    @Volatile var plein = 0.84f
    fun jeu(regle: String?) = regle?.substringBefore(":") == TirAPart.JEU
    /** La même courbe, toute la force arrivant à [k] fois sa course ; toujours 11 points (fonction pure, testée). */
    fun reduire(c: List<Pair<Int, Int>>, k: Float): List<Pair<Int, Int>> { val h = c.indexOfFirst { it.second >= 98 }; if (k >= 1f || h < 1) return c; val r = ArrayList<Pair<Int, Int>>()
        for (i in 0..h) r.add((if (i == 0) c[0].first else maxOf(Math.round(c[i].first * k), r.last().first + 1)) to c[i].second); if (h == c.size - 1) r.removeAt(r.size / 2)
        val d = r.last().first; val reste = c.size - r.size; for (n in 1..reste) r.add(d + (100 - d) * n / reste to 100); return r }
    /** Une courbe posée stick tenu : toute la force à 66 % au plus (fonction pure, testée). */
    fun tenue(c: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val x = c.firstOrNull { it.second >= 98 }?.first ?: return c; return if (x <= LIMITE) c else reduire(c, LIMITE / x.toFloat()) }
    fun courbe(c: List<Pair<Int, Int>>, tenu: Boolean): List<Pair<Int, Int>> = if (cran == 0) c else if (tenu) tenue(c) else reduire(c, PARTS[cran])
    fun signature(side: Int, jeu: String?) = if (side == 1 && jeu == TirAPart.JEU && cran > 0) "|tn$cran" else ""
    /** Le tir est reconnu dès cette course, vers le bas seulement. */
    fun seuil(bas: Boolean, habituel: Float) = if (cran > 0 && bas) minOf(habituel, RECONNU) else habituel
    /** Force pleine, arrivée en bas, hauteur, tenue, son écart, retour, tirs reconnus sur 100. */
    class Bilan(val n: Int, val plein: Int, val bas: Int, val haut: Int, val tenue: Int, val ecart: Int, val retour: Int, val vus: Int)
    val SANS = Bilan(129, 105, 115, 100, 714, 159, 74, 100); val AVANT = Bilan(26, 312, 257, 96, 711, 188, 84, 69)
    fun ecrire(l: Collection<TirMesure>) = l.joinToString(";") { it.l.joinToString(",") }
    fun lire(s: String?): List<TirMesure> = s?.split(";")?.mapNotNull { e -> val n = e.split(",").map { it.toIntOrNull() ?: return@mapNotNull null }; if (n.size != 6) null else TirMesure(n[0], n[1], n[2], n[3], n[4], n[5] == 1) } ?: emptyList()
    private fun milieu(l: List<Int>) = l.sorted()[l.size / 2]
    /** Le bilan de ces tirs, null avant 5 (fonction pure, testée). */
    fun bilan(l: Collection<TirMesure>): Bilan? { if (l.size < ASSEZ) return null; val m = milieu(l.map { it.tenue })
        return Bilan(l.size, milieu(l.map { it.mi }), milieu(l.map { it.bas }), milieu(l.map { it.haut }), m, milieu(l.map { kotlin.math.abs(it.tenue - m) }), milieu(l.map { it.retour }), l.count { it.vu } * 100 / l.size) }
    private fun s(ms: Int) = String.format(java.util.Locale.FRANCE, "%.2f s", ms / 1000f)
    /** Les stats, comparées à ses tirs sans l'anneau (fonction pure, testée). */
    fun texte(a: Bilan, b: Bilan = SANS): String = listOf("Le jeu reçoit toute la force après ${s(a.plein)} (sans l'anneau : ${s(b.plein)})", "Ton stick arrive en bas en ${s(a.bas)} (${s(b.bas)})", "Il descend jusqu'à ${a.haut} % (${b.haut} %)",
        "Tu le tiens ${s(a.tenue)}, à ${s(a.ecart)} près (${s(b.tenue)}, à ${s(b.ecart)} près)", "Il revient au centre en ${s(a.retour)} (${s(b.retour)})", "Tirs reconnus : ${a.vus} sur 100 (${b.vus} sur 100)").joinToString("\n") }
private fun MainActivity.tnP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireTirAnneau() { val x = TirAnneau; x.cran = tnP().getInt(x.CLE, x.DEPART).coerceIn(0, 5); x.tirs.clear(); x.tirs.addAll(x.lire(tnP().getString(x.CLE_TIRS, null))) }
/** Dernière étape de la courbe du stick droit dans 2K26. */
internal fun MainActivity.avecAnneau(pr: Int, stick: Boolean, side: Int, c: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val x = TirAnneau; if (!stick || side != 1) return c; val regle = tnP().getString("valeurStick_${pr}_1", null); if (!x.jeu(regle)) return c
    val tenu = regle == TirAPart.REGLE || stickAFond(pr, 1) || DeclicSeul.stick(TirAPart.JEU, 1); val r = x.courbe(c, tenu); if (regle != TirAPart.REGLE && !stickAFond(pr, 1)) r.firstOrNull { it.second >= 98 }?.let { x.plein = it.first / 100f }; return r }
/** À chaque position du stick droit, dans 2K26 seulement. */
internal fun MainActivity.suiviTirAnneau(px: Float, py: Float) { val x = TirAnneau; if (jeuAnticipation().substringBefore(".") != TirAPart.JEU) { x.suivi.pause(); return }
    val tir = x.suivi.suivre(px, py, System.currentTimeMillis(), !gachetteTenue[0], x.seuil(true, 0.95f), x.plein) ?: return
    x.tirs.addLast(tir); while (x.tirs.size > x.GARDES) x.tirs.removeFirst(); tnP().edit().putString(x.CLE_TIRS, x.ecrire(x.tirs)).apply(); if (auPremierPlan && !gachetteTenue[1]) rebuildKeepScroll() }
private fun MainActivity.choisirCranTir(n: Int) { val x = TirAnneau; if (n == x.cran) return; if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return }
    x.cran = n; x.tirs.clear(); x.suivi.pause(); tnP().edit().putInt(x.CLE, n).remove(x.CLE_TIRS).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
    val dit = if (n == 0) "sans anneau" else "cran $n sur 5"; noterJournal("Stick droit", "tir avec l'anneau, choisi", dit, false); toast("Tir : $dit"); rebuildKeepScroll() }
/** Dans Jouer, NBA 2K26. */
internal fun MainActivity.carteTirAnneau(): View { val x = TirAnneau; val b = x.bilan(x.tirs); val n = x.tirs.size
    val v = arrayListOf<View>(title("🏀 Tir avec l'anneau"), chipRow(listOf("Sans anneau", "1", "2", "3", "4", "5"), x.cran, ACCENT2) { choisirCranTir(it) }, body((if (x.cran == 0) "" else "Cran ${x.cran} : ") + x.AIDES[x.cran] + (if (x.cran == 0) "" else ". Stick droit, dribbles compris")))
    if (b != null) { v.add(label("📊 Tes $n derniers tirs")); v.add(body(x.texte(b))) } else { v.add(label("📊 Encore ${x.ASSEZ - n} tirs et tes nouveaux chiffres s'affichent")); v.add(body("Avant ce réglage, tes 26 tirs du 30 décembre :\n" + x.texte(x.AVANT))) }
    return card(*v.toTypedArray()) }
