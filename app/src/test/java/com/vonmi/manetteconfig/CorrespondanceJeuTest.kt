package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Détection automatique du jeu : quel jeu de l'appli correspond au titre donné par PlayStation (fonctions pures). */
class CorrespondanceJeuTest {
    @Test
    fun lesTitresDeTesHuitJeuxSontReconnus() {
        val attendus = mapOf(
            "EA SPORTS FC™ 24" to "fc24", "EA SPORTS FC 24" to "fc24",
            "F1® 25" to "f1", "F1 25" to "f1", "F1® 25 Iconic Edition" to "f1",
            "Dragon Age™: The Veilguard" to "dav", "Dragon Age: The Veilguard" to "dav",
            "The Witcher 3: Wild Hunt" to "w3", "The Witcher® 3: Wild Hunt – Complete Edition" to "w3", "Witcher 3" to "w3",
            "NBA 2K26" to "nba2k26", "NBA 2K26 Standard Edition" to "nba2k26",
            "Star Wars Outlaws™" to "swo", "STAR WARS Outlaws" to "swo",
            "Horizon Forbidden West™" to "horizon", "Horizon Forbidden West™ Complete Edition" to "horizon",
            "Cyberpunk 2077" to "cp2077", "Cyberpunk 2077 Ultimate Edition" to "cp2077", "Wo Long: Fallen Dynasty" to "wolong", "Banishers: Ghosts of New Eden" to "banishers"
        )
        for ((titre, id) in attendus) assertEquals(titre, id, CorrespondanceJeu.jeuPour(titre))
    }

    @Test
    fun unJeuInconnuNeChangeRien() {
        for (titre in listOf(
            "EA SPORTS FC™ 25", "EA SPORTS FC™ 26", "F1® 24", "Dragon Age: Inquisition", "Horizon Zero Dawn™", "The Witcher 4",
            "NBA 2K25", "Call of Duty®", "Fortnite", "Astro Bot", "Écran d'accueil", ""
        )) assertNull(titre, CorrespondanceJeu.jeuPour(titre))
        assertNull(CorrespondanceJeu.jeuPour(null))
    }

    @Test
    fun lesTitresSontSimplifiesSansAccentsNiSymboles() {
        assertEquals("ea sports fc 24", CorrespondanceJeu.normaliser("EA SPORTS FC™ 24"))
        assertEquals("f1 25", CorrespondanceJeu.normaliser("F1® 25"))
        assertEquals("the witcher 3 wild hunt complete edition", CorrespondanceJeu.normaliser("The Witcher® 3: Wild Hunt – Complete Edition"))
        assertEquals("ecran d accueil", CorrespondanceJeu.normaliser("Écran d'accueil"))
    }

    @Test
    fun chaqueJeuDeLAppliAUneRegleEtChaqueRegleVisUnJeuDeLAppli() {
        assertEquals(JEUX_REGLAGE.map { it.id }.toSet(), CorrespondanceJeu.ids().toSet())
        assertEquals(CorrespondanceJeu.ids().size, CorrespondanceJeu.ids().toSet().size)
    }

    @Test
    fun laFenetreDEssaiDitQuelJeuDeLAppliCorrespond() {
        assertEquals("Jeu de l'appli : F1 2025", CorrespondanceJeu.resume("F1® 25"))
        assertEquals("Jeu de l'appli : Cyberpunk 2077", CorrespondanceJeu.resume("Cyberpunk 2077"))
        val inconnu = CorrespondanceJeu.resume("Astro Bot")
        assertTrue(inconnu, inconnu.contains("Aucun de tes jeux"))
        assertEquals("", CorrespondanceJeu.resume(null))
    }

    @Test
    fun laLigneDEtatDeLaCarteDitOuEnEstLaDetection() {
        assertEquals("Accès au compte expiré : relie-le de nouveau.", CorrespondanceJeu.etat(true, 5L, "F1® 25", "f1"))
        assertEquals("Pas encore de lecture.", CorrespondanceJeu.etat(false, 0L, null, null))
        val avecJeu = CorrespondanceJeu.etat(false, 1_802_865_600_000L, "F1® 25", "f1")
        assertTrue(avecJeu, avecJeu.startsWith("Dernière lecture à ") && avecJeu.endsWith(" : F1® 25 → F1 2025"))
        val inconnu = CorrespondanceJeu.etat(false, 1_802_865_600_000L, "Astro Bot", null)
        assertTrue(inconnu, inconnu.endsWith(" : Astro Bot"))
        val accueil = CorrespondanceJeu.etat(false, 1_802_865_600_000L, null, null)
        assertTrue(accueil, accueil.endsWith(" : aucun jeu"))
    }
}
