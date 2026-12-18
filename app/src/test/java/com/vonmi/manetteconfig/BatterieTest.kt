package com.vonmi.manetteconfig

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Texte de la carte « Compte PlayStation » sur l'optimisation de batterie (fonctions pures). */
class BatterieTest {
    @Test
    fun lesDeuxEtatsOntUnTexteDifferentQuiParleDeLaDetectionDuJeu() {
        val exclue = Batterie.statut(true)
        val limitee = Batterie.statut(false)
        assertNotEquals(exclue, limitee)
        assertTrue(exclue.contains("continue"))
        assertTrue(limitee.contains("veille"))
        assertTrue(exclue.contains("détection du jeu") && limitee.contains("détection du jeu"))
    }

    @Test
    fun laDemandeNEstPasEnAttenteAuDepart() {
        assertFalse(Batterie.retour)
    }

    @Test
    fun lAideXiaomiNommeLesDeuxReglagesAFaire() {
        assertTrue(Batterie.AIDE_XIAOMI.contains("Aucune restriction"))
        assertTrue(Batterie.AIDE_XIAOMI.contains("démarrage automatique"))
    }
}
