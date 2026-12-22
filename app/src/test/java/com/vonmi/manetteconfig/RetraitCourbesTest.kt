package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Retrait de Linéaire, Exponentielle et Agressive (courbes de l'application officielle SCUF) : plus proposées nulle part, et les réglages déjà enregistrés
 * qui les utilisent passent à la courbe gardée la plus proche, sans décaler les autres numéros enregistrés.
 */
class RetraitCourbesTest {
    private val retirees = listOf(Curve.LINEAR, Curve.EXPO, Curve.AGGRESSIVE)

    /** Écart moyen (racine de la moyenne des carrés) entre deux courbes, sur 101 points d'entrée. */
    private fun ecart(a: Curve, b: Curve): Double =
        Math.sqrt((0..100).map { i -> val d = (a.apply(i / 100f) - b.apply(i / 100f)).toDouble(); d * d }.average())

    @Test
    fun lesTroisCourbesRetireesNeSontPlusDansLesListes() {
        assertEquals(retirees.toSet(), COURBES_RETIREES)
        assertEquals(Curve.values().size - 3, COURBES.size)
        for (c in retirees) assertFalse("$c ne doit plus être proposée", c in COURBES)
        // Les autres courbes restent, dans l'ordre de leurs numéros enregistrés
        assertEquals(COURBES.map { it.ordinal }.sorted(), COURBES.map { it.ordinal })
        for (c in listOf(Curve.DYNAMIC, Curve.SMOOTH, Curve.SINUSOIDAL, Curve.LOGARITHMIC, Curve.STEPPED)) assertTrue("$c doit rester", c in COURBES)
        for (c in Curve.values().filter { it.ordinal >= Curve.ENHANCED.ordinal }) assertTrue("$c (courbe ajoutée) doit rester", c in COURBES)
    }

    @Test
    fun uneCourbeRetireeEstRemplaceeParLaPlusProche() {
        for (c in retirees) {
            val r = c.remplacante()
            assertTrue("$c : la remplaçante doit être proposée", r in COURBES)
            val plusProche = (COURBES - COURBES_DE_REGLE).minByOrNull { ecart(c, it) }
            assertEquals("$c : remplaçante", plusProche, r)
        }
        for (c in COURBES) assertEquals("$c se remplace elle-même", c, c.remplacante())
    }

    @Test
    fun unNumeroEnregistreDonneToujoursUneCourbeProposee() {
        for (n in Curve.values().indices) {
            val c = courbeEnregistree(n)
            assertTrue("numéro $n : ${c} n'est pas proposée", c in COURBES)
            if (Curve.values()[n] in COURBES) assertEquals("numéro $n : une courbe gardée ne change pas", Curve.values()[n], c)
        }
        // Un numéro hors liste ne plante pas
        assertTrue(courbeEnregistree(-3) in COURBES)
        assertTrue(courbeEnregistree(9999) in COURBES)
    }

    @Test
    fun lesCouchesParDefautSontDesCourbesProposees() {
        assertEquals(4, COUCHES_DEFAUT.size)
        for (n in COUCHES_DEFAUT) assertTrue("couche par défaut ${Curve.values()[n]}", Curve.values()[n] in COURBES)
    }

    @Test
    fun lesPositionsDesSticksSuiventLaNouvelleListe() {
        val nb = NB_COURBES_AVANT_RETRAIT
        // Seules les courbes d'avant le retrait comptent dans les anciennes positions (les courbes ajoutées depuis sont à la fin)
        for (c in Curve.values().take(nb)) {
            val attendu = COURBES.indexOf(c.remplacante())
            assertEquals("stick, courbe $c", attendu, positionApresRetrait(true, c.ordinal))
        }
        // Avant : « Personnalisé » à la suite des courbes, puis les ★ ; après : la ligne cachée à la suite des courbes proposées, puis les ★
        assertEquals(COURBES.size, positionApresRetrait(true, nb))
        assertEquals(COURBES.size + 1, positionApresRetrait(true, nb + 1))
        assertEquals(COURBES.size + 5, positionApresRetrait(true, nb + 5))
    }

    @Test
    fun lesPositionsDesGachettesGardentLesModesEtSuiventLaNouvelleListe() {
        val modes = TRIG_MODES.size
        val nb = NB_COURBES_AVANT_RETRAIT
        for (p in 0 until modes) assertEquals("mode $p", p, positionApresRetrait(false, p))
        for (c in Curve.values().take(nb)) {
            val attendu = modes + COURBES.indexOf(c.remplacante())
            assertEquals("gâchette, forme $c", attendu, positionApresRetrait(false, modes + c.ordinal))
        }
        assertEquals(modes + COURBES.size, positionApresRetrait(false, modes + nb))
        assertEquals(modes + COURBES.size + 2, positionApresRetrait(false, modes + nb + 2))
    }

    @Test
    fun lesCourbesAjouteesApresLeRetraitDecalentSeulementLaLigneCacheeEtLesEtoiles() {
        // Position enregistrée en 3.403 (23 courbes proposées) : les courbes ajoutées ensuite sont à la fin, donc celles d'avant ne bougent pas
        val ajoutees = COURBES.size - NB_COURBES_PROPOSEES_403
        assertTrue("des courbes ont été ajoutées depuis la 3.403", ajoutees > 0)
        for (stick in listOf(true, false)) {
            val debut = if (stick) 0 else TRIG_MODES.size
            for (p in 0 until debut + NB_COURBES_PROPOSEES_403) assertEquals("avant la ligne cachée $p", p, positionApresAjout(stick, p, NB_COURBES_PROPOSEES_403))
            assertEquals("ligne cachée", debut + COURBES.size, positionApresAjout(stick, debut + NB_COURBES_PROPOSEES_403, NB_COURBES_PROPOSEES_403))
            assertEquals("première ★", debut + COURBES.size + 1, positionApresAjout(stick, debut + NB_COURBES_PROPOSEES_403 + 1, NB_COURBES_PROPOSEES_403))
            // Une liste déjà à jour ne bouge pas
            for (p in 0..debut + COURBES.size + 3) assertEquals("liste à jour $p", p, positionApresAjout(stick, p, COURBES.size))
        }
    }

    @Test
    fun lesPoidsDuMelangeIgnorentLesCourbesRetirees() {
        for ((objectif, poids) in MELANGE_POIDS) {
            assertEquals("$objectif : un poids par forme jusqu'à Gauss cumulée", Curve.GAUSS_CUMULEE.ordinal + 1, poids.size)
            assertEquals("$objectif : la somme des poids", 1.0, poids.sum(), 1e-3)
            for (c in retirees) assertEquals("$objectif : poids de $c", 0.0, poids[c.ordinal], 0.0)
        }
    }

    @Test
    fun aucunPackNUtiliseUneCourbeRetiree() {
        for (p in PACKS_CREES) {
            val etats = listOf(p.sg, p.sd).flatMap { s -> listOfNotNull(s.base, s.l2, s.r2, s.autre) }.map { it.formes } +
                listOf(p.l2, p.r2).flatMap { g -> listOfNotNull(g.base, g.autre, g.stickG, g.stickD) }.map { it.formes }
            for (f in etats) for (c in f) assertFalse("${p.jeu}|${p.id} : $c est retirée", c in COURBES_RETIREES)
        }
    }
}
