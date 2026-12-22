package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.628 : double courbe élargie du stick gauche, sur le modèle de la F1 : une courbe large qui reste en place, un seul changement, l'arrêt net.
 *   large : 20 % de sortie dès 15 % de course (départ), puis 15 à 60 % étalés sur 68 % de la course ; pleine vitesse au bord ;
 *   arrêt : posé à plus de 90 % de course pendant 0,2 s (0,3 s dans NBA 2K26), gardé jusqu'au centre (10 %) ou jusqu'à 0,4 s d'inclinaison ; coupe entre 50 et 70 % de course.
 * Simulé sur 5 parties de FC 24 et une journée de NBA 2K26 (22/12/2026), tous les départs et tous les arrêts comptés :
 *   FC 24 : arrêt vu en 89 ms au lieu de 126, 13 envois par minute au lieu de 26 ; NBA : départ 35 ms au lieu de 63, arrêt 108 au lieu de 135, 22 envois au lieu de 20.
 * Cyberpunk et Horizon gardent leur départ vif et leurs règles : ils ne prennent que le nouvel arrêt. La F1 n'est pas concernée.
 */
internal object DoubleLarge {
    /** Jeux qui prennent seulement l'arrêt : leur départ est déjà presque immédiat. */
    val ARRET_SEUL = listOf("cp2077", "horizon")
    val JEUX = listOf("fc24", "nba2k26") + ArretNet.AVENTURE
    const val SEUIL = 0.90f
    const val CENTRE = 0.10f
    @Volatile private var actifs: Set<String> = JEUX.toSet()
    var incline = 0L; var depuis = 0L
    fun lire(pref: (String) -> Boolean) { actifs = JEUX.filter { pref("doubleLarge_$it") }.toSet() }
    fun actif(jeu: String): Boolean = jeu in actifs
    /** La courbe large remplace la base du stick gauche dans ce jeu. */
    fun large(jeu: String): Boolean = actif(jeu) && jeu !in ARRET_SEUL
    fun base(jeu: String): String = "$jeu:tq_large"
    fun arret(jeu: String): String = "$jeu:tq_arretlarge"
    /** 4.3 : hauteur et délai trouvés par « Votre double », par jeu. */
    @Volatile var perso: Map<String, Pair<Float, Long>> = emptyMap()
    fun lirePerso(s: String?): Pair<Float, Long>? = s?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 && it[0] in 84..96 && it[1] in 60..400 }?.let { it[0] / 100f to it[1].toLong() }
    fun seuil(jeu: String): Float = perso[jeu]?.first ?: SEUIL
    fun delai(jeu: String): Long = perso[jeu]?.second ?: if (jeu == "nba2k26") 300L else 200L

    /** À fond assez longtemps pour poser l'arrêt net ? (fonction pure, testée) */
    fun poser(jeu: String, depuis: Long, maintenant: Long): Boolean = depuis != 0L && maintenant - depuis >= delai(jeu)
    /** Faut-il rendre la courbe large ? Stick revenu au centre, ou resté incliné 0,4 s ; un petit relâchement en course ne compte pas (fonction pure, testée). */
    fun rendre(a: Float, incline: Long, maintenant: Long): Boolean = a < CENTRE || (incline != 0L && maintenant - incline >= TripleCourbe.INCLINE_MS)

    /** Menus du stick gauche à retirer : tout sauf « à fond » et la base (fonction pure, testée). */
    fun retires(jeu: String, pr: Int): List<String> = if (!large(jeu)) emptyList() else
        (clesReglesStick(pr, 0) + listOf("sRelache_${pr}_0_0", "sRelache_${pr}_1_0", "sRepos_${pr}_0") - (if (ArretNet.regle(jeu, 0) != null) "sFond_${pr}_0" else ""))
}
internal val COURBE_LARGE = CourbeParPoints(0f to 0f, 0.0675f to 0.05f, 0.15f to 0.20f, 0.82f to 0.62f, 0.97f to 1f, 1f to 1f)

internal fun reglagesDoubleLarge(): List<ReglageStick> = DoubleLarge.JEUX.flatMap { j ->
    val objectif = when (j) { "fc24" -> "reactif"; "nba2k26" -> "equilibre"; else -> objectifDeBase(j, 0) }
    val forme = when (j) { "fc24" -> formeCree("fc24", 0, "fc24postes", "reactif"); "nba2k26" -> formeCree("nba2k26", 0, PACK_COMPLET, "equilibre"); else -> null }
    listOf(Triple(DoubleLarge.base(j), "Courbe large (départ et vitesse dosée)", Curve.LARGE), Triple(DoubleLarge.arret(j), "Arrêt net large (stick gauche lancé à fond)", Curve.ARRET_LARGE))
        .filter { j !in DoubleLarge.ARRET_SEUL || it.first == DoubleLarge.arret(j) }
        .map { (cle, nom, courbe) -> ReglageStick(j, 0, cle.substringAfter(":"), "Technique — $nom", objectif, ajuste = -placeObjectif(objectif), regles = List(3) { cle },
            formes = listOf(courbe), explicite = true, forme = forme) }
}

/** Après l'écriture des règles du pack : le stick gauche ne garde que sa courbe large et l'arrêt net. */
internal fun MainActivity.poserDoubleLarge(jeu: String) {
    val l = DoubleLarge.retires(jeu, scufProfile); if (l.isEmpty()) return
    val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    for (k in l) ed.remove(k)
    ed.apply()
}

internal fun MainActivity.doubleLargeVues(g: JeuReglage): List<View> = listOf(
    switchRow(if (g.id in DoubleLarge.ARRET_SEUL) "2️⃣ Arrêt net amélioré : posé plus tôt, gardé jusqu'au centre" else "2️⃣ Double courbe élargie du stick gauche", DoubleLarge.actif(g.id)) { c -> changerDoubleLarge(g, c) },
    body(if (g.id in DoubleLarge.ARRET_SEUL) "Le départ vif du jeu et la conduite ne changent pas. Éteint : l'arrêt net d'avant."
        else "Une courbe large pour partir et doser, et l'arrêt net après une course à fond. Pousse jusqu'au bord pour la pleine vitesse. L2, R2 et le stick droit ne changent plus la courbe du stick gauche. Éteint : le stick gauche d'avant.")
)

internal fun MainActivity.changerDoubleLarge(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean("doubleLarge_${g.id}", on).apply()
    DoubleLarge.lire { p.getBoolean(it, true) }
    noterJournal("Stick gauche", "double courbe élargie", "${g.nom} : ${if (on) "allumée" else "coupée"}", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
