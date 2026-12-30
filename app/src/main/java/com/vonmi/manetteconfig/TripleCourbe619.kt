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
 * 3.621 : les 7 jeux d'aventure aussi (calculé avec le pouce de FC 24, aucun enregistrement de ces jeux). NBA 2K26 garde sa courbe : 27 ms de gain seulement.
 * Inclinaison : 0,4 s sous 75 % de course ; une poussée franche passe 65 % en 181 ms (272 au plus 9 fois sur 10), elle n'est pas coupée en route.
 */
internal object TripleCourbe {
    /** 3.621 : leur courbe de base part déjà plus tôt que « Départ net » (20 % de sortie à 7 % de course) : elle reste, la conduite s'ajoute. */
    val SANS_DEPART = listOf("cp2077", "horizon")
    val JEUX = listOf("fc24") + ArretNet.AVENTURE
    const val CENTRE = 0.20f
    const val INCLINE_MAX = 0.75f
    const val INCLINE_MS = 400L
    @Volatile private var actifs: Set<String> = JEUX.toSet()
    var incline = 0L; var demande = 0L
    fun lire(pref: (String) -> Boolean) { actifs = JEUX.filter { pref("tripleCourbe_$it") }.toSet() }
    fun actif(jeu: String): Boolean = jeu in actifs
    /** Réglage de base du stick gauche dans ce jeu : le seul que la triple courbe remplace. */
    fun base(jeu: String): String = if (jeu == "fc24") "fc24:c_fc24postes" else if (jeu == "nba2k26") "nba2k26:c_$PACK_COMPLET" else "$jeu:${TECHNIQUE_DEFAUT.getValue(jeu to 0)}__complet"
    fun depart(jeu: String): String = if (jeu in SANS_DEPART) base(jeu) else "$jeu:tq_departnet"
    fun conduite(jeu: String): String = "$jeu:tq_conduite"
    /** Règle réellement posée quand on demande le réglage de base (fonction pure, testée). */
    fun choisir(id: String, amplitude: Float): String {
        val jeu = id.substringBefore(":")
        if (DoubleLarge.large(jeu) && id == base(jeu)) return DoubleLarge.base(jeu)   // 3.628
        return if (!actif(jeu) || id != base(jeu)) id else if (amplitude < CENTRE) depart(jeu) else conduite(jeu)
    }
}

/** Courbes faites pour une règle précise : elles ne remplacent jamais une courbe retirée. */
internal val COURBES_DE_REGLE = setOf(Curve.FLECHE_NETTE, Curve.ARRET_NET, Curve.CAMERA_NETTE, Curve.DEPART_NET, Curve.CONDUITE, Curve.VOLANT, Curve.ARRET_NET_VIF, Curve.CAMERA_LARGE, Curve.VISEE_LARGE, Curve.FREIN_LARGE, Curve.ACCEL_LARGE,
    Curve.DISCRETE_LARGE, Curve.VOLANT_PLUIE, Curve.FREIN_PLUIE, Curve.ACCEL_PLUIE, Curve.LARGE, Curve.ARRET_LARGE, Curve.LACHER_IMMEDIAT, Curve.DEPART_OR_NBA, Curve.DEPART_OR_FC24, Curve.QUART_NET)

internal fun reglagesTripleCourbe(): List<ReglageStick> = TripleCourbe.JEUX.flatMap { j ->
    val objectif = if (j == "fc24") "reactif" else objectifDeBase(j, 0)
    listOf(Triple(TripleCourbe.depart(j), "Départ net (stick gauche au repos)", Curve.DEPART_NET), Triple(TripleCourbe.conduite(j), "Conduite (stick gauche incliné)", Curve.CONDUITE))
        .filter { it.first != TripleCourbe.base(j) }
        .map { (cle, nom, courbe) -> ReglageStick(j, 0, cle.substringAfter(":"), "Technique — $nom", objectif, ajuste = -placeObjectif(objectif), regles = List(3) { cle },
            formes = listOf(courbe), explicite = true, forme = if (j == "fc24") formeCree("fc24", 0, "fc24postes", "reactif") else null) }
}

/** À chaque position reçue : départ quand le stick est revenu au centre, conduite quand il reste incliné. */
internal fun MainActivity.suiviTripleCourbe() {
    val jeu = jeuAnticipation().substringBefore(".")
    if (!(TripleCourbe.actif(jeu) || DoubleLarge.large(jeu)) || modePrudent() || !scuf.ready || jeuTousEnCours || bancActif) return
    val a = stickAmplitude[0]; val t = System.currentTimeMillis()
    if (a >= TripleCourbe.CENTRE && a < AnneauGauche.course(TripleCourbe.INCLINE_MAX)) { if (TripleCourbe.incline == 0L) TripleCourbe.incline = t } else TripleCourbe.incline = 0L
    val centre = a < TripleCourbe.CENTRE
    val conduite = TripleCourbe.incline != 0L && t - TripleCourbe.incline >= TripleCourbe.INCLINE_MS
    if ((!centre && !conduite) || stickAFond[0] || t - TripleCourbe.demande < 300L) return
    val base = TripleCourbe.base(jeu)
    val enPlace = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_0", null)
    // Seulement entre les courbes de base : une règle de gâchette ou du stick droit reste en place
    if (enPlace != base && enPlace != TripleCourbe.depart(jeu) && enPlace != TripleCourbe.conduite(jeu) && enPlace != DoubleLarge.base(jeu)) return
    if (enPlace == TripleCourbe.choisir(base, a) || regleEncoreTenue(0).let { it != null && it != base }) return
    TripleCourbe.demande = t
    demanderStick(0, base, if (centre) "stick gauche au centre : départ" else "stick gauche incliné : conduite")
}

internal fun MainActivity.tripleCourbeVues(g: JeuReglage): List<View> {
    val sansDepart = g.id in TripleCourbe.SANS_DEPART
    return listOf(
        switchRow("3️⃣ Triple courbe du stick gauche : départ vif, conduite dosée, arrêt net", TripleCourbe.actif(g.id)) { c -> changerTripleCourbe(g, c) },
        body((if (sansDepart) "Au repos, le départ vif du jeu reste." else "Au repos, la course part dès le début du geste.") +
            " Stick incliné, la vitesse se dose. À fond, c'est l'arrêt net (interrupteur suivant). Éteint : l'ancienne courbe.")
    )
}

internal fun MainActivity.changerTripleCourbe(g: JeuReglage, on: Boolean) {
    val actif = jeuReglageActif(g, scufProfile)
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean("tripleCourbe_${g.id}", on).apply()
    TripleCourbe.lire { p.getBoolean(it, true) }
    noterJournal("Stick gauche", "triple courbe", "${g.nom} : ${if (on) "allumée" else "coupée, courbe d'avant"}", false)
    if (actif && !scuf.ready) jeuReglageAvecPack(g, packChoisi(g)) else if (actif) demanderStick(0, regleEncoreTenue(0) ?: TripleCourbe.base(g.id), "triple courbe changée")
    rebuildKeepScroll()
}
