package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Essai de détection du jeu de la PS5 : lecture de la réponse à la recherche sur le réseau (fonctions pures). */
class DetectionJeuTest {
    private val enJeu = "HTTP/1.1 200 Ok\nhost-id:A1B2C3\nhost-type:PS5\nhost-name:PS5-salon\nhost-request-port:997\nrunning-app-name:EA SPORTS FC 24\nrunning-app-titleid:PPSA00000\n"
    private val veille = "HTTP/1.1 620 Server Standby\nhost-id:A1B2C3\nhost-type:PS5\nhost-name:PS5-salon\n"

    @Test
    fun laRechercheEstUnMessageDeDecouvertePourLaPs5() {
        assertTrue(DetectionJeu.RECHERCHE.startsWith("SRCH * HTTP/1.1\n"))
        assertTrue(DetectionJeu.RECHERCHE.contains("device-discovery-protocol-version:00030010"))
        assertEquals(9302, DetectionJeu.PORT_PS5)
    }

    @Test
    fun uneReponseAvecUnJeuDonneLeNomDuJeuEtLaConsole() {
        val c = DetectionJeu.champs(enJeu)!!
        assertEquals("PS5", c["host-type"])
        assertEquals("PS5-salon", c["host-name"])
        assertEquals("EA SPORTS FC 24", DetectionJeu.jeu(enJeu))
        assertEquals(200, DetectionJeu.code(enJeu))
        val r = DetectionJeu.resume(enJeu)
        assertTrue(r, r.contains("allumée") && r.contains("EA SPORTS FC 24") && r.contains("PPSA00000"))
    }

    @Test
    fun uneConsoleEnVeilleOuSansJeuNeDonneAucunJeu() {
        assertNull(DetectionJeu.jeu(veille))
        assertEquals(620, DetectionJeu.code(veille))
        val r = DetectionJeu.resume(veille)
        assertTrue(r, r.contains("en veille") && r.contains("aucun jeu indiqué"))
    }

    @Test
    fun uneReponseQuiNEstPasDuHttpEstIgnoree() {
        assertNull(DetectionJeu.champs("bonjour"))
        assertNull(DetectionJeu.champs(""))
        assertNull(DetectionJeu.jeu("bonjour"))
        assertEquals("réponse illisible", DetectionJeu.resume("bonjour"))
    }

    @Test
    fun lesFinsDeLigneWindowsEtLesClesEnMajusculesSontAcceptees() {
        val r = "HTTP/1.1 200 Ok\r\nHost-Type:PS5\r\nRunning-App-Name:Horizon Forbidden West\r\n"
        assertEquals("Horizon Forbidden West", DetectionJeu.jeu(r))
        assertEquals("PS5", DetectionJeu.champs(r)!!["host-type"])
    }
}
