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
        for ((k, t) in TECHNIQUES_COUP) assertTrue("$k $t", existe(k.first, k.second, t))
        for ((k, v) in TECHNIQUES_LONGUE_STICK) { assertEquals(2, v.size); for (t in v) assertTrue("$k $t", existe(k.first, k.second, t)) }
        for ((k, t) in TECHNIQUES_LONGUE_GACHETTE) assertTrue("$k $t", existe(k.first, k.second + 2, t))
        for ((k, t) in TECHNIQUES_DOUBLE_GACHETTE) assertTrue("$k $t", existe(k.first, k.second + 2, t))
    }

    @Test
    fun lesTirsDes2K26CouvrentToutesLesRegles() {
        for ((pk, l) in TIRS_PAR_DECLENCHEUR_PACK) assertEquals(pk, TIRS_PAR_DECLENCHEUR.size, l.size)
    }
}
