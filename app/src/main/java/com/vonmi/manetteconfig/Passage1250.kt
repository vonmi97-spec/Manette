package com.vonmi.manetteconfig

/**
 * 12.5 : la hauteur et la fermeté changent les degrés du préréglage, mais trois courbes du même stick ne suivaient pas : le départ rapide (courbe d'or), les quarts de cercle, et l'arrêt net pour la fermeté.
 * Avec un stick de 32,4 mm « ultra ferme », le départ rapide rendait d'un coup 41 % là où le préréglage donne 37 %, puis 80 % là où il est déjà au maximum : la vitesse sautait à chaque départ.
 * Elles passent maintenant par le même chemin que le préréglage : ce que le pouce faisait à un angle, il le fait à l'angle adapté.
 */
internal object Passage {
    private val CLES = listOf(25, 50, 75, 98)
    private fun reperes(d: Map<Int, Int>) = listOf(0.0) + CLES.map { d.getValue(it) * 50.0 / CourseSticks.ANGLE_MAX } + 100.0
    private fun suivre(x: Double, de: List<Double>, vers: List<Double>): Double { if (x <= 0.0) return 0.0; if (x >= 100.0) return 100.0; val i = (1 until de.size).first { x <= de[it] }; val l = de[i] - de[i - 1]; return if (l <= 0.0) vers[i] else vers[i - 1] + (vers[i] - vers[i - 1]) * (x - de[i - 1]) / l }
    fun utile(brut: Map<Int, Int>?, regle: Map<Int, Int>?) = brut != null && regle != null && brut.size == 4 && regle.size == 4 && brut != regle
    /** Une courbe faite pour les degrés d'origine, donnée pour les degrés en place (fonction pure, testée). */
    fun transporter(p: List<Pair<Int, Int>>, brut: Map<Int, Int>, regle: Map<Int, Int>): List<Pair<Int, Int>> { if (!utile(brut, regle) || p.size != 11) return p; val b = reperes(brut); val r = reperes(regle)
        fun lire(v: Double): Int { val a = Math.floor(v).toInt().coerceIn(0, 100); val ya = CurvePoints.at(p, a); val yb = CurvePoints.at(p, minOf(100, a + 1)); return Math.round(ya + (yb - ya) * (v - a)).toInt() }
        val xs = java.util.TreeSet(listOf(0, 100)); for ((x, _) in p) if (xs.size < 11) xs.add(Math.round(suivre(x.toDouble(), b, r)).toInt().coerceIn(0, 100))
        while (xs.size < 11) { val (u, v) = xs.toList().zipWithNext().maxByOrNull { (u, v) -> v - u } ?: return p; if (v - u < 2) return p; xs.add((u + v) / 2) }
        return CurvePoints.clean(xs.map { it to lire(suivre(it.toDouble(), r, b)) }) ?: p }
    /** Un angle, en demi-degrés, passé des degrés d'origine à ceux en place (fonction pure, testée). */
    fun angle(demi: Int, brut: Map<Int, Int>, regle: Map<Int, Int>): Int = if (demi <= 0 || !utile(brut, regle)) demi else Math.round(suivre(demi * 50.0 / CourseSticks.ANGLE_MAX, reperes(brut), reperes(regle)) * CourseSticks.ANGLE_MAX / 50.0).toInt()
}
/** Le préréglage de cette technique sans hauteur ni fermeté. */
internal fun MainActivity.degresBrutPourRegle(jeu: String, side: Int, regle: String): DegresFoot.Prereglage? { val p = degresBrut(jeu, side) ?: return null
    return if (p.demis.isNotEmpty()) p else if (jeu == "nba2k26") DegresFoot.pourTechnique(regle) else DegresFoot.pourClasse(jeu, side, regle, regleStickDe(regle, side)?.action) }
internal fun MainActivity.gardeAdaptee(jeu: String, side: Int, regle: String, p: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val b = degresBrutPourRegle(jeu, side, regle)?.demis ?: return p; val r = degresPourRegle(jeu, side, regle)?.demis ?: return p; return Passage.transporter(p, b, r) }
/** Retour de l'arrêt net : par le préréglage du stick, ou par la seule hauteur s'il est automatique. */
internal fun MainActivity.retourAdapte(jeu: String?, side: Int, demi: Int): Int { val b = jeu?.let { degresBrut(it, side) }?.demis; val r = jeu?.let { degresJeu(it, side) }?.demis; return if (b != null && r != null && b.size == 4) Passage.angle(demi, b, r) else HauteurSticks.retour(side, demi) }
/** Ce qui change les degrés sans changer le nom du préréglage : à écrire de nouveau. */
internal fun signatureHauteur(side: Int): String { val x = HauteurSticks; return (if (x.de(side) == x.habitude[side] && Fermete.niveaux[side] == 0) "" else "|hf${x.de(side)},${x.habitude[side]},${x.mode[side]},${Fermete.niveaux[side]}") + Latitude.signature(side) + Longitude.signature(side) + Altitude.signature(side) + AmplitudeS.signature(side) + NiveauxReguliers.signature() + LacherLourd.signature(side) + Sgl.signature(side) + Visee.signature(side) + TirAPart.signature(side) + DribbleDeux.signature(side) + ViseeTir.signature(side) + VolantAPart.signature(side) }
