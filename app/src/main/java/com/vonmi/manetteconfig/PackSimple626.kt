package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.626 : packs refaits autour des triples courbes élargies (Cyberpunk, Outlaws, Ghost of Tsushima, The Witcher 3, Kingdom Come 2).
 *   stick gauche : départ, conduite, arrêt net, et marche discrète avec L2 ; plus aucune autre technique ;
 *   stick droit  : exploration, visée, caméra nette (Kingdom Come 2 garde tout son stick droit : il choisit la direction d'attaque) ;
 *   L2, R2       : un seul réglage chacune.
 * Simulé en rejouant deux parties (FC 24, NBA 2K26) dans chaque pack : 25 à 27 changements par minute au lieu de 26 à 64.
 * Horizon et Veilguard n'y gagnaient rien : ils gardent leur pack.
 */
internal object PackSimple {
    val JEUX = listOf("cp2077", "swo", "got", "w3", "kcd2", "wolong", "banishers")
    @Volatile private var actifs: Set<String> = JEUX.toSet()
    fun lire(pref: (String) -> Boolean) { actifs = JEUX.filter { pref("packSimple_$it") }.toSet() }
    fun actif(jeu: String): Boolean = jeu in actifs

    /** Menus d'un stick qui restent : L2 tenue et relâchée, à fond, base. */
    fun gardes(pr: Int, side: Int): Set<String> = setOf("sTient_${pr}_0_$side", "sRelache_${pr}_0_$side", "sFond_${pr}_$side", "sRetour_${pr}_$side")

    /** Menus à retirer dans ce jeu, sticks et gâchettes (fonction pure, testée). */
    fun retires(jeu: String, pr: Int): List<String> {
        if (!actif(jeu)) return emptyList()
        val sticks = (if (jeu == "kcd2") listOf(0) else listOf(0, 1)).flatMap { s -> (clesReglesStick(pr, s) + listOf("sRelache_${pr}_0_$s", "sRelache_${pr}_1_$s", "sRepos_${pr}_$s")).filter { it !in gardes(pr, s) } }
        return sticks + (0..1).flatMap { menusGachette(pr, it) }
    }
}

/** Après l'écriture des règles du pack et de la triple caméra. */
internal fun MainActivity.poserPackSimple(jeu: String) {
    val l = PackSimple.retires(jeu, scufProfile); if (l.isEmpty()) return
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    for (k in l) ed.remove(k)
    ed.apply()
}

/** Jeux dont les sticks et les gâchettes sont lus même sans règle dans les menus : triple courbe, et F1 (enregistrement, course courte). */
internal fun lectureToujours(jeu: String): Boolean = jeu == "f1" || TripleCourbe.actif(jeu) || DoubleLarge.actif(jeu)

/** 15.5 : la courbe large (3.628) retire la règle de L2 du stick gauche : le texte ne l'annonce plus. */
internal fun marcheL2(jeu: String): String = if (DoubleLarge.large(jeu)) "" else ", marche discrète avec L2"

internal fun MainActivity.packSimpleVues(g: JeuReglage): List<View> = listOf(
    switchRow("🧹 Pack refait : moins de courbes, moins de changements", PackSimple.actif(g.id)) { c -> changerPackSimple(g, c) },
    body((if (g.id == "kcd2") "Stick gauche : départ, conduite, arrêt net${marcheL2(g.id)}. Stick droit : directions d'attaque et visée, comme avant."
        else if (g.id == "w3") "Stick gauche : départ, conduite, arrêt net. Stick droit : exploration, L2, caméra nette."
        else "Stick gauche : départ, conduite, arrêt net${marcheL2(g.id)}. Stick droit : exploration, visée, caméra nette.") +
        " L2 et R2 gardent un seul réglage. Éteint : l'ancien pack, avec toutes ses techniques.")
)

internal fun MainActivity.changerPackSimple(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean("packSimple_${g.id}", on).apply()
    PackSimple.lire { p.getBoolean(it, true) }
    noterJournal("Pack", "pack refait", "${g.nom} : ${if (on) "allumé" else "coupé, ancien pack"}", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
