package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** « Neutraliser les options du jeu » : la zone morte du jeu est annulée par un départ relevé, la courbe reste valide pour la manette. */
class NeutreJeuTest {
    private val droite = CurvePoints.EVEN.map { it to it }

    private fun valide(p: List<Pair<Int, Int>>) {
        assertEquals(11, p.size)
        assertEquals(0 to 0, p.first())
        assertEquals(100 to 100, p.last())
        assertTrue("entrées qui reculent : $p", p.zipWithNext().all { (a, b) -> b.first > a.first })
        assertTrue("sorties qui descendent : $p", p.zipWithNext().all { (a, b) -> b.second >= a.second })
    }

    /** La trame d'écriture d'une courbe de stick, comme l'envoie l'appli. */
    private fun accepteeParLaManette(p: List<Pair<Int, Int>>) {
        val t = ScufProtocol.read(0x64, 0, 0, p.size, *p.flatMap { listOf(it.first, it.second) }.toIntArray())
        assertNull(ScufProtocol.refus(t))
    }

    @Test
    fun sansZoneLaCourbeNeChangePas() {
        assertEquals(droite, NeutreJeu.compenser(droite, 0))
    }

    @Test
    fun laCourbeSauteDesLePremierPourCent() {
        val c = NeutreJeu.compenser(droite, 10)
        valide(c)
        assertEquals(0 to 0, c[0])
        // 10 % de zone + 90 % de la droite à 1 % d'entrée : 10,9, arrondi à 11
        assertEquals(1 to 11, c[1])
    }

    @Test
    fun laSortieSuitLaFormuleSurToutLaCourse() {
        val c = NeutreJeu.compenser(droite, 10)
        for (x in 1..100) {
            val attendu = 10 + 0.9 * x
            assertEquals("entrée $x %", attendu, CurvePoints.atD(c, x.toDouble()), 1.0)
        }
    }

    @Test
    fun uneZoneDeTrenteDonneTrenteEtUnPeuPlusAUnPourCent() {
        val c = NeutreJeu.compenser(droite, 30)
        valide(c)
        assertEquals(1 to 31, c[1])
    }

    @Test
    fun laZoneEstLimiteeATrente() {
        assertEquals(NeutreJeu.compenser(droite, NeutreJeu.ZONE_MAX), NeutreJeu.compenser(droite, 99))
        assertEquals(droite, NeutreJeu.compenser(droite, -5))
    }

    @Test
    fun uneCourbeDouceResteFideleAuPackAuPlusDeuxPoints() {
        val pack = CurvePoints.slow(2.0)
        for (zone in listOf(3, 8, 15, 30)) {
            val c = NeutreJeu.compenser(pack, zone)
            valide(c)
            for (x in 1..100) assertEquals("zone $zone, entrée $x %", NeutreJeu.sortie(pack, zone, x.toDouble()), CurvePoints.atD(c, x.toDouble()), 2.0)
            assertTrue("la zone $zone doit être atteinte dès 1 %", c[1].first == 1 && c[1].second >= zone)
        }
    }

    @Test
    fun uneCourbeQuiAdejaUnPointAUnPourCentGardeSesEntrees() {
        val longue = CurvePoints.longue()
        val c = NeutreJeu.compenser(longue, 10)
        valide(c)
        assertEquals(longue.map { it.first }, c.map { it.first })
        // 30 % à 1 % d'entrée sur la courbe d'origine : 10 + 0,9 x 30 = 37
        assertEquals(1 to 37, c[1])
    }

    @Test
    fun uneCourbeSansOnzePointsOuQuiNePartPasDeZeroEstRendueTelleQuelle() {
        val courte = listOf(0 to 0, 50 to 50, 100 to 100)
        assertEquals(courte, NeutreJeu.compenser(courte, 10))
        val decalee = (0..10).map { (it * 10).coerceAtLeast(1) to it * 10 }
        assertEquals(decalee, NeutreJeu.compenser(decalee, 10))
    }

    @Test
    fun laCourbeCompenseeEstAccepteeParLeGardeFouDeLaManette() {
        val modeles = listOf(droite, CurvePoints.slow(2.0), CurvePoints.slow(1.5), CurvePoints.longue(), CurvePoints.ultraLongue(), CurvePoints.sensitivity(70))
        for (m in modeles) for (zone in 1..NeutreJeu.ZONE_MAX) {
            val c = NeutreJeu.compenser(m, zone)
            valide(c)
            accepteeParLaManette(c)
        }
    }

    @Test
    fun leStickDroitDeF1GardeLaZoneDuJeu() {
        assertFalse(zoneJeuPossible("f1", 1))
        assertTrue(zoneJeuPossible("f1", 0))
        for (g in JEUX_REGLAGE.filter { it.id != "f1" }) for (side in 0..1) assertTrue(zoneJeuPossible(g.id, side))
    }

    @Test
    fun linterrupteurSAllumeAvecLeJeuMaisNAgitQuApresLeReglageDeLaZone() {
        assertTrue(NeutreJeu.PAR_DEFAUT)
        assertTrue(neutreSansEffet("dav", true, listOf(0, 0)))
        assertFalse(neutreSansEffet("dav", true, listOf(8, 0)))
        assertFalse(neutreSansEffet("dav", true, listOf(0, 5)))
        assertFalse(neutreSansEffet("dav", false, listOf(0, 0)))
    }

    @Test
    fun surF1SeulLeStickGaucheCompteDansLeReglage() {
        assertTrue(neutreSansEffet("f1", true, listOf(0, 12)))
        assertFalse(neutreSansEffet("f1", true, listOf(6, 0)))
    }

    @Test
    fun chaqueJeuADeSaFiche() {
        assertEquals(JEUX_REGLAGE.map { it.id }, OPTIONS_JEUX.map { it.jeu })
        assertTrue(OPTIONS_JEUX.all { it.resume.length > 20 })
    }

    @Test
    fun seuleLaZoneDOrigineDeCyberpunkEstConnue() {
        assertEquals(15, zoneDefautJeu("cp2077", 0))
        assertEquals(15, zoneDefautJeu("cp2077", 1))
        for (g in JEUX_REGLAGE.filter { it.id != "cp2077" }) for (side in 0..1) assertEquals(0, zoneDefautJeu(g.id, side))
    }

    @Test
    fun laZoneDOrigineResteDansLaPlageEtLeStickDeF1EstExclu() {
        for (o in OPTIONS_JEUX) assertTrue(o.zoneDefaut in 0..NeutreJeu.ZONE_MAX)
        assertEquals(0, zoneDefautJeu("f1", 1))
        assertEquals(0, zoneDefautJeu("jeu_inconnu", 0))
    }

    @Test
    fun cyberpunkAnnuleSaZoneDOrigineDesLaSelectionEtLaManetteAccepteLaCourbe() {
        val zone = zoneDefautJeu("cp2077", 0)
        val c = NeutreJeu.compenser(CurvePoints.EVEN.map { it to it }, zone)
        assertEquals(Pair(1, 16), c[1])
        valide(c)
        accepteeParLaManette(c)
    }

    @Test
    fun linterrupteurAgitDesLaSelectionQuandLaZoneDOrigineEstConnue() {
        assertFalse(neutreSansEffet("cp2077", true, listOf(zoneDefautJeu("cp2077", 0), zoneDefautJeu("cp2077", 1))))
        assertTrue(neutreSansEffet("swo", true, listOf(zoneDefautJeu("swo", 0), zoneDefautJeu("swo", 1))))
    }

    @Test
    fun chaqueFicheDitLaZoneLaCourbeEtLaSensibilite() {
        for (o in OPTIONS_JEUX) {
            assertTrue(o.zone.length > 10 && o.courbe.length > 10 && o.sensibilite.length > 10)
            assertTrue(o.resume.startsWith("Zone morte : "))
            assertTrue(o.resume.contains("\nCourbe : ") && o.resume.contains("\nSensibilité : "))
        }
    }

    @Test
    fun lesClesSontDistinctesParJeuEtParStick() {
        val cles = JEUX_REGLAGE.flatMap { g -> listOf(cleNeutreJeu(g.id)) + (0..1).map { cleZoneJeu(g.id, it) } }
        assertEquals(cles.size, cles.toSet().size)
    }
}
