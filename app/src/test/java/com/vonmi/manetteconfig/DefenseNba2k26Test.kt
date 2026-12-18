package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pack « Défense » de 2K26 : à choisir à la main, changements automatiques du stick gauche et de R2 (fonctions pures). */
class DefenseNba2k26Test {
    private val pack get() = PACKS_CREES.first { it.jeu == "nba2k26" && it.id == "defense" }

    @Test
    fun lePackExisteSeulementPour2K26() {
        assertEquals(listOf("nba2k26"), PACKS_CREES.filter { it.id == "defense" }.map { it.jeu })
        assertEquals("Défense", pack.nom)
    }

    @Test
    fun leStickGaucheResteDevantLePorteurEtDevientVifAuSprint() {
        val sg = pack.sg
        assertEquals("equilibre", sg.base.objectif)
        assertEquals("L2 (défense intense) : précis", "precis", sg.l2?.objectif)
        assertEquals("R2 (sprint) : vif", "reactif", sg.r2?.objectif)
        assertEquals("stick droit poussé (mains en l'air, contre) : précis", "precis", sg.autre?.objectif)
    }

    @Test
    fun leStickDroitGardeLeTirInfinimentPrecisSansChangement() {
        val sd = pack.sd
        assertEquals("precis", sd.base.objectif)
        assertEquals(TirInfiniPrecis.FORMES, sd.base.formes)
        assertNull(sd.l2); assertNull(sd.r2); assertNull(sd.autre)
    }

    @Test
    fun l2EstReactivePourLaDefenseIntenseEtR2EstDoseeSaufAvecL2() {
        assertEquals("tir", pack.l2.base.action)
        assertNull(pack.l2.autre); assertNull(pack.l2.stickG); assertNull(pack.l2.stickD)
        assertEquals("sprint", pack.r2.base.action)
        assertEquals("tir", pack.r2.autre?.action)
        assertTrue("R2 plus rapide que sa base quand L2 est tenue", pack.r2.autre!!.course < pack.r2.base.course)
    }

    @Test
    fun lesReglagesCreesPourLePackExistentEtPortentSesFormes() {
        val sticks = reglagesSticksCrees().filter { it.jeu == "nba2k26" && it.id.startsWith("c_defense") }
        assertEquals("deux sticks, le gauche avec trois états de rechange", 2 + 3, sticks.size)
        val base = sticks.first { it.side == 0 && it.id == "c_defense" }
        assertEquals(3, base.regles?.count { it.isNotEmpty() })
        assertEquals(listOf(1, 1, 2), FORMES_CREES.getValue("nba2k26|0|defense").toList())
        assertEquals(List(3) { TirInfiniPrecis.FORME }, FORMES_CREES.getValue("nba2k26|1|defense").toList())
        assertNotNull(RESUMES_PACKS["defense"])
    }
}
