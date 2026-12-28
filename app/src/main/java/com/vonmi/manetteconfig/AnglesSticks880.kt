package com.vonmi.manetteconfig

import android.content.Context

/**
 * 8.8 : les autres angles d'un stick, chacun de son côté. La courbe garde son allure entre deux angles ; « Normale » ne change rien.
 * Départ : la zone intérieure de la manette. Quart, moitié, trois quarts : où la courbe donne 25, 50 et 75 %. Retour : pour les seules courbes posées
 * stick à fond (arrêt net, geste net), l'inclinaison sous laquelle la vitesse commence à tomber quand le pouce revient.
 */
internal object AnglesSticks {
    /** [demis] en demi-degrés ; [sortie] visée par la courbe, 0 pour la zone de départ. */
    class Angle(val id: String, val nom: String, val aide: String, val sortie: Int, val demis: IntRange)
    val DEPART = Angle("depart", "Départ", "le stick commence à réagir", 0, 1..8)
    val QUART = Angle("quart", "Quart de vitesse", "25 % de la vitesse", 25, 4..24)
    val MILIEU = Angle("milieu", "Moitié de vitesse", "50 % de la vitesse", 50, 8..34)
    val TROIS = Angle("trois", "Trois quarts de vitesse", "75 % de la vitesse", 75, 14..40)
    val RETOUR = Angle("retour", "Retour", "la vitesse tombe quand le pouce revient (arrêt net, geste net)", 98, 24..40)
    val COURBE = listOf(QUART, MILIEU, TROIS)
    fun cle(a: Angle, side: Int): String = "angle_${a.id}_$side"

    /** Inclinaison, en % de course, où [p] atteint [y] (fonction pure). */
    fun position(p: List<Pair<Int, Int>>, y: Int): Float {
        val i = p.indexOfFirst { it.second >= y }; if (i <= 0) return if (i == 0) 0f else 100f
        val (a, b) = p[i - 1] to p[i]
        return a.first + (b.first - a.first) * (y - a.second).toFloat() / (b.second - a.second)
    }
    private fun lire(p: List<Pair<Float, Float>>, x: Float): Float {
        val i = p.indexOfFirst { it.first >= x }.coerceAtLeast(1); val (a, b) = p[i - 1] to p[i]
        return if (b.first <= a.first) b.second else a.second + (b.second - a.second) * (x - a.first) / (b.first - a.first)
    }
    private fun ecarter(l: MutableList<Pair<Int, Int>>) { var haut = 100; for (i in l.indices.reversed()) { val x = minOf(l[i].second, haut - ECART).coerceAtLeast(ECART * (i + 1)); l[i] = l[i].first to x; haut = x } }
    /**
     * 9.6 : courbe entièrement donnée par ses angles (préréglages et symbioses), la même quelle que soit la technique. Avant, chaque technique gardait de petites différences
     * entre deux angles : la manette recevait une nouvelle courbe presque pareille à chaque geste (fonction pure, testée).
     */
    fun parAngles(voulus: Map<Int, Int>, altitude: Int = Altitude.NORMALE): List<Pair<Int, Int>> {   // 14.8 : altitude, la force au départ
        val l = voulus.toSortedMap().entries.map { it.key to it.value }.toMutableList(); ecarter(l)
        val ancres = listOf(0 to 0) + l.map { (y, x) -> x to y } + (100 to 100); val quart = l.firstOrNull()?.takeIf { it.first == 25 }?.second ?: 0
        val debut = if (altitude == Altitude.NORMALE || quart < 4) ancres else listOf(0 to 0) + Altitude.points(quart, altitude, CurvePoints.atLisseD(ancres, (quart / 2).toDouble())) + ancres.drop(1)
        val xs = sortedSetOf<Int>(); xs.addAll(debut.map { it.first })
        while (xs.size < 11) { val (a, b) = xs.zipWithNext().maxByOrNull { (a, b) -> b - a } ?: break; xs.add((a + b) / 2) }
        return xs.map { x -> x to CurvePoints.atLisse(if (x < quart) debut else ancres, x) }
    }
    /**
     * Déplace la courbe pour qu'elle donne chaque sortie à l'inclinaison voulue (sortie → % de course) ; le maximum reste où il est, sauf s'il gêne le dernier angle.
     * Deux angles choisis dans le désordre sont écartés d'au moins [ECART] % (fonction pure, testée).
     */
    const val ECART = 4
    fun deplacer(p: List<Pair<Int, Int>>, voulus: Map<Int, Int>): List<Pair<Int, Int>> {
        if (voulus.isEmpty() || p.size != 11) return p
        val l = voulus.toSortedMap().entries.map { it.key to it.value }.toMutableList()
        if (l.none { it.first >= 98 }) {
            val m = Math.round(position(p, 98))
            if (m < 100) l.add(98 to maxOf(m, minOf(96, l.last().second + ECART)))
        }
        ecarter(l)
        val ancres = listOf(0f to 0f) + l.map { (y, x) -> x.toFloat() to position(p, y) } + (100f to 100f)
        val xs = sortedSetOf(0, 100); xs.addAll(l.map { it.second })
        while (xs.size < 11) { val (a, b) = xs.zipWithNext().maxByOrNull { (a, b) -> b - a } ?: return p; if (b - a < 2) return p; xs.add((a + b) / 2) }
        val pf = p.map { it.first.toFloat() to it.second.toFloat() }; val parX = l.associate { it.second to it.first }
        val r = xs.map { x -> x to (parX[x] ?: Math.round(lire(pf, lire(ancres, x.toFloat())))) }
        return CurvePoints.clean(r) ?: p
    }
}

/** Angle choisi, en demi-degrés ; 0 : normale. */
internal fun MainActivity.angleStick(a: AnglesSticks.Angle, side: Int): Int = getSharedPreferences("etat", Context.MODE_PRIVATE).getInt(AnglesSticks.cle(a, side), 0)

/** 9.5 : départ ou retour, de la symbiose ou du joueur. */
internal fun MainActivity.bordStick(a: AnglesSticks.Angle, jeu: String?, side: Int): Int =
    accordD(jeu, side)?.let { if (a === AnglesSticks.DEPART) Symbiose.depart(jeu!!, it, side) else retourAdapte(jeu, side, Symbiose.retour(it, side)) } ?: angleStick(a, side)

internal fun MainActivity.signatureAngles(side: Int, jeu: String?): String = AnglesSticks.COURBE.joinToString(",") { "${angleStick(it, side)}" } + ",r${bordStick(AnglesSticks.RETOUR, jeu, side)}" + signatureHauteur(side) + PresetsNeufs.signature(jeu)   // 17.6

/** Courbe finale du stick : son maximum (8.5), puis ses autres angles (8.8). */
internal fun MainActivity.anglesDuStick(pr: Int, side: Int, p: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    if (side == 1) TirAPart.points(getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${pr}_1", null))?.let { return it }   // 16.4
    if (stickAFond(pr, side)) {
        val regle = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${pr}_$side", null)
        if (side == 0 && Centrifuge.est(regle)) return Centrifuge.COURBE   // 18.6
        LacherLourd.courbe(side, regle, LacherLourd.de(side))?.let { return it }   // 17.8
        val r = bordStick(AnglesSticks.RETOUR, DegresFoot.jeuDe(regle), side)
        return if (r > 0 && CourseSticks.nette(regle)) AnglesSticks.deplacer(p, mapOf(98 to CourseSticks.pourcent(r))) else p
    }
    // 8.9 : dans FC 24, le préréglage du stick passe avant ses angles
    val regle = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${pr}_$side", null)
    if (side == 1) pointsDribble(pr, regle)?.let { return it }   // 16.5
    if (side == 1) Visee.precisePour(DegresFoot.jeuDe(regle), regle)?.let { return it }   // 19.3
    val jeu = DegresFoot.jeuDe(regle)
    if (DegresFoot.gardeSaCourbe(regle)) return if (jeu == null || regle == null) p else gardeAdaptee(jeu, side, regle, p)   // 9.9, 12.5 : départ rapide et quart de cercle, le temps du geste
    if (jeu != null && regle != null && degresJeu(jeu, side) != null) return degresPourRegle(jeu, side, regle)?.let { (if (Sgl.agit(side, jeu, regle)) Sgl.courbe(MonPouce.avancer(it.demis, baisseDe(it, side))) else null) ?: DegresFoot.appliquer(it, baisseDe(it, side), Visee.pour(side, jeu, regle)?.altitude ?: Altitude.pour(side, jeu)) } ?: p
    val voulus = AnglesSticks.COURBE.mapNotNull { a -> angleStick(a, side).takeIf { it > 0 }?.let { a.sortie to CourseSticks.pourcent(it) } }.toMap()
    return AnglesSticks.deplacer(CourseGachettes.rallonger(p, courseStick(side)), voulus)
}

private fun nomStick(side: Int) = "Stick ${if (side == 0) "gauche" else "droit"}"
private val TOUS_ANGLES = listOf(AnglesSticks.DEPART) + AnglesSticks.COURBE + null + AnglesSticks.RETOUR   // null : le maximum
private fun MainActivity.valeurAngle(a: AnglesSticks.Angle?, side: Int): String? = if (a == null) courseStick(side).takeIf { it > 0 }?.let { CourseSticks.texteDegres(CourseSticks.demiDe(it)) + HauteurSticks.apres(side, CourseSticks.demiDe(it)) }
    else (if (a === AnglesSticks.DEPART || a === AnglesSticks.RETOUR) bordStick(a, jeuADegres(), side) else angleStick(a, side)).takeIf { it > 0 }?.let { CourseSticks.texteDegres(it) + HauteurSticks.apres(side, it) }

/** Ce qui agit vraiment sur ce stick : le préréglage de FC 24 s'il est en place, avec ses degrés, sinon les angles choisis. */
internal fun MainActivity.resumeAngles(side: Int): String = degresActif(side)?.let { (if (it.demis.isEmpty()) resumeAuto(side) else "Quart, moitié, trois quarts, maximum : ${DegresFoot.degres(it)}" + (if (HauteurSticks.de(side) == 0) "" else "\nEn millimètres : " + it.demis.values.joinToString(" · ") { d -> HauteurSticks.texte(HauteurSticks.de(side), d / 2f).removeSuffix(" mm") })) + texteAdapte(side) + (if (Fermete.niveaux[side] == 0) "" else "\nStick ${Fermete.NOMS[Fermete.niveaux[side]]}") } ?: TOUS_ANGLES.mapNotNull { a -> valeurAngle(a, side)?.let { "${(a?.nom ?: "Maximum").lowercase()} $it" } }.ifEmpty { listOf("Tout est normal") }.joinToString(" · ")

/** Tous les angles d'un stick, puis le choix de l'un d'eux. */
internal fun MainActivity.choisirAngles(side: Int) {
    val foot = jeuADegres() != null; val actif = degresActif(side)   // 9.0 : le préréglage est rangé dans son stick
    fun valeur(a: AnglesSticks.Angle?): String = if (actif?.demis?.isEmpty() == true && a !== AnglesSticks.DEPART && a !== AnglesSticks.RETOUR) "automatique" else actif?.demis?.get(a?.takeIf { it !== AnglesSticks.DEPART && it !== AnglesSticks.RETOUR }?.sortie ?: if (a == null) 98 else -1)?.let { "${CourseSticks.texteDegres(it)}${HauteurSticks.apres(side, it)} (préréglage)" } ?: valeurAngle(a, side) ?: "normale"
    val noms = (if (foot) listOf(titreDegres(side)) else emptyList()) + TOUS_ANGLES.map { a -> "${a?.nom ?: "Maximum"} : ${valeur(a)}" } + "↩ Tout remettre à la normale"
    dialogue().setTitle("${nomStick(side)} : ses angles").setItems(noms.toTypedArray()) { _, k ->
        val i = if (foot) k - 1 else k
        if (i < 0) { choisirDegres(side); return@setItems }
        when { i == TOUS_ANGLES.size -> toutNormal(side); TOUS_ANGLES[i] == null -> choisirCourseStick(side); else -> choisirAngle(TOUS_ANGLES[i]!!, side) }
    }.setNegativeButton("Fermer", null).show()
}

private fun MainActivity.choisirAngle(a: AnglesSticks.Angle, side: Int) {
    val l = listOf(0) + a.demis
    dialogue().setTitle("${nomStick(side)} : angle où ${a.aide}")
        .setSingleChoiceItems(l.map { if (it == 0) "Normale" else "${CourseSticks.texteDegres(it)} (${CourseSticks.pourcent(it)} %${HauteurSticks.apres(side, it)})" }.toTypedArray(), l.indexOf(if (a === AnglesSticks.DEPART || a === AnglesSticks.RETOUR) bordStick(a, jeuADegres(), side) else angleStick(a, side))) { d, i -> d.dismiss(); changerAngle(a, side, l[i]) }
        .setNegativeButton("Fermer", null).show()
}

private fun MainActivity.changerAngle(a: AnglesSticks.Angle, side: Int, v: Int) {
    val bord = (a === AnglesSticks.DEPART || a === AnglesSticks.RETOUR) && accordD(jeuADegres(), side) != null
    if (v == angleStick(a, side) && !bord) return
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    if (a !== AnglesSticks.DEPART && a !== AnglesSticks.RETOUR && degresActif(side) != null) poserDegres(side, DegresFoot.AUCUN)   // 9.0 : un angle choisi à la main remplace le préréglage
    if (bord) poserAccordD(side, Symbiose.AUCUNE)   // 9.5 : choisi à la main, il sort de la symbiose
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt(AnglesSticks.cle(a, side), v).apply { if (a === AnglesSticks.DEPART) remove("centreZone_$side") }.apply()   // 10.8 : un départ choisi à la main remplace la zone mesurée
    if (a !== AnglesSticks.DEPART || !scuf.ready) ecrireCourseGachettes()
    ecrireZonesDepart()
    noterJournal(nomStick(side), "angle : ${a.nom.lowercase()}", if (v == 0) "normale" else CourseSticks.texteDegres(v), false)
    toast("${nomStick(side)}, ${a.nom.lowercase()} : ${if (v == 0) "normale" else CourseSticks.texteDegres(v)}")
    rebuildKeepScroll()
}

private fun MainActivity.toutNormal(side: Int) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    poserAccordD(side, Symbiose.AUCUNE)
    val e = getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("${CourseSticks.CLE}_$side", 0)
    if (degresActif(side) != null) poserDegres(side, DegresFoot.AUCUN)
    for (a in AnglesSticks.COURBE + AnglesSticks.RETOUR + AnglesSticks.DEPART) e.remove(AnglesSticks.cle(a, side))
    e.remove("centreZone_$side")   // 10.8
    e.apply(); ecrireCourseGachettes(); ecrireZonesDepart()
    noterJournal(nomStick(side), "angles", "tous à la normale", false); toast("${nomStick(side)} : tout est normal"); rebuildKeepScroll()
}
