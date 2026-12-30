package com.vonmi.manetteconfig

import android.view.View

/**
 * 25.5 : tous les déclics ensemble (« synchronise-le avec les autres déclics »). Une seule force, de 1 à 5, donne la même sécheresse partout : à l'appui, à l'arrêt net, à l'étage du stick droit, au dribble et au tir, sur L2 et R2.
 * Seule la raideur change : l'endroit où la force passe la moitié ne bouge pas, donc ni l'arrêt appris ni le moment du tir. Au cran 4, le réglage des trois boutons, toutes les courbes restent celles d'avant.
 * Essayé et laissé de côté : rendre l'appui plus vite quand le pouce mollit. Coupures de 39 ms au lieu de 44 dans FC 24, 32 au lieu de 34 dans 2K26 : rien qui se sente.
 */
internal object DeclicsEnsemble { private val LARGEURS = listOf(1f, 1.6f, 1.3f, 1f, 0.6f)
    fun largeur(jeu: String?): Float = LARGEURS[Declic.de(jeu).coerceIn(0, 4)]
    /** Une coupe plus ou moins raide autour du même milieu (fonction pure, testée). */
    fun resserrer(c: Pair<Int, Int>, f: Float): Pair<Int, Int> { if (f == 1f) return c; val m = (c.first + c.second) / 2f; val d = (c.second - c.first) / 2f * f; val a = Math.round(m - d).coerceAtLeast(8); return a to Math.round(m + d).coerceIn(a + 4, 92) }
    /** Ce qui compose la rubrique, dans ce jeu. */
    fun resume(jeu: String): String = if (!DeclicSeul.stick(jeu, 0) && (0..3).none { DemiCourse.agit(jeu, it) }) "Agissent en Nerveux et en Éclair" else "Force ${Declic.de(jeu) + 1} sur 5, ${Declic.TITRES[Declic.de(jeu)]}, la même partout" + (if (DeclicSeul.stick(jeu, 0)) ". Rien ne change en jouant" else if (jeu != "f1" && ArretAuto.cran(jeu) > 0 && DemiCourse.agit(jeu, 2)) ". Arrêt net tout seul, cran ${ArretAuto.cran(jeu) + 1}" else "") }
/** Une ligne pour tous les déclics. */
internal fun MainActivity.ligneMesDeclics(jeu: String): View = ligne("💥", "Mes déclics", DeclicsEnsemble.resume(jeu)) { val l = ArrayList<Pair<String, View>>(); val seul = DeclicSeul.stick(jeu, 0) || DeclicSeul.stick(jeu, 1); val demi = (0..3).any { DemiCourse.agit(jeu, it) }
    if (demi) l.add("💥 Force : ${Declic.de(jeu) + 1} sur 5, ${Declic.TITRES[Declic.de(jeu)]}\nappui, arrêt, sticks, L2 et R2 : la même partout" to ligneDeclic(jeu))
    if (!seul && demi && jeu != "f1" && DemiCourse.agit(jeu, 2)) l.add((if (ArretAuto.cran(jeu) == 0) "🛑 Arrêt net : au milieu" else "🛑 Arrêt net : tout seul, cran ${ArretAuto.cran(jeu) + 1} sur 5") to ligneArretAuto(jeu))
    l.add("🎓 Déclic technique\nce que fait chaque étage dans ce jeu" to ligneDeclicTechnique(jeu))
    if (jeu in DeclicSeul.JEUX) l.add("🧲 Déclic seul : ${if (DeclicSeul.actif) "allumé" else "éteint"}\nune seule courbe, à la place des changements automatiques" to ligneDeclicSeul(jeu))
    if (!seul && demi) l.add("💨 Déclic du lâcher : ${DeclicLacher.de(jeu) + 1} sur 5" to ligneDeclicLacher(jeu))
    if (!seul && DeclicVisee.possible(jeu)) l.add("🎯 Déclic de visée : ${DeclicVisee.de(jeu) + 1} sur 5" to ligneDeclicVisee(jeu))
    dialogue().setTitle("💥 Mes déclics").setItems(l.map { it.first }.toTypedArray()) { _, i -> l[i].second.performClick() }.setNegativeButton("Fermer", null).show() }
