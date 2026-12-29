package com.vonmi.manetteconfig

import android.view.View

/** 21.1 : l'effet gyroscope a la même ligne dans tous les jeux, sur l'écran Jouer et dans « Mes sticks » ; elle dit ce qu'il fait vraiment dans ce jeu. */
internal object LigneGyro { enum class Genre { VISEE, SPORT, VOLANT }
    /** Ce que l'effet est dans ce jeu (fonction pure, testée). */
    fun genre(jeu: String): Genre = if (jeu in EffetGyro.JEUX) Genre.VISEE else if (jeu in PoseSport.JEUX) Genre.SPORT else Genre.VOLANT }
internal fun MainActivity.ligneEffetGyro(jeu: String): View = ligne("🎯", "Effet gyroscope dans le stick", detailLigneGyro(jeu)) { ouvrirEffetGyro(jeu) }
private fun detailLigneGyro(jeu: String): String = if (DeclicSeul.stick(jeu, 1)) (if (jeu == "fc24") "Remplacé par le déclic dans ce jeu" else if (jeu == "nba2k26") "Dans le déclic : le premier étage du dribble" else if (EffetGyro.actif) "Dans le déclic : le premier étage du stick droit, toujours fin" else "Éteint") else when (LigneGyro.genre(jeu)) {
    LigneGyro.Genre.VISEE -> if (ViseeGyro.est(jeu)) "En pause : le vrai gyroscope est allumé dans ce jeu" else detailEffetGyro(jeu)
    LigneGyro.Genre.SPORT -> detailPoseSport(jeu)
    LigneGyro.Genre.VOLANT -> if (VolantF1.actif) "Déjà dans ton volant : fin au centre, progressif dans les virages, ample au bord" else "Ton volant en trois zones est éteint" }
private fun MainActivity.ouvrirEffetGyro(jeu: String) { when (LigneGyro.genre(jeu)) {
    LigneGyro.Genre.VISEE -> if (!ViseeGyro.est(jeu)) choisirEffetGyro() else dialogue().setTitle("🎯 Effet gyroscope dans le stick").setMessage("Le vrai gyroscope est allumé dans ce jeu : il prend sa place. Je l'éteins et je remets l'effet du stick ?").setPositiveButton("Oui") { _, _ -> basculerViseeGyro(jeu) }.setNegativeButton("Non", null).show()
    LigneGyro.Genre.SPORT -> dialogue().setTitle("🎯 Effet gyroscope dans le stick").setSingleChoiceItems(arrayOf("Adapté à ta poussée, sur les deux sticks\ntes vrais gestes ne changent pas ; juste après, les petits rebonds sont affaiblis", "Éteint"), if (PoseSport.actif) 0 else 1) { d, i -> d.dismiss(); if ((i == 0) != PoseSport.actif) basculerPoseSport() }.setNegativeButton("Fermer", null).show()
    LigneGyro.Genre.VOLANT -> dialogue().setTitle("🎯 Effet gyroscope dans le stick").setMessage("En F1, le stick gauche tient le volant. Une courbe qui change en roulant ferait bouger la voiture : l'effet est donc dans une seule courbe, qui ne change jamais.\n\nPetite poussée : fine, pour les lignes droites.\nPoussée moyenne : progressive, pour les virages.\nGrande poussée : ample, pour les épingles.").setPositiveButton("OK", null).show() } }
