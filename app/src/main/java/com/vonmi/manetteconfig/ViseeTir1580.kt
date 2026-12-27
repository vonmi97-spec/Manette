package com.vonmi.manetteconfig

import android.content.Context

/**
 * 15.8 : la visée pendant le tir (Cyberpunk, Star Wars Outlaws). L2 tenue pour viser, puis R2 : le stick droit passe à une visée un ou deux crans plus calme.
 * Elle reste 0,5 s après le dernier appui sur R2 : coup par coup, la manette ne change pas de courbe à chaque balle.
 * 15.8 aussi : dans FC 24 et 2K26, la règle du stick droit avec L2 tenue part tout de suite. Sur ses parties, 107 appuis de L2 sur 790 et 48 sur 594 durent moins de 150 ms.
 */
internal object ViseeTir {
    val JEUX = listOf("cp2077", "swo")
    const val ID = "tq_viseetir"
    /** Durée gardée après le dernier appui sur R2. */
    const val GARDE_MS = 500L
    val NOMS = listOf("comme la visée", "plus calme", "très calme")
    /** Crans de moins que la visée ; 0 : éteint. */
    @Volatile var crans = 0
    var posee = false; var dernierR2 = 0L; var fois = 0
    fun regle(jeu: String) = "$jeu:$ID"
    fun est(regle: String?): Boolean = regle != null && regle.substringAfter(":") == ID && regle.substringBefore(":") in JEUX
    /** Un ou deux crans plus fin que la visée, jusqu'aux limites (fonction pure, testée). */
    fun niveaux(visee: Trio.Niveaux, n: Int = crans) = Trio.Niveaux(maxOf(0, visee.altitude - n), minOf(4, visee.longitude + n), maxOf(0, visee.latitude - n))
    /** Ce que la visée a vraiment : ses niveaux à elle, sinon ceux de la caméra. */
    fun visee(): Trio.Niveaux = Visee.niveaux ?: Trio.Niveaux(Altitude.niveaux.get(1), Longitude.niveaux.get(1), Latitude.niveaux.get(1))
    fun utile(jeu: String): Boolean = crans > 0 && jeu in JEUX && niveaux(visee()) != visee()
    /** Faut-il rendre la visée normale ? (fonction pure, testée) */
    fun rendre(maintenant: Long): Boolean = posee && maintenant - dernierR2 >= GARDE_MS
    fun signature(side: Int) = if (side != 1 || crans == 0) "" else "|vt$crans"
    /** Jeux où L2 agit tout de suite sur le stick droit, sans les 150 ms. */
    val L2_DIRECTE = listOf("fc24", "nba2k26")
    fun l2Directe(gachette: Int, jeu: String): Boolean = gachette == 0 && jeu.substringBefore(".") in L2_DIRECTE
}
private fun MainActivity.vtP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireViseeTir() { ViseeTir.crans = vtP().getInt("viseeTir", 0).coerceIn(0, 2) }
private fun MainActivity.regleVisee(): String? = vtP().getString("sTient_${scufProfile}_0_1", null)?.takeIf { Visee.est(it) }

/** À chaque mesure des gâchettes. */
internal fun MainActivity.suiviViseeTir() {
    val x = ViseeTir; val jeu = jeuAnticipation().substringBefore(".")
    if (!x.posee && !x.utile(jeu)) return
    val t = System.currentTimeMillis(); val visee = regleVisee()
    if (!gachetteTenue[0] || visee == null || !x.utile(jeu)) { x.posee = false; return }   // le relâchement de L2 rend déjà la caméra
    if (gachetteTenue[1]) {
        x.dernierR2 = t
        if (x.posee || modePrudent() || jeuTousEnCours || cacheGachetteActif() != null || stickAFond[1] || coupEnCours()) return
        x.posee = true; x.fois++; passeDroit = true
        demanderStick(1, x.regle(jeu), "tir pendant la visée")
    } else if (x.rendre(t)) { x.posee = false; if (!stickAFond[1]) { if (!modePrudent()) passeDroit = true; demanderStick(1, visee, "fin du tir pendant la visée") } }
}
/** Règle que le stick droit garde pendant le tir, ou null. */
internal fun MainActivity.viseeTirEnPlace(): String? = if (ViseeTir.posee && gachetteTenue[0]) ViseeTir.regle(jeuAnticipation().substringBefore(".")) else null

internal fun reglagesViseeTir(): List<ReglageStick> = ViseeTir.JEUX.map { j -> ReglageStick(j, 1, ViseeTir.ID, "Technique — Visée pendant le tir (L2 puis R2)", "precis",
    ajuste = -placeObjectif("precis"), regles = List(3) { ViseeTir.regle(j) }, formes = listOf(Curve.VISEE_LARGE), explicite = true) }

private fun MainActivity.forcesTir(n: Int): String { val j = jeuADegres()?.takeIf { it in ViseeTir.JEUX } ?: return ""; val b = degresBrutPourRegle(j, 1, TripleCamera.visee(j))?.takeIf { it.demis.isNotEmpty() } ?: return ""
    val v = ViseeTir.niveaux(ViseeTir.visee(), n); val c = DegresFoot.appliquer(HauteurSticks.regler(b, j, 1, niveaux = v), 0, v.altitude)
    return "\nforce à 5° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(10))} %, à 7° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(14))} %, à 9° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(18))} %" }
internal fun MainActivity.detailViseeTir(): String = "Pendant le tir : ${ViseeTir.NOMS[ViseeTir.crans]}\nQuand tu tiens L2 et que tu tires avec R2" +
    (if (ViseeTir.crans > 0 && !ViseeTir.utile(jeuADegres() ?: "")) "\nTa visée est déjà la plus fine : rien à changer" else "")
internal fun MainActivity.choisirViseeTir() {
    dialogue().setTitle("Stick droit : la visée pendant le tir\nL2 tenue, puis R2").setSingleChoiceItems(ViseeTir.NOMS.mapIndexed { i, t -> t.replaceFirstChar { it.uppercase() } + forcesTir(i) }.toTypedArray(), ViseeTir.crans) { d, i -> d.dismiss()
        if (jeuTousEnCours) toast("Patiente : un jeu est en train de se régler") else {
            vtP().edit().putInt("viseeTir", i).apply(); ViseeTir.crans = i; ViseeTir.posee = false; main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
            noterJournal("Stick droit", "visée pendant le tir", ViseeTir.NOMS[i], false); toast("Pendant le tir : ${ViseeTir.NOMS[i]}"); rebuildKeepScroll() }
    }.setNegativeButton("Fermer", null).show()
}
