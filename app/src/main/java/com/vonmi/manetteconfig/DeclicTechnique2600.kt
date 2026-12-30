package com.vonmi.manetteconfig

import android.view.View

/**
 * 26.0 : le déclic technique (sa demande) : plus aucun changement de courbe en jouant, chaque étage de la course est une technique, jeu par jeu.
 * Stick gauche. Jeux d'aventure : un palier de marche à 30 %, puis la course d'un coup entre 36 et 46 % d'inclinaison ; il bouge aussi vite qu'avant (81 ms dans Horizon), court à fond en 132 ms au lieu de 93, revient à la marche en 119 au lieu de 136.
 * FC 24 et 2K26 : le déclic à 45 %, sans palier, pour l'arrêt. FC 24 : à fond 157 ms, arrêt 132 ; 2K26 : 144 et 119. L'arrêt net posé par l'appli faisait 88 et 78 : aucune courbe fixe ne l'égale, il a choisi de ne plus rien changer en jouant.
 * L'élan n'a plus lieu d'être : c'est l'arrêt net qui coupait les virages. Le slow motion est le premier étage du stick droit. Les touches de L2 et R2 restent : une courbe ne peut pas changer un bouton.
 */
internal object DeclicTechnique { const val PALIER = 30
    /** Vitesse du stick gauche des trois boutons, dans ce jeu : là où les étages ont été mesurés. */
    private fun base(jeu: String) = if (jeu == "fc24") 1 else 0
    private fun part(jeu: String, n: Int) = Vitesses.part(n) / Vitesses.part(base(jeu))
    /** Marche puis course : un palier, puis toute la force (fonction pure, testée). */
    fun marcheCourse(part: Float, largeur: Float, dur: Float = 1f): List<Pair<Int, Int>> { val m = Math.round(41 * part).coerceIn(18, 84); val d = Math.round(5 * largeur).coerceIn(3, 8); val a = m - d; val b = m + d; val p = Math.round(PALIER * dur).coerceAtLeast(4)   // 26.5 : la dureté du gyroscope, à gauche
        return suite(listOf(Math.round(a * 0.33f) to 1, Math.round(a * 0.5f) to Math.round(12 * dur).coerceAtLeast(2), Math.round(a * 0.7f) to p, a to p + 4, m to 67, b to 100)) }
    /** Un seul déclic, plus loin : part un peu plus tard, s'arrête plus tôt (fonction pure, testée). */
    fun franc(part: Float, largeur: Float): List<Pair<Int, Int>> { val b = Math.round(45 * part).coerceIn(20, 90); val d = 0.28f * largeur
        return suite(listOf(Math.round(b * (1f - d) * 0.67f) to 1, Math.round(b * (1f - d)) to 5, Math.round(b * (1f - d * 0.57f)) to 40, Math.round(b * (1f - d * 0.28f)) to 72, b to 100)) }
    private fun suite(l: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val r = arrayListOf(0 to 0); for ((x, y) in l) r.add(maxOf(x, r.last().first + 1) to y); val d = r.last().first; val k = 11 - r.size; for (i in 1..k) r.add(d + (100 - d) * i / k to 100); return r }
    fun gauche(jeu: String, n: Int): List<Pair<Int, Int>> { val l = DeclicsEnsemble.largeur(jeu); return if (jeu == "fc24" || jeu == "nba2k26") franc(part(jeu, n), l) else marcheCourse(part(jeu, n), l, GyroDur.etage(jeu, 0)) }
    /** Ce que fait chaque étage : stick gauche, stick droit, L2, R2 ; chacun, premier étage puis déclic. */
    val ETAGES: Map<String, List<Pair<String, String>>> = mapOf(
        "fc24" to listOf("rien, l'arrêt est plus franc" to "course", "petits crochets, gyroscope" to "feinte", "rien" to "protection, face à face", "rien" to "sprint"),
        "nba2k26" to listOf("rien, l'arrêt est plus franc" to "course", "relance du dribble, gyroscope" to "dribble à fond et tir", "rien" to "poste, garde", "rien" to "sprint"),
        "horizon" to listOf("marche, hautes herbes" to "course, planeur", "visée, gyroscope et slow motion" to "caméra", "rien" to "visée à l'arc", "rien" to "corde, lance"),
        "got" to listOf("marche, infiltration" to "course, esquive", "visée, gyroscope et slow motion" to "caméra", "rien" to "visée à l'arc", "rien" to "tir"),
        "cp2077" to listOf("marche, discrétion" to "course", "visée, gyroscope et slow motion" to "caméra", "rien" to "visée", "rien" to "tir"),
        "swo" to listOf("marche, infiltration" to "course", "visée, gyroscope et slow motion" to "caméra", "rien" to "visée au blaster", "rien" to "tir"),
        "w3" to listOf("marche, enquête" to "course, esquive", "regard fin" to "caméra", "rien" to "garde", "rien" to "signe"),
        "dav" to listOf("marche" to "course, esquive", "visée, gyroscope et slow motion" to "caméra", "rien" to "roue des pouvoirs", "rien" to "visée"),
        "wolong" to listOf("déplacement en garde" to "course", "visée, gyroscope et slow motion" to "caméra", "rien" to "visée", "rien" to "sorts"),
        "banishers" to listOf("marche, enquête" to "course, esquive", "visée, gyroscope et slow motion" to "caméra", "rien" to "visée au fusil", "rien" to "tir"),
        "kcd2" to listOf("marche, discrétion" to "course", "visée" to "direction d'attaque, caméra", "rien" to "visée à l'arc", "rien" to "attaque"))
    fun texte(jeu: String): String = ETAGES[jeu]?.let { l -> listOf("🕹️ Stick gauche", "🎥 Stick droit", "L2", "R2").mapIndexed { i, n -> val (a, b) = l[i]; if (a.startsWith("rien")) "$n\ndéclic : $b" else "$n\n1er étage : $a\ndéclic : $b" }.joinToString("\n\n") } ?: "La F1 garde son volant et ses pédales : un déclic les rendrait impossibles à doser." }
internal fun MainActivity.ligneDeclicTechnique(jeu: String): View = ligne("🎓", "Déclic technique", if (DeclicSeul.stick(jeu, 0)) "Chaque étage de ta course est une technique" else "Agit en Nerveux et en Éclair") {
    dialogue().setTitle("🎓 Déclic technique").setMessage((if (DeclicSeul.stick(jeu, 0) || jeu == "f1") "" else "Touche d'abord 🔥 Nerveux ou ⚡ Éclair, et laisse le déclic seul allumé.\n\n") + DeclicTechnique.texte(jeu)).setPositiveButton("OK", null).show() }
