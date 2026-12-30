package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 22.9 : la demi-course (sa demande) : interrupteur au dos sur longue, toute la force arrive à la moitié de la course ; l'autre moitié ne fait plus rien. L'interrupteur, lui, n'a que deux positions.
 * Tout ce qui agit pendant la tenue est resserré pareil (lâcher lourd, lâcher net) : sinon un doigt posé au milieu serait coupé. Jeu par jeu, L2 et R2 à part. Aucune écriture de plus en jeu.
 */
internal object DemiCourse { const val MILIEU = 50; const val MINIMUM = 53
    val allumees: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    fun cle(jeu: String, side: Int) = "demiCourse_${jeu}_$side"
    fun agit(jeu: String?, side: Int) = jeu != null && cle(jeu, side) in allumees
    /** 23.0 : les sticks aussi (sa demande) : 2, stick gauche ; 3, stick droit. La visée garde toute sa course, c'est là que se fait la précision ; le tir à part garde son moment de lâcher (fonction pure, testée). */
    fun stickLibre(side: Int, regle: String?) = side == 0 || regle != null && !Visee.est(regle) && regle != TirAPart.REGLE
    val NOMS = listOf("L2", "R2", "stick gauche", "stick droit")
    fun signature(jeu: String?, side: Int) = if (agit(jeu, side)) "|dc" else ""
    /** La même courbe, resserrée pour que son maximum tombe au milieu ; déjà là ou avant : inchangée (fonction pure, testée). */
    fun courbe(p: List<Pair<Int, Int>>): List<Pair<Int, Int>> { if (p.size != 11) return p; val haut = p.indexOfFirst { it.second >= 98 }; if (haut < 1) return p
        val (x0, y0) = p[haut - 1]; val (x1, y1) = p[haut]; val m = if (y1 == y0) x1.toFloat() else x0 + (x1 - x0) * (98f - y0) / (y1 - y0); if (m <= MILIEU) return p
        val bas = p.take(haut).toMutableList(); while (bas.size > 9) { val i = (1 until bas.size - 1).minByOrNull { bas[it + 1].first - bas[it - 1].first }!!; bas.removeAt(i) }
        val r = ArrayList<Pair<Int, Int>>(); for ((x, y) in bas) { val v = Math.round(x * MILIEU / m); r.add((if (r.isEmpty()) 0 else maxOf(v, r.last().first + 1)) to y) }
        if (r.last().first >= MILIEU) return p; r.add(MILIEU to 100); val reste = 11 - r.size; for (k in 1..reste) r.add(MILIEU + (100 - MILIEU) * k / reste to 100); return r } }
private fun MainActivity.dcP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireDemiCourse() { lireDeclic(); lireDeclicLacher(); lireAcceleration(); lireDepartFerme(); lireDeclicSeul(); lireArretAuto(); lireAnneauGauche(); val x = DemiCourse; x.allumees.clear(); for (g in JEUX_REGLAGE) for (s in 0..3) x.cle(g.id, s).let { if (dcP().getBoolean(it, false)) x.allumees.add(it) } }
/** Dernière étape de la courbe d'une gâchette, en course longue seulement. */
internal fun MainActivity.demiCourse(side: Int, regle: String?, p: List<Pair<Int, Int>>): List<Pair<Int, Int>> = (if (gachetteEstLongue(side)) Acceleration.gachette(side, regle) else null) ?: if (gachetteEstLongue(side) && !ArcTenu.est(regle) && DemiCourse.agit(DegresFoot.jeuDe(regle), side)) (if (Vitesses.gachetteLibre(regle)) Declic.courbe(Declic.de(DegresFoot.jeuDe(regle))) else null) ?: DemiCourse.courbe(p) else p
internal fun MainActivity.demiStick(side: Int, regle: String?, p: List<Pair<Int, Int>>, coupe: Boolean): List<Pair<Int, Int>> = (if (coupe) null else Acceleration.stick(side, regle)) ?: if (DemiCourse.agit(DegresFoot.jeuDe(regle), side + 2) && DemiCourse.stickLibre(side, regle)) (if (coupe) (if (DeclicLacher.stick(side, regle)) DeclicLacher.courbe(DegresFoot.jeuDe(regle).let { if (side == 0) ArretAuto.cran(it) else DeclicLacher.de(it) }, DeclicsEnsemble.largeur(DegresFoot.jeuDe(regle))) else null) else Declic.courbe(Declic.de(DegresFoot.jeuDe(regle)))) ?: DemiCourse.courbe(p) else p
internal fun MainActivity.ligneDemiCourse(jeu: String, side: Int): View { val on = DemiCourse.agit(jeu, side)
    return ligne("🌓", "Demi-course, ${DemiCourse.NOMS[side]} : ${if (on) "allumée" else "éteinte"}", if (side >= 2) (if (on) "Toute la force à la moitié de l'inclinaison" else "Allumée : toute la force arrive à la moitié. Le stick paraît moins ferme") + (if (side == 3 && jeu in TripleCamera.VISEE) ". Pas en visant" else "") else if (on && !gachetteEstLongue(side)) "⚠ Mets l'interrupteur au dos sur longue : en course courte, elle ne fait rien" else if (on) "Toute la force à la moitié de la course" else "Allumée : toute la force arrive à la moitié de la course") { basculerDemiCourse(jeu, side) } }
internal fun MainActivity.basculerDemiCourse(jeu: String, side: Int) { val x = DemiCourse; val k = x.cle(jeu, side); val nom = DemiCourse.NOMS[side].replaceFirstChar { it.uppercase() }
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }; if (gachetteTenue[0] || gachetteTenue[1]) { toast("Lâche L2 et R2, puis recommence"); return }
    val on = k !in x.allumees; if (on) x.allumees.add(k) else x.allumees.remove(k); dcP().edit().putBoolean(k, on).apply(); LacherNet.enPlace = false; LacherL2.enPlace = false; oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
    noterJournal(nom, "demi-course", if (on) "allumée" else "éteinte", false); toast("$nom, demi-course ${if (on) "allumée" + (if (side >= 2 || gachetteEstLongue(side)) "" else " : mets l'interrupteur sur longue") else "éteinte"}"); rebuildKeepScroll() }
