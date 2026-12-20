package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version502Test {
    @Test
    fun chaqueGesteDesMenusFc24Existe() {
        val ids = GestesFc24.GESTES.map { it.first }.toSet()
        for ((cle, g) in GESTES_PAR_DECLENCHEUR) assertTrue("$cle → $g", g in ids)
        assertEquals("identifiants uniques", GestesFc24.GESTES.size, ids.size)
    }

    @Test
    fun lesFichesDuJeuSontRepriseDansLesMenus() {
        val m = GESTES_PAR_DECLENCHEUR.toMap()
        assertEquals("geste_feinterateau", m["sRepos_PR"])
        assertEquals("geste_rateautalonnade", m["sPousse_PR"])
        assertEquals("geste_roulette3temps", m["sCoupL2_PR"])
        assertEquals("geste_rateauarrierecrochet", m["sTient_PR_0"])
        assertTrue((0..3).all { m.containsKey("sRotL2_PR_$it") })
        assertEquals("geste_tourdumonde", m["sRotL2_PR_2"])
    }

    @Test
    fun leContexteEnCourseEstAPart() {
        assertEquals("course", contexteDirection(false, false, true))
        assertEquals("libre", contexteDirection(false, false, false))
        assertEquals("L2", contexteDirection(true, false, true))
    }

    @Test
    fun lElanHesitePresDUneLimite() {
        // 45° : entre droite (3) et haut (0)
        assertEquals(3 to 0, directionsVoisines(1f, 1.05f, false))
        assertNull(directionsVoisines(0f, 1f, false))
        // 22,5° avec diagonales : entre droite et haut-droite
        val r = Math.toRadians(24.0)
        assertEquals(3 to 5, directionsVoisines(Math.cos(r).toFloat(), Math.sin(r).toFloat(), true))
    }

    @Test
    fun laDirectionHabituelleDemandeUneHabitudeNette() {
        assertNull(choisirDirection(3, 0))
        assertEquals(0, choisirDirection(10, 4))
        assertEquals(1, choisirDirection(2, 6))
        assertNull(choisirDirection(8, 6))
    }

    @Test
    fun unFauxDepartEstAnnuleTot() {
        assertTrue(fauxDepart(0.6f, 0.9f, 120L, 70L))
        assertFalse("encore en train de monter", fauxDepart(0.6f, 0.9f, 120L, 20L))
        assertFalse("trop tôt", fauxDepart(0.6f, 0.9f, 50L, 70L))
        assertFalse("seuil atteint", fauxDepart(0.88f, 0.9f, 120L, 70L))
    }

    @Test
    fun laFinDuCoupEstReconnueAuRetourRapide() {
        assertTrue(finAnticipee(0.4f, 0.2f, true, 150L, 300L))
        assertFalse("pas de pic", finAnticipee(0.4f, 0.2f, false, 150L, 300L))
        assertFalse("retour lent", finAnticipee(0.4f, 0.05f, true, 150L, 300L))
        assertFalse("encore loin", finAnticipee(0.7f, 0.2f, true, 150L, 300L))
        assertFalse("geste trop long", finAnticipee(0.4f, 0.2f, true, 400L, 300L))
    }
}

class Version503Test {
    @Test
    fun lesGachettesDeFc24OntToutesLeursTechniques() {
        for (side in 0..1) {
            val ids = TECHNIQUES_JEUX.filter { it.jeu == "fc24" && it.element == side + 2 }.map { it.id.removePrefix("tq_") }.toSet()
            val auto = TECHNIQUES_AUTO_GACHETTE.getValue("fc24" to side)
            assertEquals(9, auto.size)
            for (t in auto + listOf(TECHNIQUES_LONGUE_GACHETTE, TECHNIQUES_DOUBLE_GACHETTE, TECHNIQUES_VITE_GACHETTE, TECHNIQUES_MI_GACHETTE).map { it.getValue("fc24" to side) })
                assertTrue("fc24 $side : $t", t in ids)
            for (p in PACKS_CREES.filter { it.jeu == "fc24" }) for (t in ids)
                assertTrue("tq_${t}__${p.id}", reglagesGachettesTechniquesPacks().any { it.jeu == "fc24" && it.side == side && it.id == "tq_${t}__${p.id}" })
        }
    }

    @Test
    fun leStickDroitDeFc24RemplitVisseeStabiliseeEtApresTir() {
        val m = GESTES_PAR_DECLENCHEUR.toMap()
        assertTrue(m.containsKey("sStable_PR") && m.containsKey("sApresTir_PR"))
        assertTrue("fc24" in JEUX_SANS_PRUDENCE)
    }
}
