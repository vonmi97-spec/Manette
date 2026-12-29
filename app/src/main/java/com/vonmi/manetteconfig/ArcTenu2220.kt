package com.vonmi.manetteconfig

import android.content.Context

/**
 * 22.2 : R2 qui tient l'arc (son oui). À l'arc, relâcher R2, c'est tirer. Le lâcher lourd de R2 coupait la force dès 60 à 72 % de course : un doigt qui se détend pouvait faire partir la flèche.
 * Dans Horizon, 34 fois sur 869 tenues en visant, R2 est remontée vers la moitié de la course puis s'est renfoncée, L2 toujours tenue ; il confirme que des flèches partent seules.
 * L2 et R2 tenues dans un jeu à l'arc : à la place du lâcher net, une courbe qui garde toute la force jusqu'à 44 % de course et la lâche vers 30. Au lâcher, le réglage de R2 revient, comme avant.
 */
internal object ArcTenu { const val REGLAGE = "tq_arctenu"; val JEUX: Set<String> get() = ArcBande.JEUX; @Volatile var enPlace = false; var poses = 0
    val COURBE = CurvePoints.clean(listOf(0 to 0, 8 to 1, 15 to 1, 22 to 2, 30 to 3, 37 to 51, 44 to 100, 58 to 100, 72 to 100, 86 to 100, 100 to 100))!!
    /** 22.4 : course courte (il y joue Horizon) : R2 n'envoie que 9 à 10 sur 255 à fond. Relâchée au pas 5, l'ancienne courbe ne donnait plus que 13 % de force ; ici, presque toute, et plus rien en dessous du pas 3. */
    val COURTE = listOf(0 to 0, 1 to 20, 2 to 100, 3 to 100, 15 to 100, 29 to 100, 43 to 100, 57 to 100, 71 to 100, 85 to 100, 100 to 100)
    fun courbe(longue: Boolean) = if (longue) COURBE else COURTE
    fun regle(jeu: String) = "$jeu:$REGLAGE"
    fun est(regle: String?) = regle?.endsWith(":$REGLAGE") == true }
internal fun reglagesArcTenu(): List<ReglageGachette> = ArcTenu.JEUX.map { j -> val soi = ArcTenu.regle(j)
    ReglageGachette(j, 1, ArcTenu.REGLAGE, "Technique — R2 tient l'arc (L2 et R2 tenues)", "tir", null, ProfilGachette(100, listOf(Curve.FLECHE_NETTE)), true, soi, soi, soi) }
/** R2 pressée en visant à l'arc : cette courbe prend la place du lâcher net. Faux : ce n'est pas un tir à l'arc. */
internal fun MainActivity.planifierArcTenu(appui: Long): Boolean { val x = ArcTenu; x.enPlace = false
    if (modePrudent() || EnLigne.actif || !gachetteTenue[0]) return false; val jeu = jeuAnticipation().substringBefore(".").takeIf { it in x.JEUX } ?: return false
    main.postDelayed({ poserArcTenu(appui, jeu) }, NET_APRES_MS); return true }
private fun MainActivity.poserArcTenu(appui: Long, jeu: String) { val x = ArcTenu
    if (!gachetteTenue[1] || gachetteAppui[1] != appui || x.enPlace || !scuf.ready) return
    val voulue = gachetteGardee(1) ?: getSharedPreferences("etat", Context.MODE_PRIVATE).getString("gRetour_${scufProfile}_1", null)
    if (voulue == null || (if (gachetteEstLongue(1)) LacherNet.course < netDes(voulue) else gachetteVal[1] < 0.85f) || miroirActif()) { main.postDelayed({ poserArcTenu(appui, jeu) }, 100L); return }
    x.enPlace = true; x.poses++; fileAuto.ajouter(DemandeAuto(false, 1, x.regle(jeu), "R2 tient l'arc")); appliquerVoulues() }
/** R2 lâchée : son réglage revient. */
internal fun MainActivity.finArcTenu() { if (!ArcTenu.enPlace) return; ArcTenu.enPlace = false
    retourGachette(1)?.let { fileAuto.ajouter(DemandeAuto(false, 1, it, "flèche partie : réglage d'avant")); appliquerVoulues() } }
