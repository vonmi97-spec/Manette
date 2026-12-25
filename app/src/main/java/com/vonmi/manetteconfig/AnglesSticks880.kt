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
        var haut = 100
        for (i in l.indices.reversed()) { val x = minOf(l[i].second, haut - ECART).coerceAtLeast(ECART * (i + 1)); l[i] = l[i].first to x; haut = x }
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

/** Zone de départ choisie (en %), ou null. */
internal fun MainActivity.zoneDepart(side: Int): Int? = angleStick(AnglesSticks.DEPART, side).takeIf { it > 0 }?.let { CourseSticks.pourcent(it) }

/** Zone à écrire pour un jeu : celle du joueur si elle existe ; celle du jeu est retenue pour « Normale ». */
internal fun MainActivity.zonePourJeu(i: Int, duJeu: Int): Int {
    val d = (if (i < 2) zoneDepart(i) else null) ?: return duJeu
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("departNormal_$i", duJeu).apply()
    return d
}

internal fun MainActivity.signatureAngles(side: Int): String = (AnglesSticks.COURBE + AnglesSticks.RETOUR).joinToString(",") { "${angleStick(it, side)}" }

/** Courbe finale du stick : son maximum (8.5), puis ses autres angles (8.8). */
internal fun MainActivity.anglesDuStick(pr: Int, side: Int, p: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    if (stickAFond(pr, side)) {
        val r = angleStick(AnglesSticks.RETOUR, side)
        val regle = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${pr}_$side", null)
        return if (r > 0 && CourseSticks.nette(regle)) AnglesSticks.deplacer(p, mapOf(98 to CourseSticks.pourcent(r))) else p
    }
    // 8.9 : dans FC 24, le préréglage du stick passe avant ses angles
    val regle = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${pr}_$side", null)
    DegresFoot.jeuDe(regle)?.let { j -> degresJeu(j, side) }?.let { return DegresFoot.appliquer(p, if (it.demis.isEmpty()) DegresFoot.pourTechnique(regle ?: "") else it) }
    val voulus = AnglesSticks.COURBE.mapNotNull { a -> angleStick(a, side).takeIf { it > 0 }?.let { a.sortie to CourseSticks.pourcent(it) } }.toMap()
    return AnglesSticks.deplacer(CourseGachettes.rallonger(p, courseStick(side)), voulus)
}

private fun nomStick(side: Int) = "Stick ${if (side == 0) "gauche" else "droit"}"
private val TOUS_ANGLES = listOf(AnglesSticks.DEPART) + AnglesSticks.COURBE + null + AnglesSticks.RETOUR   // null : le maximum
private fun MainActivity.valeurAngle(a: AnglesSticks.Angle?, side: Int): String? = if (a == null) courseStick(side).takeIf { it > 0 }?.let { CourseSticks.texteDegres(CourseSticks.demiDe(it)) }
    else angleStick(a, side).takeIf { it > 0 }?.let { CourseSticks.texteDegres(it) }

/** Ce qui agit vraiment sur ce stick : le préréglage de FC 24 s'il est en place, avec ses degrés, sinon les angles choisis. */
internal fun MainActivity.resumeAngles(side: Int): String = degresActif(side)?.let { if (it.demis.isEmpty()) "Tir lointain, mi-distance, finisseur ou chevilles, selon le geste" else "Quart, moitié, trois quarts, maximum : ${DegresFoot.degres(it)}" } ?: TOUS_ANGLES.mapNotNull { a -> valeurAngle(a, side)?.let { "${(a?.nom ?: "Maximum").lowercase()} $it" } }.ifEmpty { listOf("Tout est normal") }.joinToString(" · ")

/** Tous les angles d'un stick, puis le choix de l'un d'eux. */
internal fun MainActivity.choisirAngles(side: Int) {
    val foot = jeuADegres() != null; val actif = degresActif(side)   // 9.0 : le préréglage est rangé dans son stick
    fun valeur(a: AnglesSticks.Angle?): String = if (actif?.demis?.isEmpty() == true && a !== AnglesSticks.DEPART && a !== AnglesSticks.RETOUR) "automatique" else actif?.demis?.get(a?.takeIf { it !== AnglesSticks.DEPART && it !== AnglesSticks.RETOUR }?.sortie ?: if (a == null) 98 else -1)?.let { "${CourseSticks.texteDegres(it)} (préréglage)" } ?: valeurAngle(a, side) ?: "normale"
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
        .setSingleChoiceItems(l.map { if (it == 0) "Normale" else "${CourseSticks.texteDegres(it)} (${CourseSticks.pourcent(it)} %)" }.toTypedArray(), l.indexOf(angleStick(a, side))) { d, i -> d.dismiss(); changerAngle(a, side, l[i]) }
        .setNegativeButton("Fermer", null).show()
}

private fun MainActivity.changerAngle(a: AnglesSticks.Angle, side: Int, v: Int) {
    if (v == angleStick(a, side)) return
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    if (a !== AnglesSticks.DEPART && a !== AnglesSticks.RETOUR && degresActif(side) != null) poserDegres(side, DegresFoot.AUCUN)   // 9.0 : un angle choisi à la main remplace le préréglage
    if (a === AnglesSticks.DEPART) { if (!changerDepart(side, v)) return }
    else { getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt(AnglesSticks.cle(a, side), v).apply(); ecrireCourseGachettes() }
    noterJournal(nomStick(side), "angle : ${a.nom.lowercase()}", if (v == 0) "normale" else CourseSticks.texteDegres(v), false)
    toast("${nomStick(side)}, ${a.nom.lowercase()} : ${if (v == 0) "normale" else CourseSticks.texteDegres(v)}")
    rebuildKeepScroll()
}

/** La zone de départ part tout de suite dans la manette ; faux si elle n'est pas connectée ou pas encore lue. */
private fun MainActivity.changerDepart(side: Int, v: Int): Boolean {
    if (!scuf.ready || cfg[cfgKey(0x11, scufProfile, side)] == null) { toast("Connecte d'abord la manette"); return false }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val cle = "departNormal_$side"
    val e = p.edit().putInt(AnglesSticks.cle(AnglesSticks.DEPART, side), v)
    if (v > 0) { if (angleStick(AnglesSticks.DEPART, side) == 0) e.putInt(cle, zone16(0x11, side, 0)); e.apply(); ecrireZone16(0x11, side, 0, CourseSticks.pourcent(v)) }
    else { val avant = p.getInt(cle, 5); e.remove(cle).apply(); ecrireZone16(0x11, side, 0, avant) }
    return true
}

private fun MainActivity.toutNormal(side: Int) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    if (angleStick(AnglesSticks.DEPART, side) > 0 && !changerDepart(side, 0)) return
    val e = getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("${CourseSticks.CLE}_$side", 0)
    if (degresActif(side) != null) poserDegres(side, DegresFoot.AUCUN)
    for (a in AnglesSticks.COURBE + AnglesSticks.RETOUR) e.remove(AnglesSticks.cle(a, side))
    e.apply(); ecrireCourseGachettes()
    noterJournal(nomStick(side), "angles", "tous à la normale", false); toast("${nomStick(side)} : tout est normal"); rebuildKeepScroll()
}
