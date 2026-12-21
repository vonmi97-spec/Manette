package com.vonmi.manetteconfig

/*
 * 3.550 : chaque technique reconnue par les règles de l'appli (rotations, doubles coups, coups rapides avec leur direction, directions du stick droit,
 * L2 tenue longtemps…) est notée dans l'enregistrement du rejeu (« T:… »), pour apprendre une technique par geste.
 * 3.563 : le modèle à 3 techniques (observation) est retiré : l'IA réunie (3.560) le remplace.
 */
private val MOTS_TECHNIQUES = listOf("rotation", "tour", "double coup", "coup rapide", "tenue longtemps", "stick droit vers", "à fond")
internal fun MainActivity.noterTechniqueRejeu(cle: String) { if (MOTS_TECHNIQUES.any { cle.contains(it) }) enregistrerEvenementRejeu("T:" + cle.take(58)) }
