package com.vonmi.manetteconfig

import android.content.Context

/**
 * 15.4 : le stick droit en deux. La caméra garde altitude, longitude et latitude du stick droit ; la visée (règle posée quand la gâchette de visée est tenue) peut avoir les siennes.
 * Avant, avec un préréglage fixe, la règle de visée s'écrivait avec exactement la même courbe que la caméra. Aucun envoi de plus : c'est la courbe de cette même règle qui change.
 */
internal object Visee {
    /** Null : comme la caméra. */
    @Volatile var niveaux: Trio.Niveaux? = null
    /**
     * 19.3 : visée précise. La visée recevait toute la fermeté du stick droit, puis « fine » par-dessus : presque rien jusqu'à 14 ou 16°, puis tout en 5°. Ici elle a sa propre courbe, sans fermeté, latitude, longitude ni altitude :
     * la force part de presque rien au bord de la zone morte et monte sans à-coup jusqu'au bord. La zone, elle, reste celle du stick : la changer stick poussé est ce qui bloquait la manette.
     */
    const val CLE_PRECISE = "viseePrecise"; @Volatile var precise = false; const val FIN = 91
    /** [zone] : zone morte du stick, en % (fonction pure, testée). */
    fun courbe(zone: Int, cran: Int = ViseeSeule.DEPART): List<Pair<Int, Int>> { val z = zone.coerceIn(2, 30); return listOf(0 to 0, z to 1) + (1..8).map { i -> z + (FIN - z) * i / 8 to Math.round(98 * Math.pow(i / 8.0, ViseeSeule.exposant(cran))).toInt() } + (100 to 100) }
    /** La courbe précise pour cette règle, null : comme avant (fonction pure, testée). */
    fun precisePour(jeu: String?, regle: String?): List<Pair<Int, Int>>? = if (ViseeAPart.actif && jeu != null && jeu in ViseeAPart.JEUX && est(regle)) ViseeSouple.courbe(3, (ViseeSeule.cran(jeu).coerceAtLeast(0) + 1 + ViseeLente.de(jeu)).coerceIn(1, 10), 1f, GyroDur.etage(jeu)) else if (precise && jeu != null && jeu != "f1" && est(regle)) DeclicVisee.pour(EffetGyro.approche(jeu, regle, AntiRebond.zonePour(1, jeu), ViseeSeule.cran(jeu)), jeu) else null
    val FINE = Trio.Niveaux(1, 3, 1); val TRES_FINE = Trio.Niveaux(0, 4, 0)
    private val TECHNIQUES = setOf("tq_camvisee", "tq_arc", "tq_fusil", "tq_pistolet", "tq_blaster")
    /** Cette règle du stick droit est-elle une visée ? (fonction pure, testée) */
    fun est(regle: String?): Boolean = regle != null && ":" in regle && regle.substringAfter(":").substringBefore("__") in TECHNIQUES
    /** Les niveaux qui agissent pour cette règle, ou null : ceux de la caméra (fonction pure, testée). */
    fun pour(side: Int, jeu: String?, regle: String?): Trio.Niveaux? = if (side == 0 && VolantAPart.est(regle)) VolantAPart.niveaux() else if (side == 1 && ViseeTir.est(regle)) ViseeTir.niveaux(ViseeTir.visee()) else if (side == 1 && jeu != null && jeu != "f1" && est(regle)) niveaux else null
    /**
     * 15.5 : la visée plus tôt. L2 était vue tenue à 35 % de sa force, puis, sans profil prêt, l'appli attendait encore 150 ms avant d'écrire.
     * Sur ses parties (FC 24, NBA 2K26, Dragon Age), 15 % est atteint environ 30 ms avant 35 %, et un appui sur dix seulement dure moins de 150 ms.
     * R2 (Dragon Age) garde l'attente : huit appuis sur dix y sont des coups brefs.
     */
    const val SEUIL = 0.15f
    fun rapide(gachette: Int, regle: String?): Boolean = gachette == 0 && est(regle)
    fun seuil(rapide: Boolean): Float = if (rapide) SEUIL else 0.35f
    /** Temps mesurés entre l'appui vu et la fin de l'écriture. */
    var fois = 0; var totalMs = 0L
    fun mesure(): String? = if (fois == 0) null else "en place en ${totalMs / fois} ms ($fois fois, sans profil prêt)"
    fun signature(side: Int) = if (side != 1) "" else (if (ViseeAPart.actif) "|va" + ViseeSeule.signature() + ViseeLente.signature() else "") + (niveaux?.let { "|vi${it.ecrire()}" } ?: "") + (if (precise) "|vp${AntiRebond.zone(1)}${if (AntiRebond.selonJeu) "j" else ""}${ViseeSeule.signature()}${EffetGyro.signature()}${DeclicVisee.signature()}${ViseeLente.signature()}" else "")
    fun nom(n: Trio.Niveaux?) = when (n) { null -> "comme la caméra"; FINE -> "fine"; TRES_FINE -> "très fine"; else -> "à ta façon : ${n.texte()}" }
}
private fun MainActivity.viP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireVisee() { Visee.niveaux = Trio.Niveaux.lire(viP().getString("viseeDroit", null)); Visee.precise = viP().getBoolean(Visee.CLE_PRECISE, false); lireViseeSeule(); lireDeclicVisee(); lireEffetGyro(); lirePoseSport(); lireTirAPart(); lireDribbleDeux(); lireDeuxEtages(); lireAmplitude(); lirePresetsNeufs(); lireLacherLourd(); lireLacherL2(); lireSgl(); lirePalettesPretes(); lireViseeTir(); lireVolantAPart(); preparerTout() }
internal fun MainActivity.viseeRapide(s: Int): Boolean = s == 0 && !modePrudent() && Visee.rapide(s, viP().getString("sTient_${scufProfile}_0_1", null))
/** 15.5 : attend la fin de l'écriture, 1 s au plus, pour la mesurer. Rien n'est envoyé. */
internal fun MainActivity.mesurerVisee(depuis: Long) {
    val ecoule = System.currentTimeMillis() - depuis
    if (ecoule > 1000L) return
    if (ecoule > 0L && fileAuto.estVide() && !calculEnAttente && scuf.inactif()) { Visee.fois++; Visee.totalMs += ecoule; return }
    main.postDelayed({ mesurerVisee(depuis) }, 5L)
}
private fun MainActivity.gachetteVisee(): Int? = jeuADegres()?.let { TripleCamera.VISEE[it] }
/** La règle de visée est-elle posée dans ce jeu ? */
private fun MainActivity.viseeEnPlace(): Boolean = gachetteVisee()?.let { Visee.est(viP().getString("sTient_${scufProfile}_${it}_1", null)) } == true
internal fun MainActivity.detailVisee(): String = "Visée : ${if (Visee.precise) "précise" else Visee.nom(Visee.niveaux)}" + (if (viseeEnPlace()) (if (Visee.precise) "\n" + detailViseeSeule() else "") + "\nQuand tu tiens ${if (gachetteVisee() == 1) "R2" else "L2"}" else "\nCe jeu n'a pas de visée à part") + (Visee.mesure()?.let { "\n${it.replaceFirstChar { c -> c.uppercase() }}" } ?: "")

private fun MainActivity.poserPrecise() { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    viP().edit().putBoolean(Visee.CLE_PRECISE, true).apply(); Visee.precise = true; oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); noterJournal("Stick droit", "visée à part", "précise", false); toast("Visée : précise"); rebuildKeepScroll() }
/** Force à 5°, 9° et 15° avec la visée précise. */
private fun MainActivity.forcesPrecise(): String = "\n" + detailViseeSeule() + Visee.courbe(AntiRebond.zonePour(1, jeuADegres()), ViseeSeule.cran(jeuADegres())).let { c -> "\nforce à 5° : ${CurvePoints.at(c, CourseSticks.pourcent(10))} %, à 9° : ${CurvePoints.at(c, CourseSticks.pourcent(18))} %, à 15° : ${CurvePoints.at(c, CourseSticks.pourcent(30))} %" }
private fun MainActivity.poserVisee(n: Trio.Niveaux?) { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val e = viP().edit(); if (n == null) e.remove("viseeDroit") else e.putString("viseeDroit", n.ecrire()); e.putBoolean(Visee.CLE_PRECISE, false).apply(); Visee.precise = false; Visee.niveaux = n; main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
    noterJournal("Stick droit", "visée à part", Visee.nom(n), false); toast("Visée : ${Visee.nom(n)}"); rebuildKeepScroll() }

/** Force à 3°, 5° et 7° avec ces niveaux, pour le jeu en cours. */
private fun MainActivity.forces(n: Trio.Niveaux?): String { val j = jeuADegres() ?: return ""; val r = viP().getString("sTient_${scufProfile}_${gachetteVisee() ?: 0}_1", null)?.takeIf { Visee.est(it) } ?: "$j:tq_camvisee"
    val b = degresBrutPourRegle(j, 1, r)?.takeIf { it.demis.isNotEmpty() } ?: return ""; val p = HauteurSticks.regler(b, j, 1, niveaux = n); val c = DegresFoot.appliquer(p, 0, n?.altitude ?: Altitude.pour(1, j))
    return "\nforce à 3° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(6))} %, à 5° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(10))} %, à 7° : ${CurvePoints.atLisse(c, CourseSticks.pourcent(14))} %" }

internal fun MainActivity.choisirVisee() { val x = Visee; val l = listOf(null, x.FINE, x.TRES_FINE); val ici = x.niveaux
    dialogue().setTitle("Stick droit : la visée\nQuand tu tiens ${if (gachetteVisee() == 1) "R2" else "L2"}").setSingleChoiceItems(arrayOf("Comme la caméra${forces(null)}", "Fine${forces(x.FINE)}", "Très fine${forces(x.TRES_FINE)}", "À ta façon\naltitude, longitude et latitude de la visée", "Précise\nsa propre courbe, sans la fermeté : la force monte sans à-coup${forcesPrecise()}"), if (x.precise) 4 else l.indexOf(ici).let { if (it < 0) 3 else it }) { d, i -> d.dismiss()
        if (i < 3) poserVisee(l[i]) else if (i == 4) poserPrecise() else viseeAMaFacon() }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.viseeAMaFacon() { val n = Visee.niveaux ?: Trio.Niveaux(Altitude.niveaux.get(1), Longitude.niveaux.get(1), Latitude.niveaux.get(1))
    dialogue().setTitle("La visée, à ta façon").setItems(arrayOf("Altitude, le début : ${Altitude.NOMS[n.altitude]}", "Longitude, le milieu : ${Longitude.NOMS[n.longitude]}", "Latitude, la fin : ${Latitude.NOMS[n.latitude]}")) { _, q ->
        val noms = listOf(Altitude.NOMS, Longitude.NOMS, Latitude.NOMS)[q]; fun avec(k: Int) = when (q) { 0 -> n.copy(altitude = k); 1 -> n.copy(longitude = k); else -> n.copy(latitude = k) }
        dialogue().setTitle("Visée : ${listOf("altitude", "longitude", "latitude")[q]}").setSingleChoiceItems(noms.mapIndexed { k, t -> t.replaceFirstChar { it.uppercase() } + forces(avec(k)) }.toTypedArray(), listOf(n.altitude, n.longitude, n.latitude)[q]) { d, k -> d.dismiss(); poserVisee(avec(k)) }.setNegativeButton("Fermer", null).show()
    }.setNegativeButton("Fermer", null).show() }
