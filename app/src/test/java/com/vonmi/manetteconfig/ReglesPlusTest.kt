package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Règles ajoutées en 3.434 : direction du stick, coup rapide, appui long, double appui (fonctions pures et techniques). */
class ReglesPlusTest {
    @Test
    fun leSecteurSuitLAxeLePlusPousse() {
        assertEquals(0, secteurStick(0.1f, 0.9f))
        assertEquals(1, secteurStick(-0.2f, -0.8f))
        assertEquals(2, secteurStick(-0.9f, 0.3f))
        assertEquals(3, secteurStick(0.7f, -0.5f))
    }

    @Test
    fun lesTechniquesDesNouvellesReglesExistentDansLeurJeu() {
        fun existe(jeu: String, element: Int, t: String) = TECHNIQUES_JEUX.any { it.jeu == jeu && it.element == element && it.id == "tq_$t" }
        for ((k, v) in TECHNIQUES_DIRECTION) { assertEquals(4, v.size); for (t in v) assertTrue("$k $t", existe(k.first, k.second, t)) }
        for ((k, t) in TECHNIQUES_COUP) { assertEquals("coup rapide : stick droit seulement", 1, k.second); assertTrue("$k $t", existe(k.first, k.second, t)) }
        for ((k, v) in TECHNIQUES_COUP_DIRECTION) { assertEquals(1, k.second); assertEquals(4, v.size); for (t in v) assertTrue("$k $t", existe(k.first, k.second, t)) }
        for ((k, v) in TECHNIQUES_LONGUE_STICK) { assertEquals(2, v.size); for (t in v) assertTrue("$k $t", existe(k.first, k.second, t)) }
        for ((k, t) in TECHNIQUES_LONGUE_GACHETTE) assertTrue("$k $t", existe(k.first, k.second + 2, t))
        for ((k, t) in TECHNIQUES_DOUBLE_GACHETTE) assertTrue("$k $t", existe(k.first, k.second + 2, t))
    }

    @Test
    fun lesTirsDes2K26CouvrentToutesLesRegles() {
        for ((pk, l) in TIRS_PAR_DECLENCHEUR_PACK) assertEquals(pk, TIRS_PAR_DECLENCHEUR.size, l.size)
    }

    @Test
    fun leRaccourciDeF1NeReagitQuADroiteEtAGauche() {
        assertEquals(-1, sensRaccourciF1(-0.9f, 0.1f))
        assertEquals(1, sensRaccourciF1(0.85f, -0.2f))
        assertEquals("rapport (haut) : rien", 0, sensRaccourciF1(0.1f, 0.95f))
        assertEquals("rapport (bas) : rien", 0, sensRaccourciF1(-0.2f, -0.9f))
        assertEquals("diagonale : rien", 0, sensRaccourciF1(0.7f, 0.6f))
        assertEquals("pluie", packRaccourciF1(-1))
        assertEquals("sec", packRaccourciF1(1))
        for (id in listOf("pluie", "sec")) assertTrue(PACKS_CREES.any { it.jeu == "f1" && it.id == id })
    }
}
