package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.615 : FC 24, double courbe du stick gauche. Au départ et pour doser, le stick garde ses courbes. Poussé à fond depuis 0,4 s, il passait à une courbe très vive
 * (la moitié de la sortie dès 20 % de course) : au retour du pouce, le jeu voyait la course presque jusqu'au centre. Il passe maintenant à l'arrêt net :
 * 100 % au-dessus de 60 % de course, presque rien sous 35 %.
 * Enregistrement de FC 24 du 22/12/2026 (47 arrêts, 100 creux sans arrêt) : le pouce met 215 ms à repasser sous 15 % et 125 ms à repasser sous 50 % ;
 * 3 creux sur 4 restent au-dessus de 60 % : la course n'y est pas coupée.
 *
 * 3.616 : jeux d'aventure aussi (aucun enregistrement de ces jeux : rien n'y est mesuré).
 * Stick gauche : la même courbe. Stick droit : après un grand mouvement de caméra, une courbe fine jusqu'à la moitié de la course, 100 % dès 80 % ;
 * la caméra se pose plus tôt et la fin du mouvement reste dosable.
 * 3.617 : NBA 2K26 au stick gauche (pouce mesuré : gain d'environ 25 ms) ; KCD2 et FC 24 au stick droit, seulement quand il est tenu à fond : un geste bref
 * finit avant que la courbe change. À fond, toutes les directions donnent 100 % : la courbe propre à chaque direction n'y changeait que le retour.
 * 3.622 : FC 24, arrêt plus rapide (100 % au-dessus de 70 % de course, presque rien sous 45 %). Calculé sur 86 min, 87 arrêts : vu en 108 ms au lieu de 132 ;
 * en échange 56 creux sur 239 passent sous 80 % de sortie au lieu de 43. Interrupteur « arretVif_fc24 ».
 * L'objectif (donc la sensibilité et la forme) est celui de la technique de base du jeu, et 100 % reste 100 % : rien ne change tant que le stick est à fond.
 */
internal object ArretNet {
    val AVENTURE = listOf("cp2077", "swo", "horizon", "got", "w3", "dav", "kcd2")
    val GAUCHE = listOf("fc24", "nba2k26") + AVENTURE
    val CAMERA = AVENTURE
    val DROITE = CAMERA + "fc24"
    const val REGLAGE = "tq_arretnet"
    const val REGLAGE_VIF = "tq_arretvif"
    const val PREF_VIF = "arretVif_fc24"
    @Volatile var vif = true
        private set
    const val REGLAGE_CAMERA = "tq_cameranette"
    const val REGLAGE_GESTE = "tq_gestenet"
    @Volatile private var gauche: Set<String> = GAUCHE.toSet()
    @Volatile private var camera: Set<String> = DROITE.toSet()
    fun lire(pref: (String) -> Boolean) { gauche = GAUCHE.filter { pref("arretNet_$it") }.toSet(); camera = DROITE.filter { pref("cameraNette_$it") }.toSet(); vif = pref(PREF_VIF) }
    /** Stick à fond sur sa courbe nette : ces demandes ne changeraient rien en main (100 % partout) et la feraient partir (fonction pure, testée).
     *  Stick droit : L2 et R2 passent toujours, elles changent aussi la sensibilité de la visée. */
    fun garde(jeu: String, side: Int, id: String, raison: String): Boolean = regle(jeu, side).let { it != null && it != id } &&
        (if (side == 0) raison.startsWith("tenue de ") || raison.startsWith("relâchement de ") else raison.startsWith("stick droit vers"))
    fun actif(jeu: String, side: Int): Boolean = jeu in (if (side == 0) gauche else camera)
    /** Règle « à fond » de ce stick, ou null si la double courbe est coupée ou pas prévue. */
    fun regle(jeu: String, side: Int): String? = if (actif(jeu, side)) "$jeu:${if (side == 0) (if (DoubleLarge.actif(jeu)) DoubleLarge.arret(jeu).substringAfter(":") else if (jeu == "fc24" && vif) REGLAGE_VIF else REGLAGE) else if (jeu == "fc24") (if (GesteImmediat.actif(jeu)) GesteImmediat.regle(jeu).substringAfter(":") else REGLAGE_GESTE) else REGLAGE_CAMERA}" else null
}

internal fun objectifDeBase(jeu: String, side: Int): String = TECHNIQUES_JEUX.first { it.jeu == jeu && it.element == side && it.id == TECHNIQUE_DEFAUT.getValue(jeu to side) }.base

/** La place opposée annule celle de l'objectif : la courbe est appliquée telle quelle. */
private fun reglageNet(jeu: String, side: Int, id: String, nom: String, base: String, courbe: Curve, forme: Int?): ReglageStick =
    ReglageStick(jeu, side, id, nom, base, ajuste = -placeObjectif(base), regles = List(3) { "$jeu:$id" }, formes = listOf(courbe), explicite = true, forme = forme)

/** 3.622 : la variante plus rapide de FC 24. */
internal fun reglageArretVif(): ReglageStick =
    reglageNet("fc24", 0, ArretNet.REGLAGE_VIF, "Technique — Arrêt net rapide (stick gauche lancé à fond)", "reactif", Curve.ARRET_NET_VIF, formeCree("fc24", 0, "fc24postes", "reactif"))

internal fun reglagesArretNet(): List<ReglageStick> =
    listOf(reglageNet("fc24", 0, ArretNet.REGLAGE, "Technique — Arrêt net (stick gauche lancé à fond)", "reactif", Curve.ARRET_NET, formeCree("fc24", 0, "fc24postes", "reactif")),
        reglageNet("fc24", 1, ArretNet.REGLAGE_GESTE, "Technique — Geste net (stick droit tenu à fond)", "reactif", Curve.ARRET_NET, formeCree("fc24", 1, "fc24postes", "reactif")),
        reglageNet("nba2k26", 0, ArretNet.REGLAGE, "Technique — Arrêt net (stick gauche lancé à fond)", "equilibre", Curve.ARRET_NET, formeCree("nba2k26", 0, PACK_COMPLET, "equilibre"))) +
    ArretNet.AVENTURE.map { reglageNet(it, 0, ArretNet.REGLAGE, "Technique — Arrêt net (stick gauche lancé à fond)", objectifDeBase(it, 0), Curve.ARRET_NET, null) } +
    ArretNet.CAMERA.map { reglageNet(it, 1, ArretNet.REGLAGE_CAMERA, "Technique — Caméra nette (après un grand mouvement)", objectifDeBase(it, 1), Curve.CAMERA_NETTE, null) }

internal fun MainActivity.arretNetVues(g: JeuReglage): List<View> = listOf<View>(
    switchRow(if (g.id == "fc24" || g.id == "nba2k26") "🛑 Arrêt net : le joueur lancé s'arrête plus tôt quand tu lâches le stick gauche" else "🛑 Arrêt net : le personnage lancé s'arrête plus tôt quand tu lâches le stick gauche", ArretNet.actif(g.id, 0)) { c -> changerArretNet(g, 0, c) },
    body("Seulement après ${if (DoubleLarge.actif(g.id)) (if (g.id == "nba2k26") "0,3" else "0,2") else "0,4"} s de course à fond. Pour ralentir sans t'arrêter, garde le stick au-dessus des trois quarts. Éteint : la courbe d'avant.")
) + (if (g.id == "fc24" && ArretNet.actif("fc24", 0) && !DoubleLarge.actif("fc24")) listOf<View>(
    switchRow("⚡ Arrêt encore plus rapide", ArretNet.vif) { c -> changerArretVif(g, c) },
    body("L'arrêt est vu un peu plus tôt, mais un petit relâchement en pleine course ralentit plus vite. Éteint : l'arrêt net d'avant.")
) else emptyList()) + (if (g.id in ArretNet.DROITE) listOf<View>(
    switchRow(if (g.id == "fc24") "⚽ Geste net : le stick droit tenu à fond est vu lâché plus tôt" else "🎥 Caméra nette : elle se pose dès que le pouce revient, après un grand mouvement", ArretNet.actif(g.id, 1)) { c -> changerArretNet(g, 1, c) },
    body(if (g.id == "fc24") "Seulement quand le stick droit est tenu à fond. Les gestes brefs ne changent pas." else "Seulement quand le stick droit est resté à fond. Les petits mouvements et la visée gardent leurs courbes.")
) else emptyList())

internal fun MainActivity.changerArretNet(g: JeuReglage, side: Int, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean("${if (side == 0) "arretNet" else "cameraNette"}_${g.id}", on).apply()
    ArretNet.lire { p.getBoolean(it, true) }
    noterJournal(if (side == 0) "Stick gauche" else "Stick droit", if (side == 0) "arrêt net" else "caméra nette", "${g.nom} : ${if (on) "allumé" else "coupé"}", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}

internal fun MainActivity.changerArretVif(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean(ArretNet.PREF_VIF, on).apply()
    ArretNet.lire { p.getBoolean(it, true) }
    noterJournal("Stick gauche", "arrêt net rapide", "${g.nom} : ${if (on) "allumé" else "coupé"}", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
