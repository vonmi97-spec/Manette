package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 27.0 : NBA 2K26, le tir avec un anneau sur le stick droit (sa demande) : l'anneau ralentit la course du stick, l'appli rattrape.
 * Ses 26 tirs avec l'anneau contre 129 sans : le stick arrive en bas en 0,26 s au lieu de 0,12, et s'arrête à 96 % au lieu de 100, parfois à 73. L'appli attendait 95 % : 8 tirs sur 26 n'étaient pas reconnus.
 * Le palier : toute la force arrive plus tôt dans la course du stick droit, dribbles compris (l'appli ne sait pas encore si c'est un tir). Voir RECU (27.1 : les chiffres de la 27.0 partaient d'une courbe qui n'est pas la sienne).
 * Le tir est reconnu dès 72 % vers le bas (26 sur 26, aucun dribble pris pour un tir), et sa courbe donne toute la force dès 66 % au plus : tenu moins loin, il n'est pas coupé. Le moment du lâcher reste celui de son pouce.
 */
internal class TirVu(val mi: Int, val bas: Int, val haut: Int, val tenue: Int, val retour: Int, val vu: Boolean) { val l get() = listOf(mi, bas, haut, tenue, retour, if (vu) 1 else 0) }
internal class SuiviTir { private val r = ArrayList<Float>(); private val t = ArrayList<Long>(); private var en = false; private var fini = 0; private var centre = 0L
    /** À chaque position ; rend le tir quand le stick est revenu près du centre (classe pure, testée). */
    fun suivre(x: Float, y: Float, maintenant: Long, libre: Boolean, seuil: Float, plein: Float): TirVu? { val a = kotlin.math.hypot(x, y)
        if (!en) { if (a < CENTRE) { centre = maintenant; r.clear(); t.clear() }; r.add(a); t.add(maintenant); if (r.size > 400) { r.clear(); t.clear(); centre = 0L }
            if (a >= DEBUT) { if (-y > kotlin.math.abs(x) && libre && centre != 0L) { en = true; fini = 0; debut = r.size - 1 } else centre = 0L }; return null }
        r.add(a); t.add(maintenant); if (r.size > 6000) { pause(); return null }
        if (fini == 0) { if (a >= DEBUT) return null; if (maintenant - t[debut] < 300L) { pause(); if (a < CENTRE) { centre = maintenant; r.add(a); t.add(maintenant) }; return null }; fini = r.size - 1 }
        if (a >= 0.20f && maintenant - t[fini] < 400L) return null
        val h = r.subList(debut, fini); val total = t[fini] - t[debut]; var c = 0L; val haut = h.indices.sortedBy { h[it] }.first { c += t[debut + it + 1] - t[debut + it]; c * 2 >= total }.let { h[it] }
        val mi = r.indexOfFirst { it >= plein }.let { if (it < 0) 600L else t[it] - centre }; val p = r.indexOfFirst { it >= 0.9f * haut }; val k = (debut until fini).last { r[it] >= 0.93f * haut }
        var d = 0L; var bord = false; for (i in debut..fini) if (r[i] > seuil) { if (d == 0L) d = t[i] } else { if (d != 0L && t[i] - d >= 200L) bord = true; d = 0L }
        val m = TirVu(mi.toInt(), (t[p] - centre).toInt(), Math.round(haut * 100), (t[k] - t[p]).toInt(), (maintenant - t[k]).toInt(), bord); val bon = mi in 0..600 && a < 0.20f
        pause(); if (a < CENTRE) { centre = maintenant; r.add(a); t.add(maintenant) }; return if (bon) m else null }
    private var debut = 0
    fun pause() { en = false; centre = 0L; r.clear(); t.clear() }
    companion object { const val CENTRE = 0.16f; const val DEBUT = 0.60f } }
internal object TirAnneau { const val CLE = "tirAnneauCran"; const val CLE_TIRS = "tirAnneauStats"; const val DEPART = 6; const val GARDES = 50; const val ASSEZ = 5; const val RECONNU = 0.72f; const val SORTIE = 0.55f; const val LIMITE = 66
    @Volatile var cran = 0
    /** 27.1 : dix paliers de force au lieu de cinq (sa demande) ; ses anciens crans 1 à 5 sont les 2, 4, 6, 8 et 9. */
    private val PARTS = listOf(1f, 0.95f, 0.90f, 0.85f, 0.80f, 0.74f, 0.67f, 0.62f, 0.56f, 0.50f, 0.44f); const val CLE10 = "tirAnneauPalier"; private val ANCIENS = listOf(0, 2, 4, 6, 8, 9); fun depuis5(n: Int) = ANCIENS[n.coerceIn(0, 5)]
    /** Quand le jeu reçoit toute la force, en ms, rejoué sur ses 33 tirs du 30/12 avec l'anneau ; sans l'anneau : 74. */
    val RECU = listOf(134, 121, 118, 103, 92, 89, 74, 63, 58, 45, 35)
    /** En Nerveux et en Éclair une seule courbe fait tout : le palier y place aussi la force pleine, et donc le lâcher (fonction pure, testée). */
    fun coupeSeule(): Pair<Int, Int>? = if (cran == 0) null else Math.round(62 * PARTS[cran]).let { it - 13 to it }; val suivi = SuiviTir(); val tirs = ArrayDeque<TirVu>()
    val AIDES = listOf("pas d'anneau : le stick droit normal", "le plus doux", "très doux", "doux", "assez doux", "presque comme sans l'anneau", "comme sans l'anneau", "vif", "plus vif", "très vif", "le plus vif : un petit geste suffit")
    /** Course où la courbe des dribbles donne toute la force, d'après la dernière calculée. */
    @Volatile var plein = 0.84f
    fun jeu(regle: String?) = regle?.substringBefore(":") == TirAPart.JEU
    /** La même courbe, toute la force arrivant à [k] fois sa course ; toujours 11 points (fonction pure, testée). */
    fun reduire(c: List<Pair<Int, Int>>, k: Float): List<Pair<Int, Int>> { val h = c.indexOfFirst { it.second >= 98 }; if (k == 1f || h < 1) return c; val r = ArrayList<Pair<Int, Int>>()
        for (i in 0..h) r.add((if (i == 0) c[0].first else maxOf(Math.round(c[i].first * k), r.last().first + 1)) to c[i].second); if (h == c.size - 1) r.removeAt(r.size / 2)
        val d = r.last().first; val reste = c.size - r.size; for (n in 1..reste) r.add(d + (100 - d) * n / reste to 100); return r }
    /** Une courbe posée stick tenu : toute la force à 66 % au plus (fonction pure, testée). */
    fun tenue(c: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val x = c.firstOrNull { it.second >= 98 }?.first ?: return c; return if (x <= LIMITE) c else reduire(c, LIMITE / x.toFloat()) }
    fun courbe(c: List<Pair<Int, Int>>, tenu: Boolean): List<Pair<Int, Int>> = if (cran == 0) c else if (tenu) tenue(c) else placer(c)
    /** 27.2 : le palier fixe l'endroit de la force pleine, quelle que soit la vitesse des dribbles : 6 = 42 % de course dans tous les réglages (fonction pure, testée). */
    private fun placer(c: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val x = c.firstOrNull { it.second >= 98 }?.first ?: return c; return if (x < 1) c else reduire(c, Math.round(62 * PARTS[cran]) / x.toFloat()) }
    fun signature(side: Int, jeu: String?) = if (side == 1 && jeu == TirAPart.JEU && cran > 0) "|tn$cran" else ""
    /** Le tir est reconnu dès cette course, vers le bas seulement. */
    fun seuil(bas: Boolean, habituel: Float) = if (cran > 0 && bas) minOf(habituel, RECONNU) else habituel
    /** Force pleine, arrivée en bas, hauteur, tenue, son écart, retour, tirs reconnus sur 100. */
    class Bilan(val n: Int, val plein: Int, val bas: Int, val haut: Int, val tenue: Int, val ecart: Int, val retour: Int, val vus: Int)
    val SANS = Bilan(129, 74, 115, 100, 714, 159, 74, 100); val AVANT = Bilan(26, 134, 257, 96, 711, 188, 84, 69)
    fun ecrire(l: Collection<TirVu>) = l.joinToString(";") { it.l.joinToString(",") }
    fun lire(s: String?): List<TirVu> = s?.split(";")?.mapNotNull { e -> val n = e.split(",").map { it.toIntOrNull() ?: return@mapNotNull null }; if (n.size != 6) null else TirVu(n[0], n[1], n[2], n[3], n[4], n[5] == 1) } ?: emptyList()
    private fun milieu(l: List<Int>) = l.sorted()[l.size / 2]
    /** Le bilan de ces tirs, null avant 5 (fonction pure, testée). */
    fun bilan(l: Collection<TirVu>): Bilan? { if (l.size < ASSEZ) return null; val m = milieu(l.map { it.tenue })
        return Bilan(l.size, milieu(l.map { it.mi }), milieu(l.map { it.bas }), milieu(l.map { it.haut }), m, milieu(l.map { kotlin.math.abs(it.tenue - m) }), milieu(l.map { it.retour }), l.count { it.vu } * 100 / l.size) }
    private fun s(ms: Int) = String.format(java.util.Locale.FRANCE, "%.2f s", ms / 1000f)
    /** Les stats, comparées à ses tirs sans l'anneau (fonction pure, testée). */
    fun texte(a: Bilan, b: Bilan = SANS, reconnus: Boolean = true): String = listOfNotNull("Le jeu reçoit toute la force après ${s(a.plein)} (sans l'anneau : ${s(b.plein)})", "Ton stick arrive en bas en ${s(a.bas)} (${s(b.bas)})", "Il descend jusqu'à ${a.haut} % (${b.haut} %)",
        "Tu le tiens ${s(a.tenue)}, à ${s(a.ecart)} près (${s(b.tenue)}, à ${s(b.ecart)} près)", "Il revient au centre en ${s(a.retour)} (${s(b.retour)})", if (reconnus) "Tirs reconnus : ${a.vus} sur 100 (${b.vus} sur 100)" else null).joinToString("\n") }
private fun MainActivity.tnP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireTirAnneau() { val x = TirAnneau; x.cran = (if (tnP().contains(x.CLE10)) tnP().getInt(x.CLE10, x.DEPART) else if (tnP().contains(x.CLE)) x.depuis5(tnP().getInt(x.CLE, 3)) else x.DEPART).coerceIn(0, 10); x.tirs.clear(); x.tirs.addAll(x.lire(tnP().getString(x.CLE_TIRS, null))) }
/** Dernière étape de la courbe du stick droit dans 2K26. */
internal fun MainActivity.avecAnneau(pr: Int, stick: Boolean, side: Int, c: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val x = TirAnneau; if (stick && side == 0 && DegresFoot.jeuDe(tnP().getString("valeurStick_${pr}_0", null)) == "f1") return AnneauGauche.volant(c); if (!stick || side != 1) return c; val regle = tnP().getString("valeurStick_${pr}_1", null); if (!x.jeu(regle)) return c
    val tenu = regle == TirAPart.REGLE || stickAFond(pr, 1) || DeclicSeul.stick(TirAPart.JEU, 1); val r = x.courbe(c, tenu); if (regle != TirAPart.REGLE && !stickAFond(pr, 1)) r.firstOrNull { it.second >= 98 }?.let { x.plein = it.first / 100f }; return r }
/** À chaque position du stick droit, dans 2K26 seulement. */
internal fun MainActivity.suiviTirAnneau(px: Float, py: Float) { val x = TirAnneau; if (jeuAnticipation().substringBefore(".") != TirAPart.JEU) { x.suivi.pause(); return }
    val tir = x.suivi.suivre(px, py, System.currentTimeMillis(), !gachetteTenue[0], x.seuil(true, 0.95f), x.plein) ?: return
    x.tirs.addLast(tir); while (x.tirs.size > x.GARDES) x.tirs.removeFirst(); tnP().edit().putString(x.CLE_TIRS, x.ecrire(x.tirs)).apply(); if (auPremierPlan && !gachetteTenue[1]) rebuildKeepScroll() }
private fun MainActivity.choisirCranTir(n: Int) { val x = TirAnneau; if (n == x.cran) return; if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return }
    x.cran = n; x.tirs.clear(); x.suivi.pause(); tnP().edit().putInt(x.CLE10, n).remove(x.CLE_TIRS).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
    val dit = if (n == 0) "sans anneau" else "palier $n sur 10"; noterJournal("Stick droit", "tir avec l'anneau, choisi", dit, false); toast("Tir : $dit"); rebuildKeepScroll() }
/** Dans Jouer, NBA 2K26. */
internal fun MainActivity.carteTirAnneau(): View { val x = TirAnneau; val b = x.bilan(x.tirs); val n = x.tirs.size
    val v = arrayListOf<View>(title("🏀 Tir avec l'anneau"), chipRow(listOf("Sans anneau", "Avec l'anneau"), if (x.cran == 0) 0 else 1, ACCENT2) { if (it == 0) choisirCranTir(0) else if (x.cran == 0) choisirCranTir(x.DEPART) },
        label("Palier de force"), chipRow(List(5) { "${it + 1}" }, x.cran - 1, ACCENT) { choisirCranTir(it + 1) }, chipRow(List(5) { "${it + 6}" }, x.cran - 6, ACCENT) { choisirCranTir(it + 6) }, body((if (x.cran == 0) "" else "Palier ${x.cran} : ") + x.AIDES[x.cran] + (if (x.cran == 0) "" else ". Le jeu reçoit toute la force après 0,%03d s environ. Dribbles compris".format(x.RECU[x.cran]))))
    if (b != null) { v.add(label("📊 Tes $n derniers tirs")); v.add(body(x.texte(b, reconnus = !SansAide.actif))) } else { v.add(label("📊 Encore ${x.ASSEZ - n} tirs et tes nouveaux chiffres s'affichent")); v.add(body("Avant ce réglage, tes 26 tirs du 30 décembre :\n" + x.texte(x.AVANT, reconnus = !SansAide.actif))) }
    return card(*v.toTypedArray()) }
