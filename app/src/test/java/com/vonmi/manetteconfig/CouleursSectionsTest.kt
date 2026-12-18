package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Couleur de chaque famille de sections de l'appli (fonctions pures). */
class CouleursSectionsTest {
    private val toutes = listOf(CouleursSections.STICKS, CouleursSections.GACHETTES, CouleursSections.JEUX, CouleursSections.PLAYSTATION, CouleursSections.BOUTONS,
        CouleursSections.ECLAIRAGE, CouleursSections.PROFIL, CouleursSections.AUTOMATIQUE, CouleursSections.ALERTE, CouleursSections.TECHNIQUE)

    private fun luminance(c: Int): Double {
        fun canal(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
        return 0.2126 * canal((c shr 16) and 255) + 0.7152 * canal((c shr 8) and 255) + 0.0722 * canal(c and 255)
    }

    private fun contraste(a: Int, b: Int): Double {
        val l1 = luminance(a); val l2 = luminance(b)
        return (Math.max(l1, l2) + 0.05) / (Math.min(l1, l2) + 0.05)
    }

    @Test
    fun lesTitresDesCartesPrennentLaCouleurDeLeurFamille() {
        val attendu = mapOf(
            "🕹️ Action de chaque stick" to CouleursSections.STICKS,
            "🎯 Préréglages de sensibilité" to CouleursSections.STICKS,
            "〰️ Lissage des courbes — profil 1" to CouleursSections.STICKS,
            "➕ Ajouter aux zones des préréglages — profil 2" to CouleursSections.STICKS,
            "Mes zones mortes (profil 1)" to CouleursSections.STICKS,
            "🎯 Action de chaque gâchette" to CouleursSections.GACHETTES,
            "⚡ Préréglages de course" to CouleursSections.GACHETTES,
            "🎮 Préréglages de jeux" to CouleursSections.JEUX,
            "📦 Packs par jeu" to CouleursSections.JEUX,
            "🛡️ Neutraliser les options du jeu" to CouleursSections.JEUX,
            "🎮 Compte PlayStation" to CouleursSections.PLAYSTATION,
            "📡 Détection du jeu (essai)" to CouleursSections.PLAYSTATION,
            "🎮 Assignation des touches — profil 1" to CouleursSections.BOUTONS,
            "↩️ Remettre l'assignation des touches — profil 1" to CouleursSections.BOUTONS,
            "Noms des boutons et actions" to CouleursSections.BOUTONS,
            "Éclairage de la manette — profil 1" to CouleursSections.ECLAIRAGE,
            "💾 Sauvegarde du profil 1" to CouleursSections.PROFIL,
            "📋 Modes actifs — profil 1" to CouleursSections.PROFIL,
            "Notification du profil" to CouleursSections.PROFIL,
            "⚡ Changements automatiques — 3 règles" to CouleursSections.AUTOMATIQUE,
            "⚡ Changements automatiques — aucune règle" to CouleursSections.AUTOMATIQUE,
            "Sécurité" to CouleursSections.ALERTE,
            "Erreur d'affichage" to CouleursSections.ALERTE,
            "Réparer les boutons — profil 1" to CouleursSections.ALERTE,
            "Diagnostic" to CouleursSections.TECHNIQUE,
            "Journal des échanges" to CouleursSections.TECHNIQUE,
            "Taux de réponse (polling)" to CouleursSections.TECHNIQUE,
            "À propos" to CouleursSections.TECHNIQUE
        )
        for ((titre, couleur) in attendu) assertEquals(titre, couleur, CouleursSections.pour(titre))
    }

    @Test
    fun lesCouleursSontToutesDifferentesEtOpaques() {
        assertEquals(10, toutes.size)
        assertEquals(toutes.size, toutes.toSet().size)
        for (c in toutes) assertEquals("opaque", 0xFF, (c shr 24) and 255)
    }

    @Test
    fun chaqueCouleurResteLisibleSurLeFondDesCartes() {
        for (c in toutes) assertTrue("contraste de ${Integer.toHexString(c)} : ${contraste(c, CARD)}", contraste(c, CARD) >= 4.5)
    }

    @Test
    fun unTitreSansMotCleEstTechnique() {
        assertEquals(CouleursSections.TECHNIQUE, CouleursSections.pour("Quelque chose d'autre"))
    }
}
