package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Courbes ajoutées en 3.404 d'après la liste des courbes : arcs de Lamé (exposants 3 et 4) et Gompertz. */
class NouvellesCourbesTest {
    private val nouvelles = listOf(Curve.LAME_PRECIS, Curve.LAME_REACTIF, Curve.SQUIRCLE_PRECIS, Curve.SQUIRCLE_REACTIF, Curve.GOMPERTZ)

    /** Écart moyen (racine de la moyenne des carrés) entre deux courbes, sur 101 points d'entrée. */
    private fun ecart(a: Curve, b: Curve): Double =
        Math.sqrt((0..100).map { i -> val d = (a.apply(i / 100f) - b.apply(i / 100f)).toDouble(); d * d }.average())

    @Test
    fun lesNouvellesCourbesSontALaFinEtProposees() {
        assertEquals(5, nouvelles.size)
        // L'ordre de l'énumération est le numéro enregistré : les anciennes courbes gardent leur numéro
        assertEquals(26, Curve.LAME_PRECIS.ordinal)
        assertEquals(listOf(26, 27, 28, 29, 30), nouvelles.map { it.ordinal })
        assertEquals(Curve.CISSOIDE.ordinal - 1, Curve.GOMPERTZ.ordinal)   // la cissoïde (3.426) vient après, puis les courbes de tir de 2K26 (3.464)
        for (c in nouvelles) assertTrue("$c proposée", c in COURBES)
    }

    @Test
    fun chaqueCourbePartDeZeroEtArriveACentPourCentSansReculer() {
        for (c in nouvelles) {
            assertEquals("$c : départ", 0.0, c.apply(0f).toDouble(), 1e-6)
            assertEquals("$c : arrivée", 1.0, c.apply(1f).toDouble(), 1e-6)
            var avant = 0f
            for (i in 1..200) {
                val v = c.apply(i / 200f)
                assertTrue("$c : recule en ${i / 200.0}", v >= avant)
                assertTrue("$c : hors de 0 à 1 en ${i / 200.0}", v in 0f..1f)
                avant = v
            }
        }
    }

    @Test
    fun lesValeursCorrespondentAuxFormules() {
        // Valeurs calculées à part : Lamé n=3 précis 1 − (1 − x³)^(1/3), son symétrique 1 − précis(1 − x), idem n=4, Gompertz exp(−5·exp(−5x)) ramenée de 0 à 1
        val attendu = mapOf(
            Curve.LAME_PRECIS to listOf(0.0003, 0.0052, 0.0435, 0.1669, 0.3529),
            Curve.LAME_REACTIF to listOf(0.6471, 0.8331, 0.9565, 0.9948, 0.9997),
            Curve.SQUIRCLE_PRECIS to listOf(0.0, 0.0010, 0.0160, 0.0907, 0.2342),
            Curve.SQUIRCLE_REACTIF to listOf(0.7658, 0.9093, 0.9840, 0.9990, 1.0),
            Curve.GOMPERTZ to listOf(0.0432, 0.2416, 0.6839, 0.9190, 0.9782)
        )
        val entrees = listOf(0.1f, 0.25f, 0.5f, 0.75f, 0.9f)
        for ((c, valeurs) in attendu) for ((i, x) in entrees.withIndex()) assertEquals("$c en $x", valeurs[i], c.apply(x).toDouble(), 0.0006)
    }

    @Test
    fun uneCourbePreciseResteBasseEtUneCourbeReactiveMonteVite() {
        for (c in listOf(Curve.LAME_PRECIS, Curve.SQUIRCLE_PRECIS)) assertTrue("$c : précise", c.apply(0.5f) < 0.05f)
        for (c in listOf(Curve.LAME_REACTIF, Curve.SQUIRCLE_REACTIF)) assertTrue("$c : réactive", c.apply(0.1f) > 0.6f)
        // L'exposant 4 va plus loin que l'exposant 3, des deux côtés
        assertTrue(Curve.SQUIRCLE_PRECIS.apply(0.75f) < Curve.LAME_PRECIS.apply(0.75f))
        assertTrue(Curve.SQUIRCLE_REACTIF.apply(0.1f) > Curve.LAME_REACTIF.apply(0.1f))
    }

    @Test
    fun chaqueNouvelleCourbeEstDifferenteDeToutesLesAutres() {
        for (c in nouvelles) for (autre in Curve.values()) {
            if (autre == c) continue
            assertTrue("$c ressemble trop à $autre (${ecart(c, autre)})", ecart(c, autre) >= 0.05)
        }
    }

    @Test
    fun lesCourbesRetireesGardentLeurRemplacanteMemeAvecLesNouvelles() {
        // Les remplaçantes restent les plus proches parmi toutes les courbes proposées, nouvelles comprises
        for (c in COURBES_RETIREES) assertEquals("$c", (COURBES - COURBES_DE_REGLE).minByOrNull { ecart(c, it) }, c.remplacante())
    }

    @Test
    fun lesPointsDeChaqueNouvelleCourbeSontAcceptesParLaManette() {
        for (c in nouvelles) {
            val p = pointsDeFormes(listOf(c))
            assertEquals("$c", 11, p.size)
            assertEquals("$c", 0 to 0, p.first())
            assertEquals("$c", 100 to 100, p.last())
            assertEquals("$c", p, CurvePoints.clean(p))
            for (code in ScufProtocol.ECRITURES_COURBE) {
                val trame = ScufProtocol.read(code, 0, 0, p.size, *p.flatMap { listOf(it.first, it.second) }.toIntArray())
                assertNull("$c : la manette doit l'accepter", ScufProtocol.refus(trame))
            }
        }
    }
}
