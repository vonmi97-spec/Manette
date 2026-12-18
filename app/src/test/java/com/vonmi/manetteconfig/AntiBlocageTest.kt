package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pack F1 « Sans ABS ni antipatinage » : le frein (L2) a un palier au plafond, et la courbe reste valide pour la manette. */
class AntiBlocageTest {
    private val droite = CurvePoints.EVEN.map { it to it }

    private fun valide(p: List<Pair<Int, Int>>, nom: String) {
        assertEquals(nom, 11, p.size)
        assertEquals(nom, 0 to 0, p.first())
        assertEquals(nom, 100 to 100, p.last())
        assertTrue("$nom : entrées qui reculent $p", p.zipWithNext().all { (a, b) -> b.first > a.first })
        assertTrue("$nom : sorties qui descendent $p", p.zipWithNext().all { (a, b) -> b.second >= a.second })
        assertEquals("$nom : l'appli ne doit pas la modifier", p, CurvePoints.clean(p))
        val trame = ScufProtocol.read(0x66, 0, 0, p.size, *p.flatMap { listOf(it.first, it.second) }.toIntArray())
        assertTrue("$nom : la manette doit l'accepter", ScufProtocol.refus(trame) == null)
    }

    @Test
    fun lePalierGardeLePlafondDuDebutALaFinEtLaButeeDonneCent() {
        for (plafond in listOf(60, 75, 90, 99)) {
            val p = AntiBlocage.plafonner(droite, plafond)
            valide(p, "plafond $plafond")
            assertEquals(plafond, p.first { it.first == AntiBlocage.DEBUT }.second)
            assertEquals(plafond, p.first { it.first == AntiBlocage.SAUT }.second)
            assertTrue("palier à plat", p.filter { it.first in AntiBlocage.DEBUT..AntiBlocage.SAUT }.all { it.second == plafond })
            assertTrue("avant le palier, jamais au-dessus", p.filter { it.first < AntiBlocage.DEBUT }.all { it.second <= plafond })
        }
    }

    @Test
    fun avantLaButeeLaSortieNeDepasseJamaisLePlafond() {
        for (plafond in listOf(60, 80, 90, 99)) {
            val p = AntiBlocage.plafonner(droite, plafond)
            for (x in 0..AntiBlocage.SAUT) assertTrue("x=$x plafond $plafond", CurvePoints.atD(p, x.toDouble()) <= plafond + 1e-9)
            assertEquals(100.0, CurvePoints.atD(p, 100.0), 1e-9)
        }
    }

    @Test
    fun lePlafondResteDansSesBornes() {
        assertEquals(AntiBlocage.plafonner(droite, AntiBlocage.PLAFOND_MIN), AntiBlocage.plafonner(droite, 10))
        assertEquals(AntiBlocage.plafonner(droite, AntiBlocage.PLAFOND_MAX), AntiBlocage.plafonner(droite, 150))
        assertTrue(AntiBlocage.PLAFOND_DEFAUT in AntiBlocage.PLAFOND_MIN..AntiBlocage.PLAFOND_MAX)
    }

    @Test
    fun uneCourbeSansOnzePointsDe0A100EstRendueTelleQuelle() {
        val courte = listOf(0 to 0, 50 to 40, 100 to 100)
        assertEquals(courte, AntiBlocage.plafonner(courte, 90))
        val decalee = (0..10).map { (it * 10).coerceAtLeast(5) to it * 10 }
        assertEquals(decalee, AntiBlocage.plafonner(decalee, 90))
    }

    @Test
    fun laCourbeDuPackMonteDoucementAvantLePalier() {
        // Courbe douce du pack (x puissance 2,5) : à mi-course le frein est bien en dessous de la droite, et il monte encore entre 50 % et 80 %
        val p = AntiBlocage.plafonner(pointsDeFormes(listOf(Curve.ENHANCED_PLUS)), AntiBlocage.PLAFOND_DEFAUT)
        valide(p, "ENHANCED_PLUS")
        assertTrue("mi-course trop vive : ${CurvePoints.atD(p, 50.0)}", CurvePoints.atD(p, 50.0) < 40.0)
        assertTrue(CurvePoints.atD(p, 70.0) > CurvePoints.atD(p, 50.0))
        assertTrue(CurvePoints.atD(p, 80.0) > CurvePoints.atD(p, 70.0))
    }

    @Test
    fun chaqueEtatDeL2DuPackF1DonneUneCourbeAcceptee() {
        val pack = PACKS_CREES.first { it.jeu == "f1" && it.id == AntiBlocage.PACK }
        for (e in listOfNotNull(pack.l2.base, pack.l2.autre, pack.l2.stickG, pack.l2.stickD)) {
            valide(AntiBlocage.plafonner(pointsDeFormes(e.formes), AntiBlocage.PLAFOND_DEFAUT), "L2 ${e.action}")
        }
    }

    @Test
    fun seulF1ADuPackSansAssistanceEtSesGachettesNeMontentJamaisA100DesLeDepart() {
        assertEquals(listOf("f1"), PACKS_CREES.filter { it.id == AntiBlocage.PACK }.map { it.jeu })
        val pack = PACKS_CREES.first { it.id == AntiBlocage.PACK }
        for (e in listOfNotNull(pack.l2.base, pack.l2.autre)) {
            assertTrue("${e.action} : course ${e.course}", e.course >= 75)
            // à un quart de course, la sortie reste loin de 100 % (ni « à fond », ni « vif »)
            assertTrue("${e.action} : trop vif à 25 % de course", CurvePoints.atD(pointsDeFormes(e.formes), 25.0) < 25.0)
        }
    }

    @Test
    fun r2DuPackSansAssistanceEstEnCourseCourteAvecUneCourbeTresDouce() {
        val pack = PACKS_CREES.first { it.jeu == "f1" && it.id == AntiBlocage.PACK }
        for (e in listOfNotNull(pack.r2.base, pack.r2.autre)) {
            // course courte : 100 % atteint à mi-course, mais jamais 100 % dès le départ
            assertEquals("${e.action} : course", 50, e.course)
            val p = pointsDeFormes(e.formes)
            valide(p, "R2 ${e.action}")
            // sans antipatinage, l'accélération reste douce : au quart de la montée 1 % environ, à la moitié 10 % au plus (le frein, en puissance 2,5, donne 18 %)
            assertTrue("${e.action} : trop vive à 25 % : ${CurvePoints.atD(p, 25.0)}", CurvePoints.atD(p, 25.0) < 5.0)
            assertTrue("${e.action} : trop vive à 50 % : ${CurvePoints.atD(p, 50.0)}", CurvePoints.atD(p, 50.0) < 10.0)
            assertTrue("${e.action} : doit monter jusqu'à 100 %", CurvePoints.atD(p, 100.0) >= 99.0)
        }
    }

    @Test
    fun sansLineariteLaCourbeNeChangePas() {
        assertEquals(droite, AntiBlocage.annulerLinearite(droite, 0))
        val courte = listOf(0 to 0, 50 to 40, 100 to 100)
        assertEquals(courte, AntiBlocage.annulerLinearite(courte, 25))
    }

    @Test
    fun annulerLaLineariteReleveLeDebutDeCourseSansToucherAuxExtremites() {
        for (lin in listOf(10, 25, 50, 100)) {
            val p = AntiBlocage.annulerLinearite(droite, lin)
            valide(p, "linéarité $lin")
            assertEquals(CurvePoints.EVEN, p.map { it.first })
            assertTrue("linéarité $lin : une sortie baisse", p.indices.all { p[it].second >= droite[it].second })
            assertTrue("linéarité $lin : le milieu doit monter", p[5].second > 50)
        }
        // à 25 : 50 % devient 100 x 0,5 puissance 0,8 = 57 %
        assertEquals(57, AntiBlocage.annulerLinearite(droite, 25)[5].second)
    }

    @Test
    fun lePuissanceDuJeuRendLaCourbeVoulueAUnPourCentPres() {
        // Le jeu (supposé) élève la sortie à la puissance 1 + linéarité / 100 : appliqué à la courbe envoyée, il doit rendre la courbe du pack
        val pack = PACKS_CREES.first { it.jeu == "f1" && it.id == AntiBlocage.PACK }
        for (lin in listOf(25, 50)) for (e in listOfNotNull(pack.l2.base, pack.l2.autre)) {
            val voulue = AntiBlocage.plafonner(pointsDeFormes(e.formes), AntiBlocage.PLAFOND_DEFAUT)
            val envoyee = AntiBlocage.annulerLinearite(voulue, lin)
            valide(envoyee, "L2 ${e.action} linéarité $lin")
            for (i in voulue.indices) {
                val rendu = 100.0 * Math.pow(envoyee[i].second / 100.0, 1.0 + lin / 100.0)
                assertEquals("L2 ${e.action} linéarité $lin point $i", voulue[i].second.toDouble(), rendu, 1.6)
            }
        }
    }

    @Test
    fun lePalierEtLaLineariteSeCombinentEnUneCourbeAcceptee() {
        val p = AntiBlocage.annulerLinearite(AntiBlocage.plafonner(droite, AntiBlocage.PLAFOND_DEFAUT), AntiBlocage.LINEARITE_DEFAUT)
        valide(p, "palier puis linéarité")
        // le palier reste à plat, un peu plus haut qu'avant
        assertTrue(p.filter { it.first in AntiBlocage.DEBUT..AntiBlocage.SAUT }.map { it.second }.toSet().size == 1)
        assertTrue(p.first { it.first == AntiBlocage.DEBUT }.second > AntiBlocage.PLAFOND_DEFAUT)
    }
}
