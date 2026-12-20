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
    fun leStickDroitDesPacksDe2K26EstLeReglageTirInfiniPrecisSansChangementAutomatique() {
        for (p in PACKS_JEU.filter { it.jeu == "nba2k26" }) assertEquals("${p.id} : stick droit", TirInfiniPrecis.REGLAGE, p.sd)
        for (id in listOf("nbameneur", "nbashooteur", "nbafinisseur")) {
            val p = PACKS_CREES.first { it.jeu == "nba2k26" && it.id == id }
            assertEquals("$id : objectif", "precis", p.sd.base.objectif)
            assertEquals("$id : courbes", TirInfiniPrecis.FORMES, p.sd.base.formes)
            assertNull("$id : rien ne change quand L2 est tenue", p.sd.l2)
            assertNull("$id : rien ne change quand R2 est tenue", p.sd.r2)
            assertNull("$id : rien ne change quand le stick gauche est poussé", p.sd.autre)
            assertEquals("$id : forme ronde", List(3) { TirInfiniPrecis.FORME }, FORMES_CREES.getValue("nba2k26|1|$id").toList())
        }
        assertTrue("aucun réglage de pack pour ce stick : c'est le réglage tir infiniment précis", reglagesSticksCrees().none { it.jeu == "nba2k26" && it.side == 1 })
    }

    @Test
    fun leTirInfiniPrecisEstPrisDOfficeALaSelectionDuJeu() {
        assertEquals(TirInfiniPrecis.REGLAGE, STICK_DEFAUT_JEU["nba2k26|1"])
        assertEquals("tirmax", TirInfiniPrecis.REGLAGE)
    }

    @Test
    fun lesRéglagesDesPacksGardentLaPlaceDeLeurObjectif() {
        for (r in reglagesSticksCrees()) assertEquals("${r.jeu}|${r.side}|${r.id}", 0, r.ajuste)
    }

    @Test
    fun chaqueTechniqueDeTirADonSonPreReglageNommeAvecLesMemesReglages() {
        // 3.464 : les variantes « __fin » du pack Finisseur au panier ont leur propre test (début de course propre, fin du tir infiniment précis)
        val liste = reglagesTirTechniques().filter { !it.id.endsWith("__fin") }
        assertEquals(TirInfiniPrecis.TECHNIQUES.size, liste.size)
        assertEquals("identifiants en double", liste.size, liste.map { it.id }.toSet().size)
        assertEquals("noms en double", liste.size, liste.map { it.nom }.toSet().size)
        for (r in liste) {
            assertEquals("${r.id} : jeu", "nba2k26", r.jeu)
            assertEquals("${r.id} : stick droit", 1, r.side)
            assertEquals("${r.id} : objectif", "precis", r.base)
            assertEquals("${r.id} : place", TirInfiniPrecis.AJUSTE, r.ajuste)
            assertEquals("${r.id} : courbes", TirInfiniPrecis.FORMES, r.formes)
            assertEquals("${r.id} : forme", TirInfiniPrecis.FORME, r.forme)
            assertTrue("${r.id} : réglage créé de zéro", r.explicite)
            assertTrue("${r.id} : nom avec un séparateur interdit", !r.nom.contains(";") && !r.nom.contains("|"))
            assertTrue("${r.id} : le nom dit la technique", r.nom.startsWith(TirInfiniPrecis.TECHNIQUES.first { it.first == r.id }.second))
            assertEquals("${r.id} : trois menus remplis, qui visent le préréglage lui-même", List(3) { "nba2k26:${r.id}" }, r.regles)
        }
        assertTrue("aucun identifiant ne reprend celui du tir infiniment précis", liste.none { it.id == TirInfiniPrecis.REGLAGE })
    }

    @Test
    fun lesMenusDuTirInfiniPrecisSontRemplisEtVisentLuiMeme() {
        assertEquals(List(3) { "nba2k26:tirmax" }, TirInfiniPrecis.reglesDe(TirInfiniPrecis.REGLAGE))
    }

    @Test
    fun toutesLesTechniquesDes2SticksDe2K26OntLeurPreReglage() {
        val liste = reglagesTechniques2K26()
        assertEquals(Techniques2K26.GAUCHE.size + Techniques2K26.DROIT.size, liste.size)
        assertEquals("identifiants en double", liste.size, liste.map { "${it.side}|${it.id}" }.toSet().size)
        assertEquals("noms en double", liste.size, liste.map { "${it.side}|${it.nom}" }.toSet().size)
        val tirs = TirInfiniPrecis.TECHNIQUES.map { it.first }.toSet()
        for (r in liste) {
            assertTrue(r.id, r.id !in tirs && r.formes!!.all { it in COURBES_HYBRIDES })
            assertEquals(r.id, List(3) { "nba2k26:${r.id}" }, r.regles)
        }
        assertTrue(Techniques2K26.GAUCHE.size >= 30 && Techniques2K26.DROIT.size >= 40)
    }
}
