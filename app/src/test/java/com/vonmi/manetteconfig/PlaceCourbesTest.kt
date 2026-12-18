package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** La place automatique des courbes à la sélection d'un jeu : calculée selon l'objectif, partagée entre les couches, et appliquée aux points enregistrés et envoyés. */
class PlaceCourbesTest {
    private val toutes = Curve.values().toList()
    private val essais: List<List<Curve>> = toutes.map { listOf(it) } + toutes.map { listOf(it, Curve.SMOOTH) }
    private val totaux = listOf(-20, -10, -6, 4, 6, 10, 20)

    private fun valide(p: List<Pair<Int, Int>>, nom: String) {
        assertEquals(nom, 11, p.size)
        assertEquals(nom, 0 to 0, p.first())
        assertEquals(nom, 100 to 100, p.last())
        assertEquals(nom, p, CurvePoints.clean(p))
        val trame = ScufProtocol.read(0x64, 0, 0, p.size, *p.flatMap { listOf(it.first, it.second) }.toIntArray())
        assertTrue("$nom : la manette doit l'accepter", ScufProtocol.refus(trame) == null)
    }

    @Test
    fun lObjectifDonneLaPlace() {
        assertEquals(10, placeObjectif("reactif"))
        assertEquals(-10, placeObjectif("precis"))
        assertEquals(0, placeObjectif("equilibre"))
        assertEquals(0, placeObjectif("fond"))
        assertTrue(placeObjectif("precis") < placeObjectif("equilibre") && placeObjectif("equilibre") < placeObjectif("reactif"))
    }

    @Test
    fun laPlaceSePartageEntreLesCouchesSansPerdreDeValeur() {
        assertEquals(emptyList<Int>(), repartirPlace(10, 0))
        for (couches in 1..4) for (total in -25..25) {
            val l = repartirPlace(total, couches)
            val attendu = total.coerceIn(-20, 20)
            assertEquals("$total sur $couches", couches, l.size)
            assertEquals("$total sur $couches", attendu, l.sum())
            assertTrue("$total sur $couches : écart", l.maxOrNull()!! - l.minOrNull()!! <= 1)
            assertTrue("$total sur $couches : limites", l.all { it in -20..20 })
            // Tout du même sens que le total
            assertTrue("$total sur $couches : sens", l.all { if (attendu >= 0) it >= 0 else it <= 0 })
        }
        assertEquals(listOf(10), repartirPlace(10, 1))
        assertEquals(listOf(5, 5), repartirPlace(10, 2))
        assertEquals(listOf(-5, -5), repartirPlace(-10, 2))
        assertEquals(listOf(20), repartirPlace(35, 1))
    }

    @Test
    fun sansPlaceLesPointsSontExactementLesAnciens() {
        for (seq in essais) {
            assertEquals("$seq", pointsDeFormes(seq), pointsDeFormesPlacees(seq, List(seq.size) { 0 }))
            assertEquals("$seq", pointsDeFormes(seq), pointsPlaces(seq, 0))
        }
    }

    @Test
    fun laPlaceMonteOuBaisseLaCourbeSansToucherLesExtremites() {
        val avant = CurvePoints.placementAuto
        try {
            // Points tous les 10 % pour comparer point par point
            CurvePoints.placementAuto = false
            for (c in toutes) {
                val zero = croissant(pointsDeForme(c))
                for (d in listOf(4, 10, 20)) {
                    val haut = pointsPlaces(listOf(c), d)
                    val bas = pointsPlaces(listOf(c), -d)
                    assertEquals("$c $d", 0 to 0, haut.first()); assertEquals("$c $d", 100 to 100, haut.last())
                    assertEquals("$c -$d", 0 to 0, bas.first()); assertEquals("$c -$d", 100 to 100, bas.last())
                    for (i in 0..10) {
                        assertTrue("$c +$d point $i", haut[i].second >= zero[i].second)
                        assertTrue("$c -$d point $i", bas[i].second <= zero[i].second)
                    }
                }
            }
        } finally {
            CurvePoints.placementAuto = avant
        }
    }

    @Test
    fun uneCourbeNeReculeJamaisQuandOnPousseLePlusLoin() {
        for (seq in essais) for (d in totaux) {
            val p = pointsPlaces(seq, d)
            assertTrue("$seq $d : $p", p.zipWithNext().all { (a, b) -> b.second >= a.second && b.first > a.first })
        }
    }

    @Test
    fun lesPointsPlacesSontUneCourbeAcceptee() {
        for (seq in essais) for (d in totaux) valide(pointsPlaces(seq, d), "$seq place $d")
    }

    @Test
    fun lePlacementAutomatiqueNEstJamaisPireQueLesPointsHabituels() {
        val avant = CurvePoints.placementAuto
        try {
            for (seq in essais) for (d in totaux) {
                val places = repartirPlace(d, seq.size)
                val f = enveloppeCroissante(couchesContinues(seq.mapIndexed { i, c -> c to places[i] }))
                CurvePoints.placementAuto = false
                val base = pointsPlaces(seq, d)
                CurvePoints.placementAuto = true
                val res = pointsPlaces(seq, d)
                assertTrue("$seq $d : ${CurvePoints.ecartMax(f, res)} contre ${CurvePoints.ecartMax(f, base)}", CurvePoints.ecartMax(f, res) <= CurvePoints.ecartMax(f, base) + 1e-9)
            }
        } finally {
            CurvePoints.placementAuto = avant
        }
    }

    @Test
    fun lEnveloppeNeFaitQueMonter() {
        val f = { x: Double -> 50.0 + 40.0 * Math.sin(x / 100.0 * 2 * Math.PI) }
        val e = enveloppeCroissante(f)
        var avant = -1.0
        for (i in 0..200) {
            val v = e(i / 2.0)
            assertTrue("en ${i / 2.0}", v >= avant - 1e-9)
            avant = v
        }
        // Là où f monte déjà, l'enveloppe la suit
        assertEquals(f(10.0), e(10.0), 0.05)
        // Là où f redescend, elle garde le plus haut déjà atteint
        assertTrue(e(80.0) >= f(25.0) - 0.05)
    }

    @Test
    fun lesPacksDeChaqueJeuAvecLeurPlaceSontDesCourbesAcceptees() {
        var n = 0
        for (p in PACKS_CREES) {
            for (st in listOf(p.sg, p.sd)) for (e in listOfNotNull(st.base, st.l2, st.r2, st.autre)) {
                // Sans place (équilibré), ce sont les points d'avant : seuls les états déplacés sont contrôlés ici
                if (placeObjectif(e.objectif) != 0) { valide(pointsPlaces(e.formes, placeObjectif(e.objectif)), "${p.jeu} ${p.id} stick ${e.objectif}"); n++ }
            }
            for (g in listOf(p.l2, p.r2)) for (e in listOfNotNull(g.base, g.autre, g.stickG, g.stickD)) {
                val obj = ACTIONS_GACHETTE.firstOrNull { it.id == e.action }?.objectif ?: "equilibre"
                if (placeObjectif(obj) != 0) { valide(pointsPlaces(e.formes, placeObjectif(obj)), "${p.jeu} ${p.id} gâchette ${e.action}"); n++ }
            }
        }
        assertTrue("$n états contrôlés", n > 50)
    }

    @Test
    fun laPlaceChangeVraimentLaCourbeDesPacks() {
        // Un état précis est plus bas qu'avant, un état réactif plus haut : sinon la place n'aurait rien appliqué
        val avant = CurvePoints.placementAuto
        try {
            CurvePoints.placementAuto = false
            var plusBas = 0
            var plusHaut = 0
            for (p in PACKS_CREES) for (st in listOf(p.sg, p.sd)) for (e in listOfNotNull(st.base, st.l2, st.r2, st.autre)) {
                val zero = pointsDeFormes(e.formes)
                val place = pointsPlaces(e.formes, placeObjectif(e.objectif))
                when (e.objectif) {
                    "precis" -> if (place != zero) { plusBas++; val borne = croissant(zero); assertTrue(place.indices.all { place[it].second <= borne[it].second }) }
                    "reactif" -> if (place != zero) { plusHaut++; assertTrue(place.indices.all { place[it].second >= zero[it].second }) }
                    else -> assertEquals(zero, place)
                }
            }
            assertTrue("états précis modifiés : $plusBas", plusBas > 0)
            assertTrue("états réactifs modifiés : $plusHaut", plusHaut > 0)
            assertNotEquals(pointsDeFormes(listOf(Curve.LOGISTIQUE)), pointsPlaces(listOf(Curve.LOGISTIQUE), -10))
        } finally {
            CurvePoints.placementAuto = avant
        }
    }
}
