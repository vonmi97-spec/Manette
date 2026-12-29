package com.vonmi.manetteconfig

import android.content.Context

/**
 * 9.3 : les angles de L2 et de R2, comme pour les sticks, chacune de son côté. Seulement en course longue : en course courte, une gâchette n'envoie que 8 à 22 sur 255.
 * Aucun angle publié pour les gâchettes de l'Omega : 20° pour la course entière est une convention (1° = 5 %). Le pourcentage est la vraie valeur.
 */
internal object AnglesGachettes {
    fun pourcent(demi: Int): Int = Math.round(demi * 2.5f)
    fun texte(demi: Int): String = "${CourseSticks.texteDegres(demi)} (${pourcent(demi)} %)"
    val DEPART = AnglesSticks.Angle("depart", "Départ", "la gâchette commence à répondre", 0, 1..8)
    val QUART = AnglesSticks.Angle("quart", "Quart de force", "le jeu reçoit 25 %", 25, 2..16)
    val MILIEU = AnglesSticks.Angle("milieu", "Moitié de force", "le jeu reçoit 50 %", 50, 4..22)
    val TROIS = AnglesSticks.Angle("trois", "Trois quarts de force", "le jeu reçoit 75 %", 75, 8..28)
    val MAXIMUM = AnglesSticks.Angle("maximum", "Maximum", "le jeu reçoit 100 %", 98, 12..35)
    /** Sous 45 % de course ([NET_COURSE_MIN]) : plus haut, le lâcher net couperait l'appui en cours en se posant. */
    val RETOUR = AnglesSticks.Angle("retour", "Retour", "R2 se coupe quand le doigt remonte (lâcher net)", 98, 11..17)
    val COURBE = listOf(QUART, MILIEU, TROIS)
    fun tous(side: Int): List<AnglesSticks.Angle> = listOf(DEPART) + COURBE + MAXIMUM + (if (side == 1) listOf(RETOUR) else emptyList())
    fun cle(a: AnglesSticks.Angle, side: Int): String = "angleG_${a.id}_$side"

    /** Rien avant [debut] % de course, puis la courbe reprend son chemin au quart de force ; plus tard que ce quart, le départ est ramené juste avant (fonction pure, testée). */
    fun retarder(p: List<Pair<Int, Int>>, debut: Int): List<Pair<Int, Int>> {
        if (debut <= 0 || p.size != 11) return p
        val q = Math.round(AnglesSticks.position(p, 25)); val a = minOf(debut, q - 3)
        if (a < 1) return p
        val xs = sortedSetOf(0, a, q, 100); val m = Math.round(AnglesSticks.position(p, 98)); if (m > q) xs.add(m)
        for (c in p.map { it.first }.filter { it > q && it < m }) if (xs.size < 10) xs.add(c)
        while (xs.size < 11) { val (u, v) = xs.zipWithNext().filter { it.first >= a }.maxByOrNull { (u, v) -> v - u } ?: return p; if (v - u < 2) return p; xs.add((u + v) / 2) }
        val r = xs.map { x -> x to if (x <= a) 0 else if (x == q) 25 else if (x == m) maxOf(98, CurvePoints.at(p, x)) else if (x < q) CurvePoints.at(p, Math.round((x - a) * q / (q - a).toFloat())) else CurvePoints.at(p, x) }
        return CurvePoints.clean(r) ?: p
    }
}

/** Angle choisi, en demi-degrés ; 0 : normale. Le maximum est la course de la 8.2, gardée en %. */
internal fun MainActivity.angleGachette(a: AnglesSticks.Angle, side: Int): Int =
    if (a === AnglesGachettes.MAXIMUM) courseGachettes(side).let { v -> if (v == 0) 0 else a.demis.minByOrNull { Math.abs(AnglesGachettes.pourcent(it) - v) } ?: 0 }
    else getSharedPreferences("etat", Context.MODE_PRIVATE).getInt(AnglesGachettes.cle(a, side), 0)

/** Angle qui agit vraiment : celui de la symbiose si elle règle cette gâchette, sinon celui du joueur. */
internal fun MainActivity.angleEffectifG(a: AnglesSticks.Angle, side: Int): Int =
    if (a === AnglesGachettes.DEPART || a === AnglesGachettes.RETOUR) bordG(a, jeuADegres(), side) else accordG(jeuADegres(), side)?.gachette(side)?.get(a.sortie) ?: angleGachette(a, side)
/** 9.5 : départ ou retour, de la symbiose ou du joueur. */
internal fun MainActivity.bordG(a: AnglesSticks.Angle, jeu: String?, side: Int): Int =
    accordD(jeu, side + 2)?.let { if (a === AnglesGachettes.DEPART) Symbiose.depart(jeu!!, it, side + 2) else Symbiose.retour(it, side + 2) } ?: angleGachette(a, side)

internal fun MainActivity.signatureAnglesG(side: Int, id: String): String { val j = DegresFoot.jeuDe(id); val a = accordG(j, side)
    if (!gachetteEstLongue(side)) return Vitesses.signature(j, side + 1) + (if (a == null) "" else "|sc${a.id}") + FermeteG.signature(side) + DeuxEtages.signature(side, j)
    return Vitesses.signature(j, side + 1) + DemiCourse.signature(j, side) + Declic.signature(j, side) + Acceleration.signature(j, side) + LacherL2.signature(side) + LacherLourd.signatureG(side) + Amplitude.signature(side, j) + DeuxEtages.signature(side, j) + FermeteG.signature(side) + RebondG.signature(side, j) + (a?.let { "|sy${it.id}${it.gachette(side).values}" } ?: "") + "|bd${bordG(AnglesGachettes.DEPART, j, side)},${bordG(AnglesGachettes.RETOUR, j, side)}" +
        AnglesGachettes.tous(side).map { angleGachette(it, side) }.let { l -> if (l.all { it == 0 }) "" else "|ag" + l.joinToString(",") } }

/** Courbe finale d'une gâchette : son maximum (8.2), puis ses autres angles (9.3). */
internal fun MainActivity.anglesDeGachette(pr: Int, side: Int, p: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val g = AnglesGachettes; val regle = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurGachette_${pr}_$side", null); val jeu = DegresFoot.jeuDe(regle); val accord = accordG(jeu, side)
    if (side == 1 && ArcTenu.est(regle)) return ArcTenu.courbe(gachetteEstLongue(1))   // 22.2, 22.4
    val etages = DeuxEtages.agit(side, jeu)   // 17.3
    if (!gachetteEstLongue(side) && etages) return DeuxEtages.courte(if (accord != null && regle != null) courbeCourteDe(accord, side, regle) else p, DeuxEtages.niveaux[side], FermeteG.niveaux[side])
    if (!gachetteEstLongue(side)) return FermeteG.courte(if (accord != null && regle != null) courbeCourteDe(accord, side, regle) else p, FermeteG.niveaux[side])   // 9.5, 12.4
    if (side == 0 && LacherL2.est(regle)) return LacherL2.COURBE   // 18.8
    if (regle?.endsWith(":" + FlecheNette.REGLAGE) == true) {
        if (side == 1) LacherLourd.gachette(LacherLourd.r2)?.let { return it }   // 17.9
        val r = if (side == 1) bordG(g.RETOUR, jeu, 1) else 0
        return if (r > 0) AnglesSticks.deplacer(p, mapOf(98 to g.pourcent(r))) else p
    }
    if (etages) DeuxEtages.longue(side, DeuxEtages.niveaux[side], DeuxEtages.pied(side, jeu), FermeteG.niveaux[side])?.let { return if (Amplitude.agit(side, jeu)) Amplitude.etirer(it, Amplitude.niveaux[side]) else it }   // 17.3, 17.5
    // 9.4 : la symbiose passe avant les angles de la gâchette
    val debut = g.pourcent(bordG(g.DEPART, jeu, side)); fun ampl(c: List<Pair<Int, Int>>) = if (Amplitude.agit(side, jeu)) Amplitude.etirer(c, Amplitude.niveaux[side]) else c   // 17.5
    if (accord != null && regle != null) return ampl(RebondG.courbe(g.retarder(FermeteG.longue(AnglesSticks.parAngles(Symbiose.enPourcent(degresGachette(accord, side, regle))), FermeteG.niveaux[side]), debut), side, jeu))   // 12.8
    val voulus = g.COURBE.mapNotNull { a -> angleGachette(a, side).takeIf { it > 0 }?.let { a.sortie to g.pourcent(it) } }.toMap()
    return ampl(RebondG.courbe(g.retarder(FermeteG.longue(AnglesSticks.deplacer(CourseGachettes.rallonger(p, courseGachettes(side)), voulus), FermeteG.niveaux[side]), debut), side, jeu))
}

private fun nomGachette930(side: Int) = if (side == 0) "L2" else "R2"

internal fun MainActivity.resumeAnglesG(side: Int): String = resumeAnglesGSans(side) + (if (FermeteG.niveaux[side] == 0) "" else "\nFermeté : ${Fermete.NOMS_G[FermeteG.niveaux[side]]}")   // 12.4
private fun MainActivity.resumeAnglesGSans(side: Int): String {
    val l = AnglesGachettes.tous(side).filter { angleEffectifG(it, side) > 0 }.map { "${it.nom.lowercase()} ${CourseSticks.texteDegres(angleEffectifG(it, side))}" }
    return if (!gachetteEstLongue(side) && accordG(jeuADegres(), side) != null) (if (interrupteurVu(side)) "Course courte : réglage court de la symbiose" else "Appuie une fois à fond : l'appli doit voir si la course est longue ou courte") else if (l.isEmpty()) "Tout est normal" else if (!gachetteEstLongue(side)) "En attente : interrupteur au dos sur course courte, ou pas encore vu" else l.joinToString(" · ")
}

internal fun MainActivity.choisirAnglesG(side: Int) {
    val t = AnglesGachettes.tous(side)
    dialogue().setTitle("${nomGachette930(side)} : ses angles" + if (gachetteEstLongue(side)) "" else " (en attente de la course longue)")
        .setItems((t.map { a -> "${a.nom} : ${angleEffectifG(a, side).let { if (it == 0) "normale" else CourseSticks.texteDegres(it) }}" } + "↩ Tout remettre à la normale").toTypedArray()) { _, i -> if (i == t.size) toutNormalG(side) else choisirAngleG(t[i], side) }
        .setNegativeButton("Fermer", null).show()
}

private fun MainActivity.choisirAngleG(a: AnglesSticks.Angle, side: Int) {
    val l = listOf(0) + a.demis
    dialogue().setTitle("${nomGachette930(side)} : angle où ${a.aide}")
        .setSingleChoiceItems(l.map { if (it == 0) "Normale" else AnglesGachettes.texte(it) }.toTypedArray(), l.indexOf(angleEffectifG(a, side))) { d, i -> d.dismiss(); changerAngleG(a, side, l[i]) }
        .setNegativeButton("Fermer", null).show()
}

private fun MainActivity.changerAngleG(a: AnglesSticks.Angle, side: Int, v: Int) {
    val libre = a === AnglesGachettes.DEPART || a === AnglesGachettes.RETOUR; val accord = !libre && accordG(jeuADegres(), side) != null; val bord = libre && accordD(jeuADegres(), side + 2) != null
    if (v == angleGachette(a, side) && !accord && !bord) return
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    if (bord) poserAccordD(side + 2, Symbiose.AUCUNE)
    if (accord) poserAccordG(side, Symbiose.AUCUNE)   // 9.4 : un angle choisi à la main sort cette gâchette de la symbiose
    val e = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    if (a === AnglesGachettes.MAXIMUM) e.putInt("${CourseGachettes.CLE}_$side", AnglesGachettes.pourcent(v)) else e.putInt(AnglesGachettes.cle(a, side), v)
    e.apply(); ecrireCourseGachettes(); ecrireZonesDepart()
    val t = if (v == 0) "normale" else CourseSticks.texteDegres(v)
    noterJournal(nomGachette930(side), "angle : ${a.nom.lowercase()}", t, false); toast("${nomGachette930(side)}, ${a.nom.lowercase()} : $t"); rebuildKeepScroll()
}

private fun MainActivity.toutNormalG(side: Int) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val e = getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("${CourseGachettes.CLE}_$side", 0)
    poserAccordG(side, Symbiose.AUCUNE); poserAccordD(side + 2, Symbiose.AUCUNE)
    for (a in AnglesGachettes.tous(side)) if (a !== AnglesGachettes.MAXIMUM) e.remove(AnglesGachettes.cle(a, side))
    e.apply(); ecrireCourseGachettes(); ecrireZonesDepart()
    noterJournal(nomGachette930(side), "angles", "tous à la normale", false); toast("${nomGachette930(side)} : tout est normal"); rebuildKeepScroll()
}
