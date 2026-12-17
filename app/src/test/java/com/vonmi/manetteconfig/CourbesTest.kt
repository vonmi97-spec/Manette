package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Placement automatique des 11 points : jamais pire que les points tous les 10 %, et toujours une courbe que la manette accepte. */
class CourbesTest {
    private val droite = CurvePoints.EVEN.map { it to it }

    // Couche « très réactive » : sortie = entrée puissance 0,4, arrondie au pour cent comme le fait l'appli
    private val reactive = CurvePoints.EVEN.map { x -> x to Math.round(100.0 * Math.pow(x / 100.0, 0.4)).toInt() }

    private fun valide(p: List<Pair<Int, Int>>) {
        assertEquals(11, p.size)
        assertEquals(0 to 0, p.first())
        assertEquals(100 to 100, p.last())
        assertEquals(p, CurvePoints.clean(p))
    }

    @Test
    fun uneDroiteResteTousLesDixPourCent() {
        assertEquals(droite, CurvePoints.adapter(CurvePoints.courbeContinue(listOf(droite), true)))
    }

    @Test
    fun uneCourbeRaideAuDepartRapprocheLesPointsDuDepart() {
        val f = CurvePoints.courbeContinue(listOf(reactive), true)
        val base = reactive
        val res = CurvePoints.adapter(f, base)
        valide(res)
        assertNotEquals(base, res)
        assertTrue("écart avant ${CurvePoints.ecartMax(f, base)}", CurvePoints.ecartMax(f, res) < CurvePoints.ecartMax(f, base) - 0.5)
        assertTrue(CurvePoints.ecartMax(f, res) < 1.0)
        // Les points se resserrent au départ : le premier intervalle est plus court que 10 %
        assertTrue(res[1].first < 10)
    }

    @Test
    fun jamaisPireQueLesPointsHabituelsPourToutesLesFormes() {
        val formes = Curve.values().toList()
        val essais = formes.map { listOf(it) } + formes.flatMap { a -> listOf(Curve.SMOOTH, Curve.AGGRESSIVE, Curve.SINUSOIDAL).map { b -> listOf(a, b) } }
        val avant = CurvePoints.placementAuto
        try {
            for (seq in essais) {
                val f = { x: Double -> formesDouble(seq, x) }
                CurvePoints.placementAuto = false
                val base = pointsDeFormes(seq)
                CurvePoints.placementAuto = true
                val res = pointsDeFormes(seq)
                assertEquals("$seq", 11, res.size)
                if (res != base) {
                    valide(res)
                    assertTrue("$seq", CurvePoints.ecartMax(f, res) <= CurvePoints.ecartMax(f, base) - 0.2 + 1e-9)
                }
            }
        } finally {
            CurvePoints.placementAuto = avant
        }
    }

    @Test
    fun laCourbeAgressiveSeRapprocheBeaucoupDeLaVraieCourbe() {
        // Points habituels : un point tous les 10 %, sorties tronquées comme à l'écran des couches
        val base = CurvePoints.EVEN.map { x -> x to (Curve.AGGRESSIVE.apply(x / 100f) * 100).toInt().coerceIn(0, 100) }
        val f = couchesContinues(listOf(Curve.AGGRESSIVE to 0))
        val res = CurvePoints.adapter(f, base)
        valide(res)
        assertTrue("avant ${CurvePoints.ecartMax(f, base)}", CurvePoints.ecartMax(f, base) > 5.0)
        assertTrue("après ${CurvePoints.ecartMax(f, res)}", CurvePoints.ecartMax(f, res) < 1.5)
    }

    @Test
    fun lePlacementOptimalRameneLesCourbesDouceEtCubiqueSousUnDemiPoint() {
        // Anciennement 0,70 et 0,86 point d'écart avec les points tous les 10 % : le placement optimal descend à 0,2 et 0,5
        val douce = { x: Double -> 100.0 * Math.pow(x / 100.0, 1.6) }
        val cube = { x: Double -> 100.0 * Math.pow(x / 100.0, 3.0) }
        for (f in listOf(douce, cube)) {
            val grille = CurvePoints.EVEN.map { x -> x to Math.round(f(x.toDouble())).toInt().coerceIn(0, 100) }
            val res = CurvePoints.adapter(f, grille)
            valide(res)
            assertNotEquals(grille, res)
            assertTrue("après ${CurvePoints.ecartMax(f, res)}", CurvePoints.ecartMax(f, res) < 0.6)
        }
    }

    @Test
    fun uneZoneMorteSuivieDUneDroiteEstSuivieSansEcart() {
        // 0 jusqu'à 8 %, puis une droite : 11 points suffisent pour la suivre exactement
        val f = { x: Double -> if (x < 8.0) 0.0 else (x - 8.0) * 100.0 / 92.0 }
        val grille = CurvePoints.EVEN.map { x -> x to Math.round(f(x.toDouble())).toInt().coerceIn(0, 100) }
        val res = CurvePoints.adapter(f, grille)
        valide(res)
        assertTrue("après ${CurvePoints.ecartMax(f, res)}", CurvePoints.ecartMax(f, res) < 0.1)
    }

    @Test
    fun lesPointsPlacesPassentLeGardeFouEtResteDesCourbesAcceptees() {
        val formes = Curve.values().toList()
        val avant = CurvePoints.placementAuto
        try {
            for (seq in formes.map { listOf(it) } + formes.map { listOf(it, Curve.SMOOTH) }) {
                CurvePoints.placementAuto = false
                val base = pointsDeFormes(seq)
                CurvePoints.placementAuto = true
                val res = pointsDeFormes(seq)
                // Les points déplacés forment une courbe propre ; ceux qui restent sont exactement ceux d'avant
                if (res != base) valide(res)
                for (code in ScufProtocol.ECRITURES_COURBE) {
                    val trame = ScufProtocol.read(code, 0, 0, res.size, *res.flatMap { listOf(it.first, it.second) }.toIntArray())
                    assertTrue("$seq $res", ScufProtocol.refus(trame) == null)
                }
            }
        } finally {
            CurvePoints.placementAuto = avant
        }
    }

    @Test
    fun toutesLesFormesFinissentExactementACentPourCent() {
        for (c in Curve.values()) {
            val p = pointsDeForme(c)
            assertEquals("$c", 0 to 0, p.first())
            assertEquals("$c", 100 to 100, p.last())
        }
    }

    @Test
    fun laCatenaireEstPlaceeSurSaVraieCourbe() {
        // Avant : dernier point à 99 %, donc jamais placée au mieux. Seule, puis empilée sur Agressive.
        for (seq in listOf(listOf(Curve.CATENAIRE), listOf(Curve.CATENAIRE, Curve.AGGRESSIVE))) {
            val f = { x: Double -> formesDouble(seq, x) }
            val res = pointsDeFormes(seq)
            valide(res)
            assertTrue("$seq écart ${CurvePoints.ecartMax(f, res)}", CurvePoints.ecartMax(f, res) < 1.0)
        }
    }

    @Test
    fun uneCourbeQuiNeVaPasDeZeroACentResteTelle() {
        val relevee = listOf(0 to 20) + CurvePoints.EVEN.drop(1).map { x -> x to maxOf(20, Math.round(100.0 * Math.pow(x / 100.0, 0.4)).toInt()) }
        val f = { x: Double -> Math.pow(x / 100.0, 0.4) * 100.0 }
        assertEquals(relevee, CurvePoints.adapter(f, relevee))
    }

    @Test
    fun laCourbeReglableDouceSeRapprocheBeaucoupDeLaVraieCourbe() {
        val p = 1.0 + 1000 / 100.0 * 1.5
        val f = { x: Double -> 100.0 * Math.pow(x / 100.0, p) }
        val base = CurvePoints.EVEN.map { x -> x to (f(x.toDouble())).toInt().coerceIn(0, 100) }
        val res = CurvePoints.intensite(-1000)!!
        valide(res)
        assertTrue("avant ${CurvePoints.ecartMax(f, base)}", CurvePoints.ecartMax(f, base) > 10.0)
        assertTrue("après ${CurvePoints.ecartMax(f, res)}", CurvePoints.ecartMax(f, res) < 1.5)
    }

    @Test
    fun laCourbeReglableRaideNeSortJamaisMieuxQueSaGrille() {
        for (t in listOf(30, 100, 300, 1000, 5000, 25000)) {
            val p = 1.0 + minOf(t, 25000) / 100.0 * 3.0
            val f = { x: Double -> 100.0 * (1.0 - Math.pow(1.0 - x / 100.0, p)) }
            val res = CurvePoints.intensite(t)!!
            valide(res)
            val grille = listOf(0, 1, 2, 3, 5, 8, 12, 20, 40, 70, 100).map { x -> x to Math.round(f(x.toDouble())).toInt().coerceIn(0, 100) }
            assertTrue("t=$t", CurvePoints.ecartMax(f, res) <= CurvePoints.ecartMax(f, grille) + 1e-9)
        }
        // Départ relevé (au-delà de 25000) : le premier point reste relevé, comme avant
        assertTrue(CurvePoints.intensite(39000)!!.first().second > 0)
        assertEquals(null, CurvePoints.intensite(0))
    }

    @Test
    fun reglageCoupeLesPointsRestentCeuxDeBase() {
        val avant = CurvePoints.placementAuto
        try {
            CurvePoints.placementAuto = false
            val f = CurvePoints.courbeContinue(listOf(reactive), true)
            assertEquals(reactive, CurvePoints.adapter(f, reactive))
        } finally {
            CurvePoints.placementAuto = avant
        }
    }

    @Test
    fun lissageSansArrondiCorrespondAuLissageArrondi() {
        for (x in 0..100) {
            assertEquals(CurvePoints.atLisse(reactive, x), Math.round(CurvePoints.atLisseD(reactive, x.toDouble())).toInt().coerceIn(0, 100))
        }
    }
}
