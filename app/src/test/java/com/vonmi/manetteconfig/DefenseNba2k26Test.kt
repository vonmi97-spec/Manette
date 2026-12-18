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
        assertEquals("seul le stick gauche a des réglages de pack : la base et trois états de rechange", 1 + 3, sticks.size)
        assertTrue(sticks.all { it.side == 0 })
        assertEquals("stick droit : le réglage tir infiniment précis", TirInfiniPrecis.REGLAGE, PACKS_JEU.first { it.jeu == "nba2k26" && it.id == "defense" }.sd)
        val base = sticks.first { it.side == 0 && it.id == "c_defense" }
        assertEquals(3, base.regles?.count { it.isNotEmpty() })
        assertEquals(listOf(1, 1, 2), FORMES_CREES.getValue("nba2k26|0|defense").toList())
        assertEquals(List(3) { TirInfiniPrecis.FORME }, FORMES_CREES.getValue("nba2k26|1|defense").toList())
        assertNotNull(RESUMES_PACKS["defense"])
    }

    @Test
    fun lePackDefenseEstPrisDOfficeAvecLe2K26EtLesAutresJeuxGardentLePackDeLeurProfil() {
        for (profil in 1..3) assertEquals("defense", packParDefaut(profil, "nba2k26"))
        assertEquals("competitif", packParDefaut(1, "fc24"))
        assertEquals("precision", packParDefaut(2, "f1"))
        assertEquals("tournoi", packParDefaut(3, "cp2077"))
        assertEquals("tournoi", packParDefaut(3))
    }

    @Test
    fun aucunMenuDe2K26NeResteVide() {
        val bases = PACKS_CREES.filter { it.jeu == "nba2k26" }.map { "c_${it.id}" }
        val sticks = reglagesSticksCrees().filter { it.jeu == "nba2k26" && it.id in bases }
        assertEquals(PACKS_CREES.count { it.jeu == "nba2k26" }, sticks.size)
        for (r in sticks) assertTrue("${r.id} : un menu de stick est vide", r.regles.orEmpty().size == 3 && r.regles.orEmpty().all { it.isNotEmpty() })
        val gachettes = reglagesGachettesCrees().filter { it.jeu == "nba2k26" && it.id in bases }
        assertEquals(PACKS_CREES.count { it.jeu == "nba2k26" } * 2, gachettes.size)
        for (r in gachettes) {
            assertNotNull("${r.side}|${r.id} : L2/R2 tenue", r.cleAutre)
            assertNotNull("${r.side}|${r.id} : stick gauche poussé", r.cleStickG)
            assertNotNull("${r.side}|${r.id} : stick droit poussé", r.cleStickD)
        }
    }
}
