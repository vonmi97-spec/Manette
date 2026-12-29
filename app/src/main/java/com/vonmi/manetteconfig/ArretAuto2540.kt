package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 25.4 : « un déclic d'arrêt net qui se gère tout seul ». Stick gauche tenu à fond, la force doit tomber le plus tôt possible au lâcher, sans couper quand le pouce mollit. Ce point dépend de lui et du jeu : l'appli le trouve.
 * Elle compte, tenue après tenue, jusqu'où le pouce redescend avant de repartir à fond, sans rien écrire. Sous 45 % il change de sens, ce n'est pas un relâchement. Plus de 10 tenues sur 100 coupées en trop : un cran plus prudent ; moins de 7 au cran suivant : un cran plus net.
 * Rejoué : au cran 4, 9,7 tenues sur 100 dans FC 24, 7,5 dans 2K26, 6,4 dans Horizon ; arrêt en 88, 78 et 80 ms, contre 150 environ avec le déclic seul. Juger sur 40 tenues faisait changer de cran sans arrêt : le compte est gardé, l'ancien compte pour moitié après 240.
 */
internal class MesureArret { private var debut = 0L; private var bord = 0L; private var bas = 1f; private var creux = 1f
    /** Au lâcher d'une tenue d'au moins 0,3 s : le point le plus bas d'où le pouce est reparti à fond, 1 s'il n'a pas molli ; sinon null (classe pure, testée). */
    fun suivre(r: Float, t: Long): Float? { if (debut == 0L) { if (r >= 0.95f) { debut = t; bord = t; bas = 1f; creux = 1f }; return null }
        if (r >= 0.85f) { if (t - debut >= 300L && bas < creux) creux = bas; bas = 1f; bord = t; return null }
        if (r < bas) bas = r; if (r >= 0.10f) return null
        val c = creux.takeIf { bord - debut >= 300L }; debut = 0L; return c }
    fun vider() { debut = 0L } }
internal object ArretAuto { const val DEPART = 3; const val LOT = 60; const val MEMOIRE = 240; private val POINTS = listOf(0, 50, 56, 62, 69); val mesure = MesureArret(); private var jeuEnCours: String? = null
    class Compte(var cran: Int = DEPART, var n: Int = 0, val coupes: IntArray = IntArray(5), var depuis: Int = 0)
    val comptes = java.util.concurrent.ConcurrentHashMap<String, Compte>()
    fun cle(jeu: String) = "arretAuto_$jeu"
    /** Le cran de l'arrêt du stick gauche ; le déclic du lâcher sur 1 l'éteint. */
    fun cran(jeu: String?): Int = if (jeu == null || DeclicLacher.de(jeu) == 0) 0 else comptes[jeu]?.cran ?: DEPART
    /** Compte une tenue ; vrai si le cran change (fonction pure, testée). */
    fun noter(c: Compte, creux: Float): Boolean { c.n++; c.depuis++; if (creux >= 0.45f) for (i in 1..4) if (creux * 100 < POINTS[i]) c.coupes[i]++
        if (c.depuis < LOT) return false; c.depuis = 0; val avant = c.cran
        if (c.coupes[c.cran] * 100 > 10 * c.n && c.cran > 1) c.cran-- else if (c.cran < 4 && c.coupes[c.cran + 1] * 100 < 7 * c.n) c.cran++
        if (c.n >= MEMOIRE) { c.n /= 2; for (i in 1..4) c.coupes[i] /= 2 }; return c.cran != avant }
    fun ecrire(c: Compte) = "${c.cran},${c.n},${c.depuis}," + (1..4).joinToString(",") { "${c.coupes[it]}" }
    fun lire(s: String?): Compte? { val l = s?.split(",")?.map { it.toIntOrNull() ?: return null } ?: return null; if (l.size != 7 || l[0] !in 1..4 || l.any { it < 0 }) return null; return Compte(l[0], l[1], intArrayOf(0, l[3], l[4], l[5], l[6]), l[2]) }
    fun changerDeJeu(jeu: String?): Boolean { if (jeu == jeuEnCours) return false; jeuEnCours = jeu; mesure.vider(); return true } }
private fun MainActivity.aaP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireArretAuto() { val x = ArretAuto; x.comptes.clear(); for (g in JEUX_REGLAGE) x.lire(aaP().getString(x.cle(g.id), null))?.let { x.comptes[g.id] = it } }
/** À chaque position du stick gauche : seulement compter. */
internal fun MainActivity.suiviArretAuto(px: Float, py: Float) { val x = ArretAuto; val jeu = jeuADegres(); if (x.changerDeJeu(jeu)) return; if (jeu == null || jeu == "f1" || !DemiCourse.agit(jeu, 2) || x.cran(jeu) == 0) return
    val c = x.mesure.suivre(kotlin.math.hypot(px, py), System.currentTimeMillis()) ?: return; val k = x.comptes.getOrPut(jeu) { ArretAuto.Compte() }; val avant = k.cran; val change = x.noter(k, c)
    if (k.depuis % 10 == 0) aaP().edit().putString(x.cle(jeu), x.ecrire(k)).apply()
    if (change) { noterJournal("Stick gauche", "arrêt net, réglé seul", "cran ${avant + 1} → ${k.cran + 1} sur 5", false); poserArretAuto(0) } }
/** Le nouveau cran s'écrit quand tout est lâché. */
private fun MainActivity.poserArretAuto(essai: Int) { if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours || stickAmplitude.any { it >= 0.1f }) { if (essai < 900) main.postDelayed({ poserArretAuto(essai + 1) }, 200L); return }
    oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L) }
internal fun MainActivity.oublierArretAuto(jeu: String, cran: Int?) { val x = ArretAuto; if (cran == null || cran == 0) { x.comptes.remove(jeu); aaP().edit().remove(x.cle(jeu)).apply() } else { val c = ArretAuto.Compte(cran); x.comptes[jeu] = c; aaP().edit().putString(x.cle(jeu), x.ecrire(c)).apply() } }
internal fun MainActivity.ligneArretAuto(jeu: String): View { val x = ArretAuto; val n = x.cran(jeu); val c = x.comptes[jeu]
    return ligne("🛑", if (n == 0) "Arrêt net : au milieu" else "Arrêt net : se règle tout seul, cran ${n + 1} sur 5", if (n == 0) "Le déclic du lâcher est sur 1" else "Stick gauche. " + (if (c == null || c.n < x.LOT) "Il apprend : ${c?.n ?: 0} courses sur ${x.LOT}" else "Réglé sur tes ${c.n} dernières courses")) {
        dialogue().setTitle("🛑 Arrêt net tout seul").setMessage("L'appli compte jusqu'où ton pouce mollit quand tu tiens le stick à fond. S'il mollit souvent, l'arrêt devient plus prudent. S'il tient bien, l'arrêt devient plus net. Tu n'as rien à régler.").setPositiveButton("OK", null).setNeutralButton("Tout réapprendre") { _, _ -> oublierArretAuto(jeu, null); poserArretAuto(0); toast("Il recommence à apprendre"); rebuildKeepScroll() }.show() } }
