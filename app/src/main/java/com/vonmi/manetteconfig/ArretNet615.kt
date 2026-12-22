package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.615 : FC 24, double courbe du stick gauche. Au départ et pour doser, le stick garde ses courbes. Poussé à fond depuis 0,4 s, il passait à une courbe très vive
 * (la moitié de la sortie dès 20 % de course) : au retour du pouce, le jeu voyait la course presque jusqu'au centre. Il passe maintenant à l'arrêt net :
 * 100 % au-dessus de 60 % de course, presque rien sous 35 %. Aucune écriture en plus : la règle « à fond » existait déjà.
 * Enregistrement de FC 24 du 22/12/2026 (47 arrêts, 100 creux sans arrêt) : le pouce met 215 ms à repasser sous 15 % et 125 ms à repasser sous 50 % ;
 * 3 creux sur 4 restent au-dessus de 60 % : la course n'y est pas coupée.
 */
internal object ArretNet {
    @Volatile var actif = true
    const val REGLAGE = "tq_arretnet"
    const val CLE = "fc24:$REGLAGE"
}

/** La place −10 annule celle de l'objectif « réactif » (+10) : la courbe est appliquée telle quelle. */
internal fun reglagesArretNet(): List<ReglageStick> = listOf(ReglageStick("fc24", 0, ArretNet.REGLAGE, "Technique — Arrêt net (stick gauche lancé à fond)", "reactif", ajuste = -placeObjectif("reactif"),
    regles = List(3) { ArretNet.CLE }, formes = listOf(Curve.ARRET_NET), explicite = true, forme = formeCree("fc24", 0, "fc24postes", "reactif")))

internal fun MainActivity.arretNetVues(g: JeuReglage): List<View> = listOf(
    switchRow("🛑 Arrêt net : le joueur lancé s'arrête plus tôt quand tu lâches le stick gauche", ArretNet.actif) { c -> changerArretNet(g, c) },
    body("Seulement après 0,4 s de course à fond. Pour ralentir sans t'arrêter, garde le stick au-dessus des deux tiers. Éteint : la courbe vive d'avant.")
)

internal fun MainActivity.changerArretNet(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("arretNet_fc24", on).apply()
    ArretNet.actif = on
    noterJournal("Stick gauche", "arrêt net", if (on) "allumé" else "coupé", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
