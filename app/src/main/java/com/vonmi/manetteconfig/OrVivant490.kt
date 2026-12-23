package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 4.9 : l'or vivant. Après une partie, l'appli cherche les meilleurs départs du joueur et refait la courbe d'or. Elle est apprise sur un départ sur deux et vérifiée sur les autres :
 * elle n'est proposée que si elle bat d'au moins 10 ms celle en place. Vérifié sur les parties du 22/12/2026 : aucun faux record, alors que le seul chrono des 10 % les plus rapides en annonçait un.
 */
internal object OrVivant {
    const val MIN = 60; const val GAIN_MS = 10; private const val PAS = 4; private const val N = 66
    class Resultat(val departs: Int, val avant: Int, val apres: Int, val points: List<Pair<Int, Int>>?) { val record: Boolean get() = points != null && departs >= MIN && avant - apres >= GAIN_MS }

    /** Profils des départs francs : amplitude toutes les 4 ms à partir de 10 % de course ; 85 % atteints en moins de 250 ms (testée). */
    fun departs(p: Partie): List<FloatArray> {
        val r = ArrayList<FloatArray>(); val t = p.t; val a = p.g; var i = 1
        while (i < t.size) {
            if (!(a[i - 1] < 0.10f && a[i] >= 0.10f && t[i] - t[i - 1] <= 60L)) { i++; continue }
            val t0 = t[i] - (t[i] - t[i - 1]) * (a[i] - 0.10f) / (a[i] - a[i - 1]); val v = FloatArray(N); var k = 0; var j = i; var pt = 0f; var pa = 0.10f; var bon = false
            while (j < t.size && a[j] >= 0.10f && (j == i || t[j] - t[j - 1] < 150L) && t[j] - t0 <= N * PAS) {
                val x = t[j] - t0; while (k < N && k * PAS <= x) { v[k] = if (x > pt) pa + (a[j] - pa) * ((k * PAS - pt) / (x - pt)) else a[j]; k++ }
                if (a[j] >= 0.85f && !bon && x < 250f && j - i >= 2) bon = true
                pt = x; pa = a[j]; j++ }
            while (k < N) v[k++] = pa
            if (bon) r.add(v); i = maxOf(j, i + 1)
        }
        return r
    }
    /** Temps pour que le jeu reçoive [seuil] avec cette courbe, en ms. */
    private fun quand(v: FloatArray, y: FloatArray, seuil: Float): Int { for (k in v.indices) if (y[(v[k] * 100f).toInt().coerceIn(0, 100)] >= seuil) return k * PAS; return N * PAS }
    private fun mediane(l: List<Int>) = l.sorted().let { it[it.size / 2] }
    private fun table(p: List<Pair<Int, Int>>) = FloatArray(101) { interpoler(p, it) / 100f }

    /** Courbe apprise sur des départs : du départ moyen vers les 10 % les plus rapides, posée sur la courbe large (testée). */
    fun apprendre(d: List<FloatArray>): List<Pair<Int, Int>>? {
        val droite = FloatArray(101) { it / 100f }; val tri = d.sortedBy { quand(it, droite, 0.85f) }; val or = tri.take(maxOf(6, tri.size / 10)); if (tri.size < 12) return null
        fun med(l: List<FloatArray>, k: Int) = l.map { it[k] }.sorted().let { it[it.size / 2] }
        val x = FloatArray(N); val y = FloatArray(N); for (k in 0 until N) { x[k] = maxOf(if (k > 0) x[k - 1] else 0f, med(tri, k)); y[k] = maxOf(if (k > 0) y[k - 1] else 0f, med(or, k), x[k]) }
        var haut = 0f
        fun f(u: Float): Float { if (u <= x[0]) return u; val k = x.indexOfFirst { it >= u }; if (k <= 0) return 1f; val e = x[k] - x[k - 1]; return maxOf(u, if (e <= 1e-5f) y[k] else y[k - 1] + (y[k] - y[k - 1]) * (u - x[k - 1]) / e) }
        val s = FloatArray(101) { i -> haut = maxOf(haut, Curve.LARGE.apply(f(i / 100f).coerceIn(0f, 1f))); haut }; s[0] = 0f; s[100] = 1f
        fun g(z: Double): Double { val k = z.coerceIn(0.0, 100.0); val i = k.toInt().coerceAtMost(99); return 100.0 * (s[i] + (s[i + 1] - s[i]) * (k - i)) }
        return CurvePoints.clean(CurvePoints.adapter({ g(it) }, (0..10).map { it * 10 to if (it == 10) 100 else Math.round(g(it * 10.0)).toInt() }))
    }
    fun chercher(p: Partie, enPlace: List<Pair<Int, Int>>): Resultat {
        val d = departs(p); if (d.size < MIN) return Resultat(d.size, 0, 0, null)
        val n = apprendre(d.filterIndexed { i, _ -> i % 2 == 0 }); val b = d.filterIndexed { i, _ -> i % 2 == 1 }; fun ms(q: List<Pair<Int, Int>>) = table(q).let { y -> mediane(b.map { quand(it, y, 0.9f) }) }
        return Resultat(d.size, ms(enPlace), if (n == null) 0 else ms(n), n)
    }
    fun cle(jeu: String) = "orVivant_$jeu"
    fun valides(s: String?): List<Pair<Int, Int>>? = s?.split(",")?.mapNotNull { e -> e.split(":").takeIf { it.size == 2 }?.let { (it[0].toIntOrNull() ?: return@mapNotNull null) to (it[1].toIntOrNull() ?: return@mapNotNull null) } }?.takeIf { it.size == 11 && it.first() == 0 to 0 && it.last() == 100 to 100 && CurvePoints.clean(it) == it }

    var calculPour = ""; var resultat: Resultat? = null; var enCours = false
}

/** Points de la courbe d'or de ce jeu : le dernier record accepté, sinon celle de l'appli. */
internal fun MainActivity.pointsOr(jeu: String): List<Pair<Int, Int>> = OrVivant.valides(getSharedPreferences("etat", Context.MODE_PRIVATE).getString(OrVivant.cle(jeu), null)) ?: pointsPlaces(listOf(DepartOr.courbe(jeu)), 0)

/** Cherche un record dans la partie enregistrée, une fois par enregistrement ; l'écran Courbes se met à jour à la fin. */
internal fun MainActivity.chercherRecord(g: JeuReglage) {
    val o = OrVivant; val cle = "${g.id}|${tailleEnregistrement() / 50_000}|${pointsOr(g.id).hashCode()}"; if (o.enCours || o.calculPour == cle) return
    val p = partieEnregistree(g.id); o.calculPour = cle; o.resultat = null; if (p == null) return
    val pts = pointsOr(g.id); o.enCours = true
    Thread { val r = try { o.chercher(p, pts) } catch (_: Throwable) { null }; main.post { o.enCours = false; o.resultat = r
        if (r != null) noterJournal("Or vivant", g.nom, "${r.departs} départs francs, vérifié : ${r.avant} ms avec la courbe en place, ${r.apres} ms avec la nouvelle${if (r.record) " : record" else ""}", false); if (currentTab == ONGLET_COURBES) rebuildKeepScroll() } }.start()
}

internal fun MainActivity.carteOrVivant(g: JeuReglage): View? {
    if (g.id !in DepartOr.JEUX || DepartOr.mode(g.id) == DepartOr.ETEINT) return null
    chercherRecord(g); val r = OrVivant.resultat; val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val perso = p.contains(OrVivant.cle(g.id))
    val v = arrayListOf<View>(title("🏆 L'or vivant"), CourbeApercu(this).apply { pts = pointsOr(g.id); couleur = 0xFFFFC94D.toInt(); lisse = false })
    v.add(body(when { OrVivant.enCours -> "Je cherche tes meilleurs départs…"; r == null -> "Joue une partie de ${g.nom}, puis reviens ici : je chercherai tes nouveaux records."
        r.departs < OrVivant.MIN -> "${r.departs} départs francs sur ${OrVivant.MIN} : joue encore un peu."; !r.record -> "Pas de nouveau record sur ${r.departs} départs. Ta courbe d'or tient toujours."
        else -> "Tu t'es battu toi-même ! Avec tes nouveaux meilleurs départs, la pleine vitesse arrive en ${r.apres} ms au lieu de ${r.avant}." }))
    if (r != null && r.record) { v.add(CourbeApercu(this).apply { pts = r.points!!; couleur = CouleursSections.JEUX; lisse = false }); v.add(button("Mettre ma nouvelle courbe d'or") { choisirOr(g, r.points) }) }
    if (perso) v.add(button("Revenir à la première courbe d'or") { choisirOr(g, null) })
    return card(*v.toTypedArray())
}

private fun MainActivity.choisirOr(g: JeuReglage, pts: List<Pair<Int, Int>>?) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (jeuTousEnCours || bancActif) { toast("Patiente : un jeu est en train de se régler"); return }
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit(); if (pts == null) ed.remove(OrVivant.cle(g.id)) else ed.putString(OrVivant.cle(g.id), ptsToStr(pts)); ed.apply()
    oublierTramesPretes(); OrVivant.resultat = null
    noterJournal("Or vivant", g.nom, if (pts == null) "première courbe d'or remise" else "record accepté : ${pts.joinToString(" ") { "${it.first}→${it.second}" }}", false)
    jeuReglageAvecPack(g, packChoisi(g)); rebuildKeepScroll()
}
