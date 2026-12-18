package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Suivi des sticks : le stick droit des gestes de FC 24 est pris en compte plus tôt que les autres sticks (fonctions pures). */
class SeuilsSticksTest {
    @Test
    fun unStickOrdinaireEstPousseAuDelaDeCinquantePourCent() {
        assertFalse(SeuilsSticks.franchi(false, 0.3f, false))
        assertFalse(SeuilsSticks.franchi(false, 0.5f, false))
        assertTrue(SeuilsSticks.franchi(false, 0.6f, false))
    }

    @Test
    fun leStickDesGestesEstPousseDesVingtPourCent() {
        assertFalse(SeuilsSticks.franchi(false, 0.1f, true))
        assertFalse(SeuilsSticks.franchi(false, 0.2f, true))
        assertTrue(SeuilsSticks.franchi(false, 0.3f, true))
    }

    @Test
    fun leRelachementEstLeMemePartout() {
        for (geste in listOf(false, true)) {
            assertTrue(SeuilsSticks.franchi(true, 0.1f, geste))
            assertFalse(SeuilsSticks.franchi(true, 0.15f, geste))
            assertFalse(SeuilsSticks.franchi(true, 0.3f, geste))
        }
    }

    @Test
    fun lePoussageDuStickDesGestesSeFaitSansDelai() {
        assertEquals(0L, SeuilsSticks.attenteMs(false, true, 60L, 150L))
        assertEquals(300L, SeuilsSticks.attenteMs(false, false, 300L, 500L))
    }

    @Test
    fun leRelachementGardeLeDelaiDeLaVitesse() {
        assertEquals(150L, SeuilsSticks.attenteMs(true, true, 60L, 150L))
        assertEquals(500L, SeuilsSticks.attenteMs(true, false, 300L, 500L))
    }

    @Test
    fun entreVingtEtCinquantePourCentSeulLeStickDesGestesChange() {
        val amplitude = 0.35f
        assertTrue(SeuilsSticks.franchi(false, amplitude, true))
        assertFalse(SeuilsSticks.franchi(false, amplitude, false))
    }
}
