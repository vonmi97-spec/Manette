package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 25.1 : le déclic remplace les changements automatiques (sa demande). Jeux d'aventure, en demi-course : une seule courbe par stick et par gâchette, la même quoi qu'il fasse. Rien n'est écrit en jouant, donc rien n'arrive en retard.
 * Stick droit : une courbe à étages, fine au début comme la visée, puis le déclic. Stick gauche et gâchettes : le déclic. Rejoué dans Horizon :
 * 39 visées sur 100 commençaient avant que la courbe de visée soit arrivée ; caméra à 80 % en 97 ms au lieu de 75 ; grands gestes de visée 50 au lieu de 33 ; tremblement du début 1,8, comme la visée.
 * L'élan : creux du stick gauche tenu à fond, 1,1 par minute au lieu de 5 avec la courbe d'arrêt net. L'arc tenu : R2 tenue en visant, 40 creux au lieu de 433. En échange, l'arrêt vient un peu plus tard quand on lâche.
 * 25.2 : 2K26 et FC 24 aussi (« trouve une solution »). 2K26, stick droit : les deux temps du dribble, avec le déclic posé exactement là où son tir se lâche. Une seule courbe pour dribbler et tirer, et le moment du lâcher ne bouge pas :
 * sur ses 229 tirs, lâcher vu 32 ms après le départ du pouce, 30 avec la courbe du tir ; coupés en tenant, 3 des deux côtés. Dribbles : 99 sur 100 vont à fond, en 99 ms au lieu de 60 en demi-course. Le déclic suit la vitesse du tir choisie.
 * 25.3 : l'arrêt net revient (« il faut le remettre »), stick gauche. Aucune courbe fixe ne part vite et s'arrête net : déclic à 30 %, FC 24, départ 110 ms et arrêt 150 ; à 65 %, départ 224 et arrêt 103.
 * C'est donc le seul changement gardé, avec l'élan des virages qui l'accompagne : il s'écrit pendant que le stick est tenu à fond, bien avant le lâcher, jamais pendant un geste. Arrêt rejoué : FC 24 86 ms, 2K26 77, Horizon 84.
 * FC 24 et les sticks gauches : le déclic. Pas Kingdom Come 2, dont le stick droit choisit l'attaque. Les touches qui changent avec L2 et R2 ne sont pas concernées.
 */
internal object DeclicSeul { const val CLE = "declicSeul"; @Volatile var actif = true; val JEUX = TripleCamera.EXPLORATION + listOf("fc24", "nba2k26", "kcd2")
    /** Force à la fin de l'étage fin, d'après la vitesse de visée affichée, de 1 à 10. */
    val FINESSES = listOf(40, 34, 29, 25, 21, 18, 15, 12, 9, 7)
    private fun libre(jeu: String?) = actif && jeu != null && jeu in JEUX && (Declic.de(jeu) > 0)
    /** Un stick : 0 gauche, 1 droit (fonction pure, testée). */
    fun stick(jeu: String?, side: Int) = libre(jeu) && (DemiCourse.agit(jeu, side + 2) || SansAide.actif)   // 27.4 : en Dosage aussi
    fun gachette(jeu: String?, side: Int, longue: Boolean) = libre(jeu) && longue && DemiCourse.agit(jeu, side)
    /** La courbe à étages : fine jusqu'aux trois quarts du chemin, puis toute la force d'un coup ; [part] : la vitesse de caméra (fonction pure, testée). */
    fun etages(finesse: Int, part: Float, largeur: Float = 1f, dur: Float = 1f): List<Pair<Int, Int>> { val lo = Math.round(FINESSES[finesse.coerceIn(1, 10) - 1] * dur).coerceAtLeast(4); val b = Math.round(60 * part).coerceIn(24, 88); val a = Math.round(b * (1f - 0.25f * largeur))
        val r = arrayListOf(0 to 0); for ((x, y) in listOf(minOf(8, a / 3) to 1, Math.round(a * 0.55f) to maxOf(2, Math.round(lo * 0.4f)), a to lo, (a + b) / 2 to (lo + 100) / 2, b to 100)) r.add(maxOf(x, r.last().first + 1) to y)
        val d = r.last().first; for (k in 1..5) r.add(d + (100 - d) * k / 5 to 100); return r }
    /** Dribbles et tir de 2K26 : un palier à 30 %, puis toute la force ; la force passe la moitié au même endroit que la courbe du tir [coupe] (fonction pure, testée). */
    fun dribbleEtTir(coupe: Pair<Int, Int>, deuxTemps: Boolean, dur: Float = 1f): List<Pair<Int, Int>> {
        fun p(y: Int): Int = Math.round(y * dur).coerceAtLeast(1)
        val b = coupe.second.coerceIn(24, 92); val m = ((coupe.first + coupe.second) / 2).coerceIn(16, b - 4); if (!deuxTemps) LacherLourd.coupe(coupe.first, coupe.second)?.let { return it }
        val r = arrayListOf(0 to 0); for ((x, y) in listOf(Math.round(m * 0.14f) to p(8), Math.round(m * 0.29f) to p(20), Math.round(m * 0.63f) to p(26), m - 3 to p(30), m to 51, (m + b) / 2 to 79, b to 100)) r.add(maxOf(x, r.last().first + 1) to y)
        val d = r.last().first; val k = 11 - r.size; for (i in 1..k) r.add(d + (100 - d) * i / k to 100); return r }
    /** Où se lâche son tir : la vitesse du tir choisie, sinon le lâcher très lourd. */
    private fun coupeTir() = VitesseTir.coupe(VitesseTir.niveau ?: 2)
    private fun finesse(jeu: String) = if (jeu in TripleCamera.VISEE) (ViseeSeule.cran(jeu).coerceAtLeast(0) + 1 + ViseeLente.de(jeu)).coerceIn(1, 10) else 6
    /** 30.6 : avec la souris, le début en ligne droite. */
    fun courbeStick(jeu: String, side: Int): List<Pair<Int, Int>> { val c = courbeBase(jeu, side); return if (SourisStick.agit(jeu, side) && !(side == 0 && ViseeFoot.agit(jeu))) SourisStick.redresser(c) else c }
    private fun courbeBase(jeu: String, side: Int): List<Pair<Int, Int>> { val n = Vitesses.de(jeu, if (side == 0) 0 else 3)
        return if (side == 0 && ViseeFoot.agit(jeu)) ViseeFoot.courbe(if (SourisStick.viseeFoot) ViseeFoot.fondSouris(AnneauGauche.niveau) else ViseeFoot.fond(AnneauGauche.niveau), ViseeFoot.force, SourisStick.viseeFoot) else if (side == 1 && jeu == TirAPart.JEU) dribbleEtTir(DeclicsEnsemble.resserrer(TirAnneau.coupeSeule() ?: coupeTir(), DeclicsEnsemble.largeur(jeu)), DribbleDeux.actif, GyroDur.etage(jeu)) else if (side == 1 && jeu == "fc24") etages(6, 0.6f * Vitesses.part(n) / Vitesses.part(0), DeclicsEnsemble.largeur(jeu), GyroDur.etage(jeu)) else if (side == 1 && ViseeAPart.pose(jeu)) ViseeSouple.courbe(3, finesse(jeu), Vitesses.part(n) / Vitesses.part(2), GyroDur.etage(jeu)) else if (side == 1 && ViseeSouple.niveau > 0 && jeu in ViseeSouple.JEUX) ViseeSouple.courbe(ViseeSouple.niveau, finesse(jeu), Vitesses.part(n) / Vitesses.part(2), GyroDur.etage(jeu)) else if (side == 1) etages(finesse(jeu), Vitesses.part(n) / Vitesses.part(2), DeclicsEnsemble.largeur(jeu), GyroDur.etage(jeu)) else if (side == 0 && Acceleration.de(jeu, 2) == 0) DeclicTechnique.gauche(jeu, n) else Vitesses.entiere(Acceleration.courbe(Acceleration.de(jeu, side + 2)) ?: Declic.courbe(Declic.de(jeu))!!, n) }
    fun courbeGachette(jeu: String, side: Int): List<Pair<Int, Int>> = Vitesses.entiere(Acceleration.courbe(Acceleration.de(jeu, side)) ?: Declic.courbe(Declic.de(jeu))!!, Vitesses.de(jeu, side + 1))
    /** Toujours la même tant que les réglages ne changent pas : l'appli voit que rien n'est à écrire. */
    fun signatureStick(jeu: String?, side: Int): String? = if (stick(jeu, side)) "seul26:$jeu:$side:" + courbeStick(jeu!!, side).joinToString(",") { "${it.first}-${it.second}" } else null
    fun signatureGachette(jeu: String?, side: Int, longue: Boolean): String? = if (gachette(jeu, side, longue)) "seulg:$jeu:$side:" + courbeGachette(jeu!!, side).joinToString(",") { "${it.first}-${it.second}" } else null }
private fun MainActivity.dsP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireDeclicSeul() { DeclicSeul.actif = dsP().getBoolean(DeclicSeul.CLE, true); lireViseeSouple(); lireViseeAPart(); lireViseeFoot(); lireSourisStick() }
internal fun MainActivity.ligneDeclicSeul(jeu: String): View { val on = DeclicSeul.actif; val agit = DeclicSeul.stick(jeu, 0) || DeclicSeul.stick(jeu, 1)
    return ligne("🧲", "Déclic seul : ${if (on) "allumé" else "éteint"}", if (!on) "L'appli change la courbe selon ce que tu fais" else if (agit) "Une seule courbe pour tout : rien ne change pendant que tu joues" else "Agit en Nerveux et en Éclair") {
        if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return@ligne }; val v = !on; dsP().edit().putBoolean(DeclicSeul.CLE, v).apply(); DeclicSeul.actif = v; LacherNet.enPlace = false; LacherL2.enPlace = false
        oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); noterJournal("Réglage", "déclic seul", if (v) "allumé" else "éteint", false); toast(if (v) "Déclic seul allumé" else "Les changements automatiques sont revenus"); rebuildKeepScroll() } }
