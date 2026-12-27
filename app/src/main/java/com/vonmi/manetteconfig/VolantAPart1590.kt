package com.vonmi.manetteconfig

import android.content.Context

/**
 * 15.9 : le volant à part (Cyberpunk, Star Wars Outlaws). R2 tenue plus d'une seconde sans L2 : le joueur roule, le stick gauche prend une courbe de volant.
 * Il la garde quand on lâche les gaz ou qu'on freine dans un virage, et la rend 3 s après le dernier appui sur R2.
 * Aucune partie de ces jeux n'est enregistrée : la durée d'une seconde est un choix, pas une mesure.
 */
internal object VolantAPart {
    val JEUX = listOf("cp2077", "swo")
    const val ID = "tq_volantapart"
    const val ROULE_MS = 1000L; const val GARDE_MS = 3000L
    val NOMS = listOf("comme à pied", "doux", "très doux")
    @Volatile var niveau = 0
    var pose = false; var appuiDepuis = 0L; var dernierGaz = 0L; var fois = 0
    val DEGRES = DegresFoot.Prereglage("volant", "Volant", "doux : garder sa trajectoire", mapOf(25 to 15, 50 to 27, 75 to 37, 98 to 42))
    fun regle(jeu: String) = "$jeu:$ID"
    fun est(regle: String?): Boolean = regle != null && regle.substringAfter(":") == ID && regle.substringBefore(":") in JEUX
    fun niveaux(n: Int = niveau) = if (n >= 2) Trio.Niveaux(1, 3, 0) else Trio.Niveaux(2, 2, 1)
    fun actif(jeu: String): Boolean = niveau > 0 && jeu in JEUX
    /** Une mesure des gâchettes : vrai si le joueur roule (fonction pure, testée). */
    fun roule(l2: Boolean, r2: Boolean, t: Long): Boolean {
        if (r2) { dernierGaz = t; if (appuiDepuis == 0L || (l2 && !pose)) appuiDepuis = t } else appuiDepuis = 0L
        return if (pose) t - dernierGaz < GARDE_MS else r2 && !l2 && t - appuiDepuis >= ROULE_MS
    }
    fun oublier() { pose = false; appuiDepuis = 0L; dernierGaz = 0L }
    fun signature(side: Int) = if (side != 0 || niveau == 0) "" else "|vo$niveau"
}
private fun MainActivity.voP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireVolantAPart() { VolantAPart.niveau = voP().getInt("volantAPart", 0).coerceIn(0, 2); TirAPart.gachettes = voP().getInt("tirAPartG", 0).coerceIn(0, 3) }

/** À chaque mesure des gâchettes. */
internal fun MainActivity.suiviVolantAPart() {
    val x = VolantAPart; val jeu = jeuAnticipation().substringBefore(".")
    if (!x.actif(jeu) || modePrudent()) { if (x.pose || x.appuiDepuis != 0L) x.oublier(); return }
    if (jeuTousEnCours) return
    val roule = x.roule(gachetteTenue[0], gachetteTenue[1], System.currentTimeMillis())
    if (roule == x.pose) return
    if (roule) { x.fois++; demanderStick(0, x.regle(jeu), "R2 tenue : volant"); x.pose = true }
    else { x.pose = false; retourStick(0)?.let { demanderStick(0, it, "fin de la conduite") } }
}
/** Le volant est en place : rien d'autre ne s'écrit sur le stick gauche (fonction pure). */
internal fun volantGarde(side: Int, demande: String): Boolean = side == 0 && VolantAPart.pose && !VolantAPart.est(demande)

internal fun reglagesVolantAPart(): List<ReglageStick> = VolantAPart.JEUX.map { j -> val o = objectifDeBase(j, 0)
    ReglageStick(j, 0, VolantAPart.ID, "Technique — Volant à part (R2 tenue plus d'une seconde)", o, ajuste = -placeObjectif(o), regles = List(3) { VolantAPart.regle(j) }, formes = listOf(Curve.CONDUITE), explicite = true) }

internal fun MainActivity.degresVolantAPart(jeu: String, n: Int): DegresFoot.Prereglage = HauteurSticks.regler(VolantAPart.DEGRES, jeu, 0, niveaux = VolantAPart.niveaux(n))
private fun MainActivity.forcesVolant(n: Int): String { val j = jeuADegres()?.takeIf { it in VolantAPart.JEUX } ?: return ""
    val c = if (n == 0) degresPourRegle(j, 0, TripleCourbe.base(j))?.let { DegresFoot.appliquer(it, 0, Altitude.pour(0, j)) } ?: return "" else DegresFoot.appliquer(degresVolantAPart(j, n), 0, VolantAPart.niveaux(n).altitude)
    return "\nforce à 5° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(10))} %, à 7° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(14))} %, à 9° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(18))} %" }
internal fun MainActivity.detailVolantAPart(): String = "Au volant : ${VolantAPart.NOMS[VolantAPart.niveau]}\nR2 tenue plus d'une seconde, sans L2"
internal fun MainActivity.choisirVolantAPart() {
    dialogue().setTitle("Stick gauche : le volant à part\nVoiture, moto, speeder").setSingleChoiceItems(VolantAPart.NOMS.mapIndexed { i, t -> t.replaceFirstChar { it.uppercase() } + forcesVolant(i) }.toTypedArray(), VolantAPart.niveau) { d, i -> d.dismiss()
        if (jeuTousEnCours) toast("Patiente : un jeu est en train de se régler") else {
            voP().edit().putInt("volantAPart", i).apply(); VolantAPart.niveau = i; VolantAPart.oublier(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
            noterJournal("Stick gauche", "volant à part", VolantAPart.NOMS[i], false); toast("Au volant : ${VolantAPart.NOMS[i]}"); rebuildKeepScroll() }
    }.setNegativeButton("Fermer", null).show()
}
/** 15.9 : le tir à part avec une gâchette tenue. */
internal fun MainActivity.choisirTirGachettes() {
    dialogue().setTitle("Le tir à part, avec une gâchette").setSingleChoiceItems(TirAPart.NOMS_GACHETTES.map { it.replaceFirstChar { c -> c.uppercase() } }.toTypedArray(), TirAPart.gachettes) { d, i -> d.dismiss()
        voP().edit().putInt("tirAPartG", i).apply(); TirAPart.gachettes = i
        noterJournal("Stick droit", "tir à part, gâchettes", TirAPart.NOMS_GACHETTES[i], false); toast("Tir à part : ${TirAPart.NOMS_GACHETTES[i]}"); rebuildKeepScroll()
    }.setNegativeButton("Fermer", null).show()
}
