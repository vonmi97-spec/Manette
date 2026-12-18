package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tir infiniment précis de 2K26 : une courbe de stick plus douce que le tir ultra précis, qui monte pourtant jusqu'à 100 % (fonctions pures). */
class TirInfiniPrecisTest {
    // Tir ultra précis : courbe précise du jeu (x puissance 2,5), place de l'objectif (−10) et réglage (−6)
    private val ultra = pointsPlaces(listOf(Curve.ENHANCED_PLUS), -16)
    private val infini = pointsPlaces(TirInfiniPrecis.FORMES, TirInfiniPrecis.AJUSTE)

    @Test
    fun laCourbeEstValide() {
        assertEquals(11, infini.size)
        assertEquals(0 to 0, infini.first())
        assertEquals(100 to 100, infini.last())
        for (i in 1 until infini.size) assertTrue("sortie qui baisse au point $i", infini[i].second >= infini[i - 1].second)
        for (i in 1 until infini.size) assertTrue("entrée qui ne monte pas au point $i", infini[i].first > infini[i - 1].first)
    }

    @Test
    fun elleEstPlusDouceQueLeTirUltraPrecisPartout() {
        for (x in listOf(30.0, 50.0, 60.0, 70.0, 80.0, 90.0)) {
            assertTrue("à $x % : ${CurvePoints.atD(infini, x)} contre ${CurvePoints.atD(ultra, x)}", CurvePoints.atD(infini, x) <= CurvePoints.atD(ultra, x) + 0.5)
        }
        assertTrue("à 75 % elle doit être nettement plus douce", CurvePoints.atD(infini, 75.0) < CurvePoints.atD(ultra, 75.0) - 5.0)
    }

    @Test
    fun ellePermetEncoreDeFaireLeTir() {
        // Un tir au stick demande de tirer puis de pousser le stick presque à fond : au bord la sortie doit être entière, et à 90 % elle reste largement utilisable
        assertEquals(100.0, CurvePoints.atD(infini, 100.0), 0.01)
        assertTrue("à 90 % : ${CurvePoints.atD(infini, 90.0)}", CurvePoints.atD(infini, 90.0) >= 50.0)
    }

    @Test
    fun saFormeEstRonde() {
        assertEquals(0, TirInfiniPrecis.FORME)
    }

    @Test
    fun leStickDroitDesTroisPacksDe2K26EstLeTirInfiniPrecisSansChangementAutomatique() {
        for (id in listOf("competitif", "precision", "tournoi")) {
            val p = PACKS_CREES.first { it.jeu == "nba2k26" && it.id == id }
            assertEquals("$id : objectif", "precis", p.sd.base.objectif)
            assertEquals("$id : courbes", TirInfiniPrecis.FORMES, p.sd.base.formes)
            assertNull("$id : rien ne change quand L2 est tenue", p.sd.l2)
            assertNull("$id : rien ne change quand R2 est tenue", p.sd.r2)
            assertNull("$id : rien ne change quand le stick gauche est poussé", p.sd.autre)
            assertEquals("$id : forme ronde", List(3) { TirInfiniPrecis.FORME }, FORMES_CREES.getValue("nba2k26|1|$id").toList())
            val r = reglagesSticksCrees().first { it.jeu == "nba2k26" && it.side == 1 && it.id == "c_$id" }
            assertEquals("$id : place du tir infiniment précis", TirInfiniPrecis.AJUSTE, r.ajuste)
            assertEquals("$id : forme du réglage", TirInfiniPrecis.FORME, r.forme)
            assertEquals("$id : aucune règle", listOf("", "", ""), r.regles)
        }
    }

    @Test
    fun leTirInfiniPrecisEstPrisDOfficeALaSelectionDuJeu() {
        assertEquals("tirmax", STICK_DEFAUT_JEU["nba2k26|1"])
    }

    @Test
    fun lesAutresJeuxGardentLaPlaceDeLeursPacks() {
        for (r in reglagesSticksCrees().filter { !(it.jeu == "nba2k26" && it.side == 1) }) assertEquals("${r.jeu}|${r.side}|${r.id}", 0, r.ajuste)
    }
}
