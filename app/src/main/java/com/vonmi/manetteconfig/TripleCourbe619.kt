package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.619 : FC 24, triple courbe du stick gauche. L'ancienne courbe de base ne donnait 20 % de sortie qu'à 61 % de course : le joueur partait tard.
 *   au centre                 → départ net (20 % de sortie dès 15 % de course) ;
 *   incliné sans aller au bord → conduite (vitesse facile à doser) ;
 *   à fond depuis 0,4 s       → arrêt net (3.615).
 * Les règles de L2, R2 et du stick droit gardent la main ; la triple courbe remplace seulement le réglage de base du pack.
 * Calculé sur 116 départs francs (22/12/2026, trois parties) : 20 % de course passés à 50 ms, 15 % à 35 ms, 60 % à 167 ms (médianes).
 * Inclinaison : 0,4 s sous 75 % de course ; une poussée franche passe 65 % en 181 ms (272 au plus 9 fois sur 10), elle n'est pas coupée en route.
 */
internal object TripleCourbe {
    @Volatile var actif = true
    const val BASE = "fc24:c_fc24postes"
    const val DEPART = "fc24:tq_departnet"
    const val CONDUITE = "fc24:tq_conduite"
    const val CENTRE = 0.20f
    const val INCLINE_MAX = 0.75f
    const val INCLINE_MS = 400L
    var incline = 0L; var demande = 0L
    /** Règle réellement posée quand on demande le réglage de base (fonction pure, testée). */
    fun choisir(id: String, amplitude: Float): String = if (!actif || id != BASE) id else if (amplitude < CENTRE) DEPART else CONDUITE
}

/** Courbes faites pour une règle précise : elles ne remplacent jamais une courbe retirée. */
internal val COURBES_DE_REGLE = setOf(Curve.FLECHE_NETTE, Curve.ARRET_NET, Curve.CAMERA_NETTE, Curve.DEPART_NET, Curve.CONDUITE, Curve.VOLANT)

internal fun reglagesTripleCourbe(): List<ReglageStick> = listOf(
    Triple(TripleCourbe.DEPART, "Départ net (stick gauche au repos)", Curve.DEPART_NET), Triple(TripleCourbe.CONDUITE, "Conduite (stick gauche incliné)", Curve.CONDUITE)
).map { (cle, nom, courbe) -> ReglageStick("fc24", 0, cle.substringAfter(":"), "Technique — $nom", "reactif", ajuste = -placeObjectif("reactif"), regles = List(3) { cle },
    formes = listOf(courbe), explicite = true, forme = formeCree("fc24", 0, "fc24postes", "reactif")) }

/** À chaque position reçue : départ quand le stick est revenu au centre, conduite quand il reste incliné. */
internal fun MainActivity.suiviTripleCourbe() {
    if (!TripleCourbe.actif || !jeuAnticipation().startsWith("fc24") || modePrudent() || !scuf.ready || jeuTousEnCours || bancActif) return
    val a = stickAmplitude[0]; val t = System.currentTimeMillis()
    if (a >= TripleCourbe.CENTRE && a < TripleCourbe.INCLINE_MAX) { if (TripleCourbe.incline == 0L) TripleCourbe.incline = t } else TripleCourbe.incline = 0L
    val centre = a < TripleCourbe.CENTRE
    val conduite = TripleCourbe.incline != 0L && t - TripleCourbe.incline >= TripleCourbe.INCLINE_MS
    if ((!centre && !conduite) || stickAFond[0] || t - TripleCourbe.demande < 300L) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val enPlace = p.getString("valeurStick_${scufProfile}_0", null)
    // Seulement entre les courbes de base : une règle de gâchette ou du stick droit reste en place
    if (enPlace != TripleCourbe.BASE && enPlace != TripleCourbe.DEPART && enPlace != TripleCourbe.CONDUITE) return
    if (enPlace == TripleCourbe.choisir(TripleCourbe.BASE, a) || regleEncoreTenue(0) != null) return
    TripleCourbe.demande = t
    demanderStick(0, TripleCourbe.BASE, if (centre) "stick gauche au centre : départ" else "stick gauche incliné : conduite")
}

internal fun MainActivity.tripleCourbeVues(g: JeuReglage): List<View> = listOf(
    switchRow("3️⃣ Triple courbe du stick gauche : départ vif, conduite dosée, arrêt net", TripleCourbe.actif) { c -> changerTripleCourbe(g, c) },
    body("Au repos, la course part dès le début du geste. Stick incliné, la vitesse se dose. À fond, c'est l'arrêt net (interrupteur suivant). Éteint : l'ancienne courbe précise.")
)

internal fun MainActivity.changerTripleCourbe(g: JeuReglage, on: Boolean) {
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && (!scuf.ready || jeuTousEnCours)) { toast("Connecte d'abord la manette et attends la fin du réglage"); rebuildKeepScroll(); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean("tripleCourbe_fc24", on).apply()
    TripleCourbe.actif = on
    noterJournal("Stick gauche", "triple courbe", if (on) "allumée" else "coupée : courbe précise d'avant", false)
    if (actif) demanderStick(0, regleEncoreTenue(0) ?: TripleCourbe.BASE, "triple courbe changée")
    rebuildKeepScroll()
}
