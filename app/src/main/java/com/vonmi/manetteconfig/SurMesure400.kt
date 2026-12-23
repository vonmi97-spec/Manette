package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 4.0 : courbes sur mesure. Pendant la partie, l'appli note où le pouce (ou le doigt) se pose quand il dose, jeu par jeu et commande par commande.
 * Après environ une minute de dosage, elle propose une courbe plus calme à cet endroit ; le joueur accepte ou non. Jamais pendant une partie, jamais sans accord.
 * Testé hors de l'appli le 22/12/2026 (stick gauche de FC 24 et NBA 2K26, une moitié pour apprendre, l'autre pour vérifier) : 10 à 23 % de tremblement en moins, départ inchangé.
 * Les courbes de tir, de geste, d'arrêt et de départ vif ne sont pas concernées : on ne les dose pas.
 */
internal class CibleMesure(val cle: String, val nom: String, val element: Int, val gachette: Int?, val gachetteTenue: Boolean, val courbe: Curve, val fixe: Float) {
    val jeu: String get() = cle.substringBefore(":")
}

internal object SurMesure {
    const val CASES = 10
    const val MIN_MESURES = 150
    const val GAIN_MIN = 8
    const val FENETRE_MS = 200L
    private const val MAX_MESURES = 3000

    /** Ce qui se dose dans un jeu, avec la courbe en place (fonction pure, testée). element : 0 stick gauche, 1 stick droit, 2 L2, 3 R2. */
    fun cibles(jeu: String, pluie: Boolean = EtatF1.pluie): List<CibleMesure> {
        val l = ArrayList<CibleMesure>()
        // Le départ (20 % de sortie à 15 % de course) ne bouge pas
        if (DoubleLarge.large(jeu)) l.add(CibleMesure(DoubleLarge.base(jeu), "Stick gauche : marche et vitesse", 0, null, false, Curve.LARGE, 0.20f))
        if (jeu == "f1") {
            if (VolantF1.actif) l.add(CibleMesure("f1:" + (if (pluie) VolantF1.REGLAGE_PLUIE else VolantF1.REGLAGE), "Volant", 0, null, false, if (pluie) Curve.VOLANT_PLUIE else Curve.VOLANT, 0.05f))
            if (PedalesF1.actif) {
                l.add(CibleMesure("f1:" + PedalesF1.reglage(0, pluie), "Frein (L2)", 2, null, false, if (pluie) Curve.FREIN_PLUIE else Curve.FREIN_LARGE, 0.05f))
                l.add(CibleMesure("f1:" + PedalesF1.reglage(1, pluie), "Accélérateur (R2)", 3, null, false, if (pluie) Curve.ACCEL_PLUIE else Curve.ACCEL_LARGE, 0.05f))
            }
        }
        if (TripleCamera.actif(jeu)) {
            val g = TripleCamera.VISEE[jeu]
            if (jeu in TripleCamera.EXPLORATION) l.add(CibleMesure(TripleCamera.exploration(jeu), "Stick droit : regarder autour", 1, g ?: 0, false, Curve.CAMERA_LARGE, 0.05f))
            if (g != null) l.add(CibleMesure(TripleCamera.visee(jeu), "Stick droit : viser avec ${if (g == 0) "L2" else "R2"}", 1, g, true, Curve.VISEE_LARGE, 0.05f))
        }
        return l
    }

    /** Pente de la courbe, par pas de 1 % de course. */
    private fun pentes(c: Curve): FloatArray = FloatArray(100) { c.apply((it + 1) / 100f) - c.apply(it / 100f) }

    private fun poids(h: IntArray): FloatArray {
        val m = (h.maxOrNull() ?: 0).coerceAtLeast(1)
        return FloatArray(100) { i ->
            val x = ((i + 0.5f) / 10f - 0.5f).coerceIn(0f, (CASES - 1).toFloat()); val k = x.toInt().coerceAtMost(CASES - 2); val f = x - k
            (h[k] * (1f - f) + h[k + 1] * f) / m
        }
    }

    /** Pentes sur mesure : plus douces là où le pouce se pose (0,6 fois au moins), un peu plus fortes ailleurs ; rien ne change sous [fixe] (fonction pure). */
    private fun nouvellesPentes(h: IntArray, c: Curve, fixe: Float): FloatArray {
        val d = pentes(c); val w = poids(h); val debut = Math.round(fixe * 100f)
        val n = FloatArray(100) { if (it < debut) d[it] else d[it] * (1.25f - 0.65f * w[it]).coerceIn(0.6f, 1.5f) }
        var avant = 0f; var apres = 0f
        for (i in debut until 100) { avant += d[i]; apres += n[i] }
        if (apres > 0f) for (i in debut until 100) n[i] = n[i] * avant / apres
        return n
    }

    /** Les 11 points de la courbe sur mesure (fonction pure, testée). */
    fun courbe(h: IntArray, c: Curve, fixe: Float): List<Pair<Int, Int>> {
        val n = nouvellesPentes(h, c, fixe); val y = FloatArray(101); for (i in 0 until 100) y[i + 1] = y[i] + n[i]
        fun f(x: Double): Double { val k = x.coerceIn(0.0, 100.0); val i = k.toInt().coerceAtMost(99); return ((y[i] + (y[i + 1] - y[i]) * (k - i)) * 100.0).coerceIn(0.0, 100.0) }
        val base = (0..10).map { it * 10 to if (it == 10) 100 else Math.round(f(it * 10.0)).toInt() }
        return CurvePoints.adapter({ f(it) }, base)
    }

    /** Tremblement en moins, en %, là où le pouce se pose vraiment (fonction pure, testée). */
    fun gain(h: IntArray, c: Curve, fixe: Float): Int {
        val d = pentes(c); val n = nouvellesPentes(h, c, fixe); val w = poids(h)
        var a = 0f; var b = 0f
        for (i in 0 until 100) { a += w[i] * d[i]; b += w[i] * n[i] }
        return if (a <= 0f) 0 else Math.round(100f * (1f - b / a))
    }

    fun pret(h: IntArray, c: Curve, fixe: Float): Boolean = h.sum() >= MIN_MESURES && gain(h, c, fixe) >= GAIN_MIN

    /** Où le pouce se pose le plus, en % de course. */
    fun position(h: IntArray): Int = if (h.sum() == 0) 0 else { var s = 0; val m = h.sum() / 2; var r = 0; for (i in h.indices) { s += h[i]; if (s > m) { r = i * 10 + 5; break } }; r }

    // ----- Mesure pendant la partie -----
    private class Fenetre { var debut = 0L; var min = 1f; var max = 0f; var somme = 0f; var n = 0 }
    private val fenetres = Array(4) { Fenetre() }
    val comptes = HashMap<String, IntArray>()
    var aSauver = 0
    var cache: List<CibleMesure> = emptyList(); var cacheA = 0L

    /** Une position reçue : rend la position tenue quand 0,2 s viennent de passer sans grand mouvement, sinon null (testée). */
    fun noter(element: Int, v: Float, t: Long): Float? {
        val f = fenetres[element]
        if (f.debut == 0L || t - f.debut > 2 * FENETRE_MS) { f.debut = t; f.min = v; f.max = v; f.somme = v; f.n = 1; return null }
        if (t - f.debut < FENETRE_MS) { f.min = minOf(f.min, v); f.max = maxOf(f.max, v); f.somme += v; f.n++; return null }
        val moyenne = f.somme / f.n; val tenue = f.n >= 5 && f.max - f.min < 0.12f && moyenne in 0.10f..0.90f
        f.debut = t; f.min = v; f.max = v; f.somme = v; f.n = 1
        return if (tenue) moyenne else null
    }
    fun oublierFenetres() { for (f in fenetres) f.debut = 0L }

    fun ajouter(h: IntArray, position: Float) {
        h[(position * CASES).toInt().coerceIn(0, CASES - 1)]++
        if (h.sum() > MAX_MESURES) for (i in h.indices) h[i] /= 2   // les parties récentes comptent plus
    }

    fun cleMesure(cle: String) = "mesurePouce_$cle"
    fun cleCourbe(cle: String) = "surMesure_$cle"
}

internal fun MainActivity.mesuresDe(cle: String): IntArray = SurMesure.comptes.getOrPut(cle) {
    (getSharedPreferences("etat", Context.MODE_PRIVATE).getString(SurMesure.cleMesure(cle), "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.takeIf { it.size == SurMesure.CASES }?.toIntArray() ?: IntArray(SurMesure.CASES)
}

internal fun MainActivity.sauverMesures() {
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    for ((k, h) in SurMesure.comptes) ed.putString(SurMesure.cleMesure(k), h.joinToString(","))
    ed.apply(); SurMesure.aSauver = 0
}

/** À chaque position des sticks : note où le pouce et les doigts se posent dans le jeu actif. */
internal fun MainActivity.suiviSurMesure(gauche: Float, droit: Float) {
    val t = System.currentTimeMillis()
    if (t - SurMesure.cacheA > 2000L) { SurMesure.cacheA = t; SurMesure.cache = SurMesure.cibles(jeuAnticipation().substringBefore(".")) }
    if (SurMesure.cache.isEmpty() || jeuTousEnCours || bancActif) { SurMesure.oublierFenetres(); return }
    for (e in 0..3) {
        val v = when (e) { 0 -> gauche; 1 -> droit; else -> gachetteVal[e - 2] }
        val p = SurMesure.noter(e, v, t) ?: continue
        if (e == 0 && stickAFond[0] || e == 1 && stickAFond[1]) continue   // l'arrêt net ou la caméra nette est en place : ce n'est pas du dosage
        if (e >= 2 && echellesGachettes[e - 2].courte) continue
        val c = SurMesure.cache.firstOrNull { it.element == e && (it.gachette == null || gachetteTenue[it.gachette] == it.gachetteTenue) } ?: continue
        SurMesure.ajouter(mesuresDe(c.cle), p)
        if (++SurMesure.aSauver >= 25) sauverMesures()
    }
}

/** Points acceptés par le joueur pour un réglage, ou null. */
internal fun MainActivity.pointsAcceptes(jeuId: String?, reglageId: String?): List<Pair<Int, Int>>? {
    if (jeuId == null || reglageId == null) return null
    val s = getSharedPreferences("etat", Context.MODE_PRIVATE).getString(SurMesure.cleCourbe("$jeuId:$reglageId"), null) ?: return null
    return strToPts(s)?.let { CurvePoints.clean(it) }
}
/** Points à envoyer à la place de ceux de l'appli : courbe acceptée, puis plus vive ou plus douce (4.1) ; null si rien n'a été choisi. */
internal fun MainActivity.pointsSurMesure(jeuId: String?, reglageId: String?): List<Pair<Int, Int>>? {
    if (jeuId != null && reglageId == "tq_large" && DepartOr.mode(jeuId) == DepartOr.TOUJOURS) return pointsOr(jeuId)   // 4.8
    if (jeuId in DepartOr.JEUX && reglageId == "tq_or") return pointsOr(jeuId!!)   // 4.9
    val base = pointsAcceptes(jeuId, reglageId)
    if (jeuId == null || reglageId == null) return null
    val c = BoutonsRapides.toutes(jeuId).firstOrNull { it.cle == "$jeuId:$reglageId" } ?: return base
    val n = niveauVif(jeuId, c.element); if (n == 0) return base
    return BoutonsRapides.vivacite(base ?: pointsPlaces(listOf(c.courbe), 0), n)
}
/** Ajout à la signature d'un réglage : une courbe sur mesure, plus vive ou plus douce n'est pas la même écriture. */
internal fun MainActivity.suffixeSurMesure(jeuId: String?, reglageId: String?): String = pointsSurMesure(jeuId, reglageId)?.let { "|sm${it.hashCode()}" } ?: ""

internal fun MainActivity.choisirSurMesure(c: CibleMesure, points: List<Pair<Int, Int>>?) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val g = JEUX_REGLAGE.firstOrNull { it.id == c.jeu } ?: return
    val actif = jeuReglageActif(g, 0)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); return }
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    if (points == null) ed.remove(SurMesure.cleCourbe(c.cle)) else ed.putString(SurMesure.cleCourbe(c.cle), ptsToStr(points))
    if (points == null) ed.remove("reveAvant_${c.cle}")   // 5.3
    ed.apply(); oublierReves(c.cle)
    oublierTramesPretes()
    noterJournal("Courbes", "sur mesure", "${g.nom}, ${c.nom} : ${if (points == null) "courbe de l'appli remise" else "courbe sur mesure acceptée ${points.joinToString(" ") { "${it.first}→${it.second}" }}"}", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    toast(if (points == null) "Courbe de l'appli remise" else "Courbe sur mesure mise en place")
    rebuildKeepScroll()
}

/** Carte d'une commande qui se dose : courbe en place, mesure, proposition. */
internal fun MainActivity.carteSurMesure(c: CibleMesure): View {
    val h = mesuresDe(c.cle); val n = h.sum(); val enPlace = pointsAcceptes(c.jeu, c.cle.substringAfter(":"))
    val defaut = pointsPlaces(listOf(c.courbe), 0)
    val v = ArrayList<View>()
    v.add(title(c.nom + if (enPlace != null) " — sur mesure" else ""))
    v.add(CourbeApercu(this).apply { pts = enPlace ?: defaut; couleur = if (enPlace != null) CouleursSections.JEUX else ACCENT; lisse = false })
    if (enPlace != null && courbeRevee(c.cle)) v.add(body("Courbe rêvée, faite à partir de tes parties."))   // 5.3
    else if (n < SurMesure.MIN_MESURES) {
        v.add(body("Mesure de ton pouce : $n sur ${SurMesure.MIN_MESURES}. Joue normalement, l'appli te proposera une courbe quand elle en saura assez."))
    } else {
        val nouvelle = SurMesure.courbe(h, c.courbe, c.fixe); val gain = SurMesure.gain(h, c.courbe, c.fixe)
        v.add(body("Tu doses surtout vers ${SurMesure.position(h)} % de course ($n mesures)."))
        if (gain < SurMesure.GAIN_MIN) v.add(body("La courbe de l'appli te convient déjà : une courbe sur mesure ne changerait presque rien ($gain %)."))
        else if (enPlace != nouvelle) {
            v.add(label("Proposition : environ $gain % de tremblement en moins à cet endroit"))
            v.add(CourbeApercu(this).apply { pts = nouvelle; couleur = CouleursSections.JEUX; lisse = false })
            v.add(button(if (enPlace == null) "Mettre cette courbe" else "Mettre à jour ma courbe") { choisirSurMesure(c, nouvelle) })
        } else v.add(body("Ta courbe est à jour."))
    }
    if (enPlace != null) v.add(button("Remettre la courbe de l'appli") { choisirSurMesure(c, null) })
    if (n > 0) v.add(texte("Recommencer la mesure", 12.5f, MUTED).apply {
        setPadding(0, dp(10), 0, dp(6)); setOnClickListener { SurMesure.comptes[c.cle] = IntArray(SurMesure.CASES); sauverMesures(); rebuildKeepScroll() } })
    return card(*v.toTypedArray())
}
