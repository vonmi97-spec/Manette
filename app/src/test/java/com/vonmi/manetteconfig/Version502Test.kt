package com.vonmi.manetteconfig

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Version502Test {
    @Test
    fun chaqueGesteDesMenusFc24Existe() {
        val ids = GestesFc24.GESTES.map { it.first }.toSet()
        for ((cle, g) in GESTES_PAR_DECLENCHEUR) assertTrue("$cle → $g", g in ids)
        assertEquals("identifiants uniques", GestesFc24.GESTES.size, ids.size)
    }

    @Test
    fun lesFichesDuJeuSontRepriseDansLesMenus() {
        val m = GESTES_PAR_DECLENCHEUR.toMap()
        assertEquals("geste_feinterateau", m["sRepos_PR"])
        assertEquals("geste_rateautalonnade", m["sPousse_PR"])
        assertEquals("geste_roulette3temps", m["sCoupL2_PR"])
        assertEquals("geste_rateauarrierecrochet", m["sTient_PR_0"])
        assertTrue((0..3).all { m.containsKey("sRotL2_PR_$it") })
        assertEquals("geste_tourdumonde", m["sRotL2_PR_2"])
    }

    @Test
    fun leContexteEnCourseEstAPart() {
        assertEquals("course", contexteDirection(false, false, true))
        assertEquals("libre", contexteDirection(false, false, false))
        assertEquals("L2", contexteDirection(true, false, true))
    }

    @Test
    fun lElanHesitePresDUneLimite() {
        // 45° : entre droite (3) et haut (0)
        assertEquals(3 to 0, directionsVoisines(1f, 1.05f, false))
        assertNull(directionsVoisines(0f, 1f, false))
        // 22,5° avec diagonales : entre droite et haut-droite
        val r = Math.toRadians(24.0)
        assertEquals(3 to 5, directionsVoisines(Math.cos(r).toFloat(), Math.sin(r).toFloat(), true))
    }

    @Test
    fun laDirectionHabituelleDemandeUneHabitudeNette() {
        assertNull(choisirDirection(3, 0))
        assertEquals(0, choisirDirection(10, 4))
        assertEquals(1, choisirDirection(2, 6))
        assertNull(choisirDirection(8, 6))
    }

    @Test
    fun unFauxDepartEstAnnuleTot() {
        assertTrue(fauxDepart(0.6f, 0.9f, 120L, 70L))
        assertFalse("encore en train de monter", fauxDepart(0.6f, 0.9f, 120L, 20L))
        assertFalse("trop tôt", fauxDepart(0.6f, 0.9f, 50L, 70L))
        assertFalse("seuil atteint", fauxDepart(0.88f, 0.9f, 120L, 70L))
    }

    @Test
    fun laFinDuCoupEstReconnueAuRetourRapide() {
        assertTrue(finAnticipee(0.4f, 0.2f, true, 150L, 300L))
        assertFalse("pas de pic", finAnticipee(0.4f, 0.2f, false, 150L, 300L))
        assertFalse("retour lent", finAnticipee(0.4f, 0.05f, true, 150L, 300L))
        assertFalse("encore loin", finAnticipee(0.7f, 0.2f, true, 150L, 300L))
        assertFalse("geste trop long", finAnticipee(0.4f, 0.2f, true, 400L, 300L))
    }
}

class Version503Test {
    @Test
    fun lesGachettesDeFc24OntToutesLeursTechniques() {
        for (side in 0..1) {
            val ids = TECHNIQUES_JEUX.filter { it.jeu == "fc24" && it.element == side + 2 }.map { it.id.removePrefix("tq_") }.toSet()
            val auto = TECHNIQUES_AUTO_GACHETTE.getValue("fc24" to side)
            assertEquals(9, auto.size)
            for (t in auto + listOf(TECHNIQUES_LONGUE_GACHETTE, TECHNIQUES_DOUBLE_GACHETTE, TECHNIQUES_VITE_GACHETTE, TECHNIQUES_MI_GACHETTE).map { it.getValue("fc24" to side) })
                assertTrue("fc24 $side : $t", t in ids)
            for (p in PACKS_CREES.filter { it.jeu == "fc24" }) for (t in ids)
                assertTrue("tq_${t}__${p.id}", reglagesGachettesTechniquesPacks().any { it.jeu == "fc24" && it.side == side && it.id == "tq_${t}__${p.id}" })
        }
    }

    @Test
    fun leStickDroitDeFc24RemplitVisseeStabiliseeEtApresTir() {
        val m = GESTES_PAR_DECLENCHEUR.toMap()
        assertTrue(m.containsKey("sStable_PR") && !m.containsKey("sApresTir_PR"))
        assertTrue("fc24" in JEUX_SANS_PRUDENCE)
    }
}

class Version504Test {
    @Test
    fun chaquePackDeFc24ASesTechniques() {
        val ids = (GestesFc24.GESTES.map { it.first } + ActionsFc24.ACTIONS.map { it.id }).toSet()
        for (pk in PACKS_CREES.filter { it.jeu == "fc24" }.map { it.id }) {
            val l = gestesFc24Pack(pk)
            assertEquals(GESTES_PAR_DECLENCHEUR.size, l.size)
            for ((k, g) in l) assertTrue("$pk $k → $g", g in ids)
        }
        val m = gestesFc24Pack(PACK_FC24).toMap()
        assertEquals("act_changement", m["sTient_PR_0"]); assertEquals("act_coursedir", m["sTient_PR_1"]); assertEquals("geste_pichenette", m["sDir_PR_0"])
        val techs = TECHNIQUES_JEUX.filter { it.jeu == "fc24" }.map { it.element to it.id.removePrefix("tq_") }.toSet()
        for ((k, l) in TECHNIQUES_AUTO_GACHETTE_PACK.filterKeys { it.first == "fc24" }) { assertEquals(9, l.size); for (t in l) assertTrue("$k $t", (k.second + 2 to t) in techs) }
        for ((k, l) in TECHNIQUES_EXTRA_GACHETTE_PACK) { assertEquals(4, l.size); for (t in l) assertTrue("$k $t", (k.second + 2 to t) in techs) }
        for (a in ActionsFc24.ACTIONS) assertTrue(a.courbe in COURBES_HYBRIDES)
    }
}

class Version505Test {
    @Test
    fun lesMenusDeFc24RestentRemplis() {
        assertTrue("fc24" in JEUX_GACHETTE_SUIT_STICKS && "fc24" in JEUX_MENUS_COMPLETS)
        assertEquals("geste_feintecorps", techniqueDefaut("fc24", 1, PACK_FC24))
    }
}

class Version506Test {
    @Test
    fun unDepartTresVifEstAnnonceDes25Pourcent() {
        assertTrue(departParVitesse(0.27f, 0.008f, 0.40f, 120L))
        assertFalse("trop tôt", departParVitesse(0.22f, 0.008f, 0.40f, 120L))
        assertFalse("trop lent", departParVitesse(0.30f, 0.003f, 0.40f, 120L))
    }

    @Test
    fun laDirectionDominanteDemandeSeptCoupsSurDix() {
        assertNull(directionDominante(listOf(10, 1, 1, 1, 0, 0, 0, 0)))
        assertEquals(3, directionDominante(listOf(2, 2, 1, 20, 0, 0, 0, 0)))
        assertNull(directionDominante(listOf(10, 10, 5, 5, 0, 0, 0, 0)))
    }

    @Test
    fun unGestePresqueArriveSertAApprendreLeSeuil() {
        assertTrue(gestePresqueArrive(0.85f, 0.95f, 300L, 500L))
        assertFalse("trop loin du seuil", gestePresqueArrive(0.70f, 0.95f, 300L, 500L))
        assertFalse("trop long", gestePresqueArrive(0.85f, 0.95f, 600L, 500L))
        assertFalse("seuil atteint", gestePresqueArrive(0.96f, 0.95f, 300L, 500L))
    }

    @Test
    fun lAnticipationDeLaGachetteEcraseeSArreteQuandElleEstSouventAnnulee() {
        var h = ""
        repeat(5) { h = ajouterVite(h, true) }
        repeat(4) { h = ajouterVite(h, false) }
        assertFalse(viteTropAnnulee(h))
        h = ajouterVite(h, false)
        assertTrue(viteTropAnnulee(h))
        repeat(6) { h = ajouterVite(h, true) }
        assertFalse(viteTropAnnulee(h))
        assertEquals(400L, GACHETTE_STICK_MS)
    }
}

class Version507Test {
    @Test
    fun lesGestesDeFc24OntUneCourbeParFamille() {
        assertEquals(Curve.HYPERBOLE, GestesFc24.courbeDe("geste_feintecorps"))
        assertEquals(Curve.HYB_RAPPORT, GestesFc24.courbeDe("geste_rateauxrapides"))
        assertEquals(Curve.HYB_GESTE, GestesFc24.courbeDe("geste_passement"))
        assertEquals(Curve.HYB_CONTRE_BRAQUAGE, GestesFc24.courbeDe("geste_roulette3temps"))
        val ids = GestesFc24.GESTES.map { it.first }.toSet()
        for (s in listOf(GestesFc24.TENUS, GestesFc24.ROTATIONS, GestesFc24.AVEC_TOUCHE)) for (g in s) assertTrue(g, g in ids)
        for (g in ids) assertTrue(g, GestesFc24.courbeDe(g) !in COURBES_DE_BASE)
        assertEquals(4, ids.map { GestesFc24.courbeDe(it) }.toSet().size)
    }

    @Test
    fun leRythmeDemandeDesEcartsReguliers() {
        assertEquals(1000L, rythmeRegulier(listOf(950L, 1000L, 1050L)))
        assertNull("irrégulier", rythmeRegulier(listOf(600L, 1000L, 1400L)))
        assertNull("trop court", rythmeRegulier(listOf(300L, 300L, 300L)))
        assertNull("pas assez de coups", rythmeRegulier(listOf(1000L, 1000L)))
    }

    @Test
    fun lesGestesAnticipesSEcriventSansRelecture() {
        for (r in listOf("armement : coup rapide prêt", "coup anticipé corrigé en vol : vers le haut", "rotation anticipée (quart de tour horaire) du stick droit", "rythme : coup suivant prêt"))
            assertTrue(r, RAISONS_ECLAIR.any { r.startsWith(it) })
    }
}

class Version508Test {
    @Test
    fun leBordDeLaBasePrendLaCourbeDuCoup() {
        val base = (0..10).map { it * 10 to it * 5 }          // base douce : 50 au bout
        val coup = (0..10).map { it * 10 to it * 10 }         // coup linéaire : 100 au bout
        val r = bordDuCoup(base, coup)
        assertEquals("centre gardé", base.take(9), r.take(9))
        assertEquals(68, r[9].second)                          // 90 : moitié entre 45 et 90
        assertEquals(100, r[10].second)
        for (i in 1 until r.size) assertTrue(r[i].second >= r[i - 1].second)
    }

    @Test
    fun leLienRapideEstGardeSeulementSIlSerreLesMesures() {
        assertTrue(fluxPlusRapide(300, 300 * 8, 300, 300 * 15))
        assertFalse(fluxPlusRapide(300, 300 * 12, 300, 300 * 15))
        assertFalse("pas assez de mesures", fluxPlusRapide(100, 100 * 8, 300, 300 * 15))
    }

    @Test
    fun lesCoupsEtLesGestesPassentDevantLaFile() {
        assertTrue(estPrioritaire("coup rapide vers la droite sur le stick droit"))
        assertTrue(estPrioritaire("coup anticipé corrigé en vol : vers le haut"))
        assertTrue(estPrioritaire("rythme : coup suivant prêt"))
        assertFalse(estPrioritaire("stick gauche poussé"))
        assertFalse(estPrioritaire("tenue de L2"))
    }
}

class Version509Test {
    @Test
    fun unGesteQuiRalentitEstUnTirTenu() {
        assertTrue(gesteQuiRalentit(0.5f, 0.002f, 0.006f))
        assertFalse("accélère", gesteQuiRalentit(0.5f, 0.007f, 0.006f))
        assertFalse("déjà loin", gesteQuiRalentit(0.8f, 0.002f, 0.006f))
        assertFalse("première mesure", gesteQuiRalentit(0.5f, 0.002f, 0f))
    }

    @Test
    fun leDepartVifSeJugeSurSixEssais() {
        assertTrue(tropRate("111000", 6))
        assertFalse(tropRate("11100", 6))
        assertFalse(tropRate("1110001111", 6))
        assertTrue(departParVitesse(0.3f, 0.011f, 0.4f, 120L, 3f))
        assertFalse(departParVitesse(0.3f, 0.008f, 0.4f, 120L, 3f))
    }

    @Test
    fun lesReglesDuStickVoisinAttendentQuatreDixiemes() {
        assertEquals(400L, STICK_AUTRE_MS)
        assertTrue("nba2k26.nbapostes" in PACKS_TIR_TENU && "nba2k26.nbameneur" !in PACKS_TIR_TENU)
        assertEquals(setOf(0x63, 0x11, 0x13), STICK_CODES)
    }
}

class Version514Test {
    @Test
    fun leBordSePlaceAuDessusDesGestesLents() {
        assertNull(debutBordAppris(List(10) { 0.8f }))
        assertEquals(88, debutBordAppris(List(18) { 0.7f } + listOf(0.85f, 0.85f)))
        assertEquals(75, debutBordAppris(List(20) { 0.4f }))
        assertEquals(92, debutBordAppris(List(20) { 0.96f }))
        val r = bordDuCoup((0..10).map { it * 10 to it * 5 }, (0..10).map { it * 10 to it * 10 }, 90)
        assertEquals(45, r[9].second)
    }

    @Test
    fun lesRotationsEtLeDoubleCoupSApprennent() {
        assertTrue(demiTourFrequent("1111111100"))
        assertFalse(demiTourFrequent("1111111000"))
        assertTrue(preparationInutile("0000000011"))
        assertFalse(preparationInutile("0000000111"))
        assertTrue(doubleFrequent(2, 15, DOUBLE_PART_BAS))
        assertFalse(doubleFrequent(2, 15))
        assertEquals(50L, REGROUPEMENT_MS)
    }
}

class Version515Test {
    @Test
    fun lesRelecturesSEspacentApresDeuxCentsReussites() {
        assertTrue(relireEcriture(199, 3))
        assertFalse(relireEcriture(200, 3))
        assertTrue(relireEcriture(200, 5))
    }

    @Test
    fun laGachetteMixtePrendLaMiCourseEtLEcrasee() {
        val base = (0..10).map { it * 10 to it * 10 }
        val mi = (0..10).map { it * 10 to it * 5 }
        val vite = (0..10).map { it * 10 to 100 }
        val r = courbeGachetteMixte(base, mi, vite, 30, 70)
        assertEquals(10, r[1].second)
        assertEquals(25, r[5].second)
        assertEquals(100, r[10].second)
        for (i in 1 until r.size) assertTrue(r[i].second >= r[i - 1].second)
        assertEquals(base, courbeGachetteMixte(base, null, null))
    }

    @Test
    fun lesClesDesTramesGardentCellesDuStickDroit() {
        assertEquals("a@1", cleTrames(true, 1, "a", 1))
        assertEquals("s0:a@1", cleTrames(true, 0, "a", 1))
        assertEquals("t1:a@2", cleTrames(false, 1, "a", 2))
    }
}

class Version517Test {
    @Test
    fun laMedianeEtLaComparaison() {
        assertEquals(20L, mediane(listOf(30L, 10L, 20L)))
        assertNull(mediane(emptyList()))
        val m = mesuresPeriode(mapOf("A" to 6L, "T" to 3L, "R" to 1L, "antArrApres" to 2L, "antArrApresMs" to 40L, "antTpsNb" to 4L, "antTpsCalcul" to 40L, "antTpsEnvoi" to 36L))
        assertEquals(10L, m["n"]); assertEquals(60L, m["armés %"]); assertEquals(10L, m["écrits après %"])
        assertEquals(20L, m["retard ms"]); assertEquals(10L, m["calcul ms"]); assertEquals(9L, m["envoi ms"])
        val t = texteComparaison(m, mapOf("armés %" to 50L, "retard ms" to 26L))
        assertTrue(t.contains("armés 60 % (+10)"))
        assertTrue(t.contains("retard moyen 20 ms (−6)"))
    }
}

class Version518Test {
    @Test
    fun leRetourEtLeSeuilSAjustent() {
        assertEquals(600L, retourMixteAppris(500L, "1100100000"))
        assertEquals(450L, retourMixteAppris(500L, "0000000000"))
        assertEquals(500L, retourMixteAppris(500L, "1000000000"))
        assertEquals(500L, retourMixteAppris(500L, "000"))
        assertEquals(300L, retourMixteAppris(300L, "0000000000"))
        assertTrue(tropEcritsApres("AARTRARTAA"))
        assertFalse(tropEcritsApres("AARTAATTAA"))
    }

    @Test
    fun laTechniqueDominanteAdditionneSesDirections() {
        val r = listOf("a", "a", "b", "a", "c", "a", "b", "a")
        assertEquals("a", techniqueDominante(r, listOf(4, 4, 1, 4, 1, 4, 1, 4)))
        assertNull(techniqueDominante(r, listOf(1, 1, 5, 1, 5, 1, 5, 1)))
        assertNull(techniqueDominante(r, listOf(1, 1, 0, 1, 0, 1, 0, 1)))
        assertTrue(cleSauvegardee("anticipSeuil_x"))
        assertFalse(cleSauvegardee("trames_a@1"))
        assertFalse(cleSauvegardee("iaCle"))
    }
}

class Version519Test {
    @Test
    fun laReecritureEstLimitee() {
        assertTrue(reecritureAutorisee(null, 5000L))
        assertFalse(reecritureAutorisee(1000L, 9000L))
        assertTrue(reecritureAutorisee(1000L, 11000L))
    }
}

class Version522Test {
    @Test
    fun uneTrancheSeLit() {
        val t = texteTranche("21:30", "21:45", "nba2k26.meneur", false, mapOf("n" to 40L, "armés %" to 60L, "retard ms" to 20L), listOf(3L, 1L, 50L, 10L, 0L, 2L))
        assertTrue(t.startsWith("21:30–21:45 · nba2k26.meneur · normal : 40 gestes, armés 60 %, retard 20 ms"))
        assertTrue(t.contains("3 coups couverts"))
        assertTrue(texteTranche("a", "b", "p", true, mapOf("n" to 0L), listOf(0L, 0L, 0L, 0L, 0L, 0L)).contains("prudent : aucun geste"))
        assertEquals(30000, JOURNAL_EXPORT_MAX)
    }
}

class Version523Test {
    @Test
    fun uneDirectionJamaisJusteNEstPlusAnticipee() {
        assertTrue(directionJamaisJuste("00000"))
        assertTrue(directionJamaisJuste("0001000000"))
        assertFalse(directionJamaisJuste("0000"))
        assertFalse(directionJamaisJuste("0010100"))
        assertFalse(directionJamaisJuste("111"))
        assertEquals("000000000", historiqueDepart(0, 9))
        assertEquals("1100000", historiqueDepart(2, 5))
        assertFalse(directionJamaisJuste(historiqueDepart(2, 5)))
        assertTrue(directionJamaisJuste(historiqueDepart(0, 5)))
    }
}

class Version524Test {
    @Test
    fun laTenueLongueSApprend() {
        assertTrue(tenueLongueFrequente("1101101011"))
        assertFalse(tenueLongueFrequente("1101001001"))
        assertFalse(tenueLongueFrequente("111111"))
    }
}

class Version525Test {
    @Test
    fun lArmementSuffitQuandIlCouvreLesCoups() {
        val h = historiqueArmesDepart(41L, 6L)
        assertEquals(20, h.length)
        assertTrue(armementSuffit(h, 3, 26))
        assertFalse(armementSuffit(h, 10, 26))
        assertFalse(armementSuffit(historiqueArmesDepart(30L, 24L), 3, 26))
        assertEquals("", historiqueArmesDepart(10L, 5L))
        assertFalse(armementSuffit("1111111111111111", 0, 20))
    }
}

class Version526Test {
    @Test
    fun leMiroirChoisitUnProfilAuxMemesBoutons() {
        val a = byteArrayOf(0x19, 0, 0, 0, 0, 0, 0, 0, 2, 5, 1, 7)
        val b = byteArrayOf(0x19, 0, 0, 1, 9, 9, 9, 9, 2, 5, 1, 7)
        val c = byteArrayOf(0x19, 0, 0, 1, 0, 0, 0, 0, 2, 5, 1, 8)
        assertTrue(assignationsIdentiques(a, b))
        assertFalse(assignationsIdentiques(a, c))
        assertFalse(assignationsIdentiques(a, null))
        assertEquals(2, choisirSlot(0, { it == 2 }, { true }))
        assertEquals(0, choisirSlot(2, { true }, { true }))
        assertNull(choisirSlot(1, { false }, { true }))
        assertNull(choisirSlot(1, { true }, { it == 1 }))
    }
}

class Version527Test {
    @Test
    fun leMiroirAttendDesCoupsNonCouvertsEtLeFondSeMesure() {
        assertEquals(0, trancheFond(250L))
        assertEquals(1, trancheFond(300L))
        assertEquals(2, trancheFond(999L))
        assertEquals(3, trancheFond(1000L))
    }
}

class Version528Test {
    @Test
    fun leDelaiAFondSApprend() {
        assertNull(delaiFondAppris(List(14) { 50L }))
        assertEquals(150L, delaiFondAppris(List(20) { 40L }))
        assertEquals(240L, delaiFondAppris(List(18) { 60L } + listOf(180L, 180L)))
        assertEquals(500L, delaiFondAppris(List(20) { 600L }))
    }
}

class Version530Test {
    @Test
    fun uneDemandeCalculeeAvantUnePrioritaireEstPerimee() {
        assertTrue(demandePerimee(false, 1000L, 1100L))
        assertFalse(demandePerimee(false, 1200L, 1100L))
        assertFalse(demandePerimee(true, 1000L, 1100L))
        assertFalse(demandePerimee(false, 1000L, null))
    }
}

class Version531Test {
    private fun lire(h: String) = entreesBoutons(h.split(" ").map { it.toInt(16).toByte() }.toByteArray())!!
    private val p1 = lire("19 00 00 4e 00 01 4e 00 1c 01 01 01 02 01 02 03 01 03 04 01 04 05 01 06 06 01 05 07 01 07 08 01 08 09 01 09 0a 01 0a 0b 00 0c 01 0c 0d 01 0d 0e 00 0f 01 0f 10 01 10 12 01 08 13 01 07 14 00 15 01 06 16 00 17 00 18 00 19 01 0b 1a 01 10 1b 01 0e 1c 00 1d 01 0f")
    private val p2 = lire("19 00 00 51 00 01 51 00 1c 01 01 01 02 01 02 03 01 03 04 01 04 05 01 05 06 01 06 07 01 07 08 01 08 09 01 09 0a 01 0a 0b 01 0b 0c 01 0c 0d 01 0d 0e 01 0e 0f 01 0f 10 01 10 12 01 08 13 01 07 14 00 15 01 06 16 00 17 00 18 01 06 19 01 0b 1a 01 0f 1b 01 0e 1c 00 1d 01 0f")
    private val p3 = lire("19 00 00 4b 00 01 4b 00 1c 01 01 01 02 01 02 03 01 03 04 01 04 05 01 05 06 01 06 07 01 07 08 01 08 09 01 09 0a 01 0a 0b 00 0c 01 0c 0d 01 0d 0e 00 0f 01 0f 10 01 10 12 01 08 13 01 07 14 00 15 01 06 16 00 17 00 18 00 19 00 1a 00 1b 00 1c 00 1d 01 0f")

    @Test
    fun lesBoutonsDuProfil2SeCopientSansDesactiver() {
        assertEquals(28, p1.size)
        assertEquals(listOf(5 to 5, 6 to 6, 0x0b to 0x0b, 0x0e to 0x0e, 0x18 to 6, 0x1a to 0x0f), copieBoutons(p2, p1)!!.poser)
        assertEquals(6, copieBoutons(p2, p3)!!.nombre)
        copieBoutons(p3, p2)!!.let { assertTrue("5.36 : les touches éteintes se copient", 0x0b in it.eteindre && 0x0e in it.eteindre); assertTrue(it.poser.none { x -> x.first in it.eteindre }) }
        assertNull("clavier", copieBoutons(listOf(EntreeBouton(0x18, 2, null)), p2))
        assertEquals(0, copieBoutons(p2, p2)!!.nombre)
    }

    @Test
    fun leHautDeLaCourbeSeDecale() {
        val c = (0..10).map { it * 10 to it * 9 }
        assertEquals(c, hautDecale(c, 0))
        val tard = hautDecale(c, 2)
        assertEquals(100, tard[9].second); assertEquals(72, tard[8].second)
        val tot = hautDecale(c, -2)
        assertEquals(72, tot[9].second); assertEquals(90, tot[10].second)
        for (l in listOf(tard, tot)) for (i in 1 until l.size) assertTrue(l[i].second >= l[i - 1].second)
    }
}

class Version532Test {
    @Test
    fun laTenueLongueALaMarge() {
        assertTrue(etatTenueLongue(false, "1110110100"))
        assertFalse(etatTenueLongue(false, "1110100100"))
        assertTrue(etatTenueLongue(true, "1100101100"))
        assertFalse(etatTenueLongue(true, "1100100000"))
        assertTrue(etatTenueLongue(true, "11"))
    }
}

class Version535Test {
    @Test
    fun laPrevisionPrendLaSuiteLaPlusFrequente() {
        val v = previsionDe("SGr>R2r", mapOf("TIR1" to listOf(300L, 200L, 400L), "COUP" to listOf(100L)))!!
        assertEquals(4, v.total); assertEquals("TIR1", v.suivante); assertEquals(75, v.part); assertEquals(300L, v.delaiMs)
        assertNull(previsionDe("x", emptyMap()))
        assertEquals("tir maintenu vers le bas", nomEvenement("TIR1"))
    }
}

class Version536Test {
    @Test
    fun seulsLesGestesUtilesComptent() {
        assertTrue(actionUtile("TIR1")); assertTrue(actionUtile("COUP")); assertTrue(actionUtile("L2t")); assertTrue(actionUtile("SDp"))
        assertFalse(actionUtile("SGp")); assertFalse(actionUtile("SGr")); assertFalse(actionUtile("L2r"))
        assertEquals("stick droit relâché", nomEvenement("SDr"))
    }
}

class Version537Test {
    @Test
    fun bandeEtPouceLePlusPose() {
        val n = LongArray(20); n[4] = 40; n[5] = 30; n[6] = 10; n[19] = 20
        assertEquals(4 to 4, bandePrincipale(n, 0.4))
        assertEquals(4 to 5, bandePrincipale(n))
        val v = DoubleArray(20); v[4] = 4.0; v[5] = 0.6; v[6] = 2.0; v[19] = 0.2
        assertEquals(19, trancheLaPlusPosee(n, v))
        assertNull(bandePrincipale(LongArray(20)))
    }
}

class Version538Test {
    @Test
    fun indiceDeForme() {
        val ref = Forme(nVisee = 6000, mouvVisee = 60.0, nMontees = 10, msMontees = 1500, corrections = 100)
        assertEquals(Triple(10, 150, 60), indicateursForme(ref))
        val tard = Forme(nVisee = 6000, mouvVisee = 72.0, nMontees = 10, msMontees = 1800, corrections = 100)
        assertEquals(" · forme : agitation 12 (+20 %), montée 180 ms (+20 %), corrections 60/min", texteForme(tard, ref))
        assertEquals(" · forme : pas assez de visée", texteForme(Forme(), null))
    }
}

class Version539Test {
    @Test
    fun propositionsDeFinDeSession() {
        assertEquals(listOf("pas assez de gestes pour décider (10 sur 15)"), propositions(mapOf("n" to 10L), 10, 256, 0))
        val mauvais = mapOf("n" to 50L, "armés %" to 58L, "écrits après %" to 16L, "retard ms" to 32L)
        assertEquals(listOf("rouvrir plus tôt les directions retirées (1) : elles coûtent des coups armés", "avancer la règle « à fond » : 256 → 236 ms"), propositions(mauvais, 15, 256, 1))
        val bon = mapOf("n" to 80L, "armés %" to 92L, "écrits après %" to 3L, "retard ms" to 10L)
        assertEquals(listOf("le délai « à fond » a de la marge : le garder à 256 ms"), propositions(bon, 14, 256, 0))
        assertTrue(propositions(bon, 50, 256, 0).last().startsWith("beaucoup d'écritures (50 trames/min) : surtout"))
        assertEquals(listOf("le délai « à fond » a de la marge : le garder à 256 ms"), propositions(bon, 38, 256, 0))
    }
}

class Version540Test {
    @Test
    fun enregistrementVide() { viderEnregistrement(); assertEquals("Enregistrement pour le rejeu : vide", texteEnregistrement()) }
}

class Version544Test {
    @Test
    fun bilanCompteLesTirsEtFormeAUneReference() {
        assertEquals(listOf("pas assez de gestes pour décider (14 sur 15)"), propositions(mapOf("n" to 4L), 10, 256, 0, 10))
        assertEquals(listOf("rien à changer"), propositions(mapOf("n" to 5L, "armés %" to 85L, "écrits après %" to 6L, "retard ms" to 20L), 15, 256, 0, 20))
        val ref = Forme(nVisee = 10, nMontees = 10, msMontees = 800)
        val tard = Forme(nVisee = 10, nMontees = 10, msMontees = 1000)
        assertEquals(" · forme : montée 100 ms (+25 %)", texteForme(tard, ref))
    }
}

class Version545Test {
    @Test
    fun regleDuMiroirFond() {
        assertEquals("a", choisirRegleFond(setOf("a"), emptyMap()))
        assertEquals("fade", choisirRegleFond(setOf("susp", "fade", "hop"), mapOf("susp" to 1, "fade" to 7, "hop" to 3)))
        assertNull(choisirRegleFond(setOf("susp", "fade"), mapOf("fade" to 2)))
    }
}

class Version547Test {
    @Test
    fun coachEtReseau3() {
        assertEquals(500L to 30, regularite(listOf(400L, 450L, 500L, 600L, 650L)))
        assertNull(regularite(listOf(400L, 500L)))
        assertEquals(55 to 40, comparaisonMatchs(listOf(50 to 10, 60 to 12, 45 to 30, 35 to 40)))
        assertNull(comparaisonMatchs(listOf(50 to 10, 60 to 12)))
    }
}

class Version549Test {
    @Test
    fun evolutionDuPack() {
        assertTrue(declencheurCoupable("stick droit revenu au centre")); assertTrue(declencheurCoupable("relâchement de L2"))
        assertFalse(declencheurCoupable("stick droit à fond")); assertFalse(declencheurCoupable("fin du coup rapide sur le stick droit")); assertFalse(declencheurCoupable("armement"))
        val s = mapOf("stick droit revenu au centre" to intArrayOf(20, 18), "stick gauche poussé" to intArrayOf(20, 5), "relâchement de L2" to intArrayOf(5, 5))
        assertEquals(listOf("stick droit revenu au centre"), mutationsPossibles(s, emptySet()).map { it.first })
        assertTrue(mutationsPossibles(s, setOf("stick droit revenu au centre")).isEmpty())
        val avant = Mesures(95, 1, 40)
        assertTrue(garderMutation(avant, Mesures(94, 1, 33), 45.0, 44.0))
        assertFalse(garderMutation(avant, Mesures(90, 1, 33), null, null))
        assertFalse(garderMutation(avant, Mesures(95, 1, 39), null, null))
        assertFalse(garderMutation(avant, Mesures(95, 1, 30), 50.0, 40.0))
    }
}

class Version551Test {
    @Test
    fun reseau4EtMutationParRegle() {
        assertTrue(declencheurCoupable("règle:nba2k26:tir_ultraprecis__fin"))
        assertEquals("la règle « tir_ultraprecis » par un déclencheur secondaire", nomMutation("règle:nba2k26:tir_ultraprecis__fin"))
        assertEquals("« stick droit revenu au centre »", nomMutation("stick droit revenu au centre"))
    }
}

class Version552Test {
    @Test
    fun demandeRemiseDevant() {
        val f = FileDemandesAuto()
        f.ajouter(DemandeAuto(true, 1, "b", "stick gauche poussé"))
        f.remettreDevant(DemandeAuto(true, 0, "a", "relâchement de L2"))
        assertEquals("a", f.premiere()?.id)
        f.remettreDevant(DemandeAuto(true, 1, "c", "stick gauche relâché"))   // une plus récente vise déjà le stick droit
        assertEquals(2, f.taille)
    }
}

class Version553Test {
    @Test
    fun evolutionAttendDesOccasions() { assertEquals(5, EVO_MIN_OCCASIONS) }
}

class Version555Test {
    @Test
    fun oracleChoix() {
        val c = setOf("a", "b")
        assertEquals(null, choisirOracle(listOf("a"), c, null))           // 1 seul tir : pas assez
        assertEquals("a", choisirOracle(listOf("a", "x", "a"), c, null))
        assertEquals("b", choisirOracle(listOf("a", "a", "b", "b", "b"), c, null))
        assertEquals("a", choisirOracle(listOf("a", "a", "a", "b", "b"), c, "a"))   // gardée : 70 % de la meilleure
        assertEquals(1.9f, scoresOracle(listOf("a", "x", "a"), c)["a"]!!, 1e-4f)
    }
    @Test
    fun secteurMarge() {
        // 50° (haut, mais seulement 5° au-delà de la diagonale depuis la droite) : on reste à droite
        val x = Math.cos(Math.toRadians(50.0)).toFloat(); val y = Math.sin(Math.toRadians(50.0)).toFloat()
        assertEquals(0, secteurStick(x, y)); assertEquals(3, secteurAvecMarge(x, y, 3))
        val x2 = Math.cos(Math.toRadians(60.0)).toFloat(); val y2 = Math.sin(Math.toRadians(60.0)).toFloat()
        assertEquals(0, secteurAvecMarge(x2, y2, 3))
        assertEquals(1, secteurAvecMarge(0f, -1f, -1))
        assertEquals(2, secteurAvecMarge(-1f, 0.05f, 2))
    }
}

class Version556Test {
    @Test
    fun gestesDeReference() { assertEquals(20L, EVO_MIN_GESTES_REF) }
}

class Version557Test {
    @Test
    fun oracleSansDilution() {
        // 2 Hop shots séparés par 4 Suspensions : prêt (les Suspensions ne comptent plus)
        val h = listOf("hop", "susp", "susp", "susp", "susp", "hop", "susp")
        assertEquals("hop", choisirOracle(h, setOf("hop", "step"), null))
    }
}

class Version558Test {
    @Test
    fun tirOuGeste() {
        assertEquals(true, regleEstUnTir("nba2k26:tir_suspension__fin"))
        assertEquals(false, regleEstUnTir("fc24:act_coursedir"))
        assertEquals(false, regleEstUnTir("fc24:geste_roulettecrochetsticks"))
        assertEquals(false, regleEstUnTir(null))
    }
}

class Version559Test {
    @Test
    fun evolutionGachettes() {
        assertEquals("L2 · stick gauche à fond", cleGachette(0, "stick gauche à fond"))
        assertEquals(0, gachetteDeCle("L2 · stick gauche à fond")); assertEquals(1, gachetteDeCle("R2 · stick gauche poussé")); assertEquals(null, gachetteDeCle("stick gauche poussé"))
        assertEquals(true, cleCoupable("L2 · stick gauche à fond"))
        assertEquals(true, cleCoupable("L2 · stick gauche plus à fond"))
        assertEquals(false, cleCoupable("L2 · stick droit à fond"))
        assertEquals(false, cleCoupable("R2 · 6 s sans toucher la manette : réglage de base"))
        assertEquals(false, cleCoupable("stick gauche à fond"))   // stick droit : inchangé
        val m = mutationsPossibles(mapOf("L2 · stick gauche à fond" to intArrayOf(82, 80), "R2 · stick gauche poussé" to intArrayOf(51, 20)), emptySet())
        assertEquals(listOf("L2 · stick gauche à fond"), m.map { it.first })
        assertEquals(10L, EVO_MIN_TRAMES_REF)
    }
}

class Version561Test {
    @Test
    fun iaFigee() {
        assertEquals("coup", choisirRegleFigee(62f, 33f, "coup", "tir"))
        assertEquals("tir", choisirRegleFigee(10f, 33f, "coup", "tir"))
        assertEquals("coup", choisirRegleFigee(0f, 5f, "coup", null))
        assertEquals("tir", choisirRegleFigee(5f, 0f, null, "tir"))
        assertEquals(77.0f, cumulFigee(50f, 42), 1e-4f)
    }
}

class Version564Test {
    @Test
    fun prioritaireIdentiquePasseDevant() {
        val f = FileDemandesAuto()
        f.ajouter(DemandeAuto(false, 0, "g", "relâchement de L2"))
        f.ajouter(DemandeAuto(true, 1, "susp", "stick gauche relâché"))
        f.ajouter(DemandeAuto(true, 1, "susp", "stick droit à fond"))
        assertEquals("stick droit à fond", f.premiere()?.raison)
        assertEquals(2, f.taille)
        f.ajouter(DemandeAuto(true, 1, "susp", "stick gauche relâché"))   // ordinaire identique : ignorée
        assertEquals(2, f.taille)
    }
}

class Version568Test {
    @Test
    fun maintienDuLienJamaisRaccourci() {
        assertEquals(61_000L, finMaintienLien(0L, 1_000L, LIEN_MATCH_MS))
        assertEquals(61_000L, finMaintienLien(61_000L, 2_000L, 3_000L))
    }
}

class Version571Test {
    @Test
    fun paquetGroupeEtBanc() {
        assertTrue(tientDansPaquet(listOf(33, 20, 20), 247)); assertFalse(tientDansPaquet(listOf(33, 20, 20), 23))
        assertTrue(essaiGarde(68L, 60L, 0, 10, 5L))
        assertFalse(essaiGarde(68L, 60L, 1, 10, 5L)); assertFalse(essaiGarde(68L, 65L, 0, 10, 5L)); assertFalse(essaiGarde(68L, 50L, 0, 6, 5L)); assertFalse(essaiGarde(null, 50L, 0, 10, 5L))
    }
}

class Version572Test {
    @Test
    fun gachettesEnCourseCourte() {
        val r2 = EchelleGachette()
        assertEquals(0f, r2.valeur(0), 0f); assertEquals(0f, r2.valeur(4), 0f)   // frôlement : rien
        assertEquals(1f, r2.valeur(14), 0f); assertEquals(0f, r2.valeur(0), 0f); assertEquals(1, r2.appuis)
        assertEquals(0.5f, r2.valeur(7), 1e-4f)
        // passage en course longue, puis retour en course courte : l'échelle suit après 30 appuis
        val g = EchelleGachette(); g.valeur(255); g.valeur(0)
        assertEquals(0.5f, g.valeur(127), 0.01f); g.valeur(0)
        repeat(30) { g.valeur(14); g.valeur(0) }
        assertEquals(1f, g.valeur(14), 0f)
    }

    @Test
    fun packComplet() {
        assertEquals(listOf(0, 1, 2, 3), listOf(posteVoulu(false, false), posteVoulu(false, true), posteVoulu(true, false), posteVoulu(true, true)))
        assertEquals("evoRef_nba2k26.nbapostes", nouvelleCleApprise("evoRef_nba2k26.nbashooteur")); assertEquals("anticipSeuil_nba2k26.nbapostes_d1", nouvelleCleApprise("anticipSeuil_nba2k26.nbashooteur_d1")); assertNull(nouvelleCleApprise("evoRef_nba2k26.nbashooteurfeinte"))
        val s = TIRS_PAR_DECLENCHEUR_PACK.getValue(PACK_COMPLET); val cles = TIRS_PAR_DECLENCHEUR.map { it.first }
        for ((c, t) in listOf("sTient_PR_1" to "tir_dunk", "sLong_PR_1" to "tir_dunkelabore", "sCoup2_PR" to "nba_combobreakdown", "sRot_PR_0" to "nba_renverse", "sRot_PR_1" to "nba_semirenverse")) assertEquals(c, t, s[cles.indexOf(c)])
        for (x in SUFFIXES_POSTES) assertEquals(5, TIRS_POSTES.getValue(x).toSet().size)
        assertEquals(s[cles.indexOf("sDeux_PR")], TIRS_POSTES.getValue("LR")[0])
        // 3.573 : cache de départ : deux tirs que le pack porte, un par profil libre
        val regles = (9..12).map { "nba2k26:${s[it]}__fin" }.toSet()
        assertEquals("nba2k26:tir_fadeaway__fin", cacheParDefaut(regles)); assertEquals("nba2k26:tir_stepback__fin", cacheParDefaut(regles - "nba2k26:tir_fadeaway__fin")); assertNull(cacheParDefaut(setOf("fc24:x")))
        assertTrue(PACKS_CREES.none { it.jeu == "nba2k26" && it.id != PACK_COMPLET })
        val tirs = reglagesTirTechniques().map { it.id }.toSet(); val dribbles = Techniques2K26.DROIT.map { it.first }.toSet()
        for ((c, t) in REGLES_POSTES) assertTrue("$c $t", if (t.startsWith("tir_")) "${t}__fin" in tirs else t in dribbles)
    }
}

class Version576Test {
    @Test
    fun boutonsEtCache() {
        assertEquals(EffetBoutons.RELANCER, effetBoutons(listOf(true, true), false, true))
        assertEquals(EffetBoutons.RIEN, effetBoutons(listOf(true, null), false, true)); assertEquals(EffetBoutons.RIEN, effetBoutons(listOf(true, false), false, true))
        assertEquals(EffetBoutons.RIEN, effetBoutons(listOf(true, true), false, false)); assertEquals(EffetBoutons.RETIRER, effetBoutons(listOf(false, true), true, false))
    }
}

class Version581Test {
    @Test
    fun varianteAccepteeParLaManette() {
        fun o(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
        // courbe du stick gauche du journal du 22/12 00:49 : 100 % dès 82 % d'entrée
        val c = o(11, 0, 0, 7, 2, 11, 5, 15, 9, 34, 38, 42, 45, 50, 46, 67, 76, 81, 99, 82, 100, 100, 100)
        for (d in listOf(c, o(3, 0, 0, 1, 100, 100, 100), o(4, 0, 0, 10, 0, 20, 0, 100, 100))) {
            val v = varianteCourbe(d)!!
            assertEquals(1, d.indices.count { d[it] != v[it] })
            for (i in 1 until (v[0].toInt())) assertTrue(v[2 + 2 * i].toInt() >= v[2 * i].toInt())
        }
        assertNull(varianteCourbe(o(2, 0, 0, 100, 100))); assertNull(varianteCourbe(o(3, 0, 50, 10, 50, 20, 50)))
    }
}

class Version584Test {
    @Test
    fun unSeulPackParJeu() {
        for (j in JEUX_REGLAGE) assertEquals(j.id, 1, PACKS_CREES.count { it.jeu == j.id })
        assertEquals(JEUX_REGLAGE.map { it.id }.toSet(), JEUX_PACK_UNIQUE.keys)
        // techniques qui n'existaient que dans les anciens packs : toujours là, et connues du jeu
        val l = mapOf(("cp2077" to 0) to "voiture", ("cp2077" to 1) to "camconduite", ("swo" to 0) to "speeder", ("swo" to 1) to "camspeeder", ("w3" to 0) to "ablette", ("horizon" to 0) to "monture",
            ("horizon" to 1) to "outils")   // 3.625 : le crochetage n'est plus posé tout seul, il gênait la marche
        for ((k, t) in l) assertTrue("$k $t", t in TECHNIQUES_AUTO_STICK_PACK.getValue(Triple(k.first, k.second, "complet")))
        assertTrue("arbalete" in TECHNIQUES_LONGUE_STICK.getValue("kcd2" to 1) && "camcheval" in TECHNIQUES_LONGUE_STICK.getValue("w3" to 1))
        for ((k, v) in TECHNIQUES_AUTO_STICK_PACK) { assertEquals("$k", 9, v.size); for (t in v) assertTrue("$k $t", TECHNIQUES_JEUX.any { it.jeu == k.first && it.element == k.second && it.id == "tq_$t" }) }
        for ((k, v) in TECHNIQUES_LONGUE_STICK) for (t in v) assertTrue("$k $t", TECHNIQUES_JEUX.any { it.jeu == k.first && it.element == k.second && it.id == "tq_$t" })
    }
}

class Version585Test {
    @Test
    fun f1GardeLaPluieDansSonPackUnique() {
        assertEquals("pluie", variantePack("f1", "complet", true)); assertEquals("complet", variantePack("f1", "complet", false))
        assertEquals("complet", variantePack("dav", "complet", true)); assertEquals(null, variantePack("f1", null, true))
        try {
            EtatF1.pluie = true
            assertEquals(listOf("tq_volantpluie", "tq_regard", "tq_freinpluielarge", "tq_accelpluielarge"), (0..3).map { techniqueDefaut("f1", it, "complet") })
            EtatF1.pluie = false
            assertEquals(listOf("tq_volant", "tq_regard", "tq_freinlarge", "tq_accellarge"), (0..3).map { techniqueDefaut("f1", it, "complet") })
        } finally { EtatF1.pluie = false }
        assertEquals(100, reglagesGachettesTechniquesPacks().first { it.jeu == "f1" && it.id == "tq_accel_pluie__complet" }.profil!!.course)
    }
}

class Version587Test {
    @Test
    fun leCacheDesGachettesPorteLesReglesTenues() {
        for (j in listOf("cp2077", "swo", "horizon", "got", "w3", "dav", "kcd2", "f1")) assertTrue(j, jeuACacheGachettes("$j.complet"))
        for (j in listOf("nba2k26", "fc24")) assertFalse(j, jeuACacheGachettes("$j.complet"))
        val p = mapOf("sTient_0_0_0" to "g", "sTient_0_0_1" to "d", "tient_0_0" to "r2", "sTient_0_1_1" to "d2", "tient_0_1" to "l2")
        assertEquals(listOf(Triple(true, 0, "g"), Triple(true, 1, "d"), Triple(false, 1, "r2")), reglesTenueDe({ p[it] }, 0, 0))
        assertEquals(listOf(Triple(true, 1, "d2"), Triple(false, 0, "l2")), reglesTenueDe({ p[it] }, 0, 1))
        assertTrue(reglesTenueDe({ p[it] }, 1, 0).isEmpty())
    }

    @Test
    fun seulUnVraiGesteCoupeLeCache() {
        assertTrue(gesteCoupeCacheG("coup rapide anticipé")); assertFalse(gesteCoupeCacheG("armement avec L2 : coup rapide prêt")); assertFalse(gesteCoupeCacheG("tenue de L2"))
    }

    @Test
    fun lesReglesDeTirDe2K26Restent() {
        assertTrue(garderReglesStick("nba2k26", 1)); assertFalse(garderReglesStick("nba2k26", 0)); assertTrue(garderReglesStick("fc24", 0)); assertFalse(garderReglesStick("got", 1))
    }
}

class Version591Test {
    @Test
    fun laReparationDesTouchesEstVerifiee() {
        val r = lireRemiseT("1|0|5:5,6:6")!!
        assertEquals(1, r.slot); assertEquals(0, r.joue); assertEquals(listOf(5 to 5, 6 to 6), r.touches)
        assertTrue(touchesRemises(mapOf(5 to 5, 6 to 6, 7 to 7), r))
        assertFalse(touchesRemises(mapOf(5 to 6, 6 to 5), r)); assertFalse(touchesRemises(null, r)); assertFalse(touchesRemises(mapOf(5 to 5), r))
        for (x in listOf(null, "", "3|0|5:5", "1|1|5:5", "1|0|", "a|b|c")) assertNull(lireRemiseT(x))
    }
}

class Version598Test {
    @Test
    fun memeCourbeSeulementDansUneFamille() {
        assertTrue(memeCourbeTir("nba2k26:tir_fadeaway__fin", "nba2k26:tir_fadeaway__fin"))
        assertFalse(memeCourbeTir("nba2k26:tir_fadeaway__fin", "nba2k26:tir_dunk__fin")); assertFalse(memeCourbeTir("nba2k26:tir_fadeaway__fin", "nba2k26:nba_renverse")); assertFalse(memeCourbeTir(null, null))
        assertTrue(regleDribble("nba2k26:nba_combobreakdown")); assertFalse(regleDribble("nba2k26:tir_suspension__fin")); assertFalse(regleDribble("fc24:geste_roulette")); assertFalse(regleDribble(null))
    }
}

class Version600Test {
    @Test
    fun leJeuNeVaQueSurLeProfil1() {
        assertEquals(listOf(0), profilsATraiter(true, emptySet())); assertEquals(listOf(0), profilsATraiter(true, setOf(0)))
        assertEquals(listOf(0, 1, 2), profilsATraiter(true, setOf(0, 1, 2))); assertEquals(listOf(0, 2), profilsATraiter(false, setOf(0, 2))); assertTrue(profilsATraiter(false, emptySet()).isEmpty())
    }

    @Test
    fun laSauvegardeGardeLesReglagesDuProfil1Seulement() {
        for (k in listOf("sCoupDir_0_2_1", "jeuGachettes_0", "courbeInt_0_stick_1", "zoneMemo_0_17_1", "packJeu_0_f1")) assertTrue(k, cleReglageProfil1(k))
        for (k in listOf("sCoupDir_1_0_1", "base_0", "antMi_0", "sigStick_0_1", "trames_x@0", "vitesseAuto", "habit_nba2k26_0")) assertFalse(k, cleReglageProfil1(k))
        assertTrue(cleReglageJeu("zoneJeu_fc24_1", "fc24")); assertFalse(cleReglageJeu("zoneJeu_fc24_1", "f1")); assertTrue(cleReglageJeu("f1Pluie", "f1"))
    }

    @Test
    fun laSauvegardeSeRelitALIdentique() {
        val blocs = ScufProtocol.SIDE_READS.flatMap { c -> listOf("$c:0", "$c:1") }.associateWith { byteArrayOf(11, -1, 0, 100) }
        val r = mapOf<String, Any>("a_0" to "x;y=\"é", "b_0" to -3, "c_0" to true, "d_0" to 5L, "e_0" to 0.25f, "f_0" to "")
        val s = lireSauvegardeJeu(ecrireSauvegardeJeu(SauvegardeJeu("22/12 à 05:00", r, blocs)))!!
        assertEquals(r, s.reglages); assertEquals("22/12 à 05:00", s.date); assertTrue(blocs.all { (k, d) -> d.contentEquals(s.blocs[k]) })
        assertNull(lireSauvegardeJeu("{}")); assertNull(lireSauvegardeJeu(ecrireSauvegardeJeu(SauvegardeJeu("x", r, blocs - "99:0"))))
    }
}

class Version601Test {
    @Test
    fun leFantomeRemetToutSaufLesTechniquesPreparees() {
        val avant = mapOf<String, Any>("a" to 1, "b" to "x", "c" to true); val apres = mapOf<String, Any>("a" to 2, "b" to "x", "d" to 5L, "trames_z" to "1")
        assertEquals(setOf("a", "c", "d"), clesARemettre(avant, apres).toSet()); assertTrue(clesARemettre(avant, avant).isEmpty())
    }
}

class Version603Test {
    @Test
    fun lesBlocsDesZonesOntUnNom() { assertEquals("zones de R2", nomBlocEnvoi(0x15, 1)); assertEquals("zones du stick gauche", nomBlocEnvoi(0x11, 0)); assertEquals("courbe du stick droit", nomBlocEnvoi(0x63, 1)) }
}

class Version606Test {
    @Test
    fun unBordDeMemeCourbeNeComptePas() {
        val r = "nba2k26:tir_suspension__fin"
        assertNull(bordUtile(r, r)); assertNull(bordUtile(r, null))
        assertEquals("nba2k26:nba_crossover", bordUtile(r, "nba2k26:nba_crossover")); assertEquals("fc24:geste_pivot", bordUtile("fc24:geste_roulette", "fc24:geste_pivot"))
    }
}

class Version607Test {
    @Test
    fun leCachePorteLaRegleDeLaGachetteSinonCelleDuProfilJoue() {
        val r = listOf(Triple(true, 0, "a"), Triple(false, 1, "gachette"), Triple(true, 1, "b"))
        assertEquals("a", regleSurCache(r, 0, "x")); assertEquals("b", regleSurCache(r, 1, "x"))
        assertEquals("x", regleSurCache(r.take(2), 1, "x")); assertNull(regleSurCache(emptyList(), 1, null))
    }
}

class Version609Test {
    @Test
    fun chaqueTirRetrouveSaPropreCourbe() {
        assertEquals("nba2k26:tir_dunk__fin", sansCourbeUnique("nba2k26:tir_dunk__ret")); assertEquals("nba2k26:tir_dunk__fin", sansCourbeUnique("nba2k26:tir_dunk__net"))
        for (x in listOf("nba2k26:tir_dunk__fin", "nba2k26:nba_renverse", "fc24:geste_roulette", "sRetour_0_1", "")) assertEquals(x, sansCourbeUnique(x))
        assertTrue(Curve.values().none { it.name.startsWith("TIR_RETARDEMENT") })
        val ids = reglagesTirTechniques().map { it.id }.toSet()
        for (t in TIRS_PAR_DECLENCHEUR_PACK.getValue(PACK_COMPLET).filter { it.startsWith("tir_") } + REGLES_POSTES.map { it.second }.filter { it.startsWith("tir_") }) assertTrue(t, "${t}__fin" in ids)
        assertTrue(CACHE_DEPART.none { sansCourbeUnique(it) != it })
        assertFalse(jeuACacheGachettes("nba2k26.nbapostes")); assertTrue(jeuACacheGachettes("cp2077.complet"))
    }

    @Test
    fun uneCourbeRetireeDeLaListeDevientLaLigneCachee() {
        val nb = COURBES.size + 2
        for (stick in listOf(true, false)) { val d = if (stick) 0 else TRIG_MODES.size
            assertEquals(d + 3, positionApresAjout(stick, d + 3, nb)); assertEquals(d + COURBES.size, positionApresAjout(stick, d + nb - 1, nb)); assertEquals(d + COURBES.size + 1, positionApresAjout(stick, d + nb + 1, nb)) }
    }
}

class Version610Test {
    private fun t(x: String) = "nba2k26:${x}__fin"

    @Test
    fun deuxFamillesCouvrentTousLesTirsDuPack() {
        assertTrue(memeCourbeTir(t("tir_fadeaway"), t("tir_stepback"))); assertTrue(memeCourbeTir(t("tir_dunk"), t("tir_layup"))); assertFalse(memeCourbeTir(t("tir_suspension"), t("tir_ultraprecis")))
        assertNull(courbeDuTir("nba2k26:nba_renverse")); assertNull(courbeDuTir("nba2k26:tir_dunk")); assertFalse(memeCourbeTir("fc24:a", "fc24:b")); assertTrue(memeCourbeTir("fc24:a", "fc24:a"))
        val s = TIRS_PAR_DECLENCHEUR_PACK.getValue(PACK_COMPLET); val cles = TIRS_PAR_DECLENCHEUR.map { it.first }
        val tirs = ((0..3).map { s[cles.indexOf("sDir_PR_$it")] } + s[cles.indexOf("sFond_PR")] + TIRS_POSTES.values.flatten()).map { t(it) }.toSet()
        val premier = cacheParDefaut(tirs)!!; val second = cacheParDefaut(tirs.filterNot { memeCourbeTir(it, premier) }.toSet())!!
        assertFalse(memeCourbeTir(premier, second))
        for (x in tirs) assertTrue(x, memeCourbeTir(x, premier) || memeCourbeTir(x, second))
    }

    @Test
    fun lesTirsDeMemeCourbeComptentEnsemble() {
        val c = mapOf(t("tir_fadeaway") to 2, t("tir_stepback") to 2, t("tir_dunk") to 3)
        assertEquals(Curve.TIR_DEBUT_DOUX, courbeDuTir(choisirRegleFond(c.keys, c))); assertNull(choisirRegleFond(setOf(t("tir_dunk"), t("tir_logo")), mapOf(t("tir_logo") to 2)))
    }

    @Test
    fun apresUneFeinteLaCourbeDuTirReste() {
        assertTrue(directionFeinte(1, -1)); assertFalse(directionFeinte(1, 6)); assertFalse(directionFeinte(3, -1))
        for (r in listOf("armement : coup rapide prêt", "coup prévu (habitude : L2 tenue)", "coup rapide anticipé vers le bas sur le stick droit")) assertTrue(r, prevision(r))
        for (r in listOf("coup rapide vers la droite sur le stick droit", "tenue de R2", "stick droit à fond")) assertFalse(r, prevision(r))
        assertTrue(gardeCourbeEnPlace("stick droit à fond", false)); assertFalse(gardeCourbeEnPlace("stick droit plus à fond", false)); assertTrue(gardeCourbeEnPlace("stick gauche poussé", true)); assertFalse(gardeCourbeEnPlace("feinte de tir : la courbe du tir est gardée", true))
        assertTrue(estPrioritaire("feinte de tir : la courbe du tir est gardée")); assertTrue(estPrioritaire("coup rapide de nouveau prêt après une feinte de tir"))
    }
}

class Version611Test {
    @Test
    fun leRelachementNetNeChangeQueLeHautDeLaCourbe() {
        val froide = pointsPlaces(listOf(Curve.TIR_DEBUT_DOUX), -20); val net = relachementNet(froide)
        assertNotNull(CurvePoints.clean(net)); assertEquals(net, CurvePoints.clean(net))
        for (x in 0..78) assertTrue("$x : $froide $net", kotlin.math.abs(interpoler(net, x).toFloat() - minOf(interpoler(froide, x).toFloat(), 38f)) <= 5f)
        assertTrue(interpoler(net, 88).toFloat() < 40f); assertTrue(interpoler(net, 91).toFloat() > 70f); assertEquals(100f, interpoler(net, 93).toFloat(), 0f)
        // un coup rapide couvert par le bord : le haut net l'emporte, la courbe reste croissante
        val bord = relachementNet(bordDuCoup(froide, pointsPlaces(listOf(Curve.TIR_ULTRA_PRECIS), -20), 80)); assertNotNull(CurvePoints.clean(bord)); assertEquals(100, bord[9].second)
        assertTrue(cleReglageJeu("relachementNet", "nba2k26")); assertFalse(cleReglageJeu("relachementNet", "fc24"))
    }
}

class Version612Test {
    @Test
    fun relachementNetPourToutesLesFamillesDeTir() {
        for (id in TirInfiniPrecis.TECHNIQUES.map { it.first }) assertNotNull(id, courbeDuTir("nba2k26:${id}__fin"))
        val formes = TirInfiniPrecis.TECHNIQUES.map { TirInfiniPrecis.courbeDebut(it.first) }.toSet(); assertTrue(formes.size >= 5)
        for (f in formes) { val c = pointsPlaces(listOf(f), -20); val net = relachementNet(c)
            assertEquals(f.name, net, CurvePoints.clean(net)); assertTrue(f.name, interpoler(net, 88) < 40f); assertEquals(f.name, 100f, interpoler(net, 93), 0f)
            for (x in listOf(15, 30, 45, 60, 70)) assertTrue("$f $x : $c $net", kotlin.math.abs(interpoler(net, x) - minOf(interpoler(c, x), 38f)) <= 1f) }
        assertNull(courbeDuTir("nba2k26:nba_combobreakdown"))
    }
}

class Version614Test {
    @Test
    fun leLacherNetGardeLaPleinePuissanceEtRetombeVersUnQuart() {
        val p = pointsPlaces(listOf(Curve.FLECHE_NETTE), placeObjectif("reactif")); assertEquals(p, CurvePoints.clean(p))
        assertTrue("$p", interpoler(p, 15) < 20f); assertTrue("$p", interpoler(p, 20) < 50f)
        for (x in listOf(36, NET_COURSE_MIN, 64, 100)) assertTrue("$x : $p", interpoler(p, x) >= 98f)
        assertEquals(FlecheNette.JEUX, reglagesFlecheNette().map { it.jeu }.toSet())
        for (r in reglagesFlecheNette()) { assertEquals(1, r.side); assertEquals(100, r.profil!!.course); assertEquals("reactif", ACTIONS_GACHETTE.first { it.id == r.base }.objectif) }
    }

    @Test
    fun leLacherNetNeRemplaceQueCeQuiEstPrevu() {
        assertTrue(LacherNet.remplace("fc24:tq_sprint__fc24postes")); assertTrue(LacherNet.remplace("fc24:tq_explosif__fc24postes"))
        for (x in listOf("fc24:tq_sprintdose__fc24postes", "fc24:tq_dribblesprint__fc24postes", "nba2k26:tir", "f1:tq_accel_sortie", FlecheNette.cle("horizon"))) assertFalse(x, LacherNet.remplace(x))
        assertTrue(LacherNet.remplace("horizon:tq_tir__complet")); assertTrue(LacherNet.remplace("dav:tq_tircharge__complet"))
        assertTrue(cleReglageJeu("flecheNette_fc24", "fc24")); assertTrue(cleReglageProfil1("gNet_0_1"))
        FlecheNette.lire { it == "dav" }; assertFalse(FlecheNette.active("horizon")); assertTrue(FlecheNette.active("dav")); FlecheNette.lire { true }; assertFalse(FlecheNette.active("nba2k26"))
    }
}

class Version615Test {
    @org.junit.Before fun sansDoubleLarge() { DoubleLarge.lire { false }; GesteImmediat.lire { false } }   // 3.628 : ces règles servent quand la double courbe élargie est coupée
    @org.junit.After fun remettreDoubleLarge() { DoubleLarge.lire { true }; GesteImmediat.lire { true } }

    @Test
    fun lArretNetTientLaCourseEtRetombeVersLaMoitie() {
        val r = reglagesArretNet().first { it.jeu == "fc24" && it.side == 0 }; val p = pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste); assertEquals(p, CurvePoints.clean(p))
        assertTrue("$p", interpoler(p, 30) <= 8f); assertTrue("$p", interpoler(p, 42) < 50f); for (x in listOf(65, 80, 100)) assertTrue("$x : $p", interpoler(p, x) >= 97f)
        // l'ancienne courbe « à fond » : encore la moitié de la sortie à 20 % de course
        assertTrue(Curve.HYB_PREMIER_PAS.apply(0.2f) >= 0.49f)
        assertEquals("fc24:tq_arretvif", ArretNet.regle("fc24", 0)); assertTrue(cleReglageJeu("arretNet_fc24", "fc24"))
    }

    @Test
    fun leStickGaucheNeChangePlusLesGachettesDeFc24() {
        for (side in 0..1) { val t = TECHNIQUES_AUTO_GACHETTE_PACK.getValue(Triple("fc24", side, "fc24postes")); assertEquals(9, t.size); assertEquals("poussé, relâché, à fond", 1, setOf(t[2], t[3], t[6]).size)
            for (x in t) assertTrue(x, TECHNIQUES_JEUX.any { it.jeu == "fc24" && it.element == side + 2 && it.id == "tq_$x" }) }
    }
}

class Version616Test {
    @org.junit.Before fun sansDoubleLarge() { DoubleLarge.lire { false }; GesteImmediat.lire { false } }   // 3.628 : ces règles servent quand la double courbe élargie est coupée
    @org.junit.After fun remettreDoubleLarge() { DoubleLarge.lire { true }; GesteImmediat.lire { true } }

    @Test
    fun doubleCourbeDesSticksDansLesJeuxDAventure() {
        val l = reglagesArretNet(); assertEquals(l.size, l.map { "${it.jeu}|${it.side}" }.toSet().size)
        for (r in l) { val p = pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste); assertEquals(p, CurvePoints.clean(p)); if (r.jeu != "fc24" || r.side == 1) assertEquals("${r.jeu}:${r.id}", ArretNet.regle(r.jeu, r.side))
            assertTrue("${r.jeu} $p", interpoler(p, 85) >= 97f); if (r.side == 1 && r.jeu != "fc24") { assertTrue("$p", interpoler(p, 48) <= 22f); assertTrue("la fin du mouvement reste dosable : $p", interpoler(p, 30) >= 4f) } }
        for (s in 0..1) assertNull(ArretNet.regle("f1", s)); assertNull("le tir garde son relâchement net", ArretNet.regle("nba2k26", 1)); assertNotNull(ArretNet.regle("kcd2", 1)); assertEquals("fc24:tq_gestenet", ArretNet.regle("fc24", 1))
        ArretNet.lire { it == "cameraNette_got" }; assertNull(ArretNet.regle("got", 0)); assertNotNull(ArretNet.regle("got", 1)); assertNull(ArretNet.regle("fc24", 0)); ArretNet.lire { true }; assertNotNull(ArretNet.regle("fc24", 0))
        assertTrue(cleReglageJeu("cameraNette_got", "got"))
    }
}

class Version617Test {
    @org.junit.Before fun sansDoubleLarge() { DoubleLarge.lire { false }; GesteImmediat.lire { false } }   // 3.628 : ces règles servent quand la double courbe élargie est coupée
    @org.junit.After fun remettreDoubleLarge() { DoubleLarge.lire { true }; GesteImmediat.lire { true } }

    @Test
    fun aFondLesGachettesNeFontPlusPartirLArretNet() {
        assertTrue(ArretNet.garde("nba2k26", 0, "nba2k26:nba_sprint", "tenue de R2")); assertTrue(ArretNet.garde("fc24", 0, "x", "relâchement de L2 + R2"))
        assertFalse(ArretNet.garde("nba2k26", 0, ArretNet.regle("nba2k26", 0)!!, "relâchement de R2")); assertFalse(ArretNet.garde("nba2k26", 0, "x", "stick droit poussé")); assertFalse(ArretNet.garde("nba2k26", 1, "x", "stick droit vers le bas"))
        assertFalse("L2 change la visée", ArretNet.garde("cp2077", 1, "x", "tenue de L2")); assertTrue(ArretNet.garde("fc24", 1, "fc24:geste_x", "stick droit vers la gauche")); assertFalse(ArretNet.garde("f1", 0, "x", "tenue de R2"))
    }
}

class Version618Test {
    @Test
    fun antiRebondSeulementEnCourseCourte() {
        assertTrue(lacherConfirme(false, 0L, 10L)); assertFalse(lacherConfirme(true, 1000L, 999L + ANTI_REBOND_MS)); assertTrue(lacherConfirme(true, 1000L, 1000L + ANTI_REBOND_MS)); assertFalse(lacherConfirme(true, 0L, 5000L))
        val e = EchelleGachette(); fun appui(b: Int) { e.valeur(b); e.valeur(0) }
        repeat(4) { appui(9) }; assertFalse(e.courte); appui(9); assertTrue(e.courte)
        e.valeur(180); assertFalse("retour en longue vu dès l'appui", e.courte); e.valeur(0); assertFalse(e.courte)
        repeat(5) { appui(8) }; assertTrue("retour en courte vu après 5 appuis", e.courte)
    }

    @Test
    fun l2NeSuitPlusLeSprintDansFc24() {
        val t = TECHNIQUES_AUTO_GACHETTE_PACK.getValue(Triple("fc24", 0, "fc24postes")); assertEquals(setOf("jockey"), listOf(t[0], t[1], t[2], t[3], t[5], t[6]).toSet())
        assertFalse(cleReglageProfil1("reglesVersion_fc24")); assertFalse(cleReglageJeu("reglesVersion_fc24", "fc24"))
    }
}

class Version619Test {
    @org.junit.Before fun sansDoubleLarge() { DoubleLarge.lire { false }; GesteImmediat.lire { false } }   // 3.628 : ces règles servent quand la double courbe élargie est coupée
    @org.junit.After fun remettreDoubleLarge() { DoubleLarge.lire { true }; GesteImmediat.lire { true } }

    @Test
    fun laTripleCourbePartTotEtSeDose() {
        val (d, c) = reglagesTripleCourbe().filter { it.jeu == "fc24" }.map { r -> pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste).also { assertEquals(it, CurvePoints.clean(it)) } }
        assertTrue("$d", interpoler(d, 4) <= 6f); assertTrue("$d", interpoler(d, 16) >= 15f); assertTrue("$d", interpoler(d, 50) in 42f..58f)
        assertTrue("$c", interpoler(c, 50) in 28f..43f); for (x in listOf(20, 35, 50, 70)) assertTrue("$x $c $d", interpoler(c, x) < interpoler(d, x))
        assertTrue("ancienne base : presque rien à mi-course", Curve.HYB_VISEE_RETOURNEMENT.apply(0.5f) < 0.10f)
    }

    @Test
    fun seulLeReglageDeBaseEstRemplace() {
        val base = TripleCourbe.base("fc24")
        assertEquals("fc24:tq_departnet", TripleCourbe.choisir(base, 0.05f)); assertEquals("fc24:tq_conduite", TripleCourbe.choisir(base, 0.5f))
        for (x in listOf("fc24:c_fc24postes_r2", "fc24:c_fc24postes_l2", "nba2k26:c_nbapostes", ArretNet.regle("fc24", 0)!!)) assertEquals(x, TripleCourbe.choisir(x, 0.1f))
        try { TripleCourbe.lire { false }; assertEquals(base, TripleCourbe.choisir(base, 0.1f)) } finally { TripleCourbe.lire { true } }
        assertTrue(cleReglageJeu("tripleCourbe_fc24", "fc24"))
    }
}

class Version620Test {
    @Test
    fun leVolantNeSautePas() {
        val r = reglagesVolantF1().first(); val p = pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste)
        assertEquals(p, CurvePoints.clean(p))
        for (x in 1..100) assertTrue("$x $p", interpoler(p, x) - interpoler(p, x - 1) in 0f..2.6f)
        assertTrue("$p", interpoler(p, 25) in 6f..12f); assertTrue("$p", interpoler(p, 75) in 54f..62f)
        assertTrue("l'ancienne sautait", Curve.HYB_DIRECTION.apply(0.62f) - Curve.HYB_DIRECTION.apply(0.60f) > 0.2f)
    }

    @Test
    fun uneSeuleCourbeSaufSousLaPluieOuCoupee() {
        assertEquals(VolantF1.REGLAGE, cleTechnique("f1", VolantF1.technique("f1", 0, false)!!, "complet").substringAfter(":"))
        assertTrue("f1|0|${VolantF1.REGLAGE}" in REGLAGES_SANS_REGLES)
        assertEquals("tq_volantpluie", VolantF1.technique("f1", 0, true)); assertEquals(null, VolantF1.technique("f1", 1, false)); assertEquals(null, VolantF1.technique("fc24", 0, false))
        try { VolantF1.actif = false; assertEquals("tq_rapide", techniqueDefaut("f1", 0, "complet")) } finally { VolantF1.actif = true }
        assertTrue(cleReglageJeu(VolantF1.PREF, "f1"))
    }
}

class Version621Test {
    @org.junit.Before fun sansDoubleLarge() { DoubleLarge.lire { false }; GesteImmediat.lire { false } }   // 3.628 : ces règles servent quand la double courbe élargie est coupée
    @org.junit.After fun remettreDoubleLarge() { DoubleLarge.lire { true }; GesteImmediat.lire { true } }

    @Test
    fun laTripleCourbeDesJeuxDAventure() {
        assertEquals(10, TripleCourbe.JEUX.size); assertFalse("nba2k26" in TripleCourbe.JEUX); assertFalse("f1" in TripleCourbe.JEUX)
        val regles = reglagesTripleCourbe().map { "${it.jeu}:${it.id}" }.toSet(); val techniques = reglagesSticksTechniquesPacks().filter { it.side == 0 }.map { "${it.jeu}:${it.id}" }.toSet()
        assertEquals(18, regles.size)
        for (j in ArretNet.AVENTURE) {
            val base = TripleCourbe.base(j); assertTrue(base, base in techniques)
            assertEquals("base réelle du pack", base, cleTechnique(j, techniqueDefaut(j, 0, "complet")!!, "complet"))
            assertTrue(j, TripleCourbe.choisir(base, 0.5f) in regles)
            assertEquals(j, if (j in TripleCourbe.SANS_DEPART) base else "$j:tq_departnet", TripleCourbe.choisir(base, 0.1f))
            assertEquals(ArretNet.regle(j, 0), TripleCourbe.choisir(ArretNet.regle(j, 0)!!, 0.5f)); assertTrue(cleReglageJeu("tripleCourbe_$j", j))
        }
        for (r in reglagesTripleCourbe()) { val p = pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste); assertEquals(p, CurvePoints.clean(p)) }
        try { TripleCourbe.lire { it != "tripleCourbe_w3" }; assertEquals(TripleCourbe.base("w3"), TripleCourbe.choisir(TripleCourbe.base("w3"), 0.5f)); assertTrue(TripleCourbe.actif("got")) } finally { TripleCourbe.lire { true } }
    }
}

class Version622Test {
    @org.junit.Before fun sansDoubleLarge() { DoubleLarge.lire { false }; GesteImmediat.lire { false } }   // 3.628 : ces règles servent quand la double courbe élargie est coupée
    @org.junit.After fun remettreDoubleLarge() { DoubleLarge.lire { true }; GesteImmediat.lire { true } }

    @Test
    fun lArretRapideDeFc24CoupePlusTot() {
        val r = reglageArretVif(); val p = pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste); assertEquals(p, CurvePoints.clean(p))
        assertTrue("$p", interpoler(p, 40) <= 8f); assertTrue("$p", interpoler(p, 52) < 50f); for (x in listOf(75, 85, 100)) assertTrue("$x : $p", interpoler(p, x) >= 97f)
        assertEquals("fc24:${r.id}", ArretNet.regle("fc24", 0)); assertEquals("nba2k26:tq_arretnet", ArretNet.regle("nba2k26", 0))
        try { ArretNet.lire { it != ArretNet.PREF_VIF }; assertEquals("fc24:tq_arretnet", ArretNet.regle("fc24", 0)) } finally { ArretNet.lire { true } }
        assertTrue(cleReglageJeu(ArretNet.PREF_VIF, "fc24")); assertEquals(0.05f, Curve.ARRET_NET.apply(0.35f), 0.001f)
    }
}

class Version623Test {
    @Test
    fun laCameraElargieBougeTotEtSansSaut() {
        for (r in reglagesTripleCamera()) {
            val p = pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste); assertEquals(p, CurvePoints.clean(p))
            for (x in 5..100) assertTrue("${r.id} $x $p", interpoler(p, x) - interpoler(p, x - 5) <= 18f)
            assertTrue("${r.id} $p", interpoler(p, 10) >= 2f); assertTrue("${r.id} $p", interpoler(p, 55) <= 36f)
        }
        // les deux défauts d'avant
        val visee = pointsPlaces(listOf(Curve.HYB_VISEE_RETOURNEMENT), placeObjectif("precis")); assertTrue("$visee", interpoler(visee, 50) <= 1f)
        assertTrue(Curve.HYB_CAMERA_VIVE.apply(0.35f) - Curve.HYB_CAMERA_VIVE.apply(0.30f) > 0.25f)
    }

    @Test
    fun chaqueMenuPrendLaBonneCourbe() {
        val regles = reglagesTripleCamera().map { "${it.jeu}:${it.id}" }.toSet()
        for (j in TripleCamera.JEUX) for (m in TripleCamera.MENUS) TripleCamera.regle(j, m)?.let { assertTrue("$j $m $it", it in regles) }
        assertEquals("cp2077:tq_camvisee", TripleCamera.regle("cp2077", "sTient_0")); assertEquals("cp2077:tq_camexploration", TripleCamera.regle("cp2077", "sRetour"))
        assertNull("la roue", TripleCamera.regle("dav", "sTient_0")); assertEquals("dav:tq_camvisee", TripleCamera.regle("dav", "sTient_1"))
        assertNull(TripleCamera.regle("w3", "sTient_0")); assertNull("direction d'attaque", TripleCamera.regle("kcd2", "sRetour")); assertNull(TripleCamera.regle("kcd2", "sTient_1")); assertEquals("kcd2:tq_camvisee", TripleCamera.regle("kcd2", "sTient_0"))
        assertNull(TripleCamera.regle("fc24", "sRetour"))
        assertEquals("sTient_0_1_1", TripleCamera.cle("sTient_1", 0)); assertEquals("sRetour_2_1", TripleCamera.cle("sRetour", 2))
        try { TripleCamera.lire { false }; assertNull(TripleCamera.regle("got", "sRetour")) } finally { TripleCamera.lire { true } }
        assertTrue(cleReglageJeu("cameraLarge_got", "got"))
    }
}

class Version624Test {
    @Test
    fun lesPedalesReagissentTotEtSansSaut() {
        val l = reglagesPedalesF1().take(2); assertEquals(listOf(0, 1), l.map { it.side })
        for (r in l) {
            val a = ACTIONS_GACHETTE.first { it.id == r.base }; assertEquals("aucune place ajoutée", 0, placeObjectif(a.objectif))
            val p = pointsPlaces(r.profil!!.formes, 0); assertEquals(p, CurvePoints.clean(p)); assertEquals(100, r.profil!!.course)
            assertTrue("$p", interpoler(p, 10) >= 2f); for (x in 5..100) assertTrue("$x $p", interpoler(p, x) - interpoler(p, x - 5) <= 10f)
        }
        val frein = pointsPlaces(listOf(Curve.HYB_FREIN), placeObjectif("precis")); assertTrue("ancien frein : rien à 40 % $frein", interpoler(frein, 40) <= 1f)
    }

    @Test
    fun uneSeuleCourbeParPedaleSaufSousLaPluieOuCoupees() {
        for (s in 0..1) assertEquals("f1:${PedalesF1.reglage(s)}", cleTechnique("f1", techniqueDefaut("f1", s + 2, "complet")!!, "complet"))
        for (e in 0..1) assertNull(PedalesF1.technique("f1", e, false)); assertEquals("tq_freinpluielarge", PedalesF1.technique("f1", 2, true)); assertNull(PedalesF1.technique("fc24", 3, false))
        try { PedalesF1.actif = false; assertEquals("tq_frein_degressif", techniqueDefaut("f1", 2, "complet")); assertEquals("tq_accel_sortie", techniqueDefaut("f1", 3, "complet")) } finally { PedalesF1.actif = true }
        val m = menusGachette(0, 0); for (k in listOf("gRepos_0_0_0", "gVite_0_0", "tient_0_1", "relache_0_1", "gFond_0_0_0", "gMi_0_0")) assertTrue(k, k in m)
        assertTrue(cleReglageJeu(PedalesF1.PREF, "f1"))
    }
}

class Version625Test {
    private fun verifier(nom: String, p: List<Pair<Int, Int>>, saut: Float) {
        assertEquals(nom, p, CurvePoints.clean(p)); assertTrue("$nom $p", interpoler(p, 10) >= 1f)
        for (x in 5..100) assertTrue("$nom $x $p", interpoler(p, x) - interpoler(p, x - 5) <= saut)
    }

    @Test
    fun laPluieEtLaMarcheDiscreteRepondentTot() {
        for (r in reglagesVolantF1()) verifier(r.id, pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste), 14f)
        for (r in reglagesPedalesF1()) verifier(r.id, pointsPlaces(r.profil!!.formes, placeObjectif(ACTIONS_GACHETTE.first { it.id == r.base }.objectif)), 15f)
        val d = reglagesSticksTechniquesPacks().filter { "${it.jeu}:${it.id.substringBefore("__")}" in TECHNIQUES_DISCRETES }; assertEquals(7, d.size)
        for (r in d) verifier(r.jeu, pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste), 14f)
        val sec = reglagesPedalesF1()
        for (x in listOf(30, 50, 70)) for (s in 0..1) assertTrue("pluie plus douce", interpoler(pointsPlaces(sec[s + 2].profil!!.formes, 0), x) < interpoler(pointsPlaces(sec[s].profil!!.formes, 0), x))
    }

    @Test
    fun plusDeCourbeDEscaladeSurLaMarche() {
        for (j in listOf("horizon", "kcd2")) { val t = TECHNIQUES_AUTO_STICK_PACK.getValue(Triple(j, 0, "complet")); assertEquals("caméra lâchée : $j", TECHNIQUE_DEFAUT[j to 0], "tq_${t[6]}") }
        val r2 = reglagesGachettesTechniquesPacks().filter { "${it.jeu}:${it.id.substringBefore("__")}" in TECHNIQUES_R2_TENUE }; assertEquals(2, r2.size)
        for (r in r2) { assertEquals(COURSE_R2_TENUE, r.profil!!.course); val p = pointsPlaces(r.profil!!.formes, 10); assertTrue("$p", interpoler(p, 20) >= 30f) }
        assertTrue("f1|0|${VolantF1.REGLAGE_PLUIE}" in REGLAGES_SANS_REGLES)
    }
}

class Version626Test {
    @Test
    fun lePackRefaitNeGardeQueLEssentiel() {
        for (j in PackSimple.JEUX) {
            val l = PackSimple.retires(j, 0)
            for (s in 0..1) for (k in PackSimple.gardes(0, s)) assertFalse("$j $k", k in l)
            for (k in listOf("sTient_0_1_0", "sDeux_0_0", "sPousse_0_0", "sRepos_0_0", "sDeuxSticks_0_0", "tient_0_1", "gVite_0_1", "gLong_0_0", "gRepos_0_0_1")) assertTrue("$j $k", k in l)
            assertEquals("$j directions d'attaque", j != "kcd2", "sCoupDir_0_3_1" in l)
            assertTrue(cleReglageJeu("packSimple_$j", j))
        }
        for (j in listOf("horizon", "dav", "fc24", "nba2k26", "f1")) assertTrue(j, PackSimple.retires(j, 0).isEmpty())
        try { PackSimple.lire { it != "packSimple_w3" }; assertTrue(PackSimple.retires("w3", 0).isEmpty()); assertTrue(PackSimple.retires("got", 0).isNotEmpty()) } finally { PackSimple.lire { true } }
    }

    @Test
    fun cyberpunkViseEtTireSansGlissadeEtLaF1EstLue() {
        val t = TECHNIQUES_AUTO_STICK_PACK.getValue(Triple("cp2077", 0, "complet")); assertEquals("L2 + R2", "furtif", t[4])
        assertTrue(lectureToujours("f1")); assertTrue(lectureToujours("w3")); assertTrue("3.628 : double courbe élargie", lectureToujours("nba2k26")); assertFalse(lectureToujours("aucun"))
    }
}

class Version627Test {
    @Test
    fun lePackDeCourbesRemplaceLaListe() {
        assertEquals(PACK_COURBES.size, PACK_COURBES.toSet().size)
        for (c in COURBES_DE_REGLE + COURBES_TIR_2K26) assertTrue("$c", c in PACK_COURBES)
        for (c in COURBES_DE_BASE + COURBES_HYBRIDES) assertFalse("$c", c in PACK_COURBES)
        for (c in PACK_COURBES) { val p = pointsDeFormes(listOf(c)); assertEquals("$c", p, CurvePoints.clean(p)) }
        assertEquals(PACK_COURBES, choixCourbes(Curve.VOLANT))
        assertEquals("la courbe en place reste visible", Curve.HYB_GESTE, choixCourbes(Curve.HYB_GESTE).first()); assertEquals(PACK_COURBES.size + 1, choixCourbes(Curve.HYB_GESTE).size)
    }
}

class Version628Test {
    @Test
    fun laCourbeLargePartTotDoseLargeEtLArretCoupe() {
        val l = reglagesDoubleLarge(); assertEquals(20, l.size)
        for (r in l) { val p = pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste); assertEquals(p, CurvePoints.clean(p))
            if (r.id == "tq_large") { assertTrue("$p", interpoler(p, 16) >= 17f); assertTrue("$p", interpoler(p, 5) <= 8f); assertTrue("$p", interpoler(p, 80) in 52f..68f); assertTrue("$p", interpoler(p, 98) >= 97f) }
            else { assertTrue("$p", interpoler(p, 45) <= 9f); for (x in listOf(75, 85, 100)) assertTrue("$x $p", interpoler(p, x) >= 97f) } }
    }

    @Test
    fun uneSeuleBaseEtUnSeulChangement() {
        val regles = reglagesDoubleLarge().map { "${it.jeu}:${it.id}" }.toSet()
        for (j in DoubleLarge.JEUX) {
            assertEquals(DoubleLarge.arret(j), ArretNet.regle(j, 0)); assertTrue(DoubleLarge.arret(j) in regles); assertTrue(cleReglageJeu("doubleLarge_$j", j))
            val base = TripleCourbe.base(j)
            if (j in DoubleLarge.ARRET_SEUL) { assertTrue(DoubleLarge.retires(j, 0).isEmpty()); assertEquals("départ vif gardé", base, TripleCourbe.choisir(base, 0.05f)) }
            else {
                for (a in listOf(0.05f, 0.5f, 1f)) assertEquals(DoubleLarge.base(j), TripleCourbe.choisir(base, a)); assertTrue(DoubleLarge.base(j) in regles)
                val r = DoubleLarge.retires(j, 0); for (k in listOf("sTient_0_0_0", "sTient_0_1_0", "sDeux_0_0", "sPousse_0_0", "sRelache_0_1_0")) assertTrue("$j $k", k in r)
                assertFalse("sFond_0_0" in r); assertFalse("sRetour_0_0" in r); assertTrue("le stick droit ne bouge pas", r.none { it.endsWith("_1") && it.startsWith("sFond") || it == "sTient_0_0_1" })
            }
        }
        assertFalse(DoubleLarge.actif("f1")); assertTrue(PACK_COMPLET == "nbapostes" && REGLAGES_NBA_BASE())
        try { DoubleLarge.lire { it != "doubleLarge_nba2k26" }; assertEquals("nba2k26:tq_arretnet", ArretNet.regle("nba2k26", 0)); assertEquals("nba2k26:c_nbapostes", TripleCourbe.choisir("nba2k26:c_nbapostes", 0.1f)); assertTrue(DoubleLarge.retires("nba2k26", 0).isEmpty()) } finally { DoubleLarge.lire { true } }
    }
    private fun REGLAGES_NBA_BASE() = reglagesSticksCrees().any { it.jeu == "nba2k26" && it.side == 0 && "nba2k26:${it.id}" == TripleCourbe.base("nba2k26") }

    @Test
    fun lArretEstPoseViteEtGardeJusquAuCentre() {
        assertFalse(DoubleLarge.poser("fc24", 1000L, 1199L)); assertTrue(DoubleLarge.poser("fc24", 1000L, 1200L)); assertFalse(DoubleLarge.poser("nba2k26", 1000L, 1299L)); assertTrue(DoubleLarge.poser("nba2k26", 1000L, 1300L)); assertFalse(DoubleLarge.poser("fc24", 0L, 9000L))
        assertFalse("petit relâchement", DoubleLarge.rendre(0.6f, 1000L, 1300L)); assertTrue("incliné longtemps", DoubleLarge.rendre(0.6f, 1000L, 1400L)); assertFalse(DoubleLarge.rendre(0.15f, 1000L, 1100L)); assertTrue(DoubleLarge.rendre(0.09f, 0L, 1100L)); assertFalse(DoubleLarge.rendre(0.95f, 0L, 9000L))
    }
}

class Version629Test {
    @Test
    fun leGesteTenuEstVuLacheDesLeDepartDuBord() {
        val r = reglagesGesteImmediat().single(); val p = pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste); assertEquals(p, CurvePoints.clean(p))
        for (x in listOf(90, 95, 100)) assertTrue("$x $p", interpoler(p, x) >= 95f); assertTrue("$p", interpoler(p, 78) <= 36f); assertTrue("$p", interpoler(p, 50) <= 12f)
        assertEquals("fc24:${r.id}", ArretNet.regle("fc24", 1)); assertEquals("cp2077:tq_cameranette", ArretNet.regle("cp2077", 1)); assertNull("les tirs de 2K26 ne changent pas", ArretNet.regle("nba2k26", 1))
        try { GesteImmediat.lire { false }; assertEquals("fc24:tq_gestenet", ArretNet.regle("fc24", 1)) } finally { GesteImmediat.lire { true } }
        assertFalse(GesteImmediat.poser(1000L, 1099L)); assertTrue(GesteImmediat.poser(1000L, 1100L)); assertFalse(GesteImmediat.poser(0L, 5000L)); assertTrue(cleReglageJeu("gesteImmediat_fc24", "fc24"))
    }
}

class Version400Test {
    private fun pose(vararg v: Pair<Int, Int>) = IntArray(SurMesure.CASES).also { h -> for ((c, n) in v) h[c] = n }

    @Test
    fun laCourbeSurMesureEstPlusCalmeLaOuLePouceSePose() {
        for ((c, fixe) in listOf(Curve.LARGE to 0.20f, Curve.VOLANT to 0.05f, Curve.FREIN_LARGE to 0.05f, Curve.CAMERA_LARGE to 0.05f, Curve.VISEE_LARGE to 0.05f)) for (k in 2..8) {
            val h = pose(k - 1 to 60, k to 200, k + 1 to 60); val p = SurMesure.courbe(h, c, fixe)
            assertEquals("$c $k", 0 to 0, p.first()); assertEquals("$c $k", 100 to 100, p.last()); assertEquals("points acceptés par la manette", p, CurvePoints.clean(p))
            for (i in 1 until p.size) assertTrue("$c $k $p", p[i].first > p[i - 1].first && p[i].second >= p[i - 1].second)
            assertTrue("$c $k", SurMesure.gain(h, c, fixe) >= 0)
        }
        val h = pose(6 to 60, 7 to 200, 8 to 60); assertTrue("${SurMesure.gain(h, Curve.LARGE, 0.20f)}", SurMesure.pret(h, Curve.LARGE, 0.20f)); assertEquals(75, SurMesure.position(h))
    }

    @Test
    fun leDepartNeBougePasEtRienNEstProposeSansMesure() {
        val h = pose(6 to 60, 7 to 200, 8 to 60); val p = SurMesure.courbe(h, Curve.LARGE, 0.20f)
        for (x in listOf(5, 10, 15)) assertTrue("$x $p", kotlin.math.abs(interpoler(p, x) - 100f * Curve.LARGE.apply(x / 100f)) <= 5f)
        assertFalse(SurMesure.pret(pose(7 to 149), Curve.LARGE, 0.20f)); assertEquals("pouce partout : rien à gagner", 0, SurMesure.gain(IntArray(10) { 50 }, Curve.LARGE, 0.20f))
        assertEquals(0, SurMesure.gain(IntArray(10), Curve.LARGE, 0.20f)); assertEquals(0, SurMesure.position(IntArray(10)))
    }

    @Test
    fun seulCeQuiSeDoseEstConcerne() {
        assertEquals(listOf("fc24:tq_large"), SurMesure.cibles("fc24", false).map { it.cle }); assertEquals(listOf("nba2k26:tq_large"), SurMesure.cibles("nba2k26", false).map { it.cle })
        assertEquals(3, SurMesure.cibles("f1", false).size); assertTrue(SurMesure.cibles("f1", true).none { c -> SurMesure.cibles("f1", false).any { it.cle == c.cle } })
        val sticks = reglagesSticksCrees() + reglagesSticksTechniquesPacks() + reglagesDoubleLarge() + reglagesVolantF1() + reglagesTripleCamera(); val gach = reglagesPedalesF1()
        for (g in JEUX_REGLAGE) for (pluie in listOf(false, true)) for (c in SurMesure.cibles(g.id, pluie)) {
            val id = c.cle.substringAfter(":")
            val formes = if (c.element < 2) sticks.first { it.jeu == g.id && it.side == c.element && it.id == id }.formes else gach.first { it.jeu == g.id && it.side == c.element - 2 && it.id == id }.profil?.formes
            assertEquals("la courbe affichée est celle du réglage : ${c.cle}", listOf(c.courbe), formes)
            assertTrue(cleReglageJeu(SurMesure.cleCourbe(c.cle), g.id))
        }
    }

    @Test
    fun seuleUnePositionTenueEstNotee() {
        SurMesure.oublierFenetres(); var vus = 0
        for (i in 0..40) if (SurMesure.noter(0, 0.7f + (i % 2) * 0.02f, 1000L + i * 16L) != null) vus++
        assertTrue("$vus", vus in 2..3); SurMesure.oublierFenetres()
        for (i in 0..40) assertNull(SurMesure.noter(0, i / 40f, 1000L + i * 16L).takeIf { i < 30 })
        SurMesure.oublierFenetres(); for (i in 0..40) assertNull("au repos", SurMesure.noter(1, 0.02f, 1000L + i * 16L)); SurMesure.oublierFenetres()
        val h = IntArray(10); repeat(3500) { SurMesure.ajouter(h, 0.72f) }; assertTrue(h.sum() in 1500..3000); assertEquals(h.sum(), h[7])
    }

    @Test
    fun chaqueEcranSaitOuRevenir() {
        assertEquals(listOf("Jouer", "Mes jeux", "Courbes", "Bilan", "Avancé"), PRINCIPAUX.map { it.nom })
        for (p in PRINCIPAUX) { assertEquals(p.onglet, principalDe(p.onglet)); assertTrue(p.onglet in TITRES.indices) }
        for (t in listOf(1, 2, 3, 5, ONGLET_IA, ONGLET_ZONES)) assertEquals(ONGLET_AVANCE, principalDe(t))
        assertTrue(inutile400("cerveauPoids")); assertTrue(inutile400("tirTotPoids6")); assertFalse(inutile400("surMesure_fc24:tq_large")); assertFalse(inutile400("actionStick_0_1")); assertFalse(inutile400("evoActive_fc24"))
    }
}

class Version410Test {
    @Test
    fun plusVifEtPlusDouxGardentUneCourbeValable() {
        for (g in JEUX_REGLAGE) for (c in BoutonsRapides.toutes(g.id)) { val p = pointsPlaces(listOf(c.courbe), 0); assertEquals(p, BoutonsRapides.vivacite(p, 0))
            var avant = BoutonsRapides.vivacite(p, -4)
            for (n in -4..4) { val q = BoutonsRapides.vivacite(p, n); assertEquals("${c.cle} $n", q, CurvePoints.clean(q)); assertEquals(p.map { it.first }, q.map { it.first })
                for (i in q.indices) { assertTrue("${c.cle} $n", q[i].second >= avant[i].second); assertEquals("pas de zone vide ajoutée", p[i].second == 0, q[i].second == 0) }; avant = q }
            assertTrue(BoutonsRapides.vivacite(p, 4) != p && BoutonsRapides.vivacite(p, -4) != p) }
        assertEquals(listOf(0), BoutonsRapides.sticks("fc24")); assertEquals(listOf(0), BoutonsRapides.sticks("nba2k26")); assertEquals(listOf(0), BoutonsRapides.sticks("f1")); assertEquals(listOf(0, 1), BoutonsRapides.sticks("got"))
        assertTrue(cleReglageJeu(BoutonsRapides.cleNiveau("fc24", 0), "fc24")); assertFalse(cleReglageJeu("vif_got:1", "fc24"))
    }

    @Test
    fun laSanteDUnStickSeMesureAuLacher() {
        val m = MesureStick(); var t = 1000L
        for (d in 0..7) { val x = kotlin.math.cos(d * Math.PI / 4).toFloat(); val y = kotlin.math.sin(d * Math.PI / 4).toFloat()
            for (k in 0..10) { m.noter(x * k / 10f, y * k / 10f, t); t += 16 }; for (k in 10 downTo 0) { m.noter(x * k / 10f, y * k / 10f, t); t += 16 }; repeat(30) { m.noter(0.028f, 0f, t); t += 16 } }
        val r = resultatSante(m); assertEquals(3, r.repos); assertEquals(100, r.bord); assertEquals(8, r.retours); assertTrue(r.complet); assertEquals(5, r.zone); assertEquals("en bon état", r.verdict)
        assertEquals(r.texte(), lireSante(r.texte())!!.texte()); assertNull(lireSante("x")); assertFalse(resultatSante(MesureStick()).complet)
        assertNull("trop usé pour être masqué", ResultatSante(11, 100, 8, 8).zone); assertEquals(3, ResultatSante(0, 100, 8, 8).zone); assertTrue(ResultatSante(7, 100, 8, 8).verdict.contains("dériver"))
    }

    @Test
    fun unReglagePartageNeContientQueLesChoixDuJeu() {
        val courbe = pointsPlaces(listOf(Curve.LARGE), 0).joinToString(",") { "${it.first}:${it.second}" }
        val tout = mapOf<String, Any>("surMesure_fc24:tq_large" to courbe, "vif_fc24:0" to 2, "doubleLarge_fc24" to true, "doubleLarge_got" to false, "psnCompte" to "secret", "serie" to "123", "vif_fc24:7" to 1, "arretNet_fc24" to "oui")
        val t = ecrirePartage("fc24", 710, tout); assertFalse(t.contains("secret")); assertFalse(t.contains("123,")); val r = lirePartage(t)!!
        assertEquals(mapOf("surMesure_fc24:tq_large" to courbe, "vif_fc24:0" to 2, "doubleLarge_fc24" to true), r.choix.toMap()); assertEquals("fc24", r.jeu); assertEquals(0, r.ignores)
        for (faux in listOf("", "bonjour", "{}", t.replace("\"jeu\":\"fc24\"", "\"jeu\":\"autre\""), "x".repeat(30000))) assertNull(faux.take(40), lirePartage(faux))
        val pirate = lirePartage("""{"manetteConfig":1,"version":710,"jeu":"fc24","choix":{"base_0":"sx","vif_fc24:0":"i99","surMesure_fc24:tq_large":"s0:0,5:200","surMesure_fc24:autre":"s$courbe","doubleLarge_fc24":"bfalse"}}""")!!
        assertEquals(mapOf<String, Any>("doubleLarge_fc24" to false), pirate.choix.toMap()); assertEquals(4, pirate.ignores)
    }
}


class Version430Test {
    @Test
    fun laLectureDeLaPartie() {
        val b = byteArrayOf(0, 16, 0, 127, 0, 0, 127, 0, 0, 1, 10, 0, 2, 65, 66, 0, 44, 1, 0, 0, 0, 0, 0, 0); val p = lirePartie(b); assertEquals(listOf(16L, 326L), p.t.toList()); assertEquals(1f, p.g[0], 0.01f); assertEquals(0f, p.g[1], 0f)
    }

    @Test
    fun leReglagePersoDeLArretNet() {
        assertEquals(0.92f to 160L, DoubleLarge.lirePerso("92,160")); assertNull(DoubleLarge.lirePerso("50,10"))
        try { DoubleLarge.perso = mapOf("fc24" to (0.92f to 160L)); assertTrue(DoubleLarge.poser("fc24", 1000L, 1160L)); assertEquals(0.90f, DoubleLarge.seuil("got"), 0f) } finally { DoubleLarge.perso = emptyMap() }
    }
}





class Version480Test {
    /** Pousse de 0 à [cible] en [ms] ; rend les ordres reçus, la courbe étant posée 54 ms après l'ordre. */
    private fun pousser(cible: Float, ms: Int, tenue: Int = 600): List<Pair<Int, Long>> { DepartOr.oublier(); val r = ArrayList<Pair<Int, Long>>(); var pose = false; var poseA = 0L; var t = 1000L
        fun p(a: Float) { t += 8; if (poseA != 0L && t >= poseA) { pose = true; poseA = 0L }; val s = DepartOr.voir(a, t, pose); if (s == 1) { r.add(1 to t); poseA = t + 54 }; if (s == -1) { r.add(-1 to t); pose = false } }
        repeat(10) { p(0.02f) }; val d = t; for (i in 1..ms / 8) p(cible * i * 8 / ms); repeat(tenue / 8) { p(cible) }; repeat(10) { p(0.02f) }; DepartOr.oublier(); return r.map { it.first to it.second - d } }

    @Test
    fun seulUnDepartFrancMetLaCourbeDOr() {
        val vite = pousser(1f, 160); assertEquals("$vite", listOf(1, -1), vite.map { it.first }); assertTrue("pendant la poussée : $vite", vite[0].second in 40..100); assertTrue("gardée tant qu'on court", vite[1].second > 700)
        assertEquals("poussée douce", emptyList<Pair<Int, Long>>(), pousser(1f, 500)); assertEquals("marche", emptyList<Pair<Int, Long>>(), pousser(0.35f, 40))
        val faux = pousser(0.55f, 100); assertEquals("$faux", listOf(1, -1), faux.map { it.first }); assertTrue("rendue vite si ce n'était pas un départ : $faux", faux[1].second in 250..450)
    }

    @Test
    fun laCourbeDOrPartPlusVite() {
        val large = pointsPlaces(listOf(Curve.LARGE), 0)
        for (r in reglagesDepartOr()) { val p = pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste); assertEquals(p, CurvePoints.clean(p)); assertEquals(DepartOr.cle(r.jeu), "${r.jeu}:${r.id}")
            for (x in 20..100 step 5) assertTrue("${r.jeu} $x", interpoler(p, x) >= interpoler(large, x) - 1.5f); assertTrue("$p", interpoler(p, 80) >= 97f && interpoler(large, 80) <= 65f) }
        assertEquals(DepartOr.RAPIDE, DepartOr.mode("nba2k26")); assertEquals(DepartOr.ETEINT, DepartOr.mode("got")); assertTrue(cleReglageJeu("departOr_fc24", "fc24")); assertEquals(2, choixPartageable("departOr_fc24", 2, "fc24")); assertNull(choixPartageable("departOr_fc24", 9, "fc24"))
        try { DepartOr.lire { 0 }; assertEquals(DepartOr.ETEINT, DepartOr.mode("nba2k26")); DoubleLarge.lire { false }; DepartOr.lire { 1 }; assertEquals("sans courbe large, pas d'or", DepartOr.ETEINT, DepartOr.mode("fc24")) } finally { DoubleLarge.lire { true }; DepartOr.lire { 1 } }
    }
}

class Version490Test {
    /** Joueur simulé : [n] départs de durée moyenne [ms] (0 à 100 %), certains bien plus rapides. */
    private fun joueur(n: Int, ms: Int, graine: Long = 4): Partie { val h = java.util.Random(graine); val t = ArrayList<Long>(); val a = ArrayList<Float>(); var x = 0L; fun p(v: Float) { x += 8; t.add(x); a.add(v) }
        repeat(n) { val d = ms * (0.55 + 0.7 * h.nextFloat()); repeat(20) { p(0.02f) }; var k = 0; while (k * 8 < d) { p((k * 8 / d).toFloat().coerceAtMost(1f)); k++ }; repeat(40) { p(1f) } }; return Partie(t.toLongArray(), a.toFloatArray(), a.toFloatArray()) }

    @Test
    fun unRecordNEstAnnonceQueSIlEstVrai() {
        val or = pointsPlaces(listOf(Curve.DEPART_OR_NBA), 0); val large = pointsPlaces(listOf(Curve.LARGE), 0); val p = joueur(200, 200)
        val r = OrVivant.chercher(p, large); assertTrue("${r.departs} ${r.avant} ${r.apres}", r.record && r.departs in 180..200); assertEquals(r.points, CurvePoints.clean(r.points!!)); for (x in 0..100 step 5) assertTrue("$x", interpoler(r.points!!, x) >= interpoler(large, x) - 2f)
        val encore = OrVivant.chercher(joueur(200, 200, 9), r.points!!); assertFalse("même niveau, pas de record : ${encore.avant} ${encore.apres}", encore.record)
        val peu = OrVivant.chercher(joueur(30, 200), large); assertFalse(peu.record); assertEquals(30, peu.departs); assertEquals("trop lents pour être des départs", 0, OrVivant.departs(joueur(50, 900)).size); assertTrue(or.size == 11)
    }

    @Test
    fun lesPointsRecusSontVerifies() {
        val s = pointsPlaces(listOf(Curve.DEPART_OR_NBA), 0).joinToString(",") { "${it.first}:${it.second}" }; assertNotNull(OrVivant.valides(s)); for (f in listOf(null, "", "0:0,100:100", s.replace("0:0", "0:9"), s + ",5:5")) assertNull(OrVivant.valides(f))
        assertEquals(s, choixPartageable("orVivant_nba2k26", s, "nba2k26")); assertNull(choixPartageable("orVivant_got", s, "got")); assertNull(choixPartageable("orVivant_nba2k26", "x", "nba2k26"))
    }
}

class Version500Test {
    private var t = 10_000L
    private fun LecteurGestes.jouer(pts: List<Triple<Float, Float, Int>>, l2: Boolean = false, r2: Boolean = false, gain: Float = 1f): Geste { var g: Geste? = null; var x0 = 0f; var y0 = 0f
        for ((x, y, ms) in pts + Triple(0f, 0f, 60)) { val n = maxOf(1, ms / 8); for (i in 1..n) { t += 8; val u = minOf(1f, i / 4f); val a = x0 + (x - x0) * u; val b = y0 + (y - y0) * u; voir(t, a, b, kotlin.math.hypot(a, b) * gain, l2, r2)?.let { g = it } }; x0 = x; y0 = y }; return g!! }
    private fun cap(d: String): Pair<Float, Float> { val a = DIRS8.indexOf(d) * Math.PI / 4; return kotlin.math.cos(a).toFloat() to kotlin.math.sin(a).toFloat() }
    private fun geste(k: Technique500, miroir: Boolean = false, gain: Float = 1f): Geste { val l = LecteurGestes(); val g = k.gachettes; val s = if (miroir) -1f else 1f
        val pts = when { k.type.startsWith("R") || k.type.startsWith("Q") -> { val n = if (k.type.startsWith("R")) 28 else 9; (0..n).map { i -> val a = i * Math.PI / 18; Triple(s * kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat(), 8) }.let { p -> if (k.type.endsWith("M")) p + Triple(p.last().first, p.last().second, 500) else p } }
            k.type == "ML" -> { val (x, y) = cap("BG"); val l0 = l; fun pas(ms: Int, l2: Boolean, a: Float, b: Float): Geste? { var z: Geste? = null; repeat(ms / 8) { t += 8; l0.voir(t, a, b, kotlin.math.hypot(a, b), l2, false)?.let { z = it } }; return z }; pas(200, false, s * x, y); pas(200, true, s * x, y); return pas(40, true, 0f, 0f)!! }
            else -> { val (x, y) = cap(k.dirs.ifEmpty { "H" }.split(",")[0]); listOf(Triple(s * x, y, if (k.type == "M" || k.type == "F") 500 else 80)) } }
        return l.jouer(pts, "L" in g, "R" in g, gain) }

    @Test
    fun chaqueTechniqueDuLivreEstReconnueDansLesDeuxMains() {
        assertEquals(36, LIVRE_NBA.size); assertEquals(36, LIVRE_NBA.map { it.id }.toSet().size)
        for (k in LIVRE_NBA) for (m in listOf(false, true)) { val g = geste(k, m); val avant = if (k.type == "2") Geste(g.t - 300, "T", g.dir, "", 1f, 1f, 0, 0) else if (k.type == "F") Geste(g.t - 400, "T", "B", "", 1f, 1f, 0, 0) else null
            assertNull("${k.nom} miroir $m : ${g.cle}", Livre.erreur(k, g, true, avant)); if (k.type !in listOf("2", "F", "ML")) assertEquals(k.nom, 1, Livre.fait(k, mapOf(g.cle to 1))); assertTrue(Livre.gesteDit(k).isNotBlank()) }
        for (k in LIVRE_NBA.filter { it.type !in listOf("2", "F", "ML") }) for (z in LIVRE_NBA.filter { it.gachettes != k.gachettes }) assertEquals("${k.id} ${z.id}", 0, Livre.fait(z, mapOf(geste(k).cle to 1)))
    }

    @Test
    fun leLivreDitPourquoiCaRate() {
        fun k(id: String) = LIVRE_NBA.first { it.id == id }
        val l = LecteurGestes()
        assertTrue(Livre.erreur(k("hesi"), l.jouer(listOf(Triple(0.45f, 0f, 80))), true)!!.startsWith("Trop court")); assertTrue(Livre.erreur(k("hesiR"), geste(k("hesi")), true)!!.contains("R2")); assertTrue(Livre.erreur(k("hesi"), geste(k("hesiR")), true)!!.startsWith("Lâche R2"))
        assertTrue(Livre.erreur(k("stepback"), geste(k("tir")), true)!!.startsWith("Relâche plus vite")); assertTrue(Livre.erreur(k("tir"), geste(k("stepback")), true)!!.startsWith("Garde")); assertTrue(Livre.erreur(k("goto"), geste(k("tir")), true)!!.startsWith("Parti vers bas"))
        assertTrue(Livre.erreur(k("spin"), geste(k("demispin")), true)!!.startsWith("Tourne plus")); assertTrue(Livre.erreur(k("hesi"), geste(k("spin")), true)!!.startsWith("Va tout droit")); assertTrue(Livre.erreur(k("combo"), geste(k("sizeup")), true)!!.startsWith(Livre.ETAPE))
        // Les trois finitions demandées
        assertTrue("R2 tenue : hop step", Livre.erreur(k("euro"), geste(k("hop")), true)!!.startsWith("Lâche R2")); assertTrue(Livre.erreur(k("hop"), geste(k("euro")), true)!!.contains("R2")); assertTrue("dans le dos", Livre.erreur(k("euro"), geste(k("dos")), true)!!.startsWith("Garde")); assertTrue(Livre.erreur(k("euroLent"), geste(k("euro")), true)!!.contains("L2"))
        val arret = Geste(9000, "M", "BG", "", 1f, 1f, 400, 0, gauche = 0.1f); assertTrue(Livre.erreur(k("euro"), arret, true)!!.contains("avance"))
        val feinte = Geste(9000, "T", "B", "", 1f, 1f, 60, 0); fun tenu(t: Long) = Geste(t, "M", "HG", "", 1f, 1f, 400, 0)
        assertTrue(Livre.erreur(k("step"), feinte, true)!!.startsWith(Livre.ETAPE)); assertNull(Livre.erreur(k("step"), tenu(9400), true, feinte)); assertTrue(Livre.erreur(k("step"), tenu(10_500), true, feinte)!!.startsWith("Trop tard")); assertTrue(Livre.erreur(k("step"), tenu(9400), true)!!.startsWith("Commence"))
        val faible = geste(k("hesi"), gain = 0.3f); assertTrue(Livre.erreur(k("hesi"), faible, true)!!.contains("courbe")); assertNull("sortie jamais lue : on n'accuse pas la courbe", Livre.erreur(k("hesi"), faible, false))
        val c = mapOf("T|D|" to 5, "M|B|R" to 2); assertEquals(c, Livre.lire(Livre.ecrire(c))); assertTrue(Livre.lire("x;a=b;T|D|=0").isEmpty()); assertEquals("HD", miroirDir("HG")); assertEquals("Livre des techniques", TITRES[ONGLET_LIVRE])
    }
}

/** 5.1 : l'annonce avant l'attaque et la voix naturelle. */
class Version510Test {
    private fun k(id: String) = LIVRE_NBA.first { it.id == id }
    private fun geste(t: Long, type: String, dir: String, g: String, gauche: Float = 1f, l2: Boolean = false, sortie: Float = 1f) = Geste(t, type, dir, g, 1f, sortie, if (type == "M") 400 else 60, 0, l2, gauche)

    @Test
    fun annonceApresLaDefenseSeulement() {
        val a = Annonces(); var t = 100_000L; val dites = arrayListOf<Long>()
        fun jouer(ms: Long, l2: Boolean, gauche: Float, droit: Float = 0f) { repeat((ms / 10).toInt()) { t += 10; if (a.voir(t, l2, gauche, droit, 30)) { dites.add(t); a.annoncer(t, listOf(k("step"), k("hop"))) } } }
        jouer(20_000, false, 1f); assertEquals("sans défense, rien", 0, dites.size)
        jouer(3_000, true, 1f); assertEquals("pas en défendant", 0, dites.size); val fin = t
        jouer(4_000, false, 1f); assertEquals(1, dites.size); assertTrue(dites[0] - fin in 2_300L..2_700L)
        jouer(3_000, true, 1f); jouer(5_000, false, 1f); assertEquals("au moins 30 s entre deux", 1, dites.size)
        jouer(26_000, false, 1f, 0.9f); assertEquals("pas pendant un geste", 1, dites.size); jouer(3_000, false, 1f); assertEquals(2, dites.size)
        jouer(40_000, false, 1f); jouer(3_000, true, 0f); jouer(20_000, false, 0f); assertEquals("pause : rien", 2, dites.size)
    }

    @Test
    fun laMemeTechniqueJusquaLaReussite() {
        val a = Annonces(); val l = listOf(k("step"), k("hop"), k("euro")); val vu = arrayListOf<String>(); var t = 0L
        repeat(4) { t += 30_000; vu.add(a.annoncer(t, l)!!.id) }; assertEquals(listOf("step", "step", "step", "hop"), vu)
        assertEquals(Annonces.REUSSI, a.geste(geste(t + 5000, "M", "BD", "R"), null, true)); assertNull("déjà jugée", a.geste(geste(t + 6000, "M", "BD", "R"), null, true)); assertEquals(1, a.reussies)
        assertEquals("euro", a.annoncer(t + 30_000, l)!!.id); t += 30_000
        assertNull("geste d'avant l'annonce", a.geste(geste(t - 10, "M", "BG", ""), null, true)); assertEquals(Annonces.R2_TENUE, a.geste(geste(t + 100, "M", "BG", "R"), null, true)); assertNull("une seule remarque", a.geste(geste(t + 900, "M", "BG", "R"), null, true)); assertEquals(Annonces.REUSSI, a.geste(geste(t + 1900, "M", "BD", ""), null, true))
        assertEquals("step", a.annoncer(t + 30_000, l)!!.id); a.voir(t + 30_000 + Annonces.FENETRE + 100, false, 1f, 0f, 30); assertNull(a.attendue); assertNull(Annonces().annoncer(1, emptyList()))
    }

    @Test
    fun lesAutresGestesDeLaPartieNeSontPasJuges() {
        assertNull("dribble dans le dos pendant l'euro step", Annonces.verdict(k("euro"), geste(9, "T", "BG", ""), true, null)); assertNull(Annonces.verdict(k("euro"), geste(9, "M", "H", "R"), true, null)); assertNull("tir à l'arrêt", Annonces.verdict(k("hop"), geste(9, "M", "BD", "", gauche = 0.1f), true, null))
        assertEquals(Annonces.IL_FAUT_R2, Annonces.verdict(k("hop"), geste(9, "M", "BD", ""), true, null)); assertNull(Annonces.verdict(k("hop"), geste(9, "T", "BD", ""), true, null)); assertEquals(Annonces.MANQUE_L2, Annonces.verdict(k("euroLent"), geste(9, "M", "BG", ""), true, null)); assertEquals(Annonces.AVANCE, Annonces.verdict(k("euro"), geste(9, "M", "BG", "", gauche = 0.1f), true, null)); assertEquals(Annonces.ETOUFFE, Annonces.verdict(k("euro"), geste(9, "M", "BG", "", sortie = 0.2f), true, null))
        val feinte = geste(1000, "T", "B", ""); assertNull(Annonces.verdict(k("step"), feinte, true, null)); assertEquals(Annonces.REUSSI, Annonces.verdict(k("step"), geste(1500, "M", "HG", ""), true, feinte)); assertEquals(Annonces.TROP_TARD, Annonces.verdict(k("step"), geste(2200, "M", "HG", ""), true, feinte)); assertNull(Annonces.verdict(k("step"), geste(5000, "M", "HG", ""), true, feinte))
    }

    @Test
    fun chaquePhraseAUnEnregistrement() {
        assertEquals(LIVRE_NBA.map { it.id }.toSet(), Annonces.PHRASES.keys)
        val d = listOf(java.io.File("src/main/assets/voix"), java.io.File("app/src/main/assets/voix")).first { it.exists() }
        for (p in VoixNaturelle.PHRASES) { val f = java.io.File(d, VoixNaturelle.cle(p) + ".ogg"); assertTrue("$p : ${f.name}", f.length() > 2000) }
        assertEquals(VoixNaturelle.PHRASES.size, VoixNaturelle.PHRASES.map { VoixNaturelle.cle(it) }.toSet().size); assertEquals("euro_step_lache_r2", VoixNaturelle.cle("Euro step. Lâche R2 !"))
    }
}

/** 5.2 : le livre des 10 jeux. */
class Version520Test {
    private var t = 50_000L
    /** Joue un motif comme un pouce, joueur tourné vers [face] degrés ; [connu] : le stick gauche est poussé dans cette direction. */
    private fun jouer(m: String, face: Double, connu: Boolean, l2: Boolean = false): List<Morceau> {
        val l = LecteurMorceaux(); val s = ArrayList<Morceau>(); val r = Math.toRadians(face); val gx = if (connu) Math.cos(r).toFloat() else 0f; val gy = if (connu) Math.sin(r).toFloat() else 0f
        fun pas(a: Double, deg: Double) { t += 8; val z = Math.toRadians(deg); s.addAll(l.voir(t, (a * Math.cos(z)).toFloat(), (a * Math.sin(z)).toFloat(), gx, gy, l2)) }
        var avant = 0.0
        for (x in Motif.morceaux(m)) { val d = x.removeSuffix("+"); val base = if (m.startsWith("!")) 0.0 else face - 90.0
            val tour = when (d) { "q" -> 90; "d" -> 180; "t" -> 330; "r" -> 120; else -> 0 }
            val deg = if (d == "O") avant + 180 else base + when (d) { "S", "D" -> 0; "X", "H" -> 90; "B" -> 270; "G" -> 180; else -> DIRS8.indexOf(d).coerceAtLeast(0) * 45 }
            avant = deg; for (i in 1..4) pas(i / 4.0, deg); for (i in 1..(if (x.endsWith("+")) 45 else 4)) pas(1.0, deg); for (i in 1..tour / 10) pas(1.0, deg + i * 10); for (i in 3 downTo 0) pas(i / 4.0, deg + tour); repeat(6) { pas(0.0, 0.0) } }
        return s
    }
    private fun f(jeu: String, id: String) = LivreJeux.du(jeu).first { it.id.endsWith(id) }

    @Test
    fun toutesLesTechniquesDesJeuxSontDansLeLivre() {
        assertEquals(JEUX_REGLAGE.map { it.id }.toSet(), LivreJeux.FICHES.map { it.jeu }.toSet()); assertEquals(LivreJeux.FICHES.size, LivreJeux.FICHES.map { it.jeu + it.id }.toSet().size)
        assertEquals(GestesFc24.GESTES.map { it.first }.toSet(), LivreJeux.GESTES.keys.map { "geste_$it" }.toSet()); for (x in TECHNIQUES_JEUX) assertTrue(x.nom, LivreJeux.du(x.jeu).any { it.id == "${x.element}_${x.id}" })
        for (x in LivreJeux.FICHES) { assertTrue(x.id, x.nom.isNotBlank() && !x.nom.contains("(") || x.comment.isNotEmpty() || x.nom.isNotBlank()); if (x.element >= 2 && x.vue) assertTrue(x.motif, x.motif.substringAfter("g:") in listOf("tenir", "appui", "ecraser", "fort", "doser", "degressif")) }
        println("LIVRE " + JEUX_REGLAGE.joinToString { g -> "${g.id} ${LivreJeux.du(g.id).size} dont ${LivreJeux.du(g.id).count { it.vue }} vues" })
    }

    @Test
    fun chaqueGesteDuStickEstReconnuDansTousLesSens() {
        for (x in LivreJeux.FICHES.filter { it.vue && it.element == 1 }) for (face in listOf(0.0, 45.0, 90.0, 200.0, 315.0)) for (connu in listOf(true, false)) {
            val l = jouer(x.motif, face, connu, x.l2); assertEquals("${x.jeu} ${x.id} ${x.motif} $face $connu ${l.map { "${it.angle.toInt()}/${it.rot.toInt()}/${it.tenu}" }}", "", Motif.juger(x, l)) }
    }

    @Test
    fun leLivreDitCeQuIlAVu() {
        assertTrue("à l'envers", Motif.juger(f("fc24", "geste_talonnade"), jouer("B H", 0.0, true)) != ""); assertTrue(Motif.juger(f("fc24", "geste_talonnade"), jouer("H", 0.0, true)).startsWith(Livre.ETAPE)); assertTrue(Motif.juger(f("fc24", "geste_stopgo"), jouer("B H", 0.0, true)).contains("L2"))
        assertTrue(Motif.juger(f("fc24", "geste_elastico"), jouer("q", 0.0, true)).contains("arc")); assertTrue(Motif.juger(f("fc24", "geste_pichenette"), jouer("H", 0.0, true)).contains("petit coup")); assertTrue(Motif.juger(f("kcd2", "tq_hautegauche"), jouer("!BD", 0.0, false)).contains("bas-droite")); assertTrue(Motif.juger(f("fc24", "geste_rateau"), jouer("q", 0.0, true)).contains("centre"))
        // Aller-retour le long du bord, sans repasser par le centre : deux demi-tours
        val l = LecteurMorceaux(); val s = ArrayList<Morceau>(); for (d in (0..180 step 10) + (170 downTo 0 step 10)) { t += 8; val z = Math.toRadians(d.toDouble()); s.addAll(l.voir(t, Math.cos(z).toFloat(), Math.sin(z).toFloat(), 0f, 0f, false)) }; t += 8; s.addAll(l.voir(t, 0f, 0f, 0f, 0f, false)); assertEquals("", Motif.juger(f("fc24", "geste_hocuspocus"), s))
    }

    @Test
    fun lesAppuisDeGachetteSontJuges() {
        fun appui(vararg p: Pair<Float, Int>): Appui { val l = LecteurAppui(); var a: Appui? = null; var v0 = 0f; for ((v, ms) in p.toList() + (0f to 8)) { val n = maxOf(1, ms / 8); for (i in 1..n) { t += 8; l.voir(t, v0 + (v - v0) * i / n)?.let { a = it } }; v0 = v }; return a!! }
        val bref = appui(1f to 40, 1f to 80, 0f to 40); val tenu = appui(1f to 100, 1f to 800, 0f to 60); val dose = appui(0.5f to 150, 0.55f to 700, 0f to 100); val degressif = appui(1f to 100, 1f to 300, 0f to 700); val lent = appui(1f to 600, 0f to 60)
        assertEquals("", Motif.gachette("appui", bref)); assertEquals("", Motif.gachette("ecraser", bref)); assertEquals("", Motif.gachette("tenir", tenu)); assertEquals("", Motif.gachette("doser", dose)); assertEquals("", Motif.gachette("degressif", degressif)); assertEquals("", Motif.gachette("fort", tenu))
        assertTrue(Motif.gachette("tenir", bref).contains("longtemps")); assertTrue(Motif.gachette("ecraser", lent).contains("plus vite")); assertTrue(Motif.gachette("ecraser", dose).contains("bout")); assertTrue(Motif.gachette("doser", bref).contains("milieu")); assertTrue(Motif.gachette("degressif", tenu).contains("doucement")); assertTrue(Motif.gachette("appui", tenu).contains("vite"))
    }
}

/** 5.3 : le test à l'aveugle ; 15.0 : le rêve est retiré. */
class Aveugle530Test {
    private val base = pointsPlaces(listOf(Curve.LARGE), 0)
    @Test
    fun leReveNeLaisseRien() { for (k in listOf("reve", "reves", "reveCibles", "reveAvant_x", "reveJete_x")) assertTrue(k, cleDuReve(k)); for (k in listOf("reveil", "surMesure_x", "aveugle", "rejeuPack")) assertFalse(k, cleDuReve(k)); assertEquals(base, PointsTexte.lire(PointsTexte.pts(base))); assertNull(PointsTexte.lire("1:2,x")) }

    @Test
    fun leTestALAveugleNeTrancheQueSiCEstNet() {
        fun t(o: String, vararg n: Int) = TestAveugle("nba2k26", "nba2k26:tq_large", "Stick", "a", "b", "", PointsTexte.pts(base), o, n.toList())
        for (g in 0L..30L) { val o = TestAveugle.ordre(4, java.util.Random(g)); assertEquals(8, o.length); for (i in 0..3) assertEquals(setOf('A', 'B'), o.substring(2 * i, 2 * i + 2).toSet()) }
        assertEquals('B', t("ABBAAB", 2, 4, 5, 3, 3, 4).gagnante()); assertEquals('A', t("ABBAAB", 5, 3, 2, 3, 4, 1).gagnante()); assertEquals("2 paires sur 3", ' ', t("ABBAAB", 2, 4, 5, 3, 4, 3).gagnante()); assertEquals("égalités", ' ', t("ABBAAB", 3, 3, 4, 4, 2, 2).gagnante())
        assertEquals(4, t("ABABAB", 1, 2, 1, 2, 1, 2).hasard()); assertEquals(16, t("ABABABABAB", 1, 2, 1, 2, 1, 2, 1, 2, 1, 2).hasard()); assertEquals(3.0, t("ABBA", 2, 5, 1, 4).moyenne('A'), 1e-9)
        val x = t("ABBAAB", 2, 4); assertFalse(x.fini); assertEquals(x.texte(), TestAveugle.lire(x.texte())!!.texte()); assertEquals(3, x.plus(5).notes.size); assertTrue(TestAveugle.lire(t("AB").texte())!!.notes.isEmpty()); assertNull(TestAveugle.lire(null))
    }
}

/** 5.4 : le chasseur de trophées. */
class Trophees540Test {
    private fun tr(id: Int, g: String = "bronze", en: String = "x$id", d: String = "Win a match.", cache: Boolean = false, acquis: Boolean = false, taux: Float = 20f, base: Boolean = true) = Trophee(id, g, en, d, en, d, cache, acquis, taux, base)

    @Test
    fun laReponseDeSonyEstLue() {
        val (l, suite) = Trophees.titres("""{"trophyTitles":[{"npServiceName":"trophy","npCommunicationId":"NPWR1_00","trophyTitleName":"Ghost of Tsushima","progress":40},{"npServiceName":"trophy2","npCommunicationId":"NPWR2_00","trophyTitleName":"Ghost of Tsushima DIRECTOR'S CUT","progress":40},{"npServiceName":"trophy2","npCommunicationId":"../x","trophyTitleName":"piège"}],"nextOffset":100}""")!!
        assertEquals(2, l.size); assertEquals(100, suite); assertEquals("PS5 à égalité", "NPWR2_00", Trophees.choisir("got", l)!!.id); assertNull(Trophees.choisir("w3", l)); assertNull(Trophees.titres("erreur")); assertTrue(Trophees.urlListe(l[0]).endsWith("NPWR1_00/trophyGroups/all/trophies?npServiceName=trophy"))
        val fr = """{"trophies":[{"trophyId":1,"trophyHidden":false,"trophyType":"bronze","trophyName":"Éclair","trophyDetail":"Contre-attaquez","trophyGroupId":"default","trophyProgressTargetValue":"20"},{"trophyId":0,"trophyHidden":false,"trophyType":"platinum","trophyName":"Légende","trophyDetail":"Tout"},{"trophyId":2,"trophyHidden":true,"trophyType":"silver","trophyName":"S","trophyDetail":"D","trophyGroupId":"001"}]}"""
        val en = """{"trophies":[{"trophyId":1,"trophyName":"Flash of Steel","trophyDetail":"Kill 20"},{"trophyId":0,"trophyName":"Living Legend","trophyDetail":"All"}]}"""
        val g = """{"trophies":[{"trophyId":0,"earned":false,"trophyEarnedRate":"8.1"},{"trophyId":1,"earned":true,"progress":"7","trophyEarnedRate":"30.5"},{"trophyId":2,"earned":false,"trophyEarnedRate":"0.4"}]}"""
        val t = Trophees.reunir(fr, en, g)!!; assertEquals(listOf(0, 1, 2), t.map { it.id }); val e = t[1]; assertEquals("Éclair", e.nom); assertEquals("Flash of Steel", e.nomEn); assertTrue(e.acquis); assertEquals(30.5f, e.taux, 0.01f); assertEquals(7, e.fait); assertEquals(20, e.but); assertFalse(t[2].base)
        assertEquals('T', Trophees.raison("got", e)); assertEquals('P', Trophees.raison("got", t[0])); assertEquals('H', Trophees.raison("got", t[2])); val r = Trophee.lire(org.json.JSONObject(e.json().toString())); assertEquals(e.nom, r.nom); assertEquals(e.taux, r.taux, 0.01f); assertTrue(r.acquis)
        assertNull(Trophees.reunir("{}", en, g)); assertNull(Trophees.reunir(fr, en, "refus")); assertEquals("sans l'anglais", 3, Trophees.reunir(fr, "", g)!!.size)
    }

    @Test
    fun leCollageDitCeQuiNeVaPas() {
        val j = "a1B2".repeat(16); assertEquals(j, PsnPresence.npsso("{\"npsso\":\"$j\"}")); assertEquals(j, PsnPresence.npsso(" $j\n"))
        for ((s, m) in listOf("" to "Rien", "{\"error\":\"invalid_grant\"}" to "pas connecté", "https://ca.account.sony.com/api/v1/ssocookie" to "adresse", "{\"npsso\":\"a1B2" to "manque", "bonjour toi" to "11 caractères")) { assertNull(s, PsnPresence.npsso(s)); assertTrue(s, m in PsnPresence.pourquoiPas(s)) }
    }

    @Test
    fun lePlanVaDuPlusFacileAuPlatine() {
        val l = listOf(tr(0, "platinum", taux = 1f), tr(1, taux = 60f), tr(2, taux = 0.5f), tr(3, taux = 90f, d = "Win a game in Play Now Online."), tr(4, taux = 95f, base = false), tr(5, taux = 99f, acquis = true), tr(6, taux = 30f, d = "Collect all 50 feathers"))
        assertEquals(listOf(1, 6, 2, 4, 3, 0), Trophees.plan("nba2k26", l, false).map { it.id }); assertEquals(listOf(2, 6, 1, 4, 3, 0), Trophees.plan("nba2k26", l, true).map { it.id })
        assertEquals('L', Trophees.raison("nba2k26", l[3])); assertEquals('D', Trophees.raison("nba2k26", l[6])); assertEquals('S', Trophees.raison("nba2k26", l[1])); assertTrue(Trophees.rarete(0.5f).startsWith("Ultra rare")); assertTrue(Trophees.rarete(12f).startsWith("Très rare")); assertEquals("", Trophees.rarete(-1f))
        assertEquals('R', Trophees.raison("kcd2", tr(9, en = "DÉJÀ VU"))); assertEquals('L', Trophees.raison("fc24", tr(9, en = "We're Going Up")))
    }

    @Test
    fun lesGuidesCouvrentTousLesJeux() {
        assertEquals(JEUX_REGLAGE.map { it.id }.toSet(), GUIDES_TROPHEES.keys); assertEquals("Mes trophées", TITRES[ONGLET_TROPHEES])
        for ((j, g) in GUIDES_TROPHEES) { assertTrue(j, g.conseils.isNotEmpty()); for ((n, c) in g.conseils) { assertTrue(n, c.note.isNotBlank()); c.fiche?.let { f -> assertTrue("$j $n $f", LivreJeux.du(j).any { it.id == f }) } }
            val l = Trophees.depuisGuide(j, setOf(g.conseils.keys.first())); assertEquals(1, l.count { it.acquis }); assertEquals(l.size - 1, Trophees.plan(j, l, false).size) }
    }

    @Test
    fun lesEtapesDeTheWitcher3() {
        val w = ETAPES.getValue("w3"); assertEquals("53 du jeu de base", 53, w.values.count { !it.ext }); assertEquals("13 + 13 des extensions", 26, w.values.count { it.ext })
        for ((j, m) in ETAPES) { for ((n, c) in m) { assertTrue(n, c.etapes.isNotEmpty() && c.etapes.all { it.removePrefix("§").trim().length > 10 }); c.fiche?.let { f -> assertTrue("$n $f", LivreJeux.du(j).any { it.id == f }) } }
            assertEquals("deux fois le même", m.size, m.keys.map { CorrespondanceJeu.normaliser(it) }.toSet().size) }
        for (n in GUIDES_TROPHEES.getValue("w3").conseils.keys) assertNotNull(n, Trophees.chemin("w3", tr(1, en = n)))
        val l = Trophees.depuisGuide("w3", setOf("Walked the Path")); assertEquals(79, l.size); assertEquals(79, l.map { it.id }.toSet().size); assertEquals(26, l.count { !it.base }); assertEquals('H', Trophees.raison("w3", tr(1, en = "Something More"))); assertEquals('R', Trophees.raison("w3", tr(1, en = "FULL CREW"))); assertNull(Trophees.chemin("f1", tr(1, en = "Net Racer")))
    }
}

/** 5.6 : le livre se coche tout seul. */
class Coches560Test {
    private fun f(j: String, id: String) = LivreJeux.du(j).first { it.id.endsWith(id) }
    private fun m(t: Long, angle: Double, rot: Double = 0.0, face: Double? = 0.0, l2: Boolean = false) = Morceau(t, t + 80, angle, rot, 1f, 40, face, l2)

    @Test
    fun seulsLesGestesSursSeCochent() {
        for (id in listOf("geste_talonnade", "geste_roulette", "geste_stopgo", "geste_elastico")) assertTrue(id, CocheAuto.possible(f("fc24", id)))
        for (id in listOf("geste_feintecorps", "geste_rateau", "geste_petitpont", "geste_elasticoinv", "geste_pichenette", "geste_tourdumonde", "tir_normal")) assertFalse(id, CocheAuto.possible(f("fc24", id)))
        assertTrue(CocheAuto.possible(f("kcd2", "tq_hautegauche"))); assertTrue(CocheAuto.possible(f("f1", "tq_frein_degressif"))); assertFalse(CocheAuto.possible(f("w3", "0_tq_esquive")))
    }

    @Test
    fun leGesteLePlusLongGagne() {
        val l = LivreJeux.du("fc24").filter { CocheAuto.possible(it) }
        val talon = listOf(m(1000, 0.0), m(1300, 180.0)); assertTrue(CocheAuto.gestes(l, talon).any { it.id == "geste_talonnade" }); assertTrue("à l'arrêt, sens inconnu", CocheAuto.gestes(l, talon.map { m(it.t0, it.angle, face = null) }).isEmpty())
        val double = talon + listOf(m(1600, 0.0), m(1900, 180.0)); assertEquals(listOf("geste_doubletalonnade"), CocheAuto.gestes(l, double).map { it.id })
        val stop = listOf(m(1000, 180.0, l2 = true), m(1300, 0.0, l2 = true)); assertEquals(listOf("geste_stopgo"), CocheAuto.gestes(l, stop).map { it.id }); assertTrue(CocheAuto.gestes(l, emptyList()).isEmpty())
        val k = LivreJeux.du("kcd2").filter { CocheAuto.possible(it) }; assertEquals(listOf("1_tq_hautegauche"), CocheAuto.gestes(k, listOf(m(1000, 135.0))).map { it.id })
    }

    @Test
    fun lesAppuisEtLesTropheesCochent() {
        val l = LivreJeux.du("f1").filter { CocheAuto.possible(it) }; val degressif = Appui(1f, 1200, 100, 500, 450)
        assertTrue(CocheAuto.appuis(l, 0, degressif).any { it.id == "2_tq_frein_degressif" }); assertTrue(CocheAuto.appuis(l, 0, degressif).none { it.element == 3 }); assertTrue(CocheAuto.appuis(l, 0, Appui(0.2f, 90, -1, -1, 0)).isEmpty())
        val t = listOf(Trophee(1, "bronze", "A", "", "A", "", false, false, 10f, true, 3, 20), Trophee(2, "bronze", "B", "", "B", "", false, true, 10f, true))
        val (n, neufs) = Trophees.majGagnes(t, """{"trophies":[{"trophyId":1,"earned":true,"progress":"20","trophyEarnedRate":"9.5"},{"trophyId":2,"earned":true}]}"""); assertEquals(listOf(1), neufs.map { it.id }); assertEquals(20, n[0].fait); assertEquals(9.5f, n[0].taux, 0.01f); assertEquals("A", n[0].nom)
        assertTrue(Trophees.majGagnes(t, "erreur").second.isEmpty())
    }
}

/** 5.7 : où j'en suis dans le jeu. */
class Position570Test {
    private fun l(jeu: String, vararg acquis: String): List<Trophee> { val n = (JALONS.getValue(jeu).map { it.trophee } + Trophees.depuisGuide(jeu, emptySet()).map { it.nomEn }).distinctBy { CorrespondanceJeu.normaliser(it) }
        return n.mapIndexed { i, s -> Trophee(i, "bronze", s, "", s, "", false, s in acquis, 50f, true) } }

    @Test
    fun laPositionVientDuDernierTrophee() {
        assertEquals(-1, Trophees.position("w3", l("w3"), -1)!!.pos); val p = Trophees.position("w3", l("w3", "Lilac and Gooseberries", "A Friend in Need"), -1)!!; assertEquals(2, p.pos)
        assertTrue(p.avant.any { it.first.nomEn == "Full Crew" }); assertTrue(p.tard.isEmpty()); val apres = Trophees.position("w3", l("w3", "Something More", "Kingmaker"), -1)!!; assertTrue(apres.tard.any { it.nomEn == "Full Crew" }); assertTrue(apres.tard.none { it.nomEn == "Kingmaker" })
        assertEquals("le joueur corrige", 1, Trophees.position("w3", l("w3", "Something More"), 2)!!.pos); assertEquals("nouvelle partie", -1, Trophees.position("w3", l("w3", "The King is Dead"), 0)!!.pos); assertNull(Trophees.position("f1", emptyList(), -1))
    }

    @Test
    fun onViseLeRatableQuiPresse() {
        val a = l("w3", "Necromancer"); assertEquals("Friends With Benefits", Trophees.aViser("w3", a, Trophees.position("w3", a, -1))!!.nomEn)
        val b = l("w3", "Lilac and Gooseberries"); val v = Trophees.aViser("w3", b, Trophees.position("w3", b, -1))!!; assertTrue(v.nomEn, Trophees.raison("w3", v) !in "RPLH"); assertNotNull(Trophees.chemin("w3", v))
        val c = l("kcd2", "A Bird in the Hand"); assertEquals("Silence is Golden", Trophees.aViser("kcd2", c, Trophees.position("kcd2", c, -1))!!.nomEn); val f = Trophees.depuisGuide("f1", emptySet()); assertNull("que de l'en ligne", Trophees.aViser("f1", f, null))
    }

    @Test
    fun lesJalonsParlentDeVraisTrophees() {
        for ((j, js) in JALONS) { assertTrue(j, js.size >= 6); assertEquals(js.size, js.map { it.trophee }.toSet().size); for (x in js) for (n in x.avant) assertNotNull("$j $n", GUIDES_TROPHEES.getValue(j).conseils[n]) }
    }
}

/** 5.8 : Ghost of Tsushima en entier. */
class Tsushima580Test {
    @Test
    fun les77TropheesOntLeursEtapes() {
        val g = ETAPES.getValue("got"); assertEquals(52, g.values.count { !it.ext }); assertEquals(25, g.values.count { it.ext }); assertEquals(77, Trophees.depuisGuide("got", emptySet()).size)
        for (n in GUIDES_TROPHEES.getValue("got").conseils.keys + JALONS.getValue("got").map { it.trophee }) assertTrue(n, n in g.keys)
        for ((n, c) in ETAPES.values.flatMap { it.entries }.map { it.key to it.value }) for (e in c.etapes) { assertFalse(n, "@" in texteEtape(e) || "§" in texteEtape(e)); if (e.startsWith("@")) assertTrue(n, ETAPES.values.any { m -> e.substring(1).substringBefore("@") in m.keys }) }
    }

    @Test
    fun uneEtapeSeCocheAvecSonTrophee() {
        val e = ETAPES.getValue("got").getValue("Haunting Precision").etapes; assertEquals(setOf(0), etapesProuvees(e, setOf("Leader of the People"))); assertTrue(etapesProuvees(e, emptySet()).isEmpty()); assertTrue(texteEtape(e[0]).startsWith("Obtiens")); assertEquals("abc", texteEtape("§ abc"))
        assertEquals(0, principalDe(ONGLET_TROPHEES)); assertEquals(0, principalDe(ONGLET_LIVRE))
    }
}

/** 5.8.1 : l'écran des trophées ne fige plus. */
class Vitesse581Test {
    @Test
    fun lEcranDesTropheesEstRapide() {
        val l = listOf("got", "w3").associateWith { Trophees.depuisGuide(it, emptySet()) }; val t = System.nanoTime()
        repeat(20) { for ((j, x) in l) { val p = Trophees.position(j, x, -1); Trophees.aViser(j, x, p); val r = Trophees.plan(j, x, false); for (y in r) { Trophees.raison(j, y); Trophees.chemin(j, y); Trophees.conseil(j, y) } } }
        val ms = (System.nanoTime() - t) / 1_000_000; assertTrue("$ms ms pour 40 écrans", ms < 1500)
    }
}

/** 5.9 : session du soir, route des platines, étapes devinées. */
class Session590Test {
    private fun tr(id: Int, d: String, en: String = "x$id", acquis: Boolean = false, fait: Int = 0, but: Int = 0, base: Boolean = true, taux: Float = 50f, grade: String = "bronze", cache: Boolean = false) = Trophee(id, grade, en, d, en, d, cache, acquis, taux, base, fait, but)
    private fun jeu(j: String, vararg a: String) = JALONS.getValue(j).mapIndexed { i, x -> tr(i, "Finish it", x.trophee, x.trophee in a, cache = true) }

    @Test
    fun lesEtapesSeDevinent() {
        for ((d, g) in listOf("Kill 50 enemies with headshots" to "tuer", "Collect all 15 Nix Treasures" to "ramasser", "Fully upgrade a weapon" to "fabriquer", "Reach level 35" to "parcours", "Win your first race" to "course", "Make 10 three-point shots in any one game" to "match", "Complete all side quests" to "quetes", "Place a decal on your suit" to "tenue", "Do it" to "autre")) assertEquals(d, g, Devine.genre(tr(1, d)))
        assertEquals(50, Devine.combien(tr(1, "Kill 50 enemies"))); assertTrue(Devine.etapes(tr(1, "Kill 50 enemies", fait = 20, but = 50)).last().contains("il en reste 30")); assertEquals(Devine.etapes(tr(1, "Kill 50 enemies")).size, Devine.etapes(tr(1, "Kill 50 enemies", fait = 20, but = 50)).size)
        val (e, devine) = Trophees.etapesPour("swo", tr(1, "Collect all 15 Nix Treasures")); assertTrue(devine); assertEquals(3, e.size); assertFalse(Trophees.etapesPour("w3", tr(1, "", "Full Crew")).second); assertTrue(Trophees.etapesPour("kcd2", tr(1, "", "Lent")).first[0].contains("viande"))
    }

    @Test
    fun lesConseilsSuiventLaPosition() {
        val l = jeu("kcd2", "A Bird in the Hand") + tr(50, "x", "Silence is Golden") + tr(51, "x", "True Cardinal") + tr(52, "Collect 100 herbs", taux = 10f); val p = Trophees.position("kcd2", l, -1)
        assertTrue(Devine.selonPosition("kcd2", l.first { it.id == 50 }, p)!!.contains("maintenant")); assertTrue(Devine.selonPosition("kcd2", l.first { it.id == 51 }, p)!!.startsWith("À faire avant")); assertTrue(Devine.selonPosition("kcd2", l.first { it.id == 52 }, p)!!.contains("après l'histoire")); assertTrue(Devine.selonPosition("kcd2", l[2], p)!!.contains("prochain")); assertNull(Devine.selonPosition("f1", l[0], null))
    }

    @Test
    fun laSessionTientDansLeTemps() {
        val l = jeu("swo", "Tip the scales") + tr(50, "Collect 20 things", fait = 15, but = 20, taux = 5f) + tr(51, "Buy a hat", taux = 80f); val p = Trophees.position("swo", l, -1)
        val s = Soiree.preparer("swo", 60, l, p, "3_tq_tirer" to 2); assertEquals("TPH", s.map { it.genre }.joinToString("")); assertEquals(60, s.sumOf { it.minutes }); assertEquals("le plus avancé d'abord", "50", s[1].cle); assertEquals("2", s[2].cle)
        assertEquals("TP", Soiree.preparer("swo", 30, l, p, "a" to 0).map { it.genre }.joinToString("")); val long = Soiree.preparer("swo", 120, l, p, "a" to 0); assertEquals("TPPH", long.map { it.genre }.joinToString("")); assertEquals(120, long.sumOf { it.minutes })
        val k = jeu("kcd2", "A Bird in the Hand") + tr(50, "x", "Silence is Golden"); val q = Soiree.preparer("kcd2", 60, k, Trophees.position("kcd2", k, -1), null); assertEquals("un ratable presse : pas d'histoire", "P", q.map { it.genre }.joinToString("")); assertEquals("50", q[0].cle); assertTrue(Soiree.preparer("f1", 60, emptyList(), null, null).isEmpty())
        val x = Session("swo", 60, 5L, s, setOf(1, 2)); val y = Session.lire(x.json())!!; assertEquals(x.json(), y.json()); assertNull(Session.lire(null)); assertNull(Session.lire("?"))
    }

    @Test
    fun laRouteVaDuPlusProcheAuPlusLoin() {
        fun l(a: Int, n: Int) = (0 until n).map { tr(it, "x", acquis = it < a) }
        val r = Soiree.route(mapOf("kcd2" to l(0, 49), "got" to l(19, 52), "nba2k26" to l(45, 49), "swo" to l(0, 50), "horizon" to l(59, 59))); assertEquals(listOf("got", "swo", "kcd2", "nba2k26", "horizon"), r.map { it.jeu }); assertEquals(31, r[0].heures); assertEquals("La session du soir", TITRES[ONGLET_SESSION])
    }
}

/** 5.10 : la photo du jeu. */
class Photo5100Test {
    private fun l(vararg s: String) = s.map { LigneLue(it) }

    @Test
    fun laPageDesQuetesDonneLeChapitre() {
        val r = PhotoJeu.lire(l("QUÊTES", "TOUT", "SCÉNARIO", "LE PRIX DU PASSÉ", "LES CONSEILS DU LOUP", "FACTIONS ET RÉGIONS", "Le Phare", "LES REGRETS DU LOUP IMPLACABLE", "Après la destruction de Weisshaupt,", "La chute de Weisshaupt a été un coup"))
        assertEquals("dav", r.jeu); assertEquals(11, r.quete!!.chapitre); assertEquals("Les conseils du Loup", r.quete!!.fr); assertEquals("Clear Minds and Open Hearts", r.annexes.single().trophee); assertTrue(r.acte!!.contains("acte 2"))
        assertEquals("lettres mal lues", 11, PhotoJeu.lire(l("LES CONSEILS OU L0UP")).quete!!.chapitre); assertEquals("nom sur deux lignes", 4, PhotoJeu.lire(l("Enquête sur une relique", "de contrebande")).quete!!.chapitre); assertEquals(12, PhotoJeu.lire(l("Isle of the Gods")).quete!!.chapitre)
        val s = PhotoJeu.lire(l("LE PRIX DU PASSÉ", "bla")); assertNull(s.quete); assertEquals("dav", s.jeu); assertNull(PhotoJeu.lire(l("LES REGRETS DU LOUP IMPLACABLE")).quete); assertNull(PhotoJeu.lire(l("Mongol camp", "")).jeu); assertNull("une phrase ne compte pas", PhotoJeu.lire(l("ils parlent encore du siège de Weisshaupt depuis des semaines entières")).quete)
    }

    @Test
    fun lEcranDeSauvegardeDonneNiveauEtTemps() {
        val r = PhotoJeu.lire(listOf(LigneLue("Niveau", 1690, 898, 40), LigneLue("43", 2350, 900, 34), LigneLue("Temps de jeu", 1690, 955, 40), LigneLue("33 h 55 min 14 s", 2120, 956, 38), LigneLue("Le Phare", 920, 435, 40)))
        assertEquals(43, r.niveau); assertEquals("33 h 55", r.temps); assertNull(r.jeu)
    }

    @Test
    fun lesNomsNeSeConfondentPas() {
        val g = PhotoJeu.GUIDES.getValue("dav"); for (a in g.quetes) for (n in listOf(a.fr, a.en)) assertEquals(n, a.chapitre, PhotoJeu.lire(l(n)).quete!!.chapitre)
        assertEquals((1..14).toList(), g.quetes.map { it.chapitre }.distinct()); assertEquals(14, JALONS.getValue("dav").size); for (a in g.annexes) assertTrue(a.trophee in ETAPES.getValue("dav"))
    }

    @Test
    fun laPositionDonneeCedeAuxTropheesGagnesEnsuite() {
        assertEquals("rien de neuf", 10, positionTenue(10, 9, 9)); assertEquals("chapitre 11 fini depuis", -1, positionTenue(10, 9, 10)); assertEquals("nouvelle partie", 2, positionTenue(2, 13, 13)); assertEquals("ancienne correction", 2, positionTenue(2, 99, 5)); assertEquals(-1, positionTenue(-1, 0, 5))
        val js = JALONS.getValue("dav"); val t = js.mapIndexed { i, j -> Trophee(i, "bronze", j.trophee, "", j.trophee, "", false, i < 10, 50f, true) } + Trophee(50, "bronze", "x", "", "Clear Minds and Open Hearts", "", false, false, 20f, true)
        val p = Trophees.position("dav", t, 10)!!; assertEquals(9, p.pos); assertEquals("Clear Minds and Open Hearts", Trophees.aViser("dav", t, p)!!.nomEn); assertTrue(js[p.pos + 1].alerte!!.contains("éclipse"))
    }
}

/** 5.11 : tous les jeux du compte. */
class JeuxPsn5110Test {
    @Test
    fun leTempsDeJeuSeLit() {
        assertEquals(243 * 60 + 18, JeuxPsn.minutes("PT243H18M48S")); assertEquals(21, JeuxPsn.minutes("PT21M18S")); assertEquals(0, JeuxPsn.minutes("PT5S")); assertEquals(-1, JeuxPsn.minutes("")); assertEquals("243 h", JeuxPsn.duree(14598)); assertEquals("2 h 05", JeuxPsn.duree(125)); assertEquals("", JeuxPsn.duree(-1))
        val (l, s) = JeuxPsn.temps("""{"titles":[{"titleId":"PPSA1","name":"Astro Bot","category":"ps5_native_game","playCount":4,"lastPlayedDateTime":"2026-12-20T09:34:35.120000Z","playDuration":"PT3H2M1S"}],"nextOffset":200,"totalItemCount":225}""")!!
        assertEquals(200, s); assertEquals(182, l[0].minutes); assertEquals(java.time.Instant.parse("2026-12-20T09:34:35.120Z").toEpochMilli(), l[0].dernier); assertEquals(0, JeuxPsn.temps("""{"titles":[],"nextOffset":null}""")!!.second); assertNull(JeuxPsn.temps("{}")); assertNull(JeuxPsn.temps("x"))
        val z = java.time.ZoneId.of("Europe/Paris"); fun t(x: String): Long { return java.time.Instant.parse(x).toEpochMilli() }
        assertEquals("hier", JeuxPsn.quand(t("2026-12-22T22:30:00Z"), t("2026-12-23T08:00:00Z"), z)); assertEquals("aujourd'hui", JeuxPsn.quand(t("2026-12-22T23:30:00Z"), t("2026-12-23T08:00:00Z"), z)); assertEquals("il y a 3 jours", JeuxPsn.quand(t("2026-12-20T09:34:00Z"), t("2026-12-23T08:00:00Z"), z))
    }

    @Test
    fun lesTropheesEtLeTempsSeReunissent() {
        val (t, _) = JeuxPsn.trophees("""{"trophyTitles":[{"npServiceName":"trophy2","npCommunicationId":"NPWR1_00","trophyTitleName":"Astro Bot","progress":95,"earnedTrophies":{"bronze":10,"silver":2,"gold":1,"platinum":0},"definedTrophies":{"bronze":12,"silver":2,"gold":1,"platinum":1},"lastUpdatedDateTime":"2026-12-01T10:00:00Z"},
            {"npServiceName":"trophy","npCommunicationId":"NPWR2_00","trophyTitleName":"Ghost of Tsushima","progress":5,"earnedTrophies":{},"definedTrophies":{"bronze":70}},{"npServiceName":"trophy2","npCommunicationId":"NPWR3_00","trophyTitleName":"Ghost of Tsushima","progress":27,"earnedTrophies":{"bronze":21},"definedTrophies":{"bronze":76,"platinum":1}},
            {"npServiceName":"trophy","npCommunicationId":"NPWR4_00","trophyTitleName":"Vieux jeu PS3","progress":100,"earnedTrophies":{"platinum":1},"definedTrophies":{"platinum":1}}]}""")!!
        fun h(n: String, m: Int, d: Long) = JeuPsn(n, m, d, 1, "", "", 0, 0, 0, false)
        val l = JeuxPsn.reunir(listOf(h("ASTRO BOT™", 182, 9_000_000_000_000), h("Ghost of Tsushima DIRECTOR'S CUT", 600, 5), h("Ghost of Tsushima", 60, 4), h("Netflix Quiz", 3, 2)), t); assertEquals(4, l.size)
        assertEquals("ASTRO BOT™", l[0].nom); assertEquals(16, l[0].total); assertEquals(13, l[0].gagnes); val g = l.first { "Ghost" in it.nom }; assertEquals(660, g.minutes); assertEquals("NPWR3_00", g.id); assertEquals(-1, l.first { "PS3" in it.nom }.minutes); assertTrue(l.first { "PS3" in it.nom }.platine)
        assertEquals(listOf(95, 27), JeuxPsn.trier(l, 2).map { it.progres }); assertEquals(660, JeuxPsn.trier(l, 1)[0].minutes); val r = JeuPsn.lire(g.json()); assertEquals(g.json().toString(), r.json().toString()); assertEquals("Mon compte PlayStation", TITRES[ONGLET_JEUX_PSN]); assertEquals(0, principalDe(ONGLET_JEUX_PSN))
    }
}

/** 5.12 : les règles de confidentialité disent vrai. */
class Confidentialite5120Test {
    private fun racine() = listOf(java.io.File("src/main"), java.io.File("app/src/main")).first { it.exists() }

    @Test
    fun internetNeSertQuASony() {
        val vus = racine().resolve("java").walkTopDown().filter { it.extension == "kt" && it.name !in listOf("MatchDeguise5230.kt", "Sos5250.kt", "MiseAJour5280.kt") }.flatMap { f -> Regex("\"https?://([a-zA-Z0-9.-]+)").findAll(f.readText()).map { it.groupValues[1] } }.toSet()
        assertTrue(vus.isNotEmpty()); for (h in vus) assertTrue(h, h.endsWith("playstation.com") || h.endsWith("sony.com")); assertTrue(racine().resolve("AndroidManifest.xml").readText().let { "TransportBackendDiscovery" in it && "tools:node=\"remove\"" in it })
    }

    @Test
    fun laSauvegardeGoogleNeContientQueLesReglages() {
        val a = racine().resolve("res/xml/regles_extraction.xml").readText(); val nuage = a.substringAfter("<cloud-backup>").substringBefore("</cloud-backup>"); val b = racine().resolve("res/xml/regles_sauvegarde.xml").readText()
        for (t in listOf(nuage, b)) assertEquals(setOf("etat.xml", "profiles.xml", "scuf.xml"), Regex("<include domain=\"sharedpref\" path=\"([^\"]+)\"").findAll(t).map { it.groupValues[1] }.toSet()); assertTrue("psn.xml" in a.substringAfter("<device-transfer>"))
        assertFalse(cleSauvegardee("iaCle")); assertEquals("Confidentialité", TITRES[ONGLET_CONFIDENTIALITE]); assertTrue(REGLES_CONFIDENTIALITE.size >= 6)
    }

    @Test
    fun oublierLeCompteGardeCeQueLeJoueurACoche() {
        for (k in listOf("l_got", "t_got", "pb_dav", "lu", "psnJeux", "psnJeuxA")) assertTrue(k, vientDeSony(k)); for (k in listOf("m_got", "e_w3_full crew", "p_dav", "session", "deplie580")) assertFalse(k, vientDeSony(k))
    }
}

/** 5.13 : fausses alertes de vérification. */
class Verification5130Test {
    @Test
    fun onNeJugeQueCeQuiAEteReluApresLEnvoi() {
        val a = byteArrayOf(1, 2, 3); val b = byteArrayOf(1, 2, 4)
        assertEquals(true, verdictVerif(a, a, byteArrayOf(1, 2, 3, 0), 20, 10)); assertEquals("vraie perte", false, verdictVerif(a, a, b, 20, 10)); assertEquals("lecture trop courte", false, verdictVerif(a, a, byteArrayOf(1, 2), 20, 10))
        assertNull("remplacé depuis", verdictVerif(a, b, b, 20, 10)); assertNull("pas encore relu", verdictVerif(a, a, b, 5, 10)); assertNull("jamais lu", verdictVerif(a, a, null, 0, 10)); assertEquals("oublié après relecture", false, verdictVerif(a, null, b, 20, 10))
    }
}

/** 5.14 : rattraper un trophée raté. */
class Rattraper5140Test {
    private fun t(i: Int, n: String, acquis: Boolean = false) = Trophee(i, "bronze", n, "", n, "", false, acquis, 20f, true)

    @Test
    fun chaqueRatableAUneFaconDeSeRattraper() {
        for ((j, g) in GUIDES_TROPHEES) for ((n, c) in g.conseils) if (c.type == 'R') { val r = Rattraper.pour(j, t(1, n)); assertNotNull("$j $n", r); assertTrue(r!!.texte.length > 30 && r.type in "ASN") }
        for ((j, m) in Rattraper.PAR_TROPHEE) for (n in m.keys) assertTrue("$j $n", GUIDES_TROPHEES.getValue(j).conseils[n]?.type == 'R')
        assertNull("rien de ratable", Rattraper.pour("got", t(1, "Flash of Steel"))); assertNull("déjà gagné", Rattraper.pour("w3", t(1, "Full Crew", true))); assertEquals('N', Rattraper.pour("kcd2", t(1, "Lent"))!!.type)
    }

    @Test
    fun apresLaFinCeQuiResteFaisableNEstPasTropTard() {
        val l = JALONS.getValue("cp2077").mapIndexed { i, j -> t(i, j.trophee, true) } + t(50, "The Star") + t(51, "The Devil"); val p = Trophees.position("cp2077", l, -1)!!
        assertEquals(listOf("The Devil"), p.tard.map { it.nomEn }); val x = Rattraper.liste("cp2077", l, p, setOf(Rattraper.cleMarque(t(50, "The Star")))); assertEquals("le plus court d'abord", listOf("The Star", "The Devil"), x.map { it.first.nomEn }); assertTrue(Rattraper.liste("cp2077", l, null, emptySet()).isEmpty())
        assertFalse(vientDeSony("rate_dav"))
    }
}

/** 5.15 : le suivi en direct. */
class SuiviDirect5150Test {
    private fun t(i: Int, n: String, acquis: Boolean = false, fait: Int = 0, but: Int = 0, cache: Boolean = false) = Trophee(i, "bronze", n, "", n, "", cache, acquis, 20f, true, fait, but)

    @Test
    fun unCompteurPrevientAuBonMoment() {
        assertTrue(SuiviDirect.cap(24, 25, 50)); assertFalse(SuiviDirect.cap(25, 26, 50)); assertTrue(SuiviDirect.cap(39, 40, 50)); assertTrue(SuiviDirect.cap(47, 48, 50)); assertFalse("rien de neuf", SuiviDirect.cap(48, 48, 50)); assertFalse("fini : c'est le trophée qui prévient", SuiviDirect.cap(49, 50, 50)); assertFalse(SuiviDirect.cap(0, 1, 1))
    }

    @Test
    fun onPrevientQuandCaChange() {
        val js = JALONS.getValue("dav"); fun l(n: Int, fait: Int = 0) = js.mapIndexed { i, j -> t(i, j.trophee, i < n) } + t(50, "Clear Minds and Open Hearts") + t(51, "Kill 50", fait = fait, but = 50) + t(52, "Secret", cache = true)
        fun p(x: List<Trophee>) = Trophees.position("dav", x, -1)
        val a = l(9); val b = l(10)
        assertTrue("rien ne bouge", SuiviDirect.alertes("dav", a, a, p(a), p(a)).isEmpty()); val r = SuiviDirect.alertes("dav", a, b, p(a), p(b)); assertEquals("GR", r.map { it.genre }.joinToString("")); assertTrue(r[0].titre.contains("Part 10")); assertTrue(r[1].texte.contains("Clear Minds")); assertTrue(r[1].texte.contains("éclipse")); assertEquals(50, r[1].trophee)
        val c = SuiviDirect.alertes("dav", l(9, 47), l(9, 48), p(a), p(a)); assertEquals("P", c.map { it.genre }.joinToString("")); assertTrue(c[0].titre.contains("48 sur 50")); assertEquals("Plus que 2.", c[0].texte)
        assertEquals("un trophée caché", SuiviDirect.nom(t(1, "Fin du monde", cache = true))); val d = SuiviDirect.debut("dav", "Dragon Age", b, p(b))!!; assertTrue(d.texte, d.texte.contains("Chapitre 10 fini") && d.texte.contains("Clear Minds")); assertFalse(vientDeSony("direct"))
    }
}

/** 5.16 : les quêtes secondaires. */
class Quetes5160Test {
    private fun liste(j: String) = Quetes.lire(listOf(java.io.File("src/main/assets/quetes/$j.txt"), java.io.File("app/src/main/assets/quetes/$j.txt")).first { it.exists() }.readText())

    @Test
    fun lesListesSontCompletes() {
        assertEquals(listOf(109, 68, 92, 48, 54, 95, 212), Quetes.JEUX.map { liste(it).size }); for (j in Quetes.JEUX) { val l = liste(j); assertEquals(j, l.size, l.map { it.cle }.toSet().size); assertTrue(l.all { it.section.isNotEmpty() && it.nom.length > 2 }) }
        assertEquals("les 61 récits de Tsushima et les 7 mythiques", 7, liste("got").count { it.section == "Récits mythiques" }); assertTrue(liste("dav").first { it.en == "Coffee with the Crows" }.ratable); assertEquals("Quêtes secondaires", TITRES[ONGLET_QUETES]); assertFalse(vientDeSony("q_dav"))
    }

    @Test
    fun laPhotoReconnaitLesQuetes() {
        val m = Quetes.JEUX.associateWith { liste(it) }; fun l(vararg s: String) = s.map { LigneLue(it) }
        val r = PhotoJeu.lire(l("QUÊTES", "LES CONSEILS DU LOUP", "Le Phare", "LES REGRETS DU LOUP IMPLACABLE", "ESPRITS TOURMENTES"), m); assertEquals(11, r.quete!!.chapitre); assertEquals(listOf("Les regrets du loup implacable", "Esprits tourmentés"), r.secondaires.map { it.fr })
        val f = PhotoJeu.lire(l("Les bandits rieurs", "Paniers vides", "Options"), m); assertEquals("got", f.jeu); assertEquals(2, f.secondaires.size); assertNull("un seul nom ne suffit pas", PhotoJeu.lire(l("Paniers vides", "Options"), m).jeu); assertNull(PhotoJeu.lire(l("Paramètres", "Inventaire", "Carte", "Journal"), m).jeu)
        val d = liste("dav"); assertEquals(108, Quetes.filtrer(d, setOf(d[0].cle), 0).size); assertEquals(3, Quetes.filtrer(d, emptySet(), 2).size)
    }
}

/** 5.17 : les quêtes se cochent toutes seules. */
class QuetesProuvees5170Test {
    private fun liste(j: String) = Quetes.lire(listOf(java.io.File("src/main/assets/quetes/$j.txt"), java.io.File("app/src/main/assets/quetes/$j.txt")).first { it.exists() }.readText())
    private fun noms(j: String, faites: List<String>, trophees: List<String>): List<String> { val l = liste(j); val f = l.filter { it.en in faites }.map { it.cle }.toSet(); assertEquals(faites.size, f.size); val r = QuetesProuvees.deduire(j, l, f, trophees); return l.filter { it.cle in r }.map { it.en } }

    @Test
    fun chaquePreuveDesigneDeVraiesQuetes() {
        for ((j, m) in QuetesProuvees.TROPHEES) { val l = liste(j); val noms = l.map { it.en }.toSet(); val s = l.map { it.section }.toSet(); for ((t, q) in m) for (x in q) assertTrue("$j $t $x", if (x.startsWith("# ")) x.substring(2) in s else x in noms) }
        for ((j, c) in QuetesProuvees.SUITES) { val n = liste(j).map { it.en }.toSet(); for (s in c) { assertTrue(s.size >= 2); for (x in s) assertTrue("$j $x", x in n) } }
    }

    @Test
    fun lesTropheesEtLesSeriesProuvent() {
        assertEquals(4, noms("got", emptyList(), listOf("The Headstrong Thief")).size); assertEquals("le petit récit à part ne compte pas", 8, noms("got", emptyList(), listOf("The Vengeful Warrior")).size); assertEquals(listOf("The Headman", "The Husband", "The Traitor"), noms("got", listOf("The Fool"), emptyList()))
        assertEquals(setOf("Riders on the Storm", "With a Little Help From My Friends", "Queen Of The Highway"), noms("cp2077", emptyList(), listOf("Life of the Road")).toSet()); assertTrue(noms("dav", listOf("Hauntings: From Beyond"), emptyList()).containsAll(listOf("Hauntings: Deathly Curiosity", "Hauntings: Restless Dreams"))); assertTrue(noms("dav", emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun laPageDesQuetesFinies() {
        val m = Quetes.JEUX.associateWith { liste(it) }; fun l(vararg s: String) = s.map { LigneLue(it) }
        for (s in listOf("TERMINÉES", "Quêtes terminées", "Accomplies 12", "Completed")) assertTrue(s, PhotoJeu.pageFinie(listOf("a", s))); for (s in listOf("Tout", "L'équipe a terminé sa route", "Quêtes")) assertFalse(s, PhotoJeu.pageFinie(listOf(s)))
        val a = PhotoJeu.lire(l("QUÊTES", "TERMINÉES", "ESPRITS TOURMENTÉS", "LES CONSEILS DU LOUP"), m); assertEquals(1, a.finies.size); assertNull("une page finie ne situe pas", a.quete)
        val b = PhotoJeu.lire(l("QUÊTES", "TOUT", "LES CONSEILS DU LOUP", "LES REGRETS DU LOUP IMPLACABLE"), m); val r = PhotoJeu.reunir(listOf(a, b, PhotoJeu.lire(l("rien"), m))); assertEquals("dav", r.jeu); assertEquals(11, r.quete!!.chapitre); assertEquals(1, r.finies.size); assertEquals(1, r.secondaires.size)
    }
}

/** 5.18 : des notifications qui se voient, et celles des quêtes. */
class Notifications5180Test {
    @Test
    fun onDitCeQueLeTelephoneAFait() { assertTrue(SuiviDirect.verdict(false, 4, false).startsWith("❌")); assertTrue(SuiviDirect.verdict(true, 0, false).contains("coupée")); assertTrue(SuiviDirect.verdict(true, 4, true).startsWith("✅")); assertTrue(SuiviDirect.verdict(true, 4, false).startsWith("⚠️")) }

    @Test
    fun lesQuetesOntLeurAlerte() {
        val l = Quetes.lire("# A\nUne|One|4|\nDeux|Two|5|!Vite.\nTrois|Three|12|"); val a = SuiviDirect.quetes(l, emptySet(), 11)!!; assertEquals('Q', a.genre); assertTrue(a.titre.contains("2 quêtes secondaires")); assertTrue(a.texte, a.texte.contains("À temps : Deux.")); assertFalse(a.texte.contains("Trois"))
        assertTrue(SuiviDirect.quetes(l, setOf("two"), 0)!!.texte.contains("Par exemple : Une, Trois")); assertNull(SuiviDirect.quetes(l, setOf("one", "two"), 11))
    }
}

/** 5.19 : la couleur du jeu. */
class CouleursJeux5190Test {
    @Test
    fun chaqueJeuASaCouleurLisible() {
        assertEquals(JEUX_REGLAGE.map { it.id }.toSet(), COULEURS_JEUX.keys); assertEquals("toutes différentes", COULEURS_JEUX.size, COULEURS_JEUX.values.toSet().size)
        for ((j, c) in COULEURS_JEUX) { val a = luminance(c); val b = luminance(texteSur(c)); val r = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05); assertTrue("$j : $r", r >= 4.5) }
    }
}

/** 5.20 : rattraper une partie déjà bien avancée. */
class QuetesAvancees5200Test {
    private fun dav() = Quetes.lire(listOf(java.io.File("src/main/assets/quetes/dav.txt"), java.io.File("app/src/main/assets/quetes/dav.txt")).first { it.exists() }.readText())

    @Test
    fun onSupposeSeulementLesChapitresFinis() {
        val l = dav(); val r = Quetes.supposees(l, setOf("in memoriam"), setOf("loyal friends"), setOf("only an echo"), 11, ""); assertTrue(r.size > 40); assertTrue(r.all { it.chapitre in 1..10 && !it.ratable && !it.note.startsWith("Si tu as aidé") })
        for (n in listOf("in memoriam", "loyal friends", "only an echo", "coffee with the crows", "regrets of the dread wolf", "the soul of a city")) assertTrue(n, r.none { it.cle == n })
        val t = Quetes.supposees(l, emptySet(), emptySet(), emptySet(), 11, "T"); assertTrue(t.any { it.en == "A Shroud Over the Light" }); assertTrue(t.none { it.en == "A City Blighted" }); assertTrue(Quetes.supposees(l, emptySet(), emptySet(), emptySet(), 0, "T").isEmpty())
        assertTrue(l.none { !Quetes.concernee(it, "") }); assertFalse(Quetes.concernee(l.first { it.en == "The Soul of a City" }, "T")); assertTrue(Quetes.concernee(l.first { it.en == "The Soul of a City" }, "M"))
    }

    @Test
    fun laVideoEstRegardeeSansExces() { assertEquals(listOf(0L, 600L, 1200L), PhotoJeu.instants(1500)); assertTrue(PhotoJeu.instants(60_000).size in 95..105); assertTrue(PhotoJeu.instants(600_000).size <= 120); assertTrue(PhotoJeu.instants(0).isEmpty()) }
}

/** 5.21 : le scan automatique des captures. */
class ScanPsn5210Test {
    @Test
    fun lesCapturesDesJeuxDAventure() {
        val (l, s) = ScanPsn.captures("""{"ugcDocument":[{"id":"a","ugcType":1,"sceTitleName":"Dragon Age™: The Veilguard","screenshotUrl":"https://d1.cloudfront.net/a/screenshotUrl.jpg?x=1","uploadDate":"2026-12-23T08:33:00Z"},
            {"id":"b","ugcType":2,"sceTitleName":"Ghost of Tsushima DIRECTOR'S CUT","downloadUrl":"https://d1.cloudfront.net/b/m.mp4","transcodeStatus":"complete","uploadDate":"2026-12-22T08:00:00Z"},{"id":"c","ugcType":2,"sceTitleName":"Ghost of Tsushima","downloadUrl":"https://d1.cloudfront.net/c/m.mp4","transcodeStatus":"processing"},
            {"id":"d","ugcType":1,"sceTitleName":"NBA 2K26","screenshotUrl":"https://d1.cloudfront.net/d.jpg"},{"id":"e","ugcType":1,"sceTitleName":"Cyberpunk 2077","screenshotUrl":"https://mechant.example/e.jpg"},{"id":"f","ugcType":1,"sceTitleName":"Autre jeu","screenshotUrl":"https://d1.cloudfront.net/f.jpg"}],"nextCursorMark":"-1"}""")!!
        assertEquals(listOf("a", "b"), l.map { it.id }); assertEquals(listOf("dav", "got"), l.map { it.jeu }); assertTrue(l[1].video); assertTrue(l[0].date > l[1].date); assertNull(s); assertEquals("AoE", ScanPsn.captures("""{"ugcDocument":[],"nextCursorMark":"AoE"}""")!!.second); assertNull(ScanPsn.captures("{}"))
    }

    @Test
    fun seulementDesAdressesSures() {
        for (u in listOf("https://d1.cloudfront.net/a.jpg", "https://x.np.playstation.com/b")) assertTrue(u, ScanPsn.adresseSure(u)); for (u in listOf("http://d1.cloudfront.net/a.jpg", "https://cloudfront.net.mechant.com/a", "https://moi@d1.cloudfront.net/a", "https://fauxcloudfront.net/a", "file:///etc", "")) assertFalse(u, ScanPsn.adresseSure(u))
        assertEquals(mapOf("CloudFront-Policy" to "abc=", "CloudFront-Signature" to "s"), ScanPsn.laissezPasser(listOf("CloudFront-Policy=abc=; Domain=x; Path=/", "session=1; Path=/", "CloudFront-Signature=s")))
    }

    @Test
    fun laPositionNeFaitQuAvancer() { assertEquals(10, ScanPsn.avance(11, 9)!!); assertNull(ScanPsn.avance(11, 10)); assertNull(ScanPsn.avance(3, 10)); assertNull(ScanPsn.avance(null, 0)); assertTrue(vientDeSony("capVues")) }

    @Test
    fun leJeuConnuAideALire() {
        val m = mapOf("got" to Quetes.lire("# A\nPaniers vides|Empty Baskets||")); fun l(vararg s: String): List<LigneLue> { return s.map { LigneLue(it) } }; assertNull(PhotoJeu.lire(l("Paniers vides"), m).jeu); assertEquals(1, PhotoJeu.lire(l("Paniers vides"), m, "got").secondaires.size); assertEquals(1, PhotoJeu.lire(l("Terminées", "Paniers vides"), m, "got").finies.size); assertNull("pas de quête d'un autre jeu", PhotoJeu.lire(l("Les conseils du Loup"), m, "got").quete)
    }
}

/** 5.22 : le chapitre vient des trophées, et les quêtes d'avant se cochent seules. */
class CocherSeul5220Test {
    @Test
    fun leChapitreVientDesTrophees() {
        assertEquals(1, Quetes.chapitre("dav", null)); assertEquals(1, Quetes.chapitre("dav", -1)); assertEquals(11, Quetes.chapitre("dav", 9)); assertEquals(0, Quetes.chapitre("got", 9))
        val l = Quetes.lire("# A\nUn|One|4|\nDeux|Two|10|!vite\nTrois|Three|11|\nQuatre|Four|8|\nCinq|Five|8|"); assertEquals(listOf("Un", "Quatre"), Quetes.supposees(l, emptySet(), setOf(l[4].cle), emptySet(), Quetes.chapitre("dav", 9), "").map { it.fr }); assertTrue(Quetes.supposees(l, emptySet(), emptySet(), emptySet(), Quetes.chapitre("got", 9), "").isEmpty())
    }
}

/** 5.23 : le match déguisé et les coffres. */
class MatchDeguise5230Test {
    private fun t(id: Int, n: String, d: String = "Win a match.", acquis: Boolean = false, cache: Boolean = false) = Trophee(id, "bronze", n, d, n, d, cache, acquis, 20f, true)

    @Test
    fun uneConsigneParMatch() {
        val l = listOf(t(1, "Winning", acquis = true), t(2, "Spreading The Love"), t(3, "Keep Your Distance"), t(4, "Well-Traveled", "Win a game with every regular NBA team in Play Now Online."), t(5, "Trial Terror", "Complete a Teammate Trial in Street Kings."), t(6, "Hacks", "Use a Game Changer card in MyTEAM."), t(7, "Cashing In", "Earn All MP Merchandising Rewards in MyCAREER."))
        fun ids(p: Set<Int>): List<Int> { return MatchDeguise.toutes("nba2k26", l, null, p).map { it.trophee.id } }
        assertEquals(listOf(3, 2, 7), ids(emptySet())); assertEquals(listOf(2, 7), ids(setOf(3))); assertEquals("tout passé : on recommence", listOf(3, 2, 7), ids(setOf(2, 3, 7))); assertTrue(MatchDeguise.toutes("nba2k26", l, null, emptySet())[0].texte.contains("10 paniers"))
        assertTrue(MatchDeguise.toutes("f1", listOf(t(1, "Frequent Flyer", acquis = true)), null, emptySet()).isEmpty())
    }

    @Test
    fun aventureLeRatableDAbord() {
        val l = (1..14).map { i -> t(i, JALONS.getValue("dav")[i - 1].trophee, cache = true, acquis = i <= 10) } + t(50, "Clear Minds and Open Hearts") + t(51, "Simple"); val c = MatchDeguise.toutes("dav", l, Trophees.position("dav", l, -1), emptySet()); assertEquals(50, c[0].trophee.id)
    }

    @Test
    fun lesCoffres() {
        val l = Coffres.lire(java.io.File("src/main/assets/coffres/dav.txt").readText()); assertTrue("${l.size}", l.size > 90); assertEquals(7, l.map { it.region }.distinct().size); assertEquals("clés uniques", l.size, l.map { it.cle }.toSet().size); assertTrue(l.all { it.lieu.isNotEmpty() && it.comment.isNotEmpty() })
        assertTrue(Coffres.REGIONS.values.all { r -> l.any { it.region == r } }); val a = Coffres.duSoir(l, emptySet(), "Croisée des chemins", 0); val b = Coffres.duSoir(l, emptySet(), "Croisée des chemins", 1)
        assertEquals(3, a.size); assertTrue(a.all { it.region == "Croisée des chemins" }); assertTrue(a.none { x -> b.any { it.cle == x.cle } }); assertTrue(Coffres.duSoir(l, l.map { it.cle }.toSet(), null, 4).isEmpty()); assertEquals(1, Coffres.duSoir(l, l.drop(1).map { it.cle }.toSet(), "Trévise", 5).size)
    }
}

/** 5.24 : la carte des coffres s'ouvre dans le navigateur ; ce fichier-là ne se connecte à rien. */
class CarteCoffres5240Test {
    @Test
    fun uneCarteParRegion() {
        val f = java.io.File("src/main/java/com/vonmi/manetteconfig/MatchDeguise5230.kt").readText(); assertFalse("openConnection" in f || "URL(" in f || "WebView" in f); assertEquals(setOf("gamesolce.fr", "www.gamerguides.com"), Regex("\"https?://([a-zA-Z0-9.-]+)").findAll(f).map { it.groupValues[1] }.toSet())
        val l = Coffres.lire(java.io.File("src/main/assets/coffres/dav.txt").readText()); assertEquals(l.map { it.region }.toSet(), Coffres.CARTES.keys); assertTrue(Coffres.CARTES.values.all { it.startsWith("https://") }); assertTrue(REGLES_CONFIDENTIALITE[0].second.contains("navigateur"))
        for ((r, x) in l.filter { it.region in listOf("Les Docks", "Trévise", "Forêt d'Arlathann") }.groupBy { it.region }) { assertTrue(r, x.all { it.numero.isNotEmpty() }); assertEquals(r, x.size, x.map { it.numero }.toSet().size) }; assertTrue(Coffres.ligne(l.first { it.lieu == "Anvallenim" }).endsWith("Coffre 16 sur la carte."))
    }
}

/** 5.25 : le bouton SOS. */
class Sos5250Test {
    private val l = Quetes.lire("# Trévise\nL'heure du sang|A Time to Kill|8|Compte pour un trophée.\nUn lent poison|A Slow Poison|4|\nBain de sang|Bloodbath|9|!Avant la suite.")
    private fun lu(vararg s: String): LecturePhoto { return PhotoJeu.lire(s.map { LigneLue(it) }, mapOf("dav" to l), "dav") }

    @Test
    fun laQueteAideeEstCelleQuiEstSuivie() {
        assertEquals("L'heure du sang", Sos.quelle(lu("L'heure du sang", "Parle au contact"))!!.first); assertNull("une belle photo", Sos.quelle(lu("Lucanis"))); assertNull("quêtes finies", Sos.quelle(lu("Terminées", "L'heure du sang")))
        assertEquals("L'éclipse", Sos.quelle(lu("L'éclipse"))!!.first)
    }

    @Test
    fun leMessage() {
        val a = Sos.aide("dav", "Dragon Age", lu("L'heure du sang")) { n -> "Trophée : $n" }!!; assertTrue(a.titre.contains("L'heure du sang")); assertTrue(a.texte, a.texte.contains("Trévise") && a.texte.contains("The Talons of Vengeance")); assertEquals(2, a.liens.size); assertTrue(a.liens.all { it.second.startsWith("https://www.google.com/search?q=Dragon+Age+L%27heure") })
        assertTrue(Sos.aide("dav", "Dragon Age", lu("Bain de sang")) { null }!!.texte.contains("⚠️ Avant la suite")); val f = java.io.File("src/main/java/com/vonmi/manetteconfig/Sos5250.kt").readText(); assertFalse("openConnection" in f || "WebView" in f); assertEquals(setOf("www.google.com"), Regex("\"https?://([a-zA-Z0-9.-]+)").findAll(f).map { it.groupValues[1] }.toSet()); assertTrue(REGLES_CONFIDENTIALITE[0].second.contains("Google"))
    }
}

/** 5.26 : la tournée du facteur. */
class Tournee5260Test {
    private fun f(n: String) = java.io.File("src/main/assets/$n").readText()
    private fun t(id: Int, n: String, acquis: Boolean = false) = Trophee(id, "bronze", n, "", n, "", false, acquis, 20f, true)
    private val l = Quetes.lire(f("quetes/dav.txt")); private val co = Coffres.lire(f("coffres/dav.txt")); private val arrets = Tournee.ARRETS.getValue("dav")
    private fun sacs(faites: Set<String>, tr: List<Trophee> = emptyList()): List<Sac> { return arrets.map { Tournee.sac("dav", it, l, faites, emptySet(), 11, tr, co, emptySet()) } }

    @Test
    fun lesRegionsExistent() {
        for ((j, a) in Tournee.ARRETS) { val s = Quetes.lire(f("quetes/$j.txt")).map { it.section }.toSet(); for (x in a) for (n in x.sections) assertTrue("$j $n", n in s) }
        assertEquals(co.map { it.region }.toSet(), arrets.map { it.nom }.toSet()); assertEquals(Coffres.CARTES.keys, arrets.map { it.nom }.toSet()); val c = l.map { it.section }.filter { it.startsWith("Compagnon : ") }.toSet(); assertEquals(c, arrets.map { "Compagnon : ${it.compagnon}" }.toSet())
    }

    @Test
    fun leRatablePasseEnPremier() {
        val s = sacs(emptySet()); assertEquals("Croisée des chemins", Tournee.suivante("dav", s, emptySet(), emptySet())!!.arret.nom); assertTrue(s[0].quetes[0].ratable)
        val vues = HashSet<String>(); repeat(7) { vues.add(Tournee.suivante("dav", s, vues, emptySet())!!.arret.nom) }; assertEquals("sept soirées, sept régions", 7, vues.size); assertTrue(Tournee.suivante("dav", s, vues, emptySet()) != null); assertNull(Tournee.suivante("dav", s, emptySet(), vues))
    }

    @Test
    fun leSac() {
        val s = sacs(emptySet(), listOf(t(1, "The Talons of Vengeance"), t(2, "The Unbound", true))).first { it.arret.nom == "Trévise" }; assertEquals(listOf(1), s.trophees.map { it.id }); assertEquals(15, s.coffres.size); assertTrue(s.siennes.isNotEmpty()); assertTrue(Tournee.resume(s), Tournee.resume(s).contains("1 trophée, 15 coffres")); assertEquals("Lucanis", Tournee.emmener(s.coffres)[0].first)
        val tot = Tournee.sac("dav", arrets[6], l, emptySet(), emptySet(), 8, emptyList(), co, emptySet()); assertEquals(4, tot.plusTard); assertEquals(5, tot.quetes.size)
        val q = l.filter { it.section == "Trévise" }.map { it.cle }.toSet(); assertEquals(4, Tournee.sac("dav", arrets[2], l, q, q, 11, emptyList(), co, emptySet()).aVerifier.size)
    }

    @Test
    fun leLotTourne() { val x = (1..12).toList(); assertEquals(listOf(1, 2, 3, 4, 5), Tournee.lot(x, 0)); assertEquals(listOf(6, 7, 8, 9, 10), Tournee.lot(x, 1)); assertEquals(listOf(11, 12, 1, 2, 3), Tournee.lot(x, 2)); assertEquals(listOf(1, 2), Tournee.lot(listOf(1, 2), 9)) }
}

/** 5.27 : la tournée des loups. */
class Autels5270Test {
    private val l = Autels.lire(java.io.File("src/main/assets/autels/dav.txt").readText())
    private fun t(acquis: Boolean) = listOf(Trophee(9, "silver", "Pas de vrais dieux", "", "No Real Gods", "", false, acquis, 20f, true))

    @Test
    fun vingtNeufAutels() {
        assertEquals(15, l.count { it.loup }); assertEquals(14, l.count { !it.loup }); assertEquals(29, l.map { it.cle }.toSet().size); assertTrue(l.all { it.ou.isNotEmpty() && it.solution.isNotEmpty() }); val r = Tournee.ARRETS.getValue("dav").map { it.nom }; assertTrue(l.all { it.region in r })
        assertTrue(Autels.suite(l[0]).contains("La statuette : plein nord"))
    }

    @Test
    fun ilsEntrentDansLaTournee() {
        val a = Tournee.ARRETS.getValue("dav").first { it.nom == "Trévise" }; val s = Tournee.sac("dav", a, emptyList(), emptySet(), emptySet(), 11, t(false), emptyList(), emptySet(), l); assertEquals(1, s.autels.size); assertEquals(listOf(9), s.trophees.map { it.id }); assertFalse(s.vide); assertEquals("1 trophée, 1 autel", Tournee.resume(s))
        assertEquals(29, Autels.restants(l, emptySet(), t(false)).size); assertEquals(28, Autels.restants(l, setOf(l[3].cle), t(false)).size); assertTrue("trophée gagné : tous faits", Autels.restants(l, emptySet(), t(true)).isEmpty())
        assertEquals(listOf("Harding" to 1), Tournee.emmener(emptyList(), l.filter { it.region.startsWith("Terres") }))
    }
}

/** 5.28 : la mise à jour depuis l'appli, et l'écran « Ce soir ». */
class MiseAJour5280Test {
    private val e = "a".repeat(64)
    private fun r(tag: String, nom: String = "Manette Config 5.28", url: String = "https://github.com/vonmi97-spec/Manette/releases/download/$tag/ManetteConfig.apk", d: String = "sha256:$e", corps: String = "\"5.28 : la mise à jour\\n\\nsuite\"", brouillon: Boolean = false) = """{"tag_name":"$tag","name":"$nom","body":$corps,"draft":$brouillon,"prerelease":false,"assets":[{"name":"ManetteConfig.apk","size":100,"digest":"$d","browser_download_url":"$url"}]}"""

    @Test
    fun laPlusRecente() {
        val v = MiseAJour.plusRecente("[${r("apk-761")},${r("apk-763")},${r("apk-762")}]", 761)!!; assertEquals(763, v.numero); assertEquals("5.28", v.nom); assertEquals("la mise à jour", v.quoi); assertEquals(e, v.empreinte); assertEquals("La version 5.28", MiseAJour.nom(v))
        assertNull(MiseAJour.plusRecente("[${r("apk-761")}]", 761)); assertNull("compilée hors de GitHub", MiseAJour.plusRecente("[${r("apk-761")}]", 0)); assertNull(MiseAJour.plusRecente("oups", 1)); assertEquals("", MiseAJour.plusRecente("[${r("apk-9", "Manette Config claude/version-3.404", corps = "null")}]", 1)!!.nom)
        for (x in listOf(r("apk-9", url = "https://github.com/autre/Manette/releases/download/apk-9/ManetteConfig.apk"), r("apk-9", d = ""), r("v9"), r("apk-9", brouillon = true))) assertNull(MiseAJour.plusRecente("[$x]", 1))
    }

    @Test
    fun seulementGithub() {
        for (u in listOf("https://api.github.com/x", "https://github.com/x", "https://release-assets.githubusercontent.com/x")) assertTrue(u, MiseAJour.adresseSure(u)); for (u in listOf("http://github.com/x", "https://github.com.mechant.com/x", "https://fauxgithubusercontent.com/x", "https://a@github.com/x", "")) assertFalse(u, MiseAJour.adresseSure(u))
        val f = java.io.File("src/main/java/com/vonmi/manetteconfig/MiseAJour5280.kt").readText(); assertEquals(setOf("api.github.com", "github.com"), Regex("\"https?://([a-zA-Z0-9.-]+)").findAll(f).map { it.groupValues[1] }.toSet()); assertTrue(REGLES_CONFIDENTIALITE[0].second.contains("GitHub")); assertEquals("Ce soir", TITRES[ONGLET_SOIR]); assertEquals(0, principalDe(ONGLET_SOIR))
    }
}

/** 5.30 : L2 en course courte, sauf en F1. */
class CourseL25300Test {
    @Test
    fun l2CourteNeGeneQueLaF1() { assertFalse(coursesGenantes("fc24", true, false)); assertTrue(coursesGenantes("fc24", false, true)); assertTrue(coursesGenantes("f1", true, false)); assertTrue(conseilL2("nba2k26", true)); assertFalse(conseilL2("nba2k26", false)); assertFalse(conseilL2("f1", true)); assertFalse(conseilL2("dav", true)) }

    @Test
    fun courseLongueReconnue() { val e = EchelleGachette(); repeat(5) { e.valeur(200); e.valeur(0) }; assertTrue(e.longue); assertFalse(e.courte); repeat(5) { e.valeur(20); e.valeur(0) }; assertFalse(e.longue); assertTrue(e.courte) }
}

/** 5.32 : L2 tenue change une palette. */
class ToucheL25320Test {
    private fun table(p: Int, sortie: Int?): ByteArray { val l = arrayListOf(ScufProtocol.READ_REMAP, p, 0, 0, 0, 0, 0, 0, 2, 0x01, 1, 0x01, 0x18); if (sortie == null) l.add(0) else { l.add(1); l.add(sortie) }; return ByteArray(l.size) { l[it].toByte() } }

    @Test
    fun reglageEtRemise() {
        val r = ToucheL2.lire("24:3")!!; assertEquals(24, r.palette); assertEquals(3, r.action); for (s in listOf(null, "", "24", "a:b", "10:3", "13:3", "24:0")) assertNull(ToucheL2.lire(s))
        val m = ToucheL2.lireRemise(ToucheL2.ecrire(RemiseL2(24, listOf(7, null, 7))))!!; assertEquals(listOf(7, null, 7), m.origines); assertNull(ToucheL2.lireRemise("24:-1,-1,-1")); assertNull(ToucheL2.lireRemise("x"))
        assertEquals("5.39 : bouton normal", 5, ToucheL2.lire("5:3")!!.palette); assertEquals("5.39 : éteinte gardée", listOf(0, 7, null), ToucheL2.lireRemise(ToucheL2.ecrire(RemiseL2(24, listOf(0, 7, null))))!!.origines)
    }

    @Test
    fun lOrigineNEstJamaisLaNouvelleAction() {
        val r = RegleL2(0x18, 3); assertEquals(listOf(7, 7, 0), ToucheL2.origines(listOf(table(0, 7), table(1, 7), table(2, null)), r, emptyList()))
        assertEquals("éteinte, relue pendant L2", listOf(0, 0, 0), ToucheL2.origines(listOf(table(0, 3), table(1, 3), table(2, null)), r, listOf(0, 0, 0)))
        assertEquals("table lue pendant L2", listOf(7, 7, null), ToucheL2.origines(listOf(table(0, 3), table(1, 7), null), r, listOf(7, 7, null))); assertEquals(listOf<Int?>(null, null, null), ToucheL2.origines(listOf(table(0, 3), null, null), r, listOf(3, 3, 3)))
        assertEquals(listOf(Triple(1, 24, 7), Triple(0, 24, 7)), ToucheL2.ecritures(1, listOf(RemiseL2(24, listOf(7, 7, null)))))
    }

    @Test
    fun laRelectureDitCeQuiManque() {
        assertTrue(ToucheL2.pasPrises(table(0, 3), mapOf(0x18 to 3)).isEmpty()); assertEquals(listOf(0x18), ToucheL2.pasPrises(table(0, 7), mapOf(0x18 to 3)))
        assertEquals("restée éteinte", listOf(0x18), ToucheL2.pasPrises(table(0, null), mapOf(0x18 to 3))); assertTrue(ToucheL2.pasPrises(null, mapOf(0x18 to 3)).isEmpty())
    }

    @Test
    fun l2EtR2Ensemble() {
        val v = mapOf(0 to listOf(RegleL2(24, 3), RegleL2(8, 2)), 1 to listOf(RegleL2(24, 5)))
        val l2 = ToucheL2.voulu(listOf(0), v); assertEquals(mapOf(24 to 3, 8 to 2), l2); val deux = ToucheL2.voulu(listOf(0, 1), v); assertEquals("la dernière décide", mapOf(24 to 5, 8 to 2), deux); assertEquals(3, ToucheL2.voulu(listOf(1, 0), v)[24])
        assertEquals(mapOf(24 to 5) to emptyList<Int>(), ToucheL2.changements(l2, deux)); assertEquals("R2 lâchée : l'action de L2 revient", mapOf(24 to 3) to emptyList<Int>(), ToucheL2.changements(deux, l2))
        assertEquals("L2 lâchée : Croix est rendue", emptyMap<Int, Int>() to listOf(8), ToucheL2.changements(deux, ToucheL2.voulu(listOf(1), v)))
    }

    @Test
    fun uneRemiseEnAttenteNeBloquePas() {
        val note = listOf(RemiseL2(24, listOf(0, 0, 0)), RemiseL2(26, listOf(5, 5, 5))); val f = ToucheL2.fusion(listOf(RemiseL2(24, listOf(3, 3, 3)), RemiseL2(8, listOf(8, 8, 8))), note)
        assertEquals("24:0,0,0;8:8,8,8;26:5,5,5", ToucheL2.ecrireRemises(f)); assertEquals("8:8,8,8", ToucheL2.ecrireRemises(ToucheL2.fusion(listOf(RemiseL2(8, listOf(8, 8, 8))), emptyList())))
    }

    @Test
    fun plusieursTouches() {
        assertEquals("ancien réglage relu", listOf(24), ToucheL2.lireTout("24:3").map { it.palette }); assertTrue(ToucheL2.lireTout(null).isEmpty()); assertTrue(ToucheL2.lireRemises("").isEmpty())
        var l = ToucheL2.lireTout("24:3"); l = ToucheL2.ajouter(l, RegleL2(25, 5)); assertEquals("24:3;25:5", ToucheL2.ecrireTout(l)); l = ToucheL2.ajouter(l, RegleL2(24, 6)); assertEquals("24:6;25:5", ToucheL2.ecrireTout(l))
        l = ToucheL2.ajouter(ToucheL2.ajouter(l, RegleL2(26, 1)), RegleL2(27, 1)); assertEquals(4, l.size); val plein = (1..8).fold(emptyList<RegleL2>()) { a, c -> ToucheL2.ajouter(a, RegleL2(c, 1)) }; assertEquals(8, plein.size); assertEquals("pas plus de 8", 8, ToucheL2.ajouter(plein, RegleL2(0x0b, 1)).size); assertEquals(4, ToucheL2.lireTout(ToucheL2.ecrireTout(l)).size)
        val r = listOf(RemiseL2(24, listOf(7, 7, 7)), RemiseL2(25, listOf(0, null, 8))); assertEquals(ToucheL2.ecrireRemises(r), ToucheL2.ecrireRemises(ToucheL2.lireRemises(ToucheL2.ecrireRemises(r))))
        assertEquals("le profil joué d'abord, toutes ses touches", listOf(Triple(2, 24, 7), Triple(2, 25, 8), Triple(0, 24, 7), Triple(0, 25, 0), Triple(1, 24, 7)), ToucheL2.ecritures(2, r))
    }
}

/** 5.33 : identifier les touches, sur la vraie table de sa manette. */
class Identifier5330Test {
    private val table = "19 00 00 51 00 01 51 00 1c 01 01 01 02 01 02 03 01 03 04 01 04 05 01 05 06 01 06 07 01 07 08 01 08 09 01 09 0a 01 0a 0b 01 0b 0c 01 0c 0d 01 0d 0e 01 0e 0f 01 0f 10 01 10 12 01 08 13 01 07 14 00 15 01 06 16 00 17 00 18 01 06 19 01 0b 1a 01 0f 1b 01 0e 1c 00 1d 01 0f".split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun lActionDitLeCode() {
        val t = entreesBoutons(table)!!; val l = Identifier.libres(t, listOf(0x12)); assertEquals(listOf(0x13), l[7]); assertEquals(listOf(0x15, 0x18), l[6]); assertEquals(listOf(0x14, 0x16, 0x17, 0x1c), l[Identifier.ETEINTE])
        assertEquals(mapOf("G5" to 0x13, "MUTE" to 0x19), Identifier.deduire(l, mapOf("G5" to 7, "MUTE" to 0x0b, "VOLP" to 6)))
        assertTrue("deux touches ne partagent pas un code", Identifier.deduire(l, mapOf("G5" to 7, "MUTE" to 7)).isEmpty()); assertTrue(Identifier.deduire(l, mapOf("G5" to Identifier.ETEINTE, "MUTE" to 3)).isEmpty())
        assertEquals(listOf(0x14), Identifier.pasRemis(t.map { if (it.entree == 0x14) EntreeBouton(0x14, 1, 2) else it }, listOf(0x13 to 7, 0x14 to -1)))
    }

    @Test
    fun lesAnciensNomsServent() {
        assertEquals(mapOf("P1" to 0x12, "G5" to 0x1b), Identifier.completer(mapOf("P1" to 0x12), mapOf(0x1b to "Touche G5", 0x12 to "Touche G1", 0x13 to "Autre"))); for (id in Identifier.IDS) assertFalse(id, nomSlot(id) == id)
        assertEquals(1 to listOf(26 to 15, 29 to 15), Identifier.lireNote("1|26:15,29:15")); assertNull(Identifier.lireNote(null)); assertNull(Identifier.lireNote("5|1:2")); assertEquals(0 to listOf(20 to -1), Identifier.lireNote("0|20:-1"))
    }
}

/** 5.43 : touches L2 / R2 toutes prêtes. */
class TouchesPretes5430Test {
    @Test
    fun lesReglagesSontValables() {
        for ((j, m) in TouchesPretes.JEUX) { assertTrue(j, JEUX_REGLAGE.any { it.id == j }); for ((g, l) in m) { assertTrue(g in 0..2); assertTrue(l.size <= ToucheL2.MAX); assertEquals(l.size, l.map { it.touche }.distinct().size); for (t in l) { assertTrue(t.touche, t.touche in Identifier.IDS); assertTrue(t.action, t.action in BOUTONS_STANDARD) } } }
        assertEquals("compagnon 2, capacité 2", TouchesPretes.sens("dav", 0, "Droite")); assertNull(TouchesPretes.sens("dav", 0, "Croix")); assertTrue(TouchesPretes.de("nba2k26", 1).isEmpty())
        for (m in TouchesPretes.JEUX.values) for (l in m.values) { assertEquals(l.size, l.map { it.action }.distinct().size); for (t in l) assertTrue(t.sens, t.sens.isNotEmpty()) }
        for (j in TouchesPretes.NOTES.keys) assertTrue(j, j in TouchesPretes.JEUX)
        val g = TouchesPretes.JEUX.getValue("got"); assertEquals("L2 et R2 ensemble : les palettes ne changent pas", g.getValue(0).map { it.touche to it.action }, g.getValue(1).map { it.touche to it.action })
    }

    @Test
    fun laPreparation() {
        val a = mapOf("Haut" to 2, "Gauche" to 1, "Bas" to 4, "Droite" to 3)
        val p = TouchesPretes.preparer(TouchesPretes.de("dav", 0), mapOf("P1" to 0x18, "P2" to 0x19, "P3" to 0x1a), a, mapOf(0x18 to 6, 0x19 to null, 0x1a to 4))
        assertEquals("éteinte acceptée", listOf(0x19 to 2, 0x18 to 1), p.regles.map { it.palette to it.action }); assertEquals(listOf("Droite"), p.manque.map { it.action }); assertEquals("fait déjà Bas", listOf("P3"), p.deja.map { it.touche })
    }

    @Test
    fun lesHabitudesRestent() {
        val a = mapOf("Croix" to 8, "Rond" to 7, "Carré" to 5, "Triangle" to 6); val codes = mapOf("P1" to 0x18, "P2" to 0x19, "P3" to 0x1a, "P4" to 0x1b); val l = TouchesPretes.de("nba2k26", 0)
        val p = TouchesPretes.preparer(l, codes, a, mapOf(0x18 to 8, 0x19 to 0x0b, 0x1a to 1, 0x1b to null))
        assertEquals("P1 garde Croix", listOf("P1" to "Croix"), p.deja.map { it.touche to it.action }); assertEquals("Rond prend la palette libre", setOf("P3" to "Carré", "P4" to "Triangle", "P2" to "Rond"), p.pose.map { it.touche to it.action }.toSet())
        assertTrue(p.manque.isEmpty()); assertEquals(3, p.regles.size); assertTrue(p.regles.none { it.palette == 0x18 })
        assertEquals("tout libre : chacun sa palette", l.map { it.touche to it.action }.toSet(), TouchesPretes.preparer(l, codes, a, codes.values.associateWith { null }).pose.map { it.touche to it.action }.toSet())
        assertTrue(TouchesPretes.preparer(l, emptyMap(), a, emptyMap()).regles.isEmpty())
    }
}

/** 5.47 : palettes par jeu. */
class PalettesJeu5470Test {
    private val codes = mapOf("P1" to 0x18, "P2" to 0x19, "P3" to 0x1a, "P4" to 0x1b); private val actions = BOUTONS_STANDARD.withIndex().associate { it.value to it.index + 1 }; private val miennes = mapOf(0x18 to 0, 0x19 to 3, 0x1a to 9, 0x1b to 9)

    @Test
    fun lesReglages() {
        for ((j, l) in PalettesJeu.JEUX) { assertTrue(j, JEUX_REGLAGE.any { it.id == j }); assertEquals(l.size, l.map { it.touche }.distinct().size); assertEquals(l.size, l.map { it.action }.distinct().size); for (t in l) { assertTrue(t.touche in PalettesJeu.TOUCHES); assertTrue(t.action, t.action in BOUTONS_STANDARD && t.action != "L2" && t.action != "R2") } }
        for (j in listOf("nba2k26", "fc24", "f1")) assertEquals("palettes du joueur", miennes, PalettesJeu.pour(j, miennes, codes, actions))
        assertEquals(miennes, PalettesJeu.lire(PalettesJeu.ecrire(miennes))); for (s in listOf(null, "", "24", "a:1", "5:3", "24:-1")) assertNull(PalettesJeu.lire(s))
    }

    @Test
    fun lesTouchesDeL2GardentLeursPlaces() {
        for ((j, m) in TouchesPretes.JEUX) if (j in PalettesJeu.JEUX) for ((g, l) in m) { val base = PalettesJeu.pour(j, miennes, codes, actions); val p = TouchesPretes.preparer(l, codes, actions, base)
            assertTrue(j, p.manque.isEmpty()); assertEquals("$j $g", l.map { it.action }.toSet(), (p.deja + p.pose).map { it.action }.toSet())
            if (j != "swo") assertEquals("$j $g : mêmes places", l.map { it.touche to it.action }.toSet(), (p.deja + p.pose).map { it.touche to it.action }.toSet()) }
    }

    @Test
    fun seulesLesDifferencesSEcrivent() {
        val t = listOf(EntreeBouton(0x18, 0, null), EntreeBouton(0x19, 1, 3), EntreeBouton(0x1a, 1, 4), EntreeBouton(0x1b, 2, null)); assertEquals(mapOf(0x1a to 9), PalettesJeu.aEcrire(t, miennes)); assertEquals(mapOf(0x19 to 0), PalettesJeu.aEcrire(t, mapOf(0x19 to 0, 0x18 to 0)))
    }

    @Test
    fun l2PlusR2PasseAuDessus() {
        val v = mapOf(0 to listOf(RegleL2(24, 3), RegleL2(25, 2)), 1 to listOf(RegleL2(24, 5)), 2 to listOf(RegleL2(24, 7))); assertEquals(mapOf(24 to 7, 25 to 2), ToucheL2.voulu(listOf(0, 1, 2), v)); assertEquals(mapOf(24 to 3, 25 to 2), ToucheL2.voulu(listOf(0), v))
        assertEquals(3, listOf(0, 1, 2).map { cleRegles(it, "dav") }.distinct().size); assertEquals("les réglages d'avant sont relus", "toucheL2_dav", cleRegles(0, "dav")); assertEquals("toucheR2_dav", cleRegles(1, "dav"))
    }
}

/** 5.48 : quarts de cercle. */
class QuartCercle5480Test {
    @Test
    fun laCourbeEtLesFormes() {
        val c = Curve.QUART_NET; assertTrue("un pouce qui coupe le virage reste au bord", c.apply(0.55f) >= 0.99f); assertTrue(c.apply(0.1f) <= 0.06f); var y = -1f; for (i in 0..100) { val v = c.apply(i / 100f); assertTrue("$i : $v après $y", v >= y - 1e-5f); y = v }
        val l = reglagesQuartCercle(); assertEquals((JEUX_REGLAGE.size - 1) * 3, l.size); assertTrue(l.none { it.jeu == "f1" }); assertEquals(l.size, l.map { it.jeu + it.id }.distinct().size)
        for (r in l) { assertEquals(1, r.side); assertTrue(r.forme in 0..2); val p = pointsPlaces(r.formes!!, placeObjectif(r.base) + r.ajuste); assertEquals(p, CurvePoints.clean(p)); assertTrue("$p", p.any { it.first in 50..58 && it.second >= 95 }) }
        assertEquals("dav:tq_quart2", QuartCercle.regle("dav", 7)); assertTrue(QuartCercle.est("dav:tq_quart0")); assertFalse(QuartCercle.est("dav:base")); assertFalse(QuartCercle.est(null))
    }

    @Test
    fun seulementAvecLaBonneGachette() {
        assertFalse(QuartCercle.actif(0, true, true)); assertTrue(QuartCercle.actif(1, true, false)); assertFalse(QuartCercle.actif(1, false, true)); assertTrue(QuartCercle.actif(2, false, true)); assertFalse(QuartCercle.actif(3, false, false)); assertTrue(QuartCercle.actif(3, true, true))
    }
}

/** 5.49 : la file de L2 ne déborde plus. */
class FileL25490Test {
    private val note = listOf(RemiseL2(24, listOf(7, 7, 7)), RemiseL2(25, listOf(0, 0, null)), RemiseL2(26, listOf(3, 3, 3)), RemiseL2(27, listOf(4, 4, 4))); private val l2 = mapOf(24 to 1, 25 to 2, 26 to 5, 27 to 6)

    @Test
    fun leProfilJoueDAbordEtRienDInutile() {
        val e = HashMap<ToucheL2.Place, Int>(); for (n in note) for (p in 0..2) n.origines[p]?.let { e[ToucheL2.Place(p, n.palette)] = it }
        assertNull("rien de tenu, rien à écrire", ToucheL2.prochaine(note, emptyMap(), e, listOf(1), true)); val ordre = ArrayList<Pair<ToucheL2.Place, Int>>()
        while (true) { val x = ToucheL2.prochaine(note, l2, e, listOf(1, 0), true) ?: break; e[x.first] = x.second; ordre.add(x) }
        assertEquals(11, ordre.size); assertEquals(listOf(1, 1, 1, 1, 0, 0, 0, 0, 2, 2, 2), ordre.map { it.first.profil }); assertTrue("origine inconnue : pas touchée", ordre.none { it.first == ToucheL2.Place(2, 25) })
        assertEquals("remise d'une touche éteinte", ToucheL2.ETEINTE, ToucheL2.cible(ToucheL2.Place(0, 25), note, emptyMap()))
    }

    @Test
    fun desAppuisTresRapprochesNeSEmpilentPas() {
        // 200 appuis de 150 ms toutes les 300 ms, 40 ms par écriture, une réponse sur 50 perdue : tout finit remis, et chaque appui trouve une file presque vide
        val e = HashMap<ToucheL2.Place, Int>(); val manette = HashMap<ToucheL2.Place, Int>(); for (n in note) n.origines[0]?.let { e[ToucheL2.Place(0, n.palette)] = it; manette[ToucheL2.Place(0, n.palette)] = it }
        val route = ArrayDeque<Triple<ToucheL2.Place, Int, Int>>(); var n = 0; var pleine = 0; var libre = 0
        for (t in 0 until 62_000 step 10) { val tenue = t < 60_000 && t % 300 < 150; val v = if (tenue) l2 else emptyMap()
            if (route.isNotEmpty() && t >= route.first().third) { val (p, a, _) = route.removeFirst(); if (++n % 50 == 0) e.remove(p) else manette[p] = a }
            while (route.size < ToucheL2.EN_ROUTE) { val x = ToucheL2.prochaine(note, v, e, listOf(0), false) ?: break; e[x.first] = x.second; libre = maxOf(libre, t) + 40; route.addLast(Triple(x.first, x.second, libre)) }
            pleine = maxOf(pleine, route.size) }
        assertTrue(pleine <= ToucheL2.EN_ROUTE); for (r in note) r.origines[0]?.let { assertEquals("remise", it, manette[ToucheL2.Place(0, r.palette)]) }
    }
}

/** 5.50 : deux boutons d'un seul appui. */
class DeuxBoutons5500Test {
    @Test
    fun l2DevientLePremierBouton() {
        val l = listOf(RegleL2(24, 7)); assertEquals(listOf(24 to 7, 0x0a to 0x0c), ToucheL2.avecTenu(l, 0x0c).map { it.palette to it.action }); assertEquals(l, ToucheL2.avecTenu(l, 0)); assertTrue(ToucheL2.avecTenu(emptyList(), 0x0c).isEmpty())
        val v = ToucheL2.voulu(listOf(0, 1, 2), mapOf(2 to ToucheL2.avecTenu(l, 0x0c))); assertEquals(mapOf(24 to 7, 0x0a to 0x0c), v); assertTrue("une seule gâchette : L2 reste L2", ToucheL2.voulu(listOf(0), mapOf(2 to l)).isEmpty())
        val note = ToucheL2.lireRemises(ToucheL2.ecrireRemises(listOf(RemiseL2(24, listOf(3, 3, 3)), RemiseL2(0x0a, listOf(0x0a, 0x0a, 0x0a))))); assertEquals("L2 est remise après une coupure", 0x0a, ToucheL2.cible(ToucheL2.Place(1, 0x0a), note, emptyMap()))
        assertNull("jamais dans une règle enregistrée", ToucheL2.lire("10:12"))
    }

    @Test
    fun lEssaiSArreteSiL2Disparait() {
        var n = 0; repeat(3) { n = ToucheL2.clignote(80, n) }; assertEquals(3, n); assertEquals("un vrai lâcher remet à zéro", 0, ToucheL2.clignote(900, 2))
    }
}

/** 5.51 : la même astuce sur chaque gâchette. */
class DeuxBoutons5510Test {
    @Test
    fun chaqueGachetteDevientR1() {
        val trois = listOf(RegleL2(27, 6), RegleL2(24, 7), RegleL2(26, 5)); assertEquals(0x0a to 0x0c, ToucheL2.avecTenu(trois, 0x0c, 0).last().let { it.palette to it.action }); assertEquals(0x0d to 0x0c, ToucheL2.avecTenu(trois, 0x0c, 1).last().let { it.palette to it.action })
        val r2 = ToucheL2.voulu(listOf(1), mapOf(1 to ToucheL2.avecTenu(trois, 0x0c, 1))); assertEquals(mapOf(27 to 6, 24 to 7, 26 to 5, 0x0d to 0x0c), r2); assertFalse("L2 ne bouge pas avec R2 seule", 0x0a in r2)
        assertEquals(listOf("Triangle", "Rond", "Carré"), ToucheL2.TROIS.map { it.second }); for ((id, _) in ToucheL2.TROIS) assertTrue(id in Identifier.IDS); assertTrue(ToucheL2.TROIS.size <= ToucheL2.MAX)
    }
}

/** 5.52 : R2 lâchée, le stick droit reprend bien son réglage. */
class RetourQuart5520Test {
    @Test
    fun lEvolutionNeCoupePlusLesQuarts() {
        for (r in listOf("quarts de cercle", "fin des quarts de cercle", PREFIXE_REGLE + "fc24:tq_quart2")) assertFalse(r, declencheurCoupable(r)); assertTrue("les autres restent coupables", declencheurCoupable("relâchement de R2")); assertTrue(declencheurCoupable(PREFIXE_REGLE + "fc24:geste_rateautalonnade"))
        assertTrue(mutationsPossibles(mapOf("quarts de cercle" to intArrayOf(128, 127), PREFIXE_REGLE + "fc24:tq_quart2" to intArrayOf(129, 128)), emptySet()).isEmpty())
    }

    @Test
    fun leRetourViseLaBase() {
        assertEquals("fc24:geste_feintecorps", QuartCercle.retour(null, "fc24:geste_feintecorps", "fc24:act_changement", "fc24:base")); assertEquals("L2 encore tenue", "fc24:act_changement", QuartCercle.retour("fc24:act_changement", "fc24:geste_feintecorps", null, null))
        assertEquals("jamais un quart de cercle", "dav:base", QuartCercle.retour(null, null, "dav:tq_quart1", "dav:base")); assertNull(QuartCercle.retour(null, null, null, null)); assertEquals("un vrai lâcher de R2 en course courte", 0, ToucheL2.clignote(200, 2))
    }
}

/** 5.53 : un appui profond ne rend plus L2 invisible. */
class EchelleGachette5530Test {
    @Test
    fun unAppuiProfondNeCachePlusLesSuivants() {
        val e = EchelleGachette(); assertTrue("anti-rebond dès le premier appui", e.petite); repeat(3) { e.valeur(22); e.valeur(0) }; e.valeur(111); assertFalse(e.petite); e.valeur(0)
        assertTrue("juste après, on ne sait pas encore", e.valeur(22) < 0.35f); e.valeur(0); var vus = 0; repeat(12) { if (e.valeur(22) > 0.35f) vus++; e.valeur(0) }; assertEquals("avant : 0 sur 12", 12, vus)
    }

    @Test
    fun laCourseLongueGardeSaPrecision() {
        val e = EchelleGachette(); repeat(4) { e.valeur(255); e.valeur(0) }; assertEquals(30f / 255, e.valeur(30), 0.01f); assertEquals("un appui dosé reste dosé", 0.5f, e.valeur(128), 0.01f); assertFalse(e.petite); e.valeur(0)
        e.valeur(20); e.valeur(0); assertEquals("après un effleurement, un vrai appui reprend la bonne échelle", 100f / 255, e.valeur(100), 0.01f)
    }
}

/** 5.54 : combinaisons de FC 24. */
class CombinaisonsFc245540Test {
    @Test
    fun r1AvecLesQuatreBoutonsSansPerdreLeSprint() {
        for (g in 0..2) { assertEquals("les mêmes partout", TouchesPretes.de("fc24", 2).map { it.touche to it.action }, TouchesPretes.de("fc24", g).map { it.touche to it.action }); assertEquals("R1", TouchesPretes.TENUS["fc24" to g]) }
        val l = TouchesPretes.de("fc24", 2); assertEquals(setOf("Carré", "Triangle", "Croix", "Rond"), l.map { it.action }.toSet()); assertEquals("R1", TouchesPretes.TENUS["fc24" to 2]); assertEquals("tir enroulé", TouchesPretes.sens("fc24", 2, "Rond"))
        for ((c, b) in TouchesPretes.TENUS) { assertTrue(TouchesPretes.de(c.first, c.second).isNotEmpty()); assertTrue(b in BOUTONS_STANDARD) }
        val r = ToucheL2.avecTenu(listOf(RegleL2(24, 7)), 0x0c, 2); assertTrue("c'est L2 qui change, pas R2", r.any { it.palette == 0x0a } && r.none { it.palette == 0x0d })
    }
}

/** 5.55 : R1 sur chaque gâchette, sprint gardé avec les deux. */
class CombinaisonsPartout5550Test {
    @Test
    fun lesDeuxGachettesGardentLeSprint() {
        val l = listOf(RegleL2(24, 7)); val v = (0..2).associateWith { ToucheL2.avecTenu(l, 0x0c, it) }
        assertEquals(mapOf(24 to 7, 0x0a to 0x0c), ToucheL2.voulu(listOf(0), v)); assertEquals("R2 seule devient R1", mapOf(24 to 7, 0x0d to 0x0c), ToucheL2.voulu(listOf(1), v))
        for (o in listOf(listOf(0, 1, 2), listOf(1, 0, 2))) assertEquals("les deux : R2 redevient R2", mapOf(24 to 7, 0x0a to 0x0c), ToucheL2.voulu(o, v))
        assertEquals("sans troisième carte, rien ne change", 0x0c, ToucheL2.voulu(listOf(0, 1), v)[0x0d])
    }
}

/** 5.56 : stick droit poussé. */
class StickDroitTouches5560Test {
    @Test
    fun unCoupDePouceBrefNeChangeRien() {
        val s = StickPousse(); assertEquals(3, s.suivre(0.8f, 1000L)); assertEquals(0, s.suivre(0.9f, 1100L)); assertEquals(0, s.suivre(0.1f, 1120L)); assertEquals(0, s.suivre(0f, 1160L)); assertFalse(s.tenu)
        assertEquals(3, s.suivre(0.8f, 2000L)); assertEquals(1, s.suivre(0.8f, 2155L)); assertTrue(s.tenu)
        assertEquals("un creux au milieu du geste", 3, s.suivre(0.1f, 2300L)); assertEquals(0, s.suivre(0.6f, 2350L)); assertEquals(0, s.suivre(0.3f, 2700L)); assertTrue(s.tenu)
        assertEquals(3, s.suivre(0f, 3000L)); assertEquals(2, s.suivre(0f, 3155L)); assertFalse(s.tenu)
    }
    @Test
    fun laGachettePasseAuDessus() {
        val v = mapOf(0 to listOf(RegleL2(24, 7)), ToucheL2.STICK to listOf(RegleL2(24, 5), RegleL2(25, 6)))
        for (o in listOf(listOf(0, 3), listOf(3, 0))) assertEquals(mapOf(24 to 7, 25 to 6), ToucheL2.voulu(o, v))
        assertEquals("L2 lâchée, stick encore poussé", mapOf(24 to 5, 25 to 6), ToucheL2.voulu(listOf(3), v)); assertTrue(ToucheL2.voulu(emptyList(), v).isEmpty())
    }
    @Test
    fun chacunSaCarte() {
        assertEquals(4, (0..3).map { cleRegles(it, "dav") }.toSet().size); assertEquals(4, (0..3).map { cleTenu(it, "dav") }.toSet().size)
        assertTrue(TouchesPretes.de("f1", 3).isEmpty()); assertEquals(setOf("Carré", "Triangle", "Croix", "Rond"), TouchesPretes.de("fc24", 3).map { it.action }.toSet()); assertNull(TouchesPretes.sens("fc24", 3, "Rond")); assertNull("un stick ne devient pas un bouton", TouchesPretes.TENUS["fc24" to 3])
    }
}

/** 5.57 : R2 tenue légèrement. */
class LacherTouches5570Test {
    @Test
    fun plusLongSeulementAvecDesTouches() {
        assertEquals(ANTI_REBOND_MS, delaiLacher(false)); val d = delaiLacher(true); assertTrue(d > ANTI_REBOND_MS)
        assertFalse("creux de 450 ms sous le doigt", lacherConfirme(true, 1000L, 1450L, d)); assertTrue(lacherConfirme(true, 1000L, 1500L, d)); assertTrue("course longue : tout de suite", lacherConfirme(false, 0L, 1L, d))
    }
}

/** 5.59 : toutes les techniques de FC 24 au choix. */
class TechniquesFc245590Test {
    private val x = TechniquesFc24
    @Test
    fun leCatalogueSeTient() {
        assertEquals(x.TOUTES.size, x.TOUTES.map { it.groupe to it.nom }.toSet().size); assertEquals(x.GROUPES.toSet(), x.TOUTES.map { it.groupe }.toSet())
        for (t in x.TOUTES) { for (b in t.tenir + t.boutons) { assertTrue("${t.nom} : $b", b in t.touches); assertTrue(b in BOUTONS_STANDARD) }
            if (t.aPoser) { val p = x.places(t.tenir); assertTrue(t.nom, p.isNotEmpty()); for (q in p) assertEquals("${t.nom}, ${q.g}", t.tenir, if (t.tenir == setOf("L1") || t.tenir == setOf("R1")) q.tenir - "R2" else q.tenir) } }
    }
    @Test
    fun tirPuissant() {
        val p = x.places(setOf("L1", "R1")).single(); assertEquals(PlaceFc(2, "L1", "R1"), p)
        val seule = ToucheL2.avecTenus(listOf(RegleL2(24, 7)), 0x0c, 0, 0); val deux = ToucheL2.avecTenus(listOf(RegleL2(24, 7)), 0x09, 0x0c, 2)
        assertEquals(mapOf(24 to 7, 0x0a to 0x09, 0x0d to 0x0c), ToucheL2.voulu(listOf(0, 2), mapOf(0 to seule, 2 to deux)))
        assertEquals("L2 redevient L2 si la carte des deux n'en parle pas", mapOf(24 to 7, 0x0d to 0x0c), ToucheL2.voulu(listOf(0, 2), mapOf(0 to seule, 2 to ToucheL2.avecTenus(listOf(RegleL2(24, 7)), 0, 0x0c, 2))))
        assertEquals("un geste du stick : aucune palette", mapOf(0x0a to 0x09, 0x0d to 0x0c), ToucheL2.voulu(listOf(2), mapOf(2 to ToucheL2.avecTenus(emptyList(), 0x09, 0x0c, 2)))); assertTrue(ToucheL2.avecTenus(emptyList(), 0, 0, 2).isEmpty())
    }
    @Test
    fun lesPalettesSePlacent() {
        val codes = mapOf("P1" to 21, "P2" to 22, "P3" to 23, "P4" to 24); val a = mapOf("Rond" to 7, "Croix" to 8, "Carré" to 5, "Triangle" to 6, "R3" to 14); fun m(l: List<RegleL2>?) = l!!.associate { it.palette to it.action }
        assertEquals(mapOf(21 to 7), m(x.poser(listOf("Rond"), emptyList(), emptyMap(), codes, a))); assertEquals("celle qui fait déjà Rond", mapOf(23 to 7), m(x.poser(listOf("Rond"), emptyList(), mapOf(23 to 7), codes, a)))
        val quatre = x.poser(listOf("Rond", "Croix", "Carré", "Triangle"), emptyList(), emptyMap(), codes, a)!!; assertEquals(4, quatre.size); assertEquals("déjà là", m(quatre), m(x.poser(listOf("Croix"), quatre, emptyMap(), codes, a)))
        val r3 = m(x.poser(listOf("R3"), quatre, emptyMap(), codes, a)); assertEquals(4, r3.size); assertTrue(14 in r3.values); assertNull(x.poser(listOf("Rond"), emptyList(), emptyMap(), emptyMap(), a))
    }
    @Test
    fun leNomSuitLeRole() {
        assertEquals("tir enroulé, ou tacle appuyé", x.sens(setOf("R1"), "Rond")); assertEquals("avec le sprint", "tir piqué", x.sens(setOf("L1", "R2"), "Rond")); assertEquals("tir puissant", x.sens(setOf("L1", "R1"), "Rond")); assertEquals("tête à la demande", x.sens(setOf("L2", "R2"), "Rond")); assertNull(x.sens(setOf("R1"), "Haut"))
    }
}

/** 6.0 : stabilité. */
class Stabilite600Test {
    @Test
    fun uneErreurEstCompteeUneFois() {
        Erreurs.vider(); assertEquals("Aucune", Erreurs.texte()); repeat(50) { Erreurs.noter(erreur()) }
        val t = Erreurs.texte(); assertTrue(t, "50 fois" in t && "IllegalStateException" in t && "essai" in t); assertEquals(1, Regex("\\d+ fois").findAll(t).count()); Erreurs.vider()
    }
    private fun erreur() = IllegalStateException("essai")
    @Test
    fun laRepriseInsiste() {
        assertEquals(300L, Reprise.delai(1)); assertEquals(1_000L, Reprise.delai(2)); assertEquals(2_000L, Reprise.delai(3)); assertEquals(15_000L, Reprise.delai(6)); assertTrue(Reprise.encore(5)); assertFalse(Reprise.encore(Reprise.MAX))
        assertTrue("au moins 4 minutes", (1..Reprise.MAX).sumOf { Reprise.delai(it) } > 240_000L)
    }
    @Test
    fun chaqueReponseRetrouveSonEcriture() {
        for (d in listOf(ScufProtocol.parse(ScufProtocol.writeRemap(2, 0x18, 7))!!.second, ScufProtocol.parse(ScufProtocol.writeRemapOff(2, 0x18))!!.second)) { assertTrue(memeEcriture(d, 2, 0x18)); assertFalse(memeEcriture(d, 1, 0x18)); assertFalse(memeEcriture(d, 2, 0x19)) }
        assertFalse(memeEcriture(byteArrayOf(1, 0), 0, 1))
    }
    @Test
    fun leModeSombreNeCoupePasLaManette() {
        val m = java.io.File("src/main/AndroidManifest.xml").readText(); for (c in listOf("uiMode", "density", "fontScale", "keyboard|", "locale")) assertTrue(c, c in m)
        val a = java.io.File("src/main/java/com/vonmi/manetteconfig/MainActivity.kt").readText(); assertFalse("les réglages ne sont jamais effacés d'un coup", Regex("\"etat\", MODE_PRIVATE\\)\\.edit\\(\\)\\.clear").containsMatchIn(a))
    }
}

/** 6.1 : palettes inversées. */
class PalettesInversees610Test {
    @Test
    fun chaquePaletteGardeSonCode() {
        val m = mapOf("P1" to 0x18, "P2" to 0x19, "P3" to 0x1a, "P4" to 0x1b, "SAXG" to 0x15); val e = Identifier.ECHANGES.map { it.second }
        assertEquals(mapOf("P1" to 0x19, "P2" to 0x18, "P3" to 0x1b, "P4" to 0x1a, "SAXG" to 0x15), Identifier.echanger(m, e[0])); assertEquals("haut avec haut, bas avec bas", mapOf("P1" to 0x1b, "P2" to 0x1a, "P3" to 0x19, "P4" to 0x18, "SAXG" to 0x15), Identifier.echanger(m, e[1]))
        for (p in e) assertEquals("deux fois : comme avant", m, Identifier.echanger(Identifier.echanger(m, p), p))
        assertEquals("une palette pas encore identifiée", mapOf("P2" to 0x18), Identifier.echanger(mapOf("P1" to 0x18), e[0]))
    }
}

/** 6.2 : les techniques de NBA 2K26. */
class TechniquesNba620Test {
    @Test
    fun lesDeuxCataloguesSeTiennent() {
        for (x in CATALOGUES) { assertEquals(x.TOUTES.size, x.TOUTES.map { it.groupe to it.nom }.toSet().size); assertEquals(x.GROUPES.toSet(), x.TOUTES.map { it.groupe }.toSet()); assertTrue(x.defense in x.GROUPES)
            for (t in x.TOUTES) { for (b in t.tenir + t.boutons) { assertTrue("${t.nom} : $b", b in t.touches); assertTrue(b in BOUTONS_STANDARD) }
                if (t.aPoser) { assertTrue(t.nom, x.places(t.tenir).isNotEmpty()); val e = t.etapes(); assertTrue("${t.nom} : $e", e.count { it == null } >= t.boutons.size); assertEquals("${t.nom} : stick", "stick" in t.touches, e.any { it != null }) } } }
        assertNull(catalogueDe("f1")); assertTrue(TechniquesNba.TOUTES.size >= 55)
    }
    @Test
    fun lOrdreDesGestes() {
        fun n(x: CatalogueTechniques, nom: String) = x.TOUTES.first { it.nom == nom }.etapes()
        assertEquals("le stick d'abord", listOf("Stick gauche de côté ou en bas", null), n(TechniquesNba, "Petit saut et tir")); assertEquals(listOf(null, null), n(TechniquesNba, "Vrille avant le tir")); assertEquals(listOf<String?>(null), n(TechniquesNba, "Contre appuyé"))
        assertEquals(listOf(null, null, "Stick gauche"), n(TechniquesFc24, "1★ Tir feinté avec ouverture")); assertEquals(listOf<String?>("Stick droit en bas, puis sur le côté"), n(TechniquesFc24, "4★ Râteau vers le talon")); assertEquals(listOf(null, null), n(TechniquesFc24, "Centre au sol tendu"))
    }
    @Test
    fun leNomEnMatch() { assertEquals("dunk, ou contre appuyé".substringBefore(","), TechniquesNba.sens(setOf("R2"), "Carré")); assertEquals("contre appuyé", TechniquesNba.sens(setOf("R2"), "Triangle")); assertEquals("petit saut et tir, ou couper la passe au poste", TechniquesNba.sens(setOf("L2"), "Carré")) }
}

/** 6.3 : Dragon Age, The Witcher 3 et Horizon. */
class TechniquesAventure630Test {
    @Test
    fun lesJeuxSontLa() { assertEquals(listOf("fc24", "nba2k26", "dav", "w3", "horizon", "wolong", "banishers"), CATALOGUES.map { it.jeu }); for (x in CATALOGUES) assertTrue(JEUX_REGLAGE.any { it.id == x.jeu }) }
    @Test
    fun memesPlacesQueLesTouchesPretes() {
        for (x in listOf(TechniquesDav, TechniquesW3, TechniquesHorizon, TechniquesWoLong, TechniquesBanishers)) for (g in 0..1) for (p in TouchesPretes.de(x.jeu, g)) { assertEquals("${x.jeu} ${p.action}", p.touche, x.PLACES[p.action]); assertNotNull("${x.jeu} ${p.action}", x.sens(setOf(if (g == 0) "L2" else "R2"), p.action)) }
    }
    @Test
    fun lesNomsEnJeu() {
        assertEquals("aard, repousser", TechniquesW3.sens(setOf("R2"), "Croix")); assertEquals("flèche explosive", TechniquesDav.sens(setOf("R2"), "Carré")); assertEquals("compagnon 2, capacité 3", TechniquesDav.sens(setOf("L2"), "R1"))
        assertEquals("sursaut de bravoure", TechniquesHorizon.sens(setOf("L1"), "R1")); assertEquals("R2 seule ne tire plus", TechniquesDav.prix(PlaceFc(1, r2 = "L1"))); assertEquals("R2 seule ne sprinte plus", TechniquesFc24.prix(PlaceFc(1, r2 = "L1")))
    }
}

/** 6.4 : tout régler en un appui. */
class PackTechniques640Test {
    private val codes = linkedMapOf("P1" to 21, "P2" to 22, "P3" to 23, "P4" to 24, "SAXG" to 25, "SAXD" to 26, "G1" to 27, "G5" to 28)
    private val actions = BOUTONS_STANDARD.withIndex().associate { it.value to it.index + 1 }
    private fun pose(x: CatalogueTechniques, i: Int, c: Map<String, Int> = codes, base: Map<Int, Int?> = emptyMap()) = PackTechniques.poser(x, x.PACK[i].boutons, base, c, actions)
    private fun noms(p: PosePack) = p.regles.associate { r -> codes.entries.first { it.value == r.palette }.key to actions.entries.first { it.value == r.action }.key }
    @Test
    fun chaquePackTient() {
        for (x in CATALOGUES) for ((i, p) in x.PACK.withIndex()) { val r = pose(x, i); assertTrue(x.jeu, r.manque.isEmpty()); assertEquals(p.boutons.size, r.regles.map { it.palette }.toSet().size); assertTrue(p.classe == null || p.classe in x.CLASSES)
            if (x.jeu != "nba2k26") for (b in p.boutons) assertNotNull("${x.jeu} $b", x.sens(p.place.tenir, b, p.classe)) }
    }
    @Test
    fun lesPlaces() {
        assertEquals(mapOf("P1" to "Gauche", "P2" to "Haut", "P3" to "Bas", "P4" to "Droite", "SAXG" to "Carré", "SAXD" to "Croix", "G1" to "Rond", "G5" to "Triangle"), noms(pose(TechniquesDav, 0)))
        assertEquals("L2", noms(pose(TechniquesW3, 0))["SAXG"]); assertEquals("igni, feu", TechniquesW3.sens(setOf("R2"), "L2")); val h = noms(pose(TechniquesHorizon, 0)); assertEquals("Gauche", h["SAXG"]); assertFalse("l'esquive reste", "P1" in h)
        val quatre = pose(TechniquesDav, 0, codes.filterKeys { it.startsWith("P") }); assertEquals(4, quatre.regles.size); assertEquals("les compagnons restent sur les palettes", listOf("Carré", "Croix", "Rond", "Triangle"), quatre.manque)
    }
    @Test
    fun lesPalettesPartentDAbord() { assertEquals(listOf(22, 21, 0x0a, 25), PackTechniques.parImportance(listOf(RegleL2(25, 1), RegleL2(22, 1), RegleL2(21, 1), RegleL2(0x0a, 0x0c)), listOf(21, 22)).map { it.palette }) }
    @Test
    fun laListeCourte() {
        val x = TechniquesDav; val v = x.visibles(TechniquesDav.VOLEUR); assertTrue(TechniquesDav.VOLEUR in v && TechniquesDav.COMMUN in v); assertFalse(TechniquesDav.MAGE in v); assertEquals(x.GROUPES, x.visibles(null))
        assertEquals("déferlante de mort", x.sens(setOf("R2"), "Carré", TechniquesDav.MAGE)); for (c in CATALOGUES) for (g in c.GROUPES) { val l = c.liste(g).map { it.aPoser }; assertEquals("${c.jeu} $g", l.sortedDescending(), l) }
    }
}

/** 6.7 : les vrais codes des touches. */
class CodesTouches670Test {
    private val x = RetrouverTouche; private val t = (0x01..0x10).map { EntreeBouton(it, 1, it) }
    @Test
    fun chaqueToucheASonCode() {
        val avant = mapOf("P1" to 0x15, "P2" to 0x17, "P3" to 0x16, "P4" to 0x14, "SAXG" to 0x12, "SAXD" to 0x13, "G1" to 0x18, "G5" to 0x19); val r = x.ranger(avant)
        assertEquals("G5 était sur G2", mapOf(0x19 to 0x1c), x.deplaces(avant, r)); assertEquals(avant - "G5" + ("G5" to 0x1c), r); assertEquals("stable", r, x.ranger(r)); assertEquals(8, r.values.toSet().size)
        assertEquals("la dernière palette se déduit", 0x14, x.ranger(avant - "P4")["P4"]); val faux = x.ranger(mapOf("P1" to 0x1a, "P2" to 0x15, "P3" to 0x15)); assertEquals(0x15, faux["P2"]); assertFalse("P1" in faux || "P3" in faux); assertEquals(x.CONNUS, x.ranger(emptyMap()))
        assertTrue(x.CONNUS.values.none { it in x.CODES_FIXES || it in x.PALETTES })
    }
    @Test
    fun lesPalettesDUnAppui() {
        assertEquals(mapOf("P1" to 0x15, "P2" to 0x14, "P3" to 0x17, "P4" to 0x16), x.trier(mapOf("P1" to 1, "P2" to 0, "P3" to 3, "P4" to 2))); assertEquals("une sans réponse", 0x17, x.trier(mapOf("P1" to 1, "P2" to 0, "P3" to -1, "P4" to 2))["P3"])
        assertTrue("deux pareilles : pas assez sûr", x.trier(mapOf("P1" to 1, "P2" to 1, "P3" to 3, "P4" to 2)).size == 2); assertTrue(x.trier(mapOf("P1" to null, "P2" to -1)).isEmpty())
    }
    @Test
    fun lesReglagesSuivent() {
        assertEquals(listOf(0x1c to 6, 0x15 to 7), x.deplacer(listOf(RegleL2(0x19, 6), RegleL2(0x15, 7)), mapOf(0x19 to 0x1c)).map { it.palette to it.action }); assertTrue("rien sur une touche fixe", x.deplacer(listOf(RegleL2(0x1a, 6)), emptyMap()).isEmpty())
        assertEquals("échange", listOf(0x15 to 6, 0x14 to 7), x.deplacer(listOf(RegleL2(0x14, 6), RegleL2(0x15, 7)), mapOf(0x14 to 0x15, 0x15 to 0x14)).map { it.palette to it.action })
        assertTrue(x.changesNormaux(t).isEmpty()); assertEquals(listOf(2, 5), x.changesNormaux(t.map { if (it.entree == 2) EntreeBouton(2, 1, 1) else if (it.entree == 5) EntreeBouton(5, 0, null) else it })); assertTrue("G5" in PackTechniques.TOUCHES)
    }
}

/** 6.8 : les réglages de L2, R2 et du stick en tête. */
class TouchesEnTete680Test {
    @Test
    fun leResumeDitCeQuiEstRegle() {
        assertEquals("Rien de réglé pour ce jeu", resumeTouches(0, 0, 0)); assertEquals("L2 : 8 touches · L2 + R2 : 1 touche", resumeTouches(8, 0, 1))
    }
}

/** 6.9 : le dessin comme l'appli SCUF, et les palettes changées ailleurs. */
class PalettesScuf690Test {
    @Test
    fun leDessinSuitScuf() {
        val s = ScufLayout.SLOTS.getValue(0).associateBy { it.id }; val o = RetrouverTouche.ORDRE; assertEquals(RetrouverTouche.PALETTES.toSet(), o.values.toSet()); assertEquals(o + RetrouverTouche.CONNUS, RetrouverTouche.ranger(o))
        assertTrue("intérieures en haut", s.getValue("P2").ay < s.getValue("P1").ay && s.getValue("P3").ay < s.getValue("P4").ay); assertEquals("Palette gauche haute", s.getValue("P2").label)
    }
    @Test
    fun lesPalettesChangeesAilleursSeVoient() {
        val t = listOf(EntreeBouton(0x14, 1, 6), EntreeBouton(0x15, 1, 7), EntreeBouton(0x16, 1, 5), EntreeBouton(0x17, 0, null)); val voulu = mapOf(0x14 to 3, 0x15 to 7, 0x16 to 4, 0x17 to 8)
        assertEquals(mapOf(0x14 to 6, 0x16 to 5, 0x17 to 0), PalettesJeu.changees(t, voulu)); assertTrue(PalettesJeu.changees(t, voulu + PalettesJeu.changees(t, voulu)).isEmpty())
    }
}

/** 7.0 : G1 et G5 sans gâchette. */
class TouchesG700Test {
    private val x = TouchesG; private val a = BOUTONS_STANDARD.withIndex().associate { it.value to it.index + 1 }
    private fun ch(j: String, vararg p: String) = x.choisir(j, p.map { a.getValue(it) }.toSet(), a).associate { it.touche to it.action }
    @Test
    fun chaqueJeuASesTouches() {
        for (j in JEUX_REGLAGE) { val m = x.JEUX.getValue(j.id); assertTrue(m.keys.all { it in x.TOUCHES }); for ((k, l) in m) for ((b, s) in l) { assertTrue(b in BOUTONS_STANDARD); assertEquals(s, x.sens(j.id, k, b)) }
            val pal = PalettesJeu.JEUX[j.id].orEmpty().map { it.action }; val r = ch(j.id, "R3", "L3", *pal.toTypedArray()); assertTrue(j.id, r.values.none { it in pal } && r.values.distinct().size == r.size); assertEquals(j.id, if (j.id == "f1") 1 else 2, r.size) }
        assertFalse("volant libre", "G1" in x.JEUX.getValue("f1"))
    }
    @Test
    fun rienNeSeRepete() {
        assertEquals("palettes d'attaque", mapOf("G5" to "Droite", "G1" to "Bas"), ch("dav", "Rond", "Croix", "Carré", "Triangle")); assertEquals("potion et arme déjà sur les palettes", mapOf("G5" to "Gauche", "G1" to "Carré"), ch("dav", "Rond", "Croix", "Bas", "Droite"))
        assertEquals("G5 réglée à la main", listOf("G1"), x.choisir("dav", emptySet(), a, listOf("G1")).map { it.touche }); assertTrue(x.choisir("inconnu", emptySet(), a).isEmpty())
    }
}

/** 7.1 : stick gauche à fond. */
class StickGauche710Test {
    private val x = ToucheL2
    @Test
    fun marcherNeChangeRien() {
        val s = StickPousse(0.9f, 0.6f, 400L); assertEquals(0, s.suivre(0.8f, 1000L)); assertEquals(0, s.suivre(0.85f, 2000L)); assertFalse(s.tenu)
        assertEquals(3, s.suivre(1f, 3000L)); assertEquals(1, s.suivre(1f, 3155L)); assertEquals("demi-tour bref", 3, s.suivre(0.1f, 4000L)); assertEquals(0, s.suivre(0.2f, 4300L)); assertEquals(0, s.suivre(1f, 4350L)); assertTrue(s.tenu)
        assertEquals(3, s.suivre(0f, 5000L)); assertEquals(0, s.suivre(0f, 5200L)); assertEquals(2, s.suivre(0f, 5405L)); assertFalse(s.tenu)
    }
    @Test
    fun chacunSonTour() {
        val v = mapOf(0 to listOf(RegleL2(24, 1)), x.STICK to listOf(RegleL2(24, 2), RegleL2(25, 2)), x.GAUCHE to listOf(RegleL2(24, 3), RegleL2(25, 3), RegleL2(26, 3)))
        for (o in listOf(listOf(0, 3, 4), listOf(4, 3, 0), listOf(3, 0, 4))) assertEquals(mapOf(24 to 1, 25 to 2, 26 to 3), x.voulu(o, v)); assertEquals(mapOf(24 to 3, 25 to 3, 26 to 3), x.voulu(listOf(4), v))
        assertTrue("les sticks ne servent plus", x.TOUS.none { x.estStick(it) }); assertEquals(5, (0..4).map { cleRegles(it, "dav") }.toSet().size); assertEquals(5, (0..4).map { cleTenu(it, "dav") }.toSet().size); assertEquals(5, x.suivis.size)
        assertTrue(TouchesPretes.de("f1", x.GAUCHE).isEmpty()); assertEquals(4, TouchesPretes.de("dav", x.GAUCHE).size)
    }
}

/** 7.6 : la vraie courbe de L2 revient après la 7.4. */
class ReparationL2760Test {
    @Test
    fun seuleUneCourbeDeL2EstRemise() {
        fun t(p: Int, cote: Int) = ScufProtocol.frame(ScufProtocol.HDR_CMD, ScufProtocol.cmd(0x66, p, cote, 11, *(0..10).flatMap { listOf(it * 10, it * 9) }.toIntArray()))
        fun h(f: ByteArray) = ScufProtocol.hex(f).replace(" ", "")
        assertTrue(t(1, 0).contentEquals(AppuiStick.lireNote("1|" + h(t(1, 0)))!!)); assertNull("autre profil", AppuiStick.lireNote("2|" + h(t(1, 0)))); assertNull("R2", AppuiStick.lireNote("1|" + h(t(1, 1))))
        for (s in listOf(null, "", "1", "3|00", "1|zz", "1|0")) assertNull(AppuiStick.lireNote(s))
    }
}

/** 7.5 : la palette qui fait déjà l'action demandée. */
class PaletteOubliee750Test {
    private fun table(p: Int) = byteArrayOf(0x19, 0, 0, 0x50, 0, p.toByte(), 0x50, 0, 1, 0x16, 1, 5)
    @Test
    fun r2PasseAvantLeStick() {
        val r = RegleL2(0x16, 5); val t = listOf(table(0), table(1), table(2)); assertEquals("avant : oubliée", listOf<Int?>(null, null, null), ToucheL2.origines(t, r, emptyList()))
        assertEquals(listOf<Int?>(5, 5, 5), ToucheL2.origines(t, r, emptyList(), true)); assertEquals("lue pendant L2", listOf<Int?>(3, 3, 3), ToucheL2.origines(t, r, listOf(3, 3, 3), true))
        val v = mapOf(1 to listOf(r), ToucheL2.GAUCHE to listOf(RegleL2(0x16, 7))); val note = listOf(RemiseL2(0x16, listOf(5, 5, 5)))
        for (o in listOf(listOf(1, 4), listOf(4, 1))) assertEquals("en courant avec R2", 5, ToucheL2.cible(ToucheL2.Place(2, 0x16), note, ToucheL2.voulu(o, v)))
        assertEquals("R2 lâchée, il court encore", 7, ToucheL2.cible(ToucheL2.Place(2, 0x16), note, ToucheL2.voulu(listOf(4), v))); assertEquals(5, ToucheL2.cible(ToucheL2.Place(2, 0x16), note, emptyMap()))
    }
}

/** 7.7 : avec R2 tenue, la palette droite haute est toujours écrite. */
class PaletteForcee770Test {
    private val x = ToucheL2
    @Test
    fun rienNEstSuppose() {
        val l = listOf(RegleL2(0x14, 6), RegleL2(0x0d, 12)); val r = x.avecPalettes(l, mapOf(0x14 to 3, 0x16 to 5, 0x17 to 0, 0x18 to 2), listOf(0x14, 0x15, 0x16, 0x17))
        assertEquals("ajoutée à la fin, les réglées ne bougent pas", listOf(0x14 to 6, 0x0d to 12, 0x16 to 5), r.map { it.palette to it.action })
        val note = listOf(RemiseL2(0x14, listOf(3, 3, 3)), RemiseL2(0x0d, listOf(13, 13, 13)), RemiseL2(0x16, listOf(5, null, 5))); val f = x.aForcer(note, r); assertEquals(setOf(ToucheL2.Place(0, 0x16), ToucheL2.Place(2, 0x16)), f.toSet())
        val ecrit = HashMap<ToucheL2.Place, Int>(); for (n in note) for (p in 0..2) n.origines[p]?.let { ecrit[ToucheL2.Place(p, n.palette)] = it }; val v = x.voulu(listOf(1), mapOf(1 to r)); for (pl in f) ecrit.remove(pl)
        val faites = ArrayList<ToucheL2.Place>(); while (true) { val (pl, a) = x.prochaine(note, v, ecrit, listOf(2, 0), false) ?: break; ecrit[pl] = a; faites.add(pl) }
        assertTrue("écrite sur le profil joué", ToucheL2.Place(2, 0x16) in faites); assertNull(x.prochaine(note, v, ecrit, listOf(2, 0), false)); assertEquals("au lâcher, seules les changées reviennent", 0x14, x.prochaine(note, emptyMap(), ecrit, listOf(2), false)!!.first.touche)
    }
}

/** 7.8 : R2 dans FC 24, deux boutons d'un appui. */
class R2Fc780Test {
    private val a = BOUTONS_STANDARD.withIndex().associate { it.value to it.index + 1 }; private val c = RetrouverTouche.ORDRE; private val x = RemiseR2
    @Test
    fun lesDeuxBoutonsReviennent() {
        val n = x.regles(emptyList(), 0, c, a)!!; assertEquals(a["Carré"], n.first { it.palette == 0x17 }.action); assertEquals(4, n.map { it.palette }.toSet().size); assertNull("déjà réglée", x.regles(emptyList(), 12, c, a))
        val moi = listOf(RegleL2(0x16, a.getValue("Rond"))); assertEquals("son choix reste", moi, x.regles(moi, 0, c, a)); assertNull("un vrai autre réglage", x.regles(listOf(RegleL2(0x16, a.getValue("Haut"))), 0, c, a)); assertNull(x.regles(emptyList(), 0, emptyMap(), a))
    }
    @Test
    fun toutReglerGardeR2() { val p = TechniquesFc24.PACK; assertEquals(setOf(0, 1, 2), p.map { it.place.g }.toSet()); val r2 = p.first { it.place.g == 1 }; assertEquals("R1", r2.place.r2); assertTrue("Carré" in r2.boutons) }
}

/** 7.9 : un seul premier bouton par gâchette. */
class PremierBouton790Test {
    private val x = PremierBouton; private val l = listOf(RegleL2(0x16, 5), RegleL2(0x14, 6)); private val r1 = 12; private val l1 = 9
    @Test
    fun leJourDeNoel() {
        assertEquals("L1 + Croix sur la droite basse changeait la droite haute", listOf(0x16), x.touchees(l, r1, l1, listOf(0x14)).map { it.palette })
        assertTrue("même premier bouton", x.touchees(l, r1, r1, listOf(0x17)).isEmpty()); assertTrue("rien d'autre", x.touchees(l.take(1), r1, l1, listOf(0x16)).isEmpty()); assertEquals("R2 redevenue normale", 2, x.touchees(l, 0, r1, listOf(0x17)).size)
    }
    @Test
    fun lAutreGachette() {
        fun a(g: Int, t: Map<Int, Int>, n: Map<Int, Int>, p0: Set<Int> = emptySet(), p1: Set<Int> = emptySet()) = x.ailleurs(g, l1, t, n, listOf(0x14), p0, p1)
        assertEquals("L2 vide", 0, a(1, mapOf(0 to 0, 1 to r1), mapOf(0 to 0, 1 to 2))); assertEquals("L2 fait déjà L1", 0, a(1, mapOf(0 to l1, 1 to r1), mapOf(0 to 2, 1 to 2), setOf(0x16)))
        assertNull("la touche y sert déjà", a(1, mapOf(0 to l1, 1 to r1), mapOf(0 to 2, 1 to 2), setOf(0x14))); assertNull("L2 a un autre premier bouton", a(1, mapOf(0 to r1, 1 to r1), mapOf(0 to 2, 1 to 2))); assertNull("L2 a des touches simples", a(1, mapOf(0 to 0, 1 to r1), mapOf(0 to 3, 1 to 2)))
        assertEquals("depuis L2 + R2", 1, a(2, mapOf(0 to r1, 1 to 0), mapOf(0 to 2, 1 to 0)))
    }
}

/** 8.0 : les deux palettes du haut. */
class PalettesDuHaut800Test {
    private val x = RetrouverTouche
    @Test
    fun lEssaiDesFleches() {
        val fleche = { c: Int -> (c - 0x12) % 4 }
        assertEquals("muettes ensemble", fleche(0x13), fleche(x.ORDRE.getValue("P3"))); assertEquals("16 avait la flèche de SAX gauche, qui bougeait", fleche(0x12), fleche(x.ANCIEN.getValue("P3")))
        assertEquals(x.PALETTES.toSet(), x.ORDRE.values.toSet()); assertEquals(setOf("P2", "P3"), x.ORDRE.keys.filter { x.ORDRE[it] != x.ANCIEN[it] }.toSet())
    }
    @Test
    fun lesReglagesSuivent() {
        assertEquals(listOf(0x17 to 5, 0x16 to 8, 0x14 to 6), x.deplacer(listOf(RegleL2(0x16, 5), RegleL2(0x17, 8), RegleL2(0x14, 6)), x.INVERSER).map { it.palette to it.action })
        val prevu = mapOf(0x14 to 3, 0x15 to 7, 0x16 to 4, 0x17 to 8, 0x18 to 1); assertEquals(mapOf(0x14 to 3, 0x15 to 7, 0x17 to 4, 0x16 to 8, 0x18 to 2), x.inverserJeu(prevu + (0x18 to 2), prevu)); val moi = prevu + (0x16 to 5); assertEquals("choisies à la main", moi, x.inverserJeu(moi, prevu))
        assertEquals("23:5;22:8;20:6|12§23:7|0", x.inverserTexte("22:5;23:8;20:6|12§22:7|0")); assertEquals("20:22;122:1", x.inverserTexte("20:22;122:1"))
    }
    @Test
    fun lAppuiPassePartout() {
        val p = listOf(0x14, 0x15, 0x16, 0x17); val l = listOf(RegleL2(0x17, 5), RegleL2(0x0a, 9)); val d = ToucheL2.partout(l, p, p); assertEquals(setOf(0x14, 0x15, 0x16, 0x17), d.filter { it.action == 5 }.map { it.palette }.toSet()); assertEquals(5, d.size)
        assertEquals("celles qui servent au repos restent", setOf(0x17, 0x14), ToucheL2.partout(l, p, listOf(0x14)).filter { it.action == 5 }.map { it.palette }.toSet()); assertEquals("deux palettes réglées", 2, ToucheL2.partout(listOf(RegleL2(0x17, 5), RegleL2(0x16, 8)), p, p).size); assertEquals(1, ToucheL2.partout(listOf(RegleL2(0x12, 5)), p, p).size)
    }
    @Test
    fun lOrdreVuDansScuf() {
        val m = x.trier(mapOf("P2" to 0, "P3" to 1, "P1" to 2, "P4" to 3)); assertEquals(mapOf("P2" to 0x14, "P3" to 0x15, "P1" to 0x16, "P4" to 0x17), m); val vers = x.deplaces(x.ORDRE, x.ranger(m)); assertEquals("la droite haute garde son réglage", listOf(0x15 to 5), x.deplacer(listOf(RegleL2(0x17, 5)), vers).map { it.palette to it.action })
        val prevu = mapOf(0x14 to 3, 0x15 to 7, 0x16 to 8, 0x17 to 4, 0x18 to 1); val s = x.suivreJeu(prevu, prevu, vers); assertEquals(4, s[0x15]); assertEquals(1, s[0x18]); val moi = prevu + (0x17 to 5); assertEquals("choisies en les essayant", moi, x.suivreJeu(moi, prevu, vers))
    }
}

class CourseGachettes820Test {
    private fun fin(p: List<Pair<Int, Int>>) = p.first { it.second >= 98 }.first
    @Test
    fun toutesLesGachettesSontRallongees() {
        for (r in REGLAGES_GACHETTES) { val pf = r.profil ?: continue; if (pf.course > 100 || pf.course == CurvePoints.LONGUE || pf.course == CurvePoints.ULTRA_LONGUE) continue
            val couches = listOf(pointsPlaces(pf.formes, 0), CurvePoints.travel(pf.course))
            val p = CurvePoints.adapter(CurvePoints.courbeContinue(couches, false), CurvePoints.compose(couches[0], couches[1]))
            for ((v, _) in CourseGachettes.CHOIX) { val l = CourseGachettes.rallonger(p, v)
                assertEquals("${r.id} $v", 11, l.size)
                assertTrue("${r.id} $v : points croissants", l.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second })
                assertTrue("${r.id} $v : 100 % à ${fin(l)}", fin(l) >= v)
                if (v == 0 || fin(p) >= v) assertEquals("${r.id} $v : pas touchée", p, l) else assertEquals("${r.id} $v", v, fin(l)) } }
    }
    @Test
    fun laFormeReste() {
        val l = CourseGachettes.rallonger(CurvePoints.travel(25), 50)
        assertEquals(50, fin(l)); assertEquals(60, l.first { it.first == 30 }.second)
        assertEquals("déjà longue", CurvePoints.travel(100), CourseGachettes.rallonger(CurvePoints.travel(100), 88))
        assertTrue("R2 à fond envoie 244 sur 255", CourseGachettes.CHOIX.maxOf { it.first } < 244 * 100 / 255)
    }
}

class CourseCourte830Test {
    private fun appui(d: DetecteurCourse, pic: Int, t: Long, duree: Long): Boolean {
        val a = d.noter(pic, t); val b = d.noter(pic, t + duree - 1); val c = d.noter(0, t + duree)
        return a || b || c
    }
    @Test
    fun lInterrupteurEstReconnu() {
        val d = DetecteurCourse(false)
        assertTrue("111 forcé en course courte ne compte pas", !appui(d, 111, 0, 400) && !d.longue)
        assertTrue(appui(d, 244, 1000, 400)); assertTrue(d.longue)
        assertTrue("un effleurement ne compte pas", !appui(d, 12, 2000, 80) && !appui(d, 12, 3000, 80) && !appui(d, 12, 4000, 80)); assertTrue(d.longue)
        for (k in 0..1) assertTrue("23.9 : deux petits appuis ne suffisent pas", !appui(d, 9, 5000L + k * 450, 100)); assertTrue(d.longue); assertTrue(appui(d, 9, 6900, 80 + 300)); assertTrue(!d.longue)
        assertTrue(appui(d, 200, 7400, 400)); assertTrue(!appui(d, 9, 8000, 400)); assertTrue("un vrai appui remet à zéro", !appui(d, 90, 9000, 400) && !appui(d, 9, 10000, 400)); assertTrue(d.longue)
    }
}

class CourseSticks850Test {
    @Test
    fun toutesLesCourbesPassent() {
        for (c in COURBES) for (sens in listOf(100, 120)) for (v in CourseSticks.CHOIX) {
            val p = CurvePoints.compose(pointsPlaces(listOf(c), 0), CurvePoints.sensitivity(sens)); val l = CourseGachettes.rallonger(p, v)
            assertEquals(11, l.size); assertTrue("$c $v : points croissants", l.zipWithNext().all { (a, b) -> b.first > a.first })
            val i = p.indexOfFirst { it.second >= 98 }; if (v == 0 || i == 10 || p[i].first >= v) assertEquals("$c $v : pas touchée", p, l) else assertEquals("$c $v", v, l.first { it.second >= 98 }.first)
        }
    }
    @Test
    fun lesCourbesAFondGardentLeurCourse() {
        assertTrue(CourseSticks.aFond("fc24:tq_arretlarge", emptyList())); assertTrue(CourseSticks.aFond("nba2k26:tir_dunk", listOf("nba2k26:tir_dunk")))
        assertTrue(!CourseSticks.aFond("fc24:tq_courbelarge", listOf("fc24:tq_arretlarge"))); assertTrue(!CourseSticks.aFond(null, emptyList()))
    }
}

class DegresSticks870Test {
    @Test
    fun degresEtPourcentages() {
        val c = CourseSticks; assertEquals("chaque demi-degré est distinct", c.CHOIX.size, c.CHOIX.toSet().size)
        for (d in c.DEMIS) assertEquals(d, c.demiDe(c.pourcent(d)))
        assertEquals("21° (91 %)", c.texte(c.DEFAUT)); assertEquals("16,5°", c.texteDegres(33)); assertTrue(c.CHOIX.max() < 98)
    }
}

class AnglesSticks880Test {
    private val x = AnglesSticks
    @Test
    fun chaqueAngleTombeJuste() {
        for (c in COURBES) { val p = CourseGachettes.rallonger(pointsPlaces(listOf(c), 0), 91)
            for (a in x.COURBE) for (d in a.demis) { val v = CourseSticks.pourcent(d); val r = x.deplacer(p, mapOf(a.sortie to v))
                assertEquals("$c ${a.id} $d", 11, r.size); assertTrue("$c ${a.id} $d", r.zipWithNext().all { (m, n) -> n.first > m.first && n.second >= m.second })
                assertEquals("$c ${a.id} $d", v.toFloat(), x.position(r, a.sortie), 1.01f) } }
    }
    @Test
    fun lesTroisEnsembleEtLeDesordre() {
        val p = CourseGachettes.rallonger(pointsPlaces(listOf(Curve.LARGE), 0), 91)
        val r = x.deplacer(p, mapOf(25 to 20, 50 to 45, 75 to 70)); assertEquals(20f, x.position(r, 25), 1.01f); assertEquals(45f, x.position(r, 50), 1.01f); assertEquals(70f, x.position(r, 75), 1.01f)
        val m = x.deplacer(p, mapOf(25 to 50, 50 to 20, 75 to 87)); assertTrue(m.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second }); assertTrue(x.position(m, 25) < x.position(m, 50))
        assertEquals("rien de choisi, rien ne change", p, x.deplacer(p, emptyMap()))
    }
    @Test
    fun leRetour() {
        for (c in listOf(Curve.ARRET_LARGE, Curve.ARRET_NET, Curve.ARRET_NET_VIF)) for (d in x.RETOUR.demis) {
            val v = CourseSticks.pourcent(d); assertEquals("$c $d", v.toFloat(), x.position(x.deplacer(pointsPlaces(listOf(c), 0), mapOf(98 to v)), 98), 1.01f) }
    }
}

class DegresFoot890Test {
    @Test
    fun chaquePrereglageTombeJuste() {
        for (c in COURBES) for (d in DegresFoot.JEUX.flatMap { j -> DegresFoot.tous(j, 0) + DegresFoot.tous(j, 1) }.filter { it.demis.isNotEmpty() }) { val r = DegresFoot.appliquer(d)
            assertTrue("$c ${d.id}", r.size == 11 && r.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second })
            for ((y, demi) in d.demis) assertEquals("$c ${d.id} $y", CourseSticks.pourcent(demi).toFloat(), AnglesSticks.position(r, y), 1.01f) }
    }
    @Test
    fun chaqueJeuLesSiens() {
        assertEquals("fc24", DegresFoot.jeuDe("fc24:geste_pivot")); assertEquals("nba2k26", DegresFoot.jeuDe("nba2k26:tir_dunk__fin")); assertEquals("got", DegresFoot.jeuDe("got:tq_sprint")); assertEquals(null, DegresFoot.jeuDe("dome:tq_sprint")); assertEquals(null, DegresFoot.jeuDe(null))
        assertEquals("5,5° · 11,5° · 18,5° · 20°", DegresFoot.degres(DegresFoot.tous("fc24", 0)[0])); assertEquals("4° · 9° · 14° · 18°", DegresFoot.degres(DegresFoot.tous("fc24", 1)[0]))
        assertTrue(DegresFoot.trouver("gestes", "fc24", 0) == null); assertTrue(DegresFoot.trouver("lointain", "fc24", 1) == null)
        assertEquals("une clé par jeu et par stick", 24, DegresFoot.JEUX.flatMap { g -> (0..1).map { DegresFoot.cle(g, it) } }.toSet().size)
    }
    @Test
    fun automatiqueDans2K26() {
        val d = DegresFoot; fun c(t: String) = d.pourTechnique("nba2k26:$t").id
        for (t in listOf("tir_ultraprecis__fin", "tir_logo", "tir_lancerfranc")) assertEquals(t, "lointain", c(t))
        for (t in listOf("tir_suspension__fin", "tir_fadeaway", "tir_stepback", "tir_spinfade", "tir_poste", "c_nbapostes")) assertEquals(t, "mi", c(t))
        for (t in listOf("tir_dunk__fin", "tir_dunkposte", "tir_layup", "tir_eurostepdiag", "tir_flotteurarc", "tir_reverse")) assertEquals(t, "finisseur", c(t))
        for (t in listOf("nba_crossover", "nba_stepback", "tir_hesitation", "tir_pumpfake", "tir_prephop")) assertEquals(t, "chevilles", c(t))
    }
}

class DegresTousLesJeux920Test {
    @Test
    fun lesDixJeux() {
        assertEquals(JEUX_REGLAGE.map { it.id }.toSet(), DegresFoot.JEUX.toSet())
        for (j in DegresFoot.JEUX) for (s in 0..1) { val l = DegresFoot.tous(j, s); assertTrue("$j $s", l.size >= 3); assertEquals("$j $s", l.size, l.map { it.id }.toSet().size)
            for (p in l.filter { it.demis.isNotEmpty() }) { assertEquals(listOf(25, 50, 75, 98), p.demis.keys.toList()); assertTrue("$j ${p.id}", p.demis.values.zipWithNext().all { (a, b) -> b - a >= 3 }) } }
    }
    @Test
    fun automatiqueSuitLaTechnique() {
        for (t in TECHNIQUES_JEUX.filter { it.element < 2 && it.jeu !in listOf("fc24", "nba2k26") }) {
            val p = DegresFoot.pourClasse(t.jeu, t.element, "${t.jeu}:${t.id}", t.base)
            if ("stabilisee" in t.id) assertEquals(t.id, null, p) else assertEquals("${t.jeu} ${t.id}", when (t.base) { "precis" -> "doux"; "reactif" -> "vif"; else -> "calme" }, p?.id)
        }
        assertTrue("l'arc est plus fin que la caméra", DegresFoot.tous("horizon", 1).first { it.id == "doux" }.demis.getValue(50) > DegresFoot.tous("horizon", 1).first { it.id == "calme" }.demis.getValue(50))
    }
}

class AnglesGachettes930Test {
    private val g = AnglesGachettes
    private fun courbes(): List<Pair<String, List<Pair<Int, Int>>>> = REGLAGES_GACHETTES.mapNotNull { r -> r.profil?.takeIf { it.course <= 100 && it.course != CurvePoints.LONGUE && it.course != CurvePoints.ULTRA_LONGUE }?.let { pf ->
        val c = listOf(pointsPlaces(pf.formes, 0), CurvePoints.travel(pf.course)); r.id to CourseGachettes.rallonger(CurvePoints.adapter(CurvePoints.courbeContinue(c, false), CurvePoints.compose(c[0], c[1])), 50) } }
    private fun saine(n: String, p: List<Pair<Int, Int>>) { assertEquals(n, 11, p.size); assertTrue(n, p.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second }) }
    @Test
    fun chaqueAngleTombeJuste() {
        for ((n, p) in courbes()) for (a in g.COURBE) for (d in a.demis) { val v = g.pourcent(d); val r = AnglesSticks.deplacer(p, mapOf(a.sortie to v)); saine("$n ${a.id} $d", r)
            assertEquals("$n ${a.id} $d", v.toFloat(), AnglesSticks.position(r, a.sortie), 1.01f) }
    }
    @Test
    fun leDepart() {
        for ((n, p) in courbes()) for (d in g.DEPART.demis) { val v = g.pourcent(d); val r = g.retarder(p, v); saine("$n $d", r)
            val q = Math.round(AnglesSticks.position(p, 25)); if (q - 3 >= 1) { assertEquals("$n $d : rien avant", 0, CurvePoints.at(r, minOf(v, q - 3))); assertEquals("$n $d : le quart reste", q.toFloat(), AnglesSticks.position(r, 25), 1.6f) }
            assertEquals("$n $d : le maximum reste", AnglesSticks.position(p, 98), AnglesSticks.position(r, 98), 1.6f) }
    }
    @Test
    fun leRetourEtLesBornes() {
        for (d in g.RETOUR.demis) { assertTrue(g.pourcent(d) < NET_COURSE_MIN); assertEquals(g.pourcent(d).toFloat(), AnglesSticks.position(AnglesSticks.deplacer(pointsPlaces(listOf(Curve.FLECHE_NETTE), 0), mapOf(98 to g.pourcent(d))), 98), 1.01f) }
        assertEquals(88, g.pourcent(g.MAXIMUM.demis.last)); assertEquals("10° (50 %)", g.texte(20)); assertTrue(g.RETOUR !in g.tous(0) && g.RETOUR in g.tous(1))
    }
}

class Symbiose940Test {
    private val x = Symbiose
    @Test
    fun chaqueJeuASesAccords() {
        assertEquals(DegresFoot.JEUX.toSet(), x.JEUX.keys)
        for ((j, l) in x.JEUX) { assertTrue(j, l.size >= 3 && l[0].id == "complet"); assertEquals(j, l.size, l.map { it.id }.toSet().size)
            assertEquals("$j : le premier garde les sticks en place", DegresFoot.tous(j, 0)[0].id to DegresFoot.tous(j, 1)[0].id, l[0].gauche to l[0].droit)
            for (a in l) { assertTrue("$j ${a.id}", DegresFoot.trouver(a.gauche, j, 0) != null && DegresFoot.trouver(a.droit, j, 1) != null)
                assertEquals("$j ${a.id} : reconnue", a.id, x.reconnaitre(j, a.gauche, a.droit, a, a, List(4) { a })?.id) } }
        assertEquals("un morceau changé", null, x.reconnaitre("fc24", "deux", "gestes", x.trouver("fc24", "complet"), null, List(4) { x.trouver("fc24", "complet") }))
    }
    @Test
    fun lesNuancesTombentJuste() {
        val maps = x.JEUX.values.flatten().flatMap { listOf(it.l2, it.r2) }.toSet()
        for (r in REGLAGES_GACHETTES) { val pf = r.profil ?: continue; if (pf.course > 100 || pf.course == CurvePoints.LONGUE || pf.course == CurvePoints.ULTRA_LONGUE) continue
            val c = listOf(pointsPlaces(pf.formes, 0), CurvePoints.travel(pf.course)); val p = CurvePoints.adapter(CurvePoints.courbeContinue(c, false), CurvePoints.compose(c[0], c[1]))
            for (m in maps) for (o in listOf("precis", "equilibre", "reactif", "fond")) { val n = x.enPourcent(x.nuance(m, o)); val q = AnglesSticks.deplacer(p, n)
                assertTrue("${r.id} $n $q", q.size == 11 && q.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second })
                for ((y, v) in n) assertEquals("${r.id} $y $n", v.toFloat(), AnglesSticks.position(q, y), 1.01f) } }
        assertEquals("la F1 garde les mêmes pédales", x.PEDALE, x.nuance(x.PEDALE, "precis"))
    }
}

class SymbioseCourte950Test {
    private val x = Symbiose
    @Test
    fun toutTientDansLaCourseCourte() {
        val maps = x.JEUX.values.flatten().flatMap { listOf(it.l2, it.r2) }.toSet()
        for (m in maps) for (o in listOf("precis", "equilibre", "reactif", "fond", null)) for (s in 0..1) { val c = x.courbeCourte(s, m, o)
            assertEquals("$c", c, CurvePoints.clean(c)); val plein = c.first { it.second == 100 }.first
            assertTrue("$c : atteint avec le plus petit appui à fond vu", plein <= (if (s == 0) 14 else 8) * 100 / 255) }
        assertTrue("souple se dose, vive non", x.courbeCourte(1, x.SOUPLE, "equilibre")[1].second < x.courbeCourte(1, x.VIVE, "equilibre")[1].second)
    }
    @Test
    fun departsEtRetoursPossibles() {
        for ((j, l) in x.JEUX) for (a in l) for (i in 0..3) { val d = x.depart(j, a, i); val r = x.retour(a, i)
            assertTrue("$j ${a.id} $i", d == 0 || d in (if (i < 2) AnglesSticks.DEPART.demis else AnglesGachettes.DEPART.demis)); assertTrue("$j ${a.id} $i", r == 0 || r in (if (i < 2) AnglesSticks.RETOUR.demis else AnglesGachettes.RETOUR.demis)) }
    }
}

class MoinsDEcritures960Test {
    @Test
    fun uneCourbeParPrereglage() {
        val x = DegresFoot; val auto = x.tous("nba2k26", 1).filter { it.demis.isNotEmpty() }
        assertEquals("quatre courbes pour tous les gestes de 2K26", 4, auto.map { x.appliquer(it) }.toSet().size)
        val maps = Symbiose.JEUX.values.flatten().flatMap { listOf(it.l2, it.r2) }.toSet().flatMap { m -> listOf("precis", "equilibre", "reactif").map { Symbiose.enPourcent(Symbiose.nuance(m, it)) } } +
            x.JEUX.flatMap { j -> (0..1).flatMap { x.tous(j, it) } }.filter { it.demis.isNotEmpty() }.map { p -> p.demis.mapValues { CourseSticks.pourcent(it.value) } }
        for (m in maps) { val c = AnglesSticks.parAngles(m); assertEquals("$m $c", c, CurvePoints.clean(c)); for ((y, v) in m) assertEquals("$m $c", v.toFloat(), AnglesSticks.position(c, y), 1.01f) }
    }
    @Test
    fun lInterrupteurVu() {
        val d = DetecteurCourse(false); assertTrue(!d.vue); d.noter(9, 0); d.noter(0, 400); assertTrue(!d.vue); d.noter(9, 1000); d.noter(0, 1400); assertTrue("courte, vue", d.vue && !d.longue)
        val l = DetecteurCourse(false); l.noter(240, 0); assertTrue(l.vue && l.longue)
    }
}

class Reperes970Test {
    private val r = Reperes
    @Test
    fun leGesteEtLeFond() {
        assertEquals("casseur de chevilles", 73, r.coup(70, 83)); assertEquals("jamais plus tard qu'avant", 83, r.coup(89, 83)); assertEquals("sans préréglage", 83, r.coup(null, 83)); assertEquals(65, r.coup(50, 83))
        assertEquals(0.90f, r.fond(null, 0.90f), 0.001f); assertEquals(0.84f, r.fond(70, 0.90f), 0.001f); assertEquals(0.90f, r.fond(91, 0.90f), 0.001f)
        for (j in DegresFoot.JEUX) for (p in DegresFoot.tous(j, 1).filter { it.demis.isNotEmpty() }) { val m = CourseSticks.pourcent(p.demis.getValue(98)); val s = r.coup(m, 83); assertTrue("$j ${p.id}", s in 65..83 && (s > m || s == 83)) }
    }
    @Test
    fun leRetourResteSousLeFond() {
        for ((j, l) in Symbiose.JEUX) for (a in l) for (i in 0..1) assertTrue("$j ${a.id} : la courbe de retour est au maximum quand elle se pose", CourseSticks.pourcent(Symbiose.retour(a, i)) < r.FOND_MIN)
    }
    @Test
    fun laMiCourse() {
        for (a in Symbiose.JEUX.values.flatten()) for (s in 0..1) { val p = Symbiose.enPourcent(a.gachette(s)); val (b, h) = r.mi(p); assertTrue(a.id, b < p.getValue(50) && h > p.getValue(75) && h < p.getValue(98)) }
    }
}

class ConseilCourse980Test {
    @Test
    fun seulementQuandIlFautDoser() {
        val x = Symbiose; val passes = x.trouver("fc24", "passes")
        assertTrue(x.conseil("fc24", passes, 1, true)!!.contains("doser le sprint")); assertEquals("L2 peut rester courte", null, x.conseil("fc24", passes, 0, true))
        assertEquals("déjà longue", null, x.conseil("fc24", passes, 1, false)); assertEquals(null, x.conseil("fc24", x.trouver("fc24", "attaque"), 1, true)); assertEquals("sans symbiose", null, x.conseil("fc24", null, 1, true))
        for (a in x.JEUX.getValue("f1")) for (s in 0..1) assertTrue(a.id, x.conseil("f1", a, s, true) != null)
    }
}

class DoserLeSprint990Test {
    @Test
    fun leLacherNetAttendLeMaximum() {
        assertEquals("sans symbiose", NET_COURSE_MIN, netMinimum(null)); assertEquals("jamais avant 45 %", NET_COURSE_MIN, netMinimum(38)); assertEquals(70, netMinimum(70))
        val r2 = Symbiose.trouver("fc24", "passes")!!.r2
        for (o in listOf("precis", "equilibre", "reactif", "fond", null)) assertEquals("Jeu de passes : 70 % pour toutes les techniques", 70, Symbiose.enPourcent(Symbiose.nuance(r2, o))[98])
    }
    @Test
    fun lesCourbesDuGesteRestent() {
        val d = DegresFoot
        for (j in DepartOr.JEUX) assertTrue(d.gardeSaCourbe(DepartOr.cle(j)))
        for (r in reglagesQuartCercle()) assertTrue(r.id, d.gardeSaCourbe("${r.jeu}:${r.id}"))
        assertTrue(!d.gardeSaCourbe("fc24:tq_large") && !d.gardeSaCourbe("nba2k26:tir_dunk__fin") && !d.gardeSaCourbe(null))
    }
}

class MonPouce1000Test {
    @Test
    fun leMaximumEtLeDosage() {
        val fond = mapOf("fc24" to 87, "nba2k26" to 82, "dav" to 84); val dose = mapOf("fc24" to (58 to 72), "nba2k26" to (61 to 72), "dav" to (49 to 69))
        for ((j, p) in DegresFoot.POUCE) { assertEquals(j, fond.getValue(j).toFloat(), CourseSticks.pourcent(p.demis.getValue(98)).toFloat(), 1.5f)
            val c = DegresFoot.appliquer(p); assertEquals(j, c, CurvePoints.clean(c)); val (a, b) = dose.getValue(j); val pente = (CurvePoints.at(c, b) - CurvePoints.at(c, a)).toFloat() / (b - a)
            assertTrue("$j : plus fin qu'une ligne droite là où il dose ($pente, $c)", pente <= 1f); assertEquals(j, "pouce", Symbiose.de(j)[0].gauche); assertTrue(j, DegresFoot.tous(j, 1).none { it.id == "pouce" }) }
    }
}

class PouceAuto1010Test {
    private val x = MonPouce
    private fun h(vararg v: Pair<Int, Long>) = LongArray(101).also { a -> v.forEach { (i, n) -> a[i] = n } }
    @Test
    fun laMesureTrieFondEtDosage() {
        val m = MesureDegres(true); var t = 1000L
        repeat(100) { m.noter(0.95f, t); t += 15 }; repeat(20) { m.noter(0f, t); t += 15 }; repeat(100) { m.noter(0.6f, t); t += 15 }; repeat(5) { m.noter(0f, t); t += 15 }; repeat(12) { m.noter(1f, t); t += 15 }
        assertTrue("à fond ${m.plein[95]}", m.plein[95] in 1200L..1450L); assertEquals("une pointe brève ne compte pas", 0L, m.plein[100]); assertTrue(m.dose[60] in 1200L..1500L)
        val r = MesureDegres(true).apply { lire(m.ecrire()) }; assertEquals(m.plein.toList(), r.plein.toList()); assertEquals(m.dose.toList(), r.dose.toList()); assertEquals(m.actif, r.actif)
        val g = MesureDegres(false); t = 1000L; repeat(3) { repeat(40) { g.noter(0.62f, t); t += 15 }; repeat(10) { g.noter(0f, t); t += 15 } }; assertEquals("un appui tenu compte une fois", 3L, g.plein[62]); assertEquals(3L, g.plein.sum())
    }
    @Test
    fun lesDegresCalcules() {
        val l = x.stick(h(80 to 40L, 87 to 100L, 95 to 860L), h(50 to 6000L, 58 to 6000L, 65 to 8000L, 72 to 8000L))
        assertEquals("maximum atteint 95 % du temps ($l)", 40, l[3]); assertTrue("$l", l.zipWithNext().all { (a, b) -> b - a >= 3 })
        val c = DegresFoot.appliquer(DegresFoot.Prereglage("pouce", "", "", x.carte(l))); assertTrue("fin là où il dose : $c", CurvePoints.at(c, 72) - CurvePoints.at(c, 58) <= 14)
        for (p in 60..100 step 5) for ((a, b) in listOf(30 to 50, 45 to 74, 70 to 74)) { val d = x.stick(h(p to 1000L), h(a to 15_000L, b to 15_000L)); assertTrue("$p $a $b $d", d.zipWithNext().all { (u, v) -> v - u >= 3 } && d[3] in 32..43 && x.lire(d.joinToString(",")) == d) }
        for (p in 5..100 step 5) { val g = x.gachette(h(p to 60L)); assertTrue("$p $g", g.zipWithNext().all { (u, v) -> v - u >= 3 } && g[3] in 16..35) }
        assertEquals(null, x.lire("4,3,2,1")); assertEquals(null, x.lire(null))
    }
    @Test
    fun leMaximumSuitSansDepasser() {
        assertEquals(0, x.baisse(h(90 to 100L), 40)); assertTrue(x.baisse(h(83 to 100L), 40) in 1..2); assertEquals(x.BAISSE_MAX, x.baisse(h(76 to 100L), 40))
        for (p in DegresFoot.POUCE.values) for (b in 0..x.BAISSE_MAX) { val d = x.avancer(p.demis, b); assertEquals(p.demis.getValue(98) - b, d[98]); assertTrue("$d", d.values.zipWithNext().all { (u, v) -> v > u }) }
        assertTrue(!x.change(listOf(11, 23, 37, 40), mapOf(25 to 11, 50 to 22, 75 to 36, 98 to 41))); assertTrue(x.change(listOf(11, 23, 37, 40), null)); assertTrue(x.change(listOf(11, 23, 37, 40), mapOf(25 to 11, 50 to 23, 75 to 37, 98 to 43)))
    }
    @Test
    fun laPremiereSymbioseGardeSonNom() {
        val c = Symbiose.trouver("w3", "complet")!!; assertEquals("complet", Symbiose.reconnaitre("w3", "pouce", "auto", c, c, List(4) { c })?.id); assertEquals(null, Symbiose.trouver("w3", Symbiose.DOIGT))
        MonPouce.doigts["w3_1"] = mapOf(25 to 6, 50 to 12, 75 to 18, 98 to 24); val g = Symbiose.trouver("w3", Symbiose.DOIGT)!!; assertEquals(24, g.r2[98]); assertEquals(c.l2, g.l2); assertTrue(Symbiose.dose(g.r2)); assertEquals("complet", Symbiose.reconnaitre("w3", "auto", "auto", c, g, List(4) { c })?.id); MonPouce.doigts.clear()
    }
}

class TroisBoutons1020Test {
    @Test
    fun troisBoutonsPartentEnsemble() {
        val x = TroisBoutons; val n = x.regles(listOf(RegleL2(0x10 + 1, 1)), 0x15, 3)!!
        val v = ToucheL2.voulu(listOf(0, 1, 2), mapOf(2 to ToucheL2.avecTenus(n, 5, 6, 2)))
        assertEquals("L2 fait le premier", 5, v[0x0a]); assertEquals("R2 fait le deuxième", 6, v[0x0d]); assertEquals("la palette fait le troisième", 3, v[0x15]); assertEquals("l'autre palette reste", 1, v[0x11])
        val (_, rendre) = ToucheL2.changements(v, ToucheL2.voulu(emptyList(), emptyMap())); assertEquals("tout revient au lâcher", setOf(0x0a, 0x0d, 0x15, 0x11), rendre.toSet())
    }
    @Test
    fun lesChoixImpossiblesSontRefuses() {
        val x = TroisBoutons; assertTrue(x.valide(1, 2, 3)); assertTrue(!x.valide(1, 1, 3)); assertTrue(!x.valide(0x0a, 2, 3)); assertTrue(!x.valide(1, 0x0d, 3))
        val plein = (1..ToucheL2.MAX).map { RegleL2(it, 1) }; assertEquals(null, x.regles(plein, 0x15, 3)); assertEquals(3, x.regles(plein, 2, 3)!!.first { it.palette == 2 }.action)
        val l = listOf(RegleL2(0x15, 1), RegleL2(0x16, 2)); assertEquals(listOf(0x16), x.autres(l, 0x15, 0 to 0, 5 to 6).map { it.palette }); assertTrue(x.autres(l, 0x15, 5 to 6, 5 to 6).isEmpty())
        assertTrue(x.PRETS.all { t -> t.toSet().size == 3 && t.all { it in x.BOUTONS } })
    }
}

class QuatreBoutons1030Test {
    private val x = QuatreBoutons
    @Test
    fun lesQuatreSortentEnsembleEtReviennent() {
        val n = x.regles(listOf(RegleL2(0x12, 1)), 0x17, 2, 0x15, 3)!!
        val v = ToucheL2.voulu(listOf(0, 1, 2), mapOf(2 to ToucheL2.avecTenus(n, 5, 6, 2)))
        assertEquals(listOf(5, 6, 2, 3), listOf(0x0a, 0x0d, 0x17, 0x15).map { v[it] }); assertEquals("l'autre touche reste", 1, v[0x12])
        assertEquals("tout revient", v.keys, ToucheL2.changements(v, emptyMap()).second.toSet())
    }
    @Test
    fun lesChoixEtLesPaires() {
        assertTrue(x.valide(listOf(1, 2, 3, 4))); assertTrue(!x.valide(listOf(1, 2, 3, 3))); assertTrue(!x.valide(listOf(1, 2, 3, 0x0a))); assertTrue(!x.valide(listOf(1, 2, 3)))
        val p = x.paires(listOf("P1", "P2", "P3", "P4")); assertEquals("les deux de droite d'abord", "P4" to "P3", p[0]); assertEquals("P1" to "P2", p[1]); assertEquals(6, p.size); assertEquals(6, p.map { setOf(it.first, it.second) }.toSet().size)
        assertEquals(null, x.regles(emptyList(), 0x17, 2, 0x17, 3)); val presque = (1 until ToucheL2.MAX).map { RegleL2(it, 1) }; assertEquals("une seule place libre", null, x.regles(presque, 0x17, 2, 0x15, 3))
        assertTrue(x.PRETS.all { it.toSet().size == 4 && it.all { b -> b in TroisBoutons.BOUTONS } })
    }
}

class ReparerTouches1060Test {
    private val x = ReparerTouches
    /** Vraie table lue sur sa manette le 25/12/2026. */
    private fun table(change: Map<Int, Int> = emptyMap()): ByteArray { val l = "19 00 00 4c 00 01 4c 00 1c 01 01 01 02 01 02 03 01 03 04 01 04 05 01 05 06 01 06 07 01 07 08 01 08 09 01 09 0a 01 0a 0b 01 0b 0c 01 0c 0d 01 0d 0e 01 0e 0f 01 0f 10 01 10 12 01 0e 13 01 0b 14 00 15 00 16 00 17 00 18 00 19 00 1a 00 1b 00 1c 00 1d 01 0f".split(" ").map { it.toInt(16).toByte() }.toByteArray()
        for (i in 9 until 9 + 48 step 3) change[l[i].toInt()]?.let { l[i + 2] = it.toByte() }; return l }
    @Test
    fun uneToucheResteeChangeeEstVue() {
        val note = listOf(RemiseL2(0x0d, listOf(0x0d, 0x0d, 0x0d)), RemiseL2(0x15, listOf(0, 0, 0)), RemiseL2(0x12, listOf(0x0e, 0x0e, null)))
        assertTrue(x.perdues(List(3) { table() }, note).isEmpty())
        assertEquals(listOf(Triple(0, 0x0d, 0x0d)), x.perdues(listOf(table(mapOf(0x0d to 0x0c)), table(), null), note))
    }
    @Test
    fun lesTouchesNormales() {
        val n = x.normales(table(mapOf(0x0d to 0x0c)), listOf(0x0a, 0x0d, 0x12, 0x15, 0x14), mapOf(0x14 to 3))
        assertEquals("R2 redevient R2 même si la table est fausse", 0x0d, n[0x0d]); assertEquals(0x0a, n[0x0a]); assertEquals(0x0e, n[0x12]); assertEquals("éteinte", ToucheL2.ETEINTE, n[0x15]); assertEquals("connue d'abord", 3, n[0x14]); assertTrue(x.normales(null, listOf(0x0a), emptyMap()).isEmpty())
    }
    @Test
    fun moinsDEcrituresParAppui() {
        val p = listOf(0x14, 0x15, 0x16, 0x17); val l = listOf(RegleL2(0x15, 3), RegleL2(0x12, 2), RegleL2(0x0d, 12))
        assertEquals("la palette confirmée n'est plus copiée", l, ToucheL2.partout(l, p, p, listOf(0x14, 0x15))); assertEquals(6, ToucheL2.partout(l, p, p).size)
        val l2 = listOf(RegleL2(0x14, 4), RegleL2(0x0a, 12)); assertEquals("10.7 : ni la droite basse", l2, ToucheL2.partout(l2, p, p, listOf(0x14, 0x15))); assertEquals("une palette de gauche garde ses copies", 5, ToucheL2.partout(listOf(RegleL2(0x17, 4), RegleL2(0x0a, 12)), p, p, listOf(0x14, 0x15)).size)
        fun combien(regles: List<RegleL2>, autres: List<Int>): Int { val note = regles.map { RemiseL2(it.palette, listOf(0, 0, 0)) }; val e = HashMap<ToucheL2.Place, Int>(); for (n in note) for (q in 0..2) e[ToucheL2.Place(q, n.palette)] = 0; val v = regles.associate { it.palette to it.action }; var c = 0
            while (true) { val a = ToucheL2.prochaine(note, v, e, listOf(0), true, autres) ?: break; e[a.first] = a.second; c++ }; while (true) { val a = ToucheL2.prochaine(note, emptyMap(), e, listOf(0), true) ?: break; e[a.first] = a.second; c++ }; return c }
        assertEquals(36, combien(ToucheL2.partout(l, p, p), listOf(0, 1, 2))); assertEquals(12, combien(l, listOf(1)))
    }
}

class CentreSticks1080Test {
    private val x = CentreSticks
    /** Poussé à droite 300 ms, lâché, dépasse de [d], puis se pose à [r]. */
    private fun lacher(m: MesureCentre, t0: Long, d: Float, r: Float, repart: Boolean = false): Long { var t = t0
        repeat(20) { m.noter(1f, 0f, t); t += 15 }; for (v in listOf(0.7f, 0.3f, -d, -d * 0.6f)) { m.noter(v, 0f, t); t += 15 }
        if (repart) { repeat(20) { m.noter(-0.9f, 0f, t); t += 15 }; return t }
        repeat(50) { m.noter(r, 0f, t); t += 15 }; return t }
    @Test
    fun reposEtRebondSontMesures() {
        val m = MesureCentre(); var t = 1000L; repeat(10) { t = lacher(m, t, 0.06f, 0.02f) }
        assertEquals("un dépassement par lâcher", 10, m.rebonds[6]); assertTrue("repos ${m.repos.toList()}", m.repos[2] >= 9); assertEquals(m.repos.sum(), m.repos[2])
        repeat(5) { t = lacher(m, t, 0.06f, 0.02f, true) }; assertEquals("un vrai geste inverse ne compte pas", 10, m.rebonds.sum())
        val l = MesureCentre().apply { lire(m.ecrire()) }; assertEquals(m.repos.toList(), l.repos.toList()); assertEquals(m.rebonds.toList(), l.rebonds.toList()); MesureCentre().lire(""); MesureCentre().lire(null)
    }
    @Test
    fun laZoneCouvreLesDeux() {
        fun m(repos: Map<Int, Int>, reb: Map<Int, Int>) = MesureCentre().also { a -> repos.forEach { (i, n) -> a.repos[i] = n }; reb.forEach { (i, n) -> a.rebonds[i] = n } }
        val g = m(mapOf(0 to 60, 1 to 30, 2 to 20), mapOf(2 to 40, 4 to 40, 7 to 25)); assertTrue(x.pret(g)); assertEquals(4, x.zone(g))
        assertEquals("le rebond décide", 6, x.zone(m(mapOf(1 to 100), mapOf(6 to 100)))); assertEquals("jamais sous 3", 3, x.zone(m(mapOf(0 to 100), mapOf(0 to 100)))); assertEquals("jamais au-dessus de 8", 8, x.zone(m(mapOf(20 to 100), mapOf(30 to 100)))); assertTrue(!x.pret(m(mapOf(0 to 100), mapOf(1 to 99))))
        assertTrue(!x.propose(4, 4, -1)); assertTrue(!x.propose(5, 4, -1)); assertTrue(x.propose(6, 4, -1)); assertTrue("refusée, pas reproposée", !x.propose(6, 4, 6)); assertTrue(x.propose(4, 7, -1))
    }
}

class HauteurSticks1090Test {
    @Test
    fun lesMillimetres() {
        val x = HauteurSticks; assertEquals(listOf("6,3 mm", "7,4 mm", "7,8 mm", "8,6 mm"), x.CHOIX.map { x.texte(it * 10, 23f) }); assertEquals("0 mm", x.texte(200, 0f))
        assertEquals("sans hauteur, rien", "", x.apres(0, 14)); x.gauche = 160; assertEquals(", 1,9 mm", x.apres(0, 14)); assertEquals("", x.apres(1, 14)); assertEquals("", x.apres(0, 0)); x.gauche = 0
    }
}

class PrereglagesHauteur1100Test {
    private val x = HauteurSticks
    private fun d(a: Int, b: Int, c: Int, e: Int) = mapOf(25 to a, 50 to b, 75 to c, 98 to e)
    @Test
    fun lesDegresSuiventLaHauteur() {
        val passe = d(14, 27, 37, 42); assertEquals("mêmes degrés", passe, x.adapter(passe, 16, 22, x.DEGRES)); assertEquals("même hauteur", passe, x.adapter(passe, 16, 16, x.GESTE)); assertEquals("hauteur inconnue", passe, x.adapter(passe, 0, 22, x.GESTE))
        val g = x.adapter(passe, 16, 22, x.GESTE); val m = x.adapter(passe, 16, 22, x.MILIEU)
        assertEquals("même chemin du pouce", x.chemin(160, 21f), x.chemin(220, g.getValue(98) / 2f), 0.15); for (k in listOf(25, 50, 75, 98)) assertTrue("$g $m", g.getValue(k) < m.getValue(k) && m.getValue(k) < passe.getValue(k))
    }
    @Test
    fun tousLesPrereglagesRestentValables() {
        val totaux = x.CHOIX.flatMap { h -> x.CAPUCHONS.map { x.total(h, it) } }.distinct(); assertTrue(totaux.minOrNull() == 160 && totaux.maxOrNull() == 324)
        for (j in DegresFoot.JEUX) for (s in 0..1) for (p in DegresFoot.tous(j, s).filter { it.demis.isNotEmpty() }) for (a in totaux) for (h in totaux) for (m in 1..2) {
            val v = x.adapter(p.demis, a, h, m); val l = v.values.toList(); assertTrue("$j ${p.id} $a→$h $m : $l", l.zipWithNext().all { (u, w) -> w > u } && l[0] >= 2 && l[3] <= maxOf(43, p.demis.getValue(98)))
            val c = DegresFoot.appliquer(DegresFoot.Prereglage(p.id, "", "", v)); assertTrue("$j ${p.id} $a→$h $m : $c", c.first() == (0 to 0) && c.last() == (100 to 100) && c.zipWithNext().all { (u, w) -> w.first > u.first && w.second >= u.second })
            assertTrue("$j ${p.id} $a→$h $m : maximum", CurvePoints.at(c, minOf(100, CourseSticks.pourcent(l[3]))) >= 96)
        }
    }
    @Test
    fun leRetourSuitLeMaximum() {
        assertEquals(32, x.adapterRetour(32, 16, 16, x.GESTE)); assertEquals(32, x.adapterRetour(32, 16, 22, x.DEGRES)); assertEquals(0, x.adapterRetour(0, 16, 22, x.GESTE)); assertEquals("jamais plus loin", 32, x.adapterRetour(32, 22, 16, x.GESTE))
        for (r in listOf(30, 32, 35)) for (h in listOf(19, 20, 22)) for (m in 1..2) assertTrue(x.adapterRetour(r, 16, h, m) < x.adapter(d(14, 27, 37, 42), 16, h, m).getValue(98))
        for (h in x.CHOIX) for (c in x.CAPUCHONS.drop(1)) for (m in 1..2) assertTrue("11.2 : chaque capuchon change les degrés ($h, $c, $m)", x.adapter(d(14, 27, 37, 42), x.total(h, 0), x.total(h, c), m).getValue(98) < 42)
        assertEquals("16 mm + capuchon 7,9 mm", x.nom(16, 79)); assertEquals("22 mm", x.nom(22, 0)); assertEquals(239, x.total(16, 79)); assertEquals("23,9 mm", x.mm(239)); assertEquals("pas choisie", 0, x.total(0, 79))
    }
}

class SymbioseHauteur1130Test {
    @Test
    fun laSymbioseSuitLaHauteur() {
        val x = HauteurSticks
        assertEquals("capuchon posé", x.MILIEU, modePourSymbiose(239, 160, x.DEGRES)); assertEquals("même geste gardé", x.GESTE, modePourSymbiose(239, 160, x.GESTE)); assertEquals("même hauteur", x.DEGRES, modePourSymbiose(160, 160, x.DEGRES)); assertEquals("pas choisie", x.DEGRES, modePourSymbiose(0, 0, x.DEGRES))
        val a = Symbiose.trouver("fc24", "attaque")!!; val normal = degresSymbiose("fc24", a, false); assertTrue(normal, normal.startsWith("gauche "))
        x.gauche = 239; x.habitude[0] = 160; try { val haut = degresSymbiose("fc24", a, false); assertTrue("$normal / $haut", haut != normal); assertEquals("gauche 23,9 mm", texteHauteursActives(true)); assertEquals("", texteHauteursActives(false)) } finally { x.gauche = 0; x.habitude[0] = 0 }
        for (j in DegresFoot.JEUX) for ((i, s) in Symbiose.de(j).withIndex()) degresSymbiose(j, s, i == 0)
    }
}

class FermeteRebond1210Test {
    private val x = AntiRebond
    @Test
    fun lAntiRebondEstUneZoneFixe() {
        assertEquals("coupé : la zone du stick", 6, x.avec(6, 0, "fc24")); assertEquals(null, x.avec(null, 0, "fc24")); assertEquals(10, x.avec(6, 3, "fc24")); assertEquals("jamais plus petite", 9, x.avec(9, 1, "fc24")); assertEquals(8, x.avec(null, 2, "nba2k26"))
        assertEquals("la direction de la F1 ne change pas", 4, x.avec(4, 4, "f1")); assertEquals(null, x.avec(null, 4, null)); assertEquals(x.NOMS.size, x.ZONES.size); assertTrue(x.ZONES.zipWithNext().all { (a, b) -> b > a } && x.ZONES.last() <= 25 && x.ZONES[Fermete.MAX - 1] == 16)
    }
    @Test
    fun laFermeteGardeDesDegresValables() {
        val f = Fermete; val p = mapOf(25 to 14, 50 to 27, 75 to 37, 98 to 42); assertEquals(p, f.adapter(p, 0)); assertEquals(mapOf(25 to 16, 50 to 30, 75 to 38, 98 to 43), f.adapter(p, 1)); assertEquals(mapOf(25 to 18, 50 to 32, 75 to 39, 98 to 43), f.adapter(p, 2))
        assertEquals(listOf(21, 35, 40, 43), f.adapter(p, 3).values.toList()); assertEquals(listOf(25, 37, 40, 43), f.adapter(p, 4).values.toList()); assertEquals("niveau inconnu : rien", p, f.adapter(p, 9))
        for (n in 1..4) { val a = DegresFoot.appliquer(DegresFoot.Prereglage("a", "", "", f.adapter(p, n - 1))); val b = DegresFoot.appliquer(DegresFoot.Prereglage("b", "", "", f.adapter(p, n))); for (k in listOf(20, 40, 60)) assertTrue("plus dur à $k % : $n", CurvePoints.at(b, k) < CurvePoints.at(a, k)) }
        val h = HauteurSticks; for (j in DegresFoot.JEUX) for (s in 0..1) for (q in DegresFoot.tous(j, s).filter { it.demis.isNotEmpty() }) for (t in listOf(160, 239, 324)) for (n in 1 until f.NOMS.size) { val b = h.adapter(q.demis, 160, t, h.GESTE); val v = f.adapter(b, n); val l = v.values.toList(); assertTrue("$j ${q.id} $t $n $l", l.zipWithNext().all { (u, w) -> w > u } && l[3] <= maxOf(43, b.getValue(98)) && b.all { (k, d) -> v.getValue(k) >= d })
            val c = DegresFoot.appliquer(DegresFoot.Prereglage(q.id, "", "", v)); assertTrue("$c", c.zipWithNext().all { (u, w) -> w.first > u.first && w.second >= u.second }) }
    }
}

class FermeteGachettes1240Test {
    private val x = FermeteG
    @Test
    fun enCourseLongueLeMaximumNeBougePas() {
        for (j in DegresFoot.JEUX) for (a in Symbiose.de(j)) for (s in 0..1) { val q = Symbiose.enPourcent(a.gachette(s)); val p = AnglesSticks.parAngles(q); assertTrue(x.longue(p, 0) === p); val max = p.first { it.second >= 98 }.first; var avant = p
            for (n in 1..4) { val c = x.longue(p, n); assertTrue("$j ${a.id} $s $n $c", c.size == 11 && c.first() == (0 to 0) && c.last() == (100 to 100) && c.zipWithNext().all { (u, v) -> v.first > u.first && v.second >= u.second }); assertTrue("maximum gardé $c", CurvePoints.at(c, max) >= 98)
                for (k in listOf(max / 4, max / 2, max * 3 / 4)) assertTrue("$j ${a.id} $n plus dur à $k : $avant / $c", CurvePoints.at(c, k) <= CurvePoints.at(avant, k) + 1); assertTrue(CurvePoints.at(c, max / 2) < CurvePoints.at(p, max / 2)); avant = c } }
        val instant = listOf(0 to 0, 2 to 100, 100 to 100); assertEquals("tout ou rien : intact", instant, x.longue(instant, 4)); assertEquals(50.0, x.course(50.0, 50.0, 4), 0.01); assertTrue(x.course(12.5, 50.0, 4) > 25)
    }
    @Test
    fun enCourseCourteLeDernierPasResteEntier() {
        for (s in 0..1) for (m in listOf(Symbiose.VIVE, Symbiose.SOUPLE, Symbiose.FINE)) { val p = Symbiose.courbeCourte(s, m, null); for (n in 1..4) { val c = x.courte(p, n); assertEquals(p.map { it.first }, c.map { it.first }); assertEquals("100 % au même endroit", p.indexOfFirst { it.second == 100 }, c.indexOfFirst { it.second == 100 }); assertTrue("$c", c.zipWithNext().all { (u, v) -> v.second >= u.second } && c[1].second < p[1].second && c[1].second > 0) } }
        assertEquals("", x.signature(0)); x.niveaux[0] = 3; assertEquals("|fm3", x.signature(0)); x.niveaux[0] = 0
    }
}

class Passage1250Test {
    private val x = Passage
    private fun d(a: Int, b: Int, c: Int, e: Int) = mapOf(25 to a, 50 to b, 75 to c, 98 to e)
    private fun or() = (0..10).map { it * 10 to Math.round(COURBE_OR_FC24.y(it / 10f) * 100) }
    @Test
    fun leDepartRapideSuitLePrereglage() {
        val brut = d(14, 27, 37, 42); val regle = d(14, 23, 27, 31); val p = or(); val r = x.transporter(p, brut, regle)
        assertTrue("$r", r.size == 11 && r.zipWithNext().all { (u, v) -> v.first > u.first && v.second >= u.second })
        assertTrue("au maximum du préréglage, le départ rapide y est aussi : $r", CurvePoints.at(p, 67) < 85 && CurvePoints.at(r, 67) >= 97); assertTrue(x.transporter(p, brut, brut) === p); assertTrue("préréglage automatique ou absent : intact", !x.utile(emptyMap(), regle) && !x.utile(null, regle))
        assertEquals("le maximum suit", 31, x.angle(42, brut, regle)); assertEquals(23, x.angle(27, brut, regle)); assertTrue(x.angle(30, brut, regle) in 24..25); assertEquals(0, x.angle(0, brut, regle))
    }
    @Test
    fun toutesLesHauteursEtFermetesDonnentUneCourbeValable() {
        val h = HauteurSticks; for (j in DegresFoot.JEUX) for (s in 0..1) for (q in DegresFoot.tous(j, s).filter { it.demis.isNotEmpty() }) for (t in listOf(160, 207, 324)) for (n in 0..4) { val r = Fermete.adapter(h.adapter(q.demis, 160, t, h.GESTE), n)
            for (p in listOf(or(), (0..10).map { it * 10 to Math.round(COURBE_OR_NBA.y(it / 10f) * 100) })) { val c = x.transporter(p, q.demis, r); assertTrue("$j ${q.id} $t $n $c", c.size == 11 && c.first() == (0 to 0) && c.last() == (100 to 100) && c.zipWithNext().all { (u, v) -> v.first > u.first && v.second >= u.second }) }
            for (a in listOf(30, 32, 35)) assertTrue("$j ${q.id} $t $n : l'arrêt reste sous le maximum", a >= q.demis.getValue(98) || x.angle(a, q.demis, r) <= r.getValue(98)) }
    }
}

class RebondGachettes1280Test {
    @Test
    fun laPetiteRemonteeEstIgnoreeEtLeVraiAppuiPasse() {
        val f = FiltreRebondG(); assertEquals("premier appui, même léger", 0.2f, f.suivre(0.2f, 1000)); assertEquals(0.9f, f.suivre(0.9f, 1050)); assertEquals("lâcher immédiat", 0f, f.suivre(0f, 2000))
        assertEquals("rebond", 0f, f.suivre(0.33f, 2030)); assertTrue(f.attend); assertEquals(0f, f.suivre(0f, 2060)); assertEquals(1, f.ignores); assertEquals("vrai appui, tout de suite", 0.5f, f.suivre(0.5f, 2100)); assertEquals("doser ensuite reste possible", 0.2f, f.suivre(0.2f, 2200))
        assertEquals(0f, f.suivre(0f, 3000)); assertEquals(0f, f.suivre(0.3f, 3050)); assertEquals("petit appui tenu : il compte", 0.3f, f.suivre(0.3f, 3200)); assertEquals(0f, f.suivre(0f, 4000)); assertEquals("plus tard, un appui léger compte", 0.2f, f.suivre(0.2f, 4300))
    }
    @Test
    fun leDebutPlatNeToucheARienPlusLoin() {
        val x = RebondG; for (j in DegresFoot.JEUX) for (a in Symbiose.de(j)) for (s in 0..1) for (n in 0..4) { val p = AnglesGachettes.retarder(FermeteG.longue(AnglesSticks.parAngles(Symbiose.enPourcent(a.gachette(s))), n), 3); val c = x.pied(p, x.PIEDS[s])
            assertTrue("$j ${a.id} $s $n $c", c.size == 11 && c.first() == (0 to 0) && c.last() == (100 to 100) && c.zipWithNext().all { (u, v) -> v.first > u.first && v.second >= u.second }); if (c === p) continue
            assertEquals(0, CurvePoints.at(c, x.PIEDS[s])); val m = Math.round(AnglesSticks.position(p, 98)); assertTrue("maximum au même endroit", CurvePoints.at(c, m) >= 98)
            for (k in x.PIEDS[s] + 3..100) assertTrue("$j ${a.id} $s $n à $k : $p / $c", Math.abs(CurvePoints.at(c, k) - CurvePoints.at(p, k)) <= 4) }
        val net = listOf(0 to 0, 2 to 100, 100 to 100); assertTrue(x.pied(net, 17) === net); val av = IntArray(2) { x.niveaux.get(it) }
        try { x.niveaux.set(0, 2); assertTrue("le frein de la F1 ne change pas", !x.dansLeJeu(0, "f1") && !x.dansLeJeu(0, null) && x.dansLeJeu(0, "fc24")); assertEquals("|rg", x.signature(0, "fc24")); x.niveaux.set(0, 1); assertEquals("", x.signature(0, "fc24")) } finally { for (i in 0..1) x.niveaux.set(i, av[i]) }
    }
}

class Attente1320Test {
    private val x = Attente
    @Test
    fun lesNotesSeGardentDansLOrdre() {
        var m = emptyMap<String, String>(); for ((k, v) in listOf("pack" to "fc24", "bloc:17:0:0" to "0006", "touche:0:22" to "3", "touche:0:22" to "4", "eclairage:0" to "84")) m = x.ajouter(m, k, v)
        assertEquals(m, x.lire(x.ecrire(m))); assertEquals("la dernière valeur gagne", "4", m["touche:0:22"]); assertTrue(x.lire(null).isEmpty() && x.lire("").isEmpty() && x.lire("abc").isEmpty())
        val n = x.ajouter(m, "jeu", "nba2k26:1"); assertEquals("un jeu refait ses courbes, pas les touches", setOf("touche:0:22", "eclairage:0", "jeu"), n.keys)
        val o = x.ajouter(n, "courses", "1"); val ordre = ArrayList<String>(); var r = o; while (true) { val k = x.prochaine(r) ?: break; ordre.add(k); r = r - k }; assertEquals(listOf("touche:0:22", "eclairage:0", "jeu", "courses"), ordre)
    }
    @Test
    fun leJeuNoteCompteDeja() {
        val m = mapOf("jeu" to "fc24:1"); assertTrue(x.actif("fc24", false, m)); assertFalse("l'ancien jeu ne compte plus", x.actif("nba2k26", true, m)); assertTrue(x.actif("f1", true, emptyMap())); assertFalse(x.actif("f1", false, emptyMap()))
        val r = mapOf("jeu" to "fc24:0"); assertFalse(x.actif("fc24", true, r)); assertTrue(x.actif("f1", true, r)); assertEquals(null, x.jeu(mapOf("jeu" to "abc")))
        assertEquals(listOf("Jeu : FC", "Courbes, degrés et zones", "2 touches"), x.resume(mapOf("touche:0:22" to "1", "touche:1:22" to "1", "touche:0:21" to "0", "jeu" to "fc24:1", "courses" to "1")) { "FC" })
    }
    @Test
    fun laTableSuitLaTouche() {
        val t = "19 00 00 4c 00 01 4c 00 04 01 01 01 16 00 17 01 03 1d 01 0f".split(" ").map { it.toInt(16).toByte() }.toByteArray(); assertEquals(4, entreesBoutons(t)!!.size)
        fun lu(b: ByteArray) = entreesBoutons(b)!!.associate { it.entree to it.sortie }
        assertEquals(mapOf(1 to 1, 0x16 to 4, 0x17 to 3, 0x1d to 0x0f), lu(x.tableAvec(t, 0x16, 4))); assertEquals(mapOf(1 to 1, 0x16 to null, 0x17 to null, 0x1d to 0x0f), lu(x.tableAvec(t, 0x17, 0))); assertTrue("touche absente : intacte", x.tableAvec(t, 0x05, 4) === t)
        assertArrayEquals(t, x.deHexa(x.hexa(t))); assertEquals(null, x.deHexa("abc")); assertEquals(null, x.deHexa("zz"))
    }
}

class Attente1330Test {
    private val x = Attente
    @Test
    fun lesTechniquesAttendentAussi() {
        assertEquals(Triple("vif", "fc24", "tq_or"), x.technique("vif~fc24~tq_or")); assertEquals(Triple("vif", null, null), x.technique("vif~~")); assertNull(x.technique("~~")); assertNull(x.technique("vif"))
        val m = x.ajouter(x.ajouter(x.ajouter(emptyMap(), "couches", "1"), "tech:s0", "vif~fc24~tq_or"), "pack", "fc24"); assertEquals(m, x.lire(x.ecrire(m))); var r = m; val o = ArrayList<String>(); while (true) { val k = x.prochaine(r) ?: break; o.add(k); r = r - k }
        assertEquals("la technique passe après le pack", listOf("pack", "tech:s0", "couches"), o); assertEquals("un autre jeu refait tout", setOf("jeu"), x.ajouter(m, "jeu", "f1:1").keys); assertTrue("1 technique" in x.resume(m) { it })
    }
    @Test
    fun uneLecturePerdueEstRefaite() {
        assertFalse(x.relire(true, 0, 0, 60_000)); assertFalse(x.relire(false, 1000, 0, 5000)); assertTrue(x.relire(false, 1000, 0, 7000)); assertFalse("pas en boucle", x.relire(false, 1000, 7000, 9000)); assertTrue(x.relire(false, 1000, 7000, 13_000))
    }
}

class Latitude1340Test {
    private val x = Latitude
    private val d = mapOf(25 to 6, 50 to 13, 75 to 21, 98 to 27)
    @Test
    fun leMaximumBougeEtLeDebutReste() {
        assertTrue(x.adapter(d, x.NORMALE, "fc24") === d); assertTrue("la direction de la F1 ne bouge pas", x.adapter(d, 4, "f1") === d); assertTrue("automatique : intact", x.adapter(emptyMap(), 4, "fc24").isEmpty())
        assertEquals(mapOf(25 to 6, 50 to 13, 75 to 20, 98 to 23), x.adapter(d, 3, "fc24")); assertEquals(mapOf(25 to 6, 50 to 13, 75 to 21, 98 to 29), x.adapter(d, 0, "fc24")); assertEquals(19, x.reste(d)); assertEquals(23, x.reste(x.adapter(d, 3, "fc24")))
        assertEquals("", x.signature(0)); try { x.niveaux.set(0, 3); assertEquals("|lt3", x.signature(0)) } finally { x.niveaux.set(0, x.NORMALE) }
    }
    @Test
    fun toujoursUneCourbeValable() {
        val h = HauteurSticks; for (j in DegresFoot.JEUX) for (s in 0..1) for (q in DegresFoot.tous(j, s).filter { it.demis.isNotEmpty() }) for (t in listOf(160, 220, 324)) for (f in 0..4) for (n in x.NOMS.indices) { val a = Fermete.adapter(h.adapter(q.demis, 160, t, h.GESTE), f); val r = x.adapter(a, n, j); val v = listOf(25, 50, 75, 98).map { r.getValue(it) }
            assertTrue("$j ${q.id} $t $f $n $a $v", v[0] >= 1 && v.zipWithNext().all { (p, k) -> k > p } && v[3] <= 46); val c = AnglesSticks.parAngles(r.mapValues { CourseSticks.pourcent(it.value) }); assertTrue("$c", c.size == 11 && c.zipWithNext().all { (p, k) -> k.first > p.first && k.second >= p.second }) }
    }
}

class EnLigne1350Test {
    private val x = EnLigne
    @Test
    fun lesCourbesFixesSontValables() {
        for (v in 0..1) for (s in 0..1) for (f in 0..4) for (l in Latitude.NOMS.indices) { val c = x.courbe(v, s, f, l); val d = listOf(25, 50, 75, 98).map { x.regles(v, s, f, l).getValue(it) }
            assertTrue("$v $s $f $l $d $c", d.zipWithNext().all { (a, b) -> b > a } && c.size == 11 && c.first() == (0 to 0) && c.last() == (100 to 100) && c.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second })
            val o = x.octets(c); assertEquals(23, o.size); assertEquals(11, o[0].toInt()); assertTrue(x.enPlace(o, byteArrayOf(0x63, 0, 0) + o)); assertFalse(x.enPlace(o, byteArrayOf(0x63, 0, 0) + o.copyOf(10))); assertFalse(x.enPlace(o, null)) }
        for (s in 0..1) assertTrue("vif : maximum plus tôt", x.degres(1, s).getValue(98) < x.degres(0, s).getValue(98))
    }
}

/** 13.6 : Wo Long et Banishers. */
class WoLongBanishers1360Test {
    private val codes = linkedMapOf("P1" to 21, "P2" to 22, "P3" to 23, "P4" to 24, "SAXG" to 25, "SAXD" to 26, "G1" to 27, "G5" to 28); private val actions = BOUTONS_STANDARD.withIndex().associate { it.value to it.index + 1 }
    @Test
    fun lesDeuxJeuxOntToutesLesNouveautes() {
        for (j in listOf("wolong", "banishers")) { assertTrue(j, JEUX_REGLAGE.any { it.id == j } && j in PalettesJeu.JEUX && j in TouchesPretes.JEUX && j in TouchesG.JEUX && catalogueDe(j) != null)
            for (s in 0..1) for (q in DegresFoot.tous(j, s).filter { it.demis.isNotEmpty() }) for (f in 0..4) for (n in Latitude.NOMS.indices) { val a = Latitude.adapter(Fermete.adapter(q.demis, f), n, j); assertTrue("$j $s ${q.id} $f $n", listOf(25, 50, 75, 98).map { a.getValue(it) }.zipWithNext().all { (x, y) -> y > x }) }
            for (e in 0..3) assertTrue("$j $e", TECHNIQUES_JEUX.count { it.jeu == j && it.element == e } >= 2)
            assertTrue("$j : départ, conduite, arrêt", TripleCourbe.actif(j) && ArretNet.regle(j, 0) != null && TripleCamera.regle(j, "sTient_0") == "$j:tq_camvisee") }
        assertEquals("sort du Rond", TouchesPretes.sens("wolong", 1, "Rond")); assertEquals("sort du Rond", TechniquesWoLong.sens(setOf("R2"), "Rond"))
    }
}

/** 13.7 : Dragon Age sans à-coup avant le maximum. */
class Regulier1370Test {
    @Test
    fun seulLePointDesTroisQuartsBouge() {
        val h = HauteurSticks; val p = DegresFoot
        assertEquals("ses réglages, stick gauche", mapOf(25 to 9, 50 to 15, 75 to 21, 98 to 27), p.lisser(Fermete.adapter(h.adapter(p.trouver("pouce_reg", "dav", 0)!!.demis, 220, 324, h.GESTE), 1).also { assertEquals(24, it.getValue(75)) }))
        for (j in p.JEUX) for (s in 0..1) for (q in p.tous(j, s).filter { it.demis.isNotEmpty() }) for (t in listOf(160, 220, 324)) for (f in 0..4) for (n in Latitude.NOMS.indices) { val a = Latitude.adapter(Fermete.adapter(h.adapter(q.demis, 220, t, h.GESTE), f), n, j); val b = p.lisser(a)
            for (k in listOf(25, 50, 98)) assertEquals("$j ${q.id} $k", a.getValue(k), b.getValue(k)); assertTrue("$j ${q.id} $b", b.getValue(50) < b.getValue(75) && (a.getValue(98) - a.getValue(50) < 6 || b.getValue(75) < b.getValue(98))) }
        for (j in p.JEUX) assertEquals(j, j == "dav", p.tous(j, 0).any { p.regulier(it.id) }); assertEquals("regulier", Symbiose.de("dav")[1].id); assertFalse(p.regulier(p.tous("dav", 0)[0].id))
    }
}

/** 13.8 : toutes les techniques de Wo Long. */
class WoLongComplet1380Test {
    @Test
    fun rienNeManque() {
        val x = TechniquesWoLong; fun n(vararg g: String) = x.TOUTES.count { it.groupe in g }
        assertEquals("70 sorts", 70, n(x.BOIS, x.FEU, x.TERRE, x.METAL, x.EAU)); for (g in listOf(x.BOIS, x.FEU, x.TERRE, x.METAL, x.EAU)) assertEquals(g, 14, n(g)); assertEquals(10, n(x.BETE)); assertEquals("arts martiaux", 113, n(x.SABRES, x.LANCES, x.MARTEAUX, x.DOUBLES, x.EXTENSIONS))
        for (t in x.TOUTES.filter { it.groupe == x.TROIS }) { assertEquals(t.nom, listOf(PlaceFc(2, "L1", "R1")), x.places(t.tenir)); assertTrue(t.aPoser && t.boutons.size == 1); assertNotNull(x.sens(t.tenir, t.boutons[0])) }; assertEquals("art martial 3", x.sens(setOf("R1"), "Croix")); assertEquals("changer de série d'arts martiaux", x.sens(setOf("L2"), "R1")); println("WOLONG ${x.TOUTES.size}")
        val f = LivreJeux.du("wolong"); assertEquals(f.size, f.map { it.id }.toSet().size); for (t in x.TOUTES) assertTrue(t.nom, f.any { it.nom == t.nom.substringBefore(" : ") })
    }
}

/** 14.0 : les arts martiaux de Wo Long. */
class ArtsWoLong1400Test {
    @Test
    fun unModificateurEtQuatrePalettes() {
        val a = PalettesJeu.ARTS; assertEquals(mapOf("P1" to "Rond", "P2" to "Croix", "P3" to "Carré", "P4" to "Triangle", "SAXG" to "R1"), a.associate { it.touche to it.action })
        val x = TechniquesWoLong; for (b in listOf("Carré", "Triangle", "Croix", "Rond")) assertNotNull(b, x.sens(setOf("R1"), b))
        assertEquals("jamais R1 avec R2", listOf(PlaceFc(0, l2 = "R1"), PlaceFc(1, r2 = "R1")), x.places(setOf("R1"))); assertEquals(3, TechniquesDav.places(setOf("R1")).size)
        assertEquals("SAX gauche revient dans les autres jeux", mapOf(0x12 to 0x0e, 0x17 to 7), PalettesJeu.completer(mapOf(0x17 to 7), mapOf(0x12 to 0x0e, 0x17 to 0)))
    }
}

/** 14.3 : test du dongle. */
class TestDongle1430Test {
    private fun o(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()
    @Test
    fun laFicheDuDongleEstBienLue() {
        val x = TestDongle; val jeu = x.lire(o("05 01 09 05 a1 01 85 01 75 08 95 04 81 02 c0")); val prive = x.lire(o("06 42 ff 09 01 a1 01 85 02 75 08 95 40 81 02 09 02 91 02 c0"))
        assertEquals(listOf(TestDongle.Message(0, 1, 1, 4)), jeu); assertEquals(listOf(TestDongle.Message(0, 0xFF42, 2, 64), TestDongle.Message(1, 0xFF42, 2, 64)), prive)
        assertTrue(x.conclusion(prive, false, 0).startsWith("🔴")); assertTrue(x.conclusion(jeu, false, 0).startsWith("🔴")); assertTrue(x.conclusion(jeu, false, 1).startsWith("⚪")); assertTrue(x.conclusion(jeu, true, 0).startsWith("🟡"))
        assertEquals(mapOf(1 to 0x123), x.tailles(o("09 02 29 00 02 01 00 80 32 09 04 00 00 00 01 01 00 00 09 21 11 01 00 01 22 50 00 09 04 01 00 02 03 00 00 00 09 21 11 01 00 01 22 23 01 07 05 81 03 40 00 01")))
        assertTrue(x.tailles(o("00 04")).isEmpty()); assertTrue(x.conclusion(emptyList(), false, 2, 2).startsWith("🟡")); assertTrue(x.conclusion(emptyList(), false, 1, 1).startsWith("⚪"))
        for ((nom, q) in x.messages()) { assertNull(nom, ScufProtocol.refus(q)); val (e, c) = ScufProtocol.parse(q)!!; assertTrue("$nom : lecture seulement", nom == "bonjour" || (c[0].toInt() and 0xFF) in ScufProtocol.LECTURES_CONNUES); assertEquals(2, e.size)
            for (f in 0..1) { val p = x.emballer(q, f); assertEquals(64, p.size); assertArrayEquals("$nom, façon $f", c, x.deballer(p)) } }
        assertNull(x.deballer(ByteArray(64))); assertNull(x.deballer(ByteArray(3)))
        assertTrue(x.conclusion(prive, false, 0, 2, 0, 3).startsWith("🟢")); assertTrue(x.conclusion(prive, false, 0, 2, 4, 0).startsWith("🟡")); assertTrue(x.conclusion(prive, false, 0, 2).startsWith("🔴"))
        assertTrue("fiche coupée : pas de plantage", x.lire(o("06 42")).isEmpty()); assertTrue(x.lire(ByteArray(0)).isEmpty())
    }
}

/** 14.7 : longitude des sticks. */
class Longitude1470Test {
    private val x = Longitude
    private fun v(m: Map<Int, Int>) = listOf(25, 50, 75, 98).map { m.getValue(it) }
    @Test
    fun leMaximumNeBougeJamais() {
        val d = mapOf(25 to 8, 50 to 16, 75 to 19, 98 to 22)
        assertTrue(x.adapter(d, x.NORMALE, "dav") === d); assertTrue(x.adapter(d, 0, "f1") === d); assertTrue(x.adapter(emptyMap(), 0, "dav").isEmpty())
        assertEquals(listOf(6, 11, 16, 22), v(x.adapter(d, 0, "dav"))); assertEquals(listOf(7, 14, 18, 22), v(x.adapter(d, 1, "dav"))); assertEquals("plus de place : la moitié reste", listOf(9, 16, 19, 22), v(x.adapter(d, 3, "dav")))
        assertEquals("", x.signature(0)); try { x.niveaux.set(0, 1); assertEquals("|lg1", x.signature(0)) } finally { x.niveaux.set(0, x.NORMALE) }
    }
    @Test
    fun toujoursUneCourbeValable() {
        val h = HauteurSticks; for (j in DegresFoot.JEUX) for (s in 0..1) for (q in DegresFoot.tous(j, s).filter { it.demis.isNotEmpty() }) for (t in listOf(160, 220, 324)) for (f in 0..4) for (l in Latitude.NOMS.indices) { val a = Latitude.adapter(Fermete.adapter(h.adapter(q.demis, 160, t, h.GESTE), f), l, j); var avant = 0
            for (n in x.NOMS.indices) { val r = x.adapter(a, n, j); val k = v(r); assertTrue("$j ${q.id} $t $f $l $n $a $k", k[0] >= 1 && k.zipWithNext().all { (p, o) -> o > p } && k[3] == a.getValue(98) && k[1] >= avant); avant = k[1]
                val c = AnglesSticks.parAngles(r.mapValues { CourseSticks.pourcent(it.value) }); assertTrue("$c", c.size == 11 && c.zipWithNext().all { (p, o) -> o.first > p.first && o.second >= p.second }) } }
    }
}

/** 14.8 : altitude des sticks. */
class Altitude1480Test {
    private val x = Altitude
    @Test
    fun seulLeDepartChange() {
        assertTrue(x.points(20, x.NORMALE, 12.0).isEmpty()); assertEquals(listOf(10 to 4), x.points(20, 0, 12.0)); assertEquals(listOf(1 to 14, 10 to 20), x.points(20, 4, 12.0)); assertTrue("pas de place", x.points(3, 4, 12.0).isEmpty())
        assertEquals("", x.signature(1)); try { x.niveaux.set(1, 3); assertEquals("|al3", x.signature(1)); assertEquals(3, x.pour(1, "dav")); assertEquals(x.NORMALE, x.pour(1, "f1")); assertEquals(x.NORMALE, x.pour(1, null)) } finally { x.niveaux.set(1, x.NORMALE) }
    }
    @Test
    fun toujoursUneCourbeValable() {
        val h = HauteurSticks; for (j in DegresFoot.JEUX) for (s in 0..1) for (q in DegresFoot.tous(j, s).filter { it.demis.isNotEmpty() }) for (t in listOf(160, 324)) for (f in 0..4) for (l in Latitude.NOMS.indices) for (g in Longitude.NOMS.indices) {
            val d = Longitude.adapter(Latitude.adapter(Fermete.adapter(h.adapter(q.demis, 160, t, h.GESTE), f), l, j), g, j).mapValues { CourseSticks.pourcent(it.value) }; val normale = AnglesSticks.parAngles(d); var avant = -1
            for (n in x.NOMS.indices) { val c = AnglesSticks.parAngles(d, n); assertTrue("$j ${q.id} $n $c", c.size == 11 && c.first() == (0 to 0) && c.last() == (100 to 100) && c.zipWithNext().all { (p, o) -> o.first > p.first && o.second >= p.second })
                val quart = normale.first { it.second == 25 }.first; for (y in listOf(25, 50, 75, 98)) assertEquals("$j ${q.id} $n $y", normale.first { it.second == y }.first, c.first { it.second == y }.first)
                val m = maxOf(1, quart / 2); val k = c.indexOfFirst { it.first >= m }; val (p, o) = c[k - 1] to c[k]; val force = p.second + (o.second - p.second) * (m - p.first) / (o.first - p.first); assertTrue("$j ${q.id} $n $c", force >= avant); avant = force } }
    }
}

/** 14.9 : le Labo est retiré, avec la caméra, l'écoute de F1 et leurs données. */
class SansLabo1490Test {
    @Test
    fun rienNeResteDuLabo() {
        val r = listOf(java.io.File("src/main"), java.io.File("app/src/main")).first { it.exists() }; val m = r.resolve("AndroidManifest.xml").readText()
        assertFalse("permission.CAMERA" in m); assertFalse("ACCESS_WIFI_STATE" in m); assertTrue(r.resolve("java").walkTopDown().filter { it.extension == "kt" }.none { "ONGLET_LABO" in it.readText() || "CameraDevice" in it.readText() })
        for (k in listOf("ecouteF1", "voixF1Tout", "bilanF1", "lisible_fc24", "tirsVus", "regardModele_w3", "oeil_got", "duelMoi_fc24", "deOreille", "chronoTele")) assertTrue(k, cleDuLabo(k))
        for (k in listOf("doublePerso_fc24", "zoneJeu_got_1", "voixLivre", "fermete_0", "tq_duel", "altitude_0", "depart_0", "duel")) assertFalse(k, cleDuLabo(k))
    }
}

/** 15.1 : L1 mis en R1 pour de bon, alors qu'une règle « L1 = R1 avec R2 » existe. */
class ToucheChoisie1510Test {
    @Test
    fun leChoixDuJoueurNEstPlusEfface() {
        val x = ToucheL2; val note = listOf(RemiseL2(0x09, listOf(0x09, 0x09, 0x09)), RemiseL2(0x11, listOf(5, 5, 5)))
        val r = x.changerOrigine(note, 0x09, listOf(0, 1), 0x0c); assertEquals(listOf(0x0c, 0x0c, 0x09), r[0].origines); assertEquals(listOf(5, 5, 5), r[1].origines)
        assertTrue("rien à remettre à L1", x.lireRemises(x.ecrireRemises(r)).first { it.palette == 0x09 }.origines[0] == 0x0c)
    }
}

/** 15.2 : trois réglages trouvés, enregistrement qui tourne, contrôle des touches, palettes de Banishers. */
class QuatreIdees1520Test {
    private fun ev(s: String) = byteArrayOf(1, 5, 0, s.length.toByte()) + s.toByteArray()
    private fun ech(ms: Int, x: Double) = byteArrayOf(0, ms.toByte(), 0, (x.coerceIn(0.0, 1.0) * 127).toInt().toByte(), 0, 0, 0, 0, 0)
    /** Départs francs, tenue à fond, puis dosage vers [pose]. */
    private fun partie(n: Int, pose: Double): ByteArray { val o = java.io.ByteArrayOutputStream(); val r = java.util.Random(4)
        repeat(n) { for (i in 0..12) o.write(ech(17, i / 12.0)); repeat(12) { o.write(ech(17, 0.98)) }; val c = pose + r.nextGaussian() * 0.05; repeat(40) { o.write(ech(17, c + r.nextGaussian() * 0.012)) }; repeat(6) { o.write(ech(17, 0.0)) } }; return o.toByteArray() }

    @Test
    fun laPlaceSeFaitSansCasserLaSuite() {
        val b = ev("JEU:dav.complet") + partie(5, 0.4) + ev("JEU:fc24.x") + partie(5, 0.6); val c = coupeEnregistrement(b, b.size, b.size / 4); assertTrue(c.place >= b.size / 4 && c.place < b.size / 4 + 70); assertEquals("dav.complet", c.pack)
        val tout = Trio.series(b, "x"); val reste = Trio.series(b.copyOfRange(c.place, b.size), c.pack!!); assertEquals(setOf("dav", "fc24"), reste.keys); assertEquals(tout.getValue("fc24").t.size, reste.getValue("fc24").t.size)
        assertEquals("le temps coupé est compté", tout.getValue("fc24").t.last(), reste.getValue("fc24").t.last() + c.ms); assertEquals(0, coupeEnregistrement(ByteArray(2), 2, 1).place)
    }

    @Test
    fun lesTroisReglagesSontMieuxOuRien() {
        // Même partie et mêmes nombres que dans le calcul fait à part (Python)
        val o = java.io.ByteArrayOutputStream(); repeat(700) { n -> val c = 0.30 + 0.02 * (n % 11); for (v in (0..12).map { it / 12.0 } + List(5) { 0.98 } + List(3) { 0.70 } + List(6) { 0.98 } + (0 until 40).map { c + if (it % 4 < 2) 0.03 else -0.03 } + List(6) { 0.0 }) o.write(ech(17, v)) }
        val x = Trio; val s = x.series(o.toByteArray(), "dav.complet").getValue("dav"); val m = s.t.size / 2; val d = mapOf(25 to 8, 50 to 18, 75 to 34, 98 to 40); val j = Trio.Jeu("dav", x.resumer(s.t, s.g, 0, m), x.resumer(s.t, s.g, m, s.t.size), d, false)
        assertEquals(845, j.a.fenetres); assertEquals(350, j.a.poussees); assertEquals(845, j.b.fenetres); assertEquals(350, j.b.poussees); assertTrue(j.assez); val normal = Trio.Niveaux(Altitude.NORMALE, Longitude.NORMALE, Latitude.NORMALE)
        val n0 = x.notes(j.b, j.courbe(normal)); for ((k, v) in listOf(5.0213, 170.0, 55.1471, 3.8462, 17.0).withIndex()) assertEquals("note $k", v, n0[k], 0.01)
        assertEquals(1.0, x.cout(j, j.b, normal, n0, j.courbe(normal)), 1e-9); val t = x.chercher(listOf(j), normal)!!; assertEquals(Trio.Niveaux(2, 1, 3), t.niveaux); assertEquals(0.9289, x.cout(j, j.b, t.niveaux, n0, j.courbe(normal)), 0.001); assertEquals(listOf("dav"), t.jeux)
        val peu = x.series(partie(20, 0.38), "dav").getValue("dav"); assertNull(x.chercher(listOf(Trio.Jeu("dav", x.resumer(peu.t, peu.g, 0, 500), x.resumer(peu.t, peu.g, 500, peu.t.size), d, false)), normal))
        for (n in x.TOUS) { val y = j.courbe(n); assertTrue(y.toList().zipWithNext().all { (a, b) -> b >= a - 1e-9 } && y[100] == 100.0); assertEquals(n, Trio.Niveaux.lire(n.ecrire())) }; assertNull(Trio.Niveaux.lire("1,2")); assertNull(Trio.Niveaux.lire("1,2,7"))
    }

    @Test
    fun leControleVoitLaToucheEffacee() {
        val v = ControleTouches.lire(ControleTouches.ecrire(mapOf(0x09 to 0x0c, 0x0a to 1, 0x11 to 0))); assertEquals(mapOf(0x09 to 0x0c, 0x11 to 0), v)
        val t = listOf(EntreeBouton(0x09, 1, 0x09), EntreeBouton(0x11, 0, null)); assertEquals(mapOf(0x09 to 0x09), PalettesJeu.changees(t, v)); assertTrue(ControleTouches.lire(null).isEmpty()); assertTrue(ControleTouches.lire("a:b;3").isEmpty())
    }
}

/** 15.3 : l'écran Jouer rangé. */
class JouerRange1530Test {
    @Test
    fun lesDeuxEcransSontDansJouer() {
        assertEquals("Mes sticks", TITRES[ONGLET_MES_STICKS]); assertEquals("Mes gâchettes", TITRES[ONGLET_MES_GACHETTES]); assertEquals("Ce soir", TITRES[ONGLET_SOIR])
        for (o in listOf(0, ONGLET_MES_STICKS, ONGLET_MES_GACHETTES)) { assertTrue(surJouer(o)); assertEquals(0, principalDe(o)) }; assertFalse(surJouer(ONGLET_AVANCE)); assertFalse(surJouer(ONGLET_SOIR))
        assertFalse(detailFermeteSticks().contains("L2"))
    }
}

/** 15.4 : la visée du stick droit à part. */
class Visee1540Test {
    @Test
    fun seuleLaViseeChange() {
        val x = Visee; for (j in TripleCamera.VISEE.keys) assertTrue(j, x.est(TripleCamera.visee(j))); for (r in listOf("wolong:tq_camexploration", "wolong:tq_cameranette", "fc24:act_changement", "nba2k26:tir_poste__fin", "tq_arc", null)) assertFalse("$r", x.est(r))
        assertEquals("comme la caméra", x.nom(null)); assertEquals("", x.signature(1)); assertNull(x.pour(1, "dav", "dav:tq_camvisee"))
        try { x.niveaux = x.FINE; assertEquals(x.FINE, x.pour(1, "wolong", "wolong:tq_camvisee")); assertNull(x.pour(1, "wolong", "wolong:tq_camexploration")); assertNull(x.pour(0, "wolong", "wolong:tq_camvisee")); assertNull(x.pour(1, "f1", "f1:tq_arc")); assertEquals("|vi1,3,1", x.signature(1)); assertEquals("", x.signature(0)) } finally { x.niveaux = null }
    }
    @Test
    fun chaqueNiveauEstPlusFin() {
        val h = HauteurSticks; val x = Visee
        for (j in TripleCamera.VISEE.keys) for (q in DegresFoot.tous(j, 1).filter { it.demis.isNotEmpty() }) for (f in 0..4) for (t in listOf(160, 324)) { val d = Fermete.adapter(h.adapter(q.demis, 160, t, h.GESTE), f)
            fun c(n: Trio.Niveaux) = Longitude.adapter(Latitude.adapter(d, n.latitude, j), n.longitude, j).let { DegresFoot.appliquer(DegresFoot.Prereglage("x", "x", "", it), 0, n.altitude) }
            val l = listOf(Trio.Niveaux(2, 2, 3), x.FINE, x.TRES_FINE).map { n -> c(n).also { p -> assertTrue("$j ${q.id} $p", p.size == 11 && p.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second }) } }
            for (g in listOf(6, 10, 14)) { val v = l.map { CurvePoints.atLisse(it, CourseSticks.pourcent(g)) }; assertTrue("$j ${q.id} ferme $f hauteur $t à ${g / 2}° : $v", v[1] <= v[0] + 1 && v[2] <= v[1] + 1) } }
    }
}

/** 15.5 : la visée plus tôt. */
class ViseeRapide1550Test {
    @Test
    fun seuleLaViseeDeL2PartPlusTot() {
        val x = Visee
        for ((j, g) in TripleCamera.VISEE) assertEquals(j, g == 0, x.rapide(g, TripleCamera.visee(j)))
        for (r in listOf("wolong:tq_camexploration", "fc24:act_changement", "nba2k26:tir_poste__fin", null)) assertFalse("$r", x.rapide(0, r))
        assertEquals(0.35f, x.seuil(false), 0f); assertEquals(0.15f, x.seuil(true), 0f)
        assertTrue(x.seuil(true) > 0.10f)   // au-dessus du seuil du relâchement
        try { x.fois = 0; x.totalMs = 0L; assertNull(x.mesure()); x.fois = 2; x.totalMs = 90L; assertTrue(x.mesure()!!.startsWith("en place en 45 ms")) } finally { x.fois = 0; x.totalMs = 0L }
    }
}

/** 15.6 : Dragon Age vise avec R2. */
class DragonAgeR21560Test {
    @Test
    fun laViseeDeDragonAgeEstSurR2() {
        assertEquals(1, TripleCamera.VISEE["dav"]); assertEquals("dav:tq_camvisee", TripleCamera.regle("dav", "sTient_1")); assertFalse(TripleCamera.regle("dav", "sTient_0") == "dav:tq_camvisee")
        for (j in DoubleLarge.ARRET_SEUL) assertTrue(marcheL2(j).contains("L2"))   // ces jeux gardent la marche discrète
    }
}

/** 15.7 : le tir à part de NBA 2K26. */
class TirAPart1570Test {
    @Test
    fun seulLeStickTenuEnBasDansNba() {
        val x = TirAPart
        try {
            x.niveau = x.ETEINT; assertFalse(x.geste("nba2k26.nbapostes", 1, false, false)); assertEquals("", x.signature(1))
            x.niveau = x.NORMAL; assertTrue(x.geste("nba2k26.nbapostes", 1, false, false)); assertFalse(x.geste("fc24.fc24postes", 1, false, false))
            for (d in listOf(-1, 0, 2, 3)) assertFalse(x.geste("nba2k26", d, false, false)); assertFalse(x.geste("nba2k26", 1, true, false)); assertFalse(x.geste("nba2k26", 1, false, true))
            assertEquals("", x.signature(0)); assertEquals("|ta2", x.signature(1)); assertNull(x.degres(x.ETEINT))
        } finally { x.niveau = x.ETEINT }
        assertEquals(x.REGLE, reglagesTirAPart().single().let { "${it.jeu}:${it.id}" })
    }
    @Test
    fun leTempoSuitLeChoix() {
        val x = TirAPart; val h = HauteurSticks
        for (f in 0..4) for (la in 0..4) for (t in listOf(220, 324)) {
            val v = listOf(x.RAPIDE, x.NORMAL, x.LENT).map { n -> val b = x.degres(n)!!.demis
                val d = if (x.fixe(n)) b else Latitude.adapter(Fermete.adapter(h.adapter(b, 220, t, h.GESTE), f), la, x.JEU)
                val c = DegresFoot.appliquer(DegresFoot.Prereglage("x", "x", "", d))
                assertTrue("$c", c.size == 11 && c.zipWithNext().all { (p, q) -> q.first > p.first && q.second >= p.second }); x.tempo(c) }
            assertTrue("fermeté $f latitude $la hauteur $t : $v", v[0] < v[1] && v[1] < v[2])
        }
    }
    @Test
    fun laMesureSeparePousseEtLacher() {
        val x = TirAPart
        try { x.pousses = 0; x.laches = 0; x.pouceMs = 0L; assertNull(x.mesure())
            x.debut(0L); x.suivre(-1f, 500L); x.suivre(0f, 550L); x.suivre(0.9f, 600L); x.suivre(1f, 700L); x.fin(); assertEquals(1, x.pousses); assertEquals(100L, x.pouceMs)
            x.debut(0L); x.suivre(-1f, 500L); x.suivre(0f, 550L); x.fin(); assertEquals(1, x.laches); assertFalse(x.pris); x.fin(); assertEquals(1, x.laches)
        } finally { x.pousses = 0; x.laches = 0; x.pouceMs = 0L; x.pris = false }
    }
}

/** 15.8 : la visée pendant le tir, et L2 sans attente dans FC 24 et 2K26. */
class ViseeTir1580Test {
    @Test
    fun plusCalmeQueLaVisee() {
        val x = ViseeTir; val h = HauteurSticks; val avant = Visee.niveaux
        try {
            Visee.niveaux = Visee.FINE; x.crans = 0; assertFalse(x.utile("cp2077")); assertEquals("", x.signature(1))
            x.crans = 1; assertTrue(x.utile("cp2077")); assertFalse(x.utile("wolong")); assertEquals(Trio.Niveaux(0, 4, 0), Visee.pour(1, "swo", "swo:tq_viseetir")); assertEquals(Visee.FINE, Visee.pour(1, "swo", "swo:tq_camvisee")); assertEquals("|vt1", x.signature(1)); assertEquals("", x.signature(0))
            Visee.niveaux = Visee.TRES_FINE; assertFalse(x.utile("cp2077")); Visee.niveaux = null; assertNull(Visee.pour(1, "swo", "swo:tq_camvisee"))
            x.posee = true; x.dernierR2 = 1000L; assertFalse(x.rendre(1400L)); assertTrue(x.rendre(1500L))
        } finally { x.crans = 0; x.posee = false; x.dernierR2 = 0L; Visee.niveaux = avant }
        assertFalse(x.est("dav:tq_viseetir")); assertFalse(x.est(null)); assertEquals(x.JEUX.map { x.regle(it) }, reglagesViseeTir().map { "${it.jeu}:${it.id}" })
        for (j in x.JEUX) for (q in DegresFoot.tous(j, 1).filter { it.demis.isNotEmpty() }) for (f in 0..4) for (b in Trio.TOUS) {
            val d = Fermete.adapter(h.adapter(q.demis, 220, 324, h.GESTE), f)
            val v = (0..2).map { k -> val n = x.niveaux(b, k); DegresFoot.appliquer(DegresFoot.Prereglage("x", "x", "", Longitude.adapter(Latitude.adapter(d, n.latitude, j), n.longitude, j)), 0, n.altitude) }
            for (g in listOf(6, 10, 14, 18)) { val w = v.map { CurvePoints.atLisse(it, CourseSticks.pourcent(g)) }; assertTrue("$j ${q.id} $f $b $w", w[1] <= w[0] + 2 && w[2] <= w[1] + 2) }
        }
    }
    @Test
    fun l2SansAttenteDansDeuxJeux() {
        val x = ViseeTir; assertTrue(x.l2Directe(0, "fc24.fc24postes")); assertTrue(x.l2Directe(0, "nba2k26.nbapostes")); assertFalse(x.l2Directe(1, "fc24.fc24postes")); assertFalse(x.l2Directe(0, "wolong.complet")); assertFalse(x.l2Directe(0, "f1.complet"))
    }
}

/** 15.9 : le volant à part, et le tir à part avec une gâchette. */
class VolantAPart1590Test {
    @Test
    fun ilRouleApresUneSeconde() {
        val x = VolantAPart
        try {
            x.oublier(); assertFalse(x.roule(false, true, 1000L)); assertFalse(x.roule(false, true, 1900L)); assertTrue(x.roule(false, true, 2000L)); x.pose = true
            assertTrue(volantGarde(0, "swo:tq_arretlarge")); assertFalse(volantGarde(0, x.regle("swo"))); assertFalse(volantGarde(1, "swo:tq_camvisee"))
            assertTrue(x.roule(true, false, 4000L)); assertFalse(x.roule(false, false, 5000L))
            x.oublier(); assertFalse(volantGarde(0, "swo:tq_arretlarge")); assertFalse(x.roule(false, true, 1000L)); assertFalse(x.roule(false, false, 1500L)); assertFalse(x.roule(false, true, 2100L))   // coup par coup
            x.oublier(); assertFalse(x.roule(true, true, 1000L)); assertFalse(x.roule(true, true, 3000L)); assertFalse(x.roule(false, true, 3500L))   // tir en visant
        } finally { x.oublier() }
        assertEquals(x.JEUX.map { x.regle(it) }, reglagesVolantAPart().map { "${it.jeu}:${it.id}" }); assertNull(Visee.pour(0, "cp2077", "cp2077:tq_conduite"))
    }
    @Test
    fun plusDouxQuaPied() {
        val x = VolantAPart; val h = HauteurSticks
        for (f in 0..4) for (la in 1..4) for (t in listOf(220, 324)) {
            fun c(d: Map<Int, Int>, n: Trio.Niveaux) = DegresFoot.appliquer(DegresFoot.Prereglage("x", "x", "", Longitude.adapter(Latitude.adapter(Fermete.adapter(h.adapter(d, 220, t, h.GESTE), f), n.latitude, "swo"), n.longitude, "swo")), 0, n.altitude).also { p -> assertTrue("$p", p.size == 11 && p.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second }) }
            val l = listOf(c(mapOf(25 to 11, 50 to 22, 75 to 32, 98 to 40), Trio.Niveaux(2, 2, la)), c(x.DEGRES.demis, x.niveaux(1)), c(x.DEGRES.demis, x.niveaux(2)))
            for (g in listOf(10, 14, 18)) { val v = l.map { CurvePoints.atLisse(it, CourseSticks.pourcent(g)) }; assertTrue("$f $la $t $g $v", v[1] <= v[0] + 1 && v[2] <= v[1] + 1) }
        }
    }
    @Test
    fun leTirAvecUneGachette() {
        val x = TirAPart
        try { x.niveau = x.NORMAL
            for (m in 0..3) { x.gachettes = m; assertTrue(x.geste("nba2k26", 1, false, false)); assertEquals(m and 1 != 0, x.geste("nba2k26", 1, false, true)); assertEquals(m and 2 != 0, x.geste("nba2k26", 1, true, false)); assertEquals(m == 3, x.geste("nba2k26", 1, true, true)); assertFalse(x.geste("nba2k26", 2, false, true)) }
        } finally { x.niveau = x.ETEINT; x.gachettes = 0 }
    }
}

/** 16.0 : la visée de L2 n'a plus besoin d'un profil prêt. */
class CacheL21600Test {
    @Test
    fun seuleLaViseeDeL2SEnPasse() {
        fun r(v: String, stick: Boolean = true, side: Int = 1) = Triple(stick, side, v)
        val v = r("wolong:tq_camvisee")
        assertTrue(cacheL2Inutile(listOf(v), 0, true)); assertFalse(cacheL2Inutile(listOf(v), 0, false)); assertFalse(cacheL2Inutile(emptyList(), 0, true))
        assertFalse(cacheL2Inutile(listOf(r("dav:tq_camvisee")), 1, true)); assertFalse(cacheL2Inutile(listOf(r("dav:tq_roue__complet")), 0, true)); assertFalse(cacheL2Inutile(listOf(v, r("wolong:tq_furtif", side = 0)), 0, true))
    }
}

/** 16.1 : « Tir extérieur du pied » mettait Rond sur les quatre palettes. */
class UneSeulePalette1610Test {
    @Test
    fun laPaletteGaucheBasseResteSeule() {
        val m = mapOf("P1" to 0x17, "P2" to 0x16, "P3" to 0x15, "P4" to 0x14); val p = m.values.toList()
        for (c in p) { val l = listOf(RegleL2(c, 7)); assertEquals("%02x".format(c), l, ToucheL2.partout(l, p, p, ToucheL2.confirmees(m))) }
        assertEquals(listOf(0x16, 0x15), ToucheL2.confirmees(mapOf("P1" to 0x17, "P2" to 0x16, "P3" to 0x15)))
        assertEquals(listOf(0x16, 0x15, 0x14), ToucheL2.confirmees(mapOf("P1" to 0x14, "P2" to 0x16, "P3" to 0x15, "P4" to 0x14)))
    }
}

/** 16.2 : le bouton qui inverse les palettes. */
class InverserPalettes1620Test {
    private val phys = mapOf("P1" to 0x17, "P2" to 0x16, "P3" to 0x15, "P4" to 0x14, "SAXG" to 0x12)
    @Test
    fun chaquePaletteChangeDePlace() {
        val x = InverserPalettes
        assertEquals(listOf("P4", "P3", "P2", "P1"), PalettesJeu.TOUCHES.map { x.autre(it, x.COTES) })
        assertEquals(listOf("P2", "P1", "P4", "P3"), PalettesJeu.TOUCHES.map { x.autre(it, x.HAUTEURS) })
        assertEquals(listOf("P3", "P4", "P1", "P2"), PalettesJeu.TOUCHES.map { x.autre(it, 3) }); assertEquals("SAXG", x.autre("SAXG", 3))
        assertTrue(x.vers(phys - "P1", 1).isEmpty()); assertEquals(phys, x.places(phys, 0)); assertEquals(0x14, x.places(phys, 1)["P1"]); assertEquals(0x12, x.places(phys, 3)["SAXG"])
    }
    @Test
    fun allerRetourSansRienPerdre() {
        val x = InverserPalettes; val l = listOf(RegleL2(0x17, 7), RegleL2(0x16, 8), RegleL2(0x15, 5), RegleL2(0x0a, 12), RegleL2(0x13, 6)); val n = mapOf(0x14 to 0, 0x15 to 5, 0x16 to 8, 0x17 to 7, 0x18 to 3)
        for (avant in 0..3) for (apres in 0..3) { val d = x.vers(phys, avant xor apres); val r = x.regles(l, d)
            assertEquals(l.size, r.map { it.palette }.distinct().size); assertEquals(l.map { it.action }, r.map { it.action }); assertEquals(l.map { it.palette }, x.regles(r, d).map { it.palette })
            assertEquals(n, x.normales(x.normales(n, d), d)); assertEquals(3, x.normales(n, d)[0x18]) }
        assertEquals(mapOf(0x17 to 0, 0x16 to 5, 0x15 to 8, 0x14 to 7, 0x18 to 3), x.normales(n, x.vers(phys, x.COTES)))
    }
}

/** 16.4 : le tir en deux temps. */
class TirDeuxTemps1640Test {
    @Test
    fun lePalierRalentitAToutSeuil() {
        val x = TirAPart; val c = x.COURBE_DEUX; assertEquals(11, c.size); assertTrue(c.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second }); assertEquals(0 to 0, c.first()); assertEquals(100 to 100, c.last())
        for (s in listOf(40, 50, 60, 80)) assertTrue("$s ${x.tempo(c, s)}", x.tempo(c, s) in 74..86)
        val lent = DegresFoot.appliquer(x.degres(x.LENT)!!); assertTrue(x.tempo(c, 50) > x.tempo(lent, 50) + 15); assertTrue(CurvePoints.atLisse(c, 87) >= 99)
        try { x.niveau = x.DEUX; assertEquals(c, x.points(x.REGLE)); assertNull(x.points("nba2k26:tir_suspension")); assertNull(x.points(null)); assertEquals("|ta4", x.signature(1)); x.niveau = x.LENT; assertNull(x.points(x.REGLE)) } finally { x.niveau = x.ETEINT }
        assertEquals(6, x.NOMS.size)
    }
}

/** 16.5 : les dribbles en deux temps. */
class DribbleDeux1650Test {
    @Test
    fun lePalierEtLesRegles() {
        val x = DribbleDeux; val c = x.COURBE; assertEquals(11, c.size); assertTrue(c.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second })
        assertTrue(CurvePoints.atLisse(c, 44) < 40); assertTrue(CurvePoints.atLisse(c, 56) >= 99)
        try { assertFalse(x.pour("nba2k26:nba_crossover", null, false)); x.actif = true; val b = "nba2k26:tir_suspension"
            assertTrue(x.pour("nba2k26:nba_crossover", b, false)); assertTrue(x.pour(b, b, true)); assertFalse(x.pour("nba2k26:tir_flotteur", b, true)); assertFalse(x.pour(TirAPart.REGLE, b, false)); assertFalse(x.pour("fc24:geste_roulette", b, false)); assertFalse(x.pour(null, b, false))
            assertEquals("|dd", x.signature(1)); assertEquals("", x.signature(0)) } finally { x.actif = false }
    }
}

/** 16.6 : le tir en quatre temps. */
class TirQuatreTemps1660Test {
    @Test
    fun lesMarchesRetiennentLeLacher() {
        val x = TirAPart; val c = x.COURBE_QUATRE; assertEquals(11, c.size); assertTrue(c.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second }); assertEquals(100, c.last().second)
        for (s in listOf(30, 50, 80)) assertTrue("$s", x.tempo(c, s) < x.tempo(x.COURBE_DEUX, s) - 7)   // la force tient jusqu'à plus près du centre
        assertTrue(CurvePoints.atLisse(c, 42) >= 99)
    }
    @Test
    fun laCourbeSuitLeGeste() {
        val x = TirAPart; val garde = x.derniers.toList()
        try { x.derniers.clear(); x.niveau = x.QUATRE; assertEquals(x.COURBE_QUATRE, x.points(x.REGLE)); assertEquals("|ta5", x.signature(1)); assertNull(x.points("nba2k26:tir_suspension"))
            for (i in 1..3) x.noter(true); assertFalse(x.pousseur()); x.noter(true); assertTrue(x.pousseur()); assertEquals(x.COURBE_DEUX, x.points(x.REGLE)); assertEquals("|ta5p", x.signature(1))
            for (i in 1..12) x.noter(false); assertEquals(x.GARDES, x.derniers.size); assertFalse(x.pousseur()); assertFalse(x.pousseur(listOf(true, true, false, false)))
            x.derniers.clear(); x.fin(); assertTrue(x.derniers.isEmpty())
        } finally { x.niveau = x.ETEINT; x.derniers.clear(); x.derniers.addAll(garde) }
    }
}

/** 16.7 : deux niveaux de fermeté de plus pour les sticks. */
class FermeteExtreme1670Test {
    @Test
    fun toujoursPlusDurEtToujoursAtteint() {
        val f = Fermete; val h = HauteurSticks; assertEquals(8, f.NOMS.size); assertEquals(7, f.NOMS_G.size)
        for (j in DegresFoot.JEUX) for (s in 0..1) for (q in DegresFoot.tous(j, s).filter { it.demis.isNotEmpty() }) for (t in listOf(160, 220, 324)) {
            val b = h.adapter(q.demis, 220, t, h.GESTE); val l = f.NOMS.indices.map { f.adapter(b, it) }
            for ((a, c) in l.zipWithNext()) for (k in listOf(25, 50, 75, 98)) assertTrue("$j ${q.id} $t $k $l", c.getValue(k) >= a.getValue(k) - 1)
            for (d in l) { assertTrue("$d", d.getValue(98) <= maxOf(43, b.getValue(98))); assertTrue("$d", d.getValue(25) < d.getValue(50) && d.getValue(50) < d.getValue(75) && d.getValue(75) < d.getValue(98)) }
            for (n in 5..7) for (la in Latitude.NOMS.indices) for (lo in 0..4) for (al in 0..4) { val c = DegresFoot.appliquer(DegresFoot.Prereglage("x", "x", "", Longitude.adapter(Latitude.adapter(l[n], la, j), lo, j)), 0, al)
                assertTrue("$j ${q.id} $n $la $lo $al $c", c.size == 11 && c.zipWithNext().all { (x, y) -> y.first > x.first && y.second >= x.second }) }
        }
        val sien = h.adapter(mapOf(25 to 11, 50 to 22, 75 to 33, 98 to 41), 220, 324, h.GESTE); assertTrue(f.adapter(sien, 5).getValue(98) >= f.adapter(sien, 4).getValue(98) + 4); assertTrue(f.adapter(sien, 6).getValue(98) >= f.adapter(sien, 5).getValue(98) + 4)
    }
}

/** 16.8 : deux niveaux d'anti-rebond de plus. */
class AntiRebondExtreme1680Test {
    @Test
    fun deuxZonesDePlus() {
        val x = AntiRebond; assertEquals(x.ZONES.size, x.NOMS.size); assertEquals(8, x.ZONES.size); assertEquals(listOf(12, 14, 16, 25), x.ZONES.takeLast(4)); assertTrue(x.ZONES.zipWithNext().all { (a, b) -> b > a })
        assertEquals(14, x.avec(null, 5, "fc24")); assertEquals(16, x.avec(3, 6, "nba2k26")); assertEquals(20, x.avec(20, 6, "nba2k26")); assertEquals(3, x.avec(3, 6, "f1")); assertNull(x.avec(null, 6, null))
    }
}

/** 16.9 : L2 et R2, extrême et extrême +, en course longue et courte. */
class FermeteGachettesExtreme1690Test {
    @Test
    fun plusDurEtAFondAuMemeEndroit() {
        val x = FermeteG
        for (j in DegresFoot.JEUX) for (a in Symbiose.de(j)) for (s in 0..1) { val p = AnglesSticks.parAngles(Symbiose.enPourcent(a.gachette(s))); val max = p.first { it.second >= 98 }.first
            for (n in 5..6) { val c = x.longue(p, n); assertTrue("$j ${a.id} $s $n $c", c.size == 11 && c.first() == (0 to 0) && c.last() == (100 to 100) && c.zipWithNext().all { (u, v) -> v.first > u.first && v.second >= u.second }); assertTrue("maximum gardé $c", CurvePoints.at(c, max) >= 98)
                for (k in listOf(max / 4, max / 2, max * 3 / 4)) assertTrue("$j ${a.id} $n $k $c", CurvePoints.at(c, k) <= CurvePoints.at(x.longue(p, n - 1), k) + 2) } }
        for (s in 0..1) for (m in listOf(Symbiose.VIVE, Symbiose.SOUPLE, Symbiose.FINE)) { val p = Symbiose.courbeCourte(s, m, null); for (n in 5..6) { val c = x.courte(p, n); val b = x.courte(p, n - 1)
            assertEquals(p.indexOfFirst { it.second == 100 }, c.indexOfFirst { it.second == 100 }); assertTrue("$c", c.drop(1).all { it.second > 0 } && c.zip(b).all { (u, v) -> u.second <= v.second }) } }
    }
}

/** 17.0 : anti-rebond extrême de L2 et R2. */
class RebondGExtreme1700Test {
    @Test
    fun leDebutPlatVaPlusLoinSansToucherLeMaximum() {
        val x = RebondG; assertEquals(4, x.NOMS.size); assertEquals(17, x.plat(0, 2, 70)); assertEquals(24, x.plat(0, 3, 70)); assertEquals(46, x.plat(1, 3, 70)); assertEquals(42, x.plat(1, 3, 50)); assertEquals("jamais moins que complet", 38, x.plat(1, 3, 30))
        for (j in DegresFoot.JEUX) for (a in Symbiose.de(j)) for (s in 0..1) for (n in 0..6) { val p = FermeteG.longue(AnglesSticks.parAngles(Symbiose.enPourcent(a.gachette(s))), n); val max = Math.round(AnglesSticks.position(p, 98)); val f = x.plat(s, 3, max); val c = x.pied(p, f)
            assertTrue("$j ${a.id} $s $n $c", c.size == 11 && c.zipWithNext().all { (u, v) -> v.first > u.first && v.second >= u.second }); if (max >= f + 8) { assertEquals(0, CurvePoints.at(c, f)); assertTrue("$c", CurvePoints.at(c, max) >= 97) } }
    }
    @Test
    fun leFiltreDeR2MonteAussi() {
        val f = FiltreRebondG(); f.haut = RebondG.HAUT_EXTREME; f.suivre(0.9f, 1000); f.suivre(0f, 1100); assertEquals(0f, f.suivre(0.48f, 1130)); assertEquals(0f, f.suivre(0f, 1160)); assertEquals(1, f.ignores); assertEquals(0.6f, f.suivre(0.6f, 1200))
        val g = FiltreRebondG(); g.suivre(0.9f, 1000); g.suivre(0f, 1100); assertEquals("niveaux d'avant : inchangé", 0.48f, g.suivre(0.48f, 1130))
    }
}

/** 17.1 : le test des touches. */
class TestTouches1710Test {
    @Test
    fun unRebondNEstPasUnAppui() {
        val c = CompteurTouches(); assertEquals("Aucune touche vue pour l'instant", c.texte())
        c.appui("Croix", 1000); c.lache("Croix", 1080); c.appui("Croix", 1092); c.lache("Croix", 1100); assertEquals(1, c.touches["Croix"]!!.appuis); assertEquals(1, c.touches["Croix"]!!.rebonds); assertEquals(12L, c.touches["Croix"]!!.plusCourt)
        c.appui("Croix", 1180); c.appui("Croix", 1190); c.lache("Croix", 1250); assertEquals("double appui rapide du pouce : un vrai appui", 2, c.touches["Croix"]!!.appuis); assertEquals(1, c.touches["Croix"]!!.rebonds)
        c.appui("Rond", 1255); c.lache("Rond", 1300); assertEquals(3, c.total); assertTrue(c.texte(), c.texte().contains("Rond : 1 appuis, aucun rebond"))
        assertEquals(listOf("Flèche gauche"), TestTouches.fleches(-1f, 0f).filter { it.value }.keys.toList()); assertTrue(TestTouches.fleches(0f, 0f).none { it.value })
    }
}

/** 17.3 : L2 et R2 en deux étages. */
class DeuxEtages1730Test {
    @Test
    fun unPalierPuisTout() {
        val x = DeuxEtages
        for (s in 0..1) for (n in 1..2) for (pied in listOf(6, RebondG.PIEDS[s], RebondG.PIEDS_EXTREME[s])) { val c = x.longue(s, n, pied)!!; val b = x.debut2(s, pied)
            assertEquals(11, c.size); assertEquals("rien avant l'anti-rebond", 0, CurvePoints.at(c, pied)); assertTrue(CurvePoints.at(c, pied + 5) in x.FORCES[n]..x.FORCES[n] + 2); assertTrue(CurvePoints.at(c, b) in x.FORCES[n]..x.FORCES[n] + 2)
            assertEquals(100, CurvePoints.at(c, x.plein(s, pied))); assertTrue("plein avant 88 %", x.plein(s, pied) <= 72); assertTrue("palier assez large", b - pied >= 12) }
        assertNull(x.longue(0, 0, 17)); val k = listOf(0 to 0, 1 to 25, 2 to 60, 3 to 100, 100 to 100); assertEquals(listOf(0, 30, 30, 100, 100), x.courte(listOf(0 to 0, 1 to 30, 2 to 60, 3 to 100, 100 to 100), 1).map { it.second }); assertEquals(k, x.courte(k, 0))
        try { x.niveaux[1] = 1; assertTrue(x.agit(1, "fc24")); assertFalse(x.agit(1, "f1")); assertFalse(x.agit(0, "fc24")); assertEquals("|de1", x.signature(1, "nba2k26")); assertEquals("", x.signature(1, "f1")) } finally { x.niveaux[1] = 0 }
    }
}

/** 17.4 : les deux étages suivent la fermeté, et le palier garde l'effet. */
class DeuxEtages1740Test {
    @Test
    fun lesEtagesSuiventLaFermete() {
        val x = DeuxEtages
        for (s in 0..1) for (n in 1..2) for (pied in listOf(6, RebondG.PIEDS[s], RebondG.PIEDS_EXTREME[s])) { var avant = 0
            for (fm in 0..6) { val c = x.longue(s, n, pied, fm)!!; val a = x.palier(pied, fm); val b = x.debut2(s, pied, fm); val fin = x.plein(s, pied, fm)
                assertEquals(11, c.size); assertTrue("palier large $s $pied $fm", b - a >= 8); assertTrue("le palier garde l'effet", (a..b).all { CurvePoints.at(c, it) in x.FORCES[n]..x.FORCES[n] + 2 })
                assertEquals(100, CurvePoints.at(c, fin)); assertTrue("plein avant 88 %", fin <= 88); assertTrue("plus ferme, plus loin", fin > avant); avant = fin
                if (fm > 0) assertTrue("plus dur au début de l'étage 1", CurvePoints.at(c, pied + 2) <= CurvePoints.at(x.longue(s, n, pied, fm - 1)!!, pied + 2)) } }
        val k = listOf(0 to 0, 1 to 20, 2 to 45, 3 to 70, 4 to 100, 100 to 100); assertEquals(listOf(0, 4, 20, 50, 100, 100), x.courte(k, 2, 2).map { it.second }); assertEquals(k, x.courte(k, 0, 6))
    }
}

/** 17.5 : l'amplitude, la distance entre le premier effet et le maximum. */
class Amplitude1750Test {
    @Test
    fun laDistanceChangeLaFormeReste() {
        val x = Amplitude; val et = DeuxEtages
        assertEquals(listOf(58, 68, 78, 88), (1..4).map { x.fin(38, it) }); assertEquals(listOf(45, 60, 74, 88), (1..4).map { x.fin(17, it) })
        for (s in 0..1) for (pied in listOf(6, RebondG.PIEDS[s], RebondG.PIEDS_EXTREME[s])) for (fm in 0..6) { val c = et.longue(s, 2, pied, fm)!!; val a = et.palier(pied, fm); val b = et.debut2(s, pied, fm); val m = et.plein(s, pied, fm)
            assertEquals(c, x.etirer(c, 0)); for (n in 1..4) { val r = x.etirer(c, n); val f = x.fin(pied, n); assertEquals(11, r.size); assertEquals("le début ne bouge pas", 0, CurvePoints.at(r, pied)); assertEquals(100, CurvePoints.at(r, f)); assertTrue(CurvePoints.at(r, f - 1) < 100)
                val milieu = Math.round(pied + ((a + b) / 2f - pied) * (f - pied) / (m - pied)); assertTrue("palier gardé $s $pied $fm $n : ${CurvePoints.at(r, milieu)}", CurvePoints.at(r, milieu) in 49..54) } }
        val direct = listOf(0 to 0, 2 to 100) + (1..9).map { 2 + it * 98 / 9 to 100 }; assertEquals("tout ou rien : intact", direct, x.etirer(direct, 4))
        try { assertNull(x.maximum(1, "fc24")); et.niveaux[1] = 2; assertEquals(et.plein(1, et.pied(1), FermeteG.niveaux[1]), x.maximum(1, "fc24")); x.niveaux[1] = 4; assertEquals(88, x.maximum(1, "fc24")); assertNull(x.maximum(1, "f1")) } finally { et.niveaux[1] = 0; x.niveaux[1] = 0 }
    }
}

/** 17.5 : l'amplitude des sticks garde les proportions. */
class AmplitudeSticks1750Test {
    @Test
    fun laDistanceChangeLesProportionsRestent() {
        val x = AmplitudeS; val d = mapOf(25 to 20, 50 to 28, 75 to 33, 98 to 37)
        assertEquals(d, x.adapter(d, 0, "nba2k26")); assertEquals("F1 garde ses degrés", d, x.adapter(d, 4, "f1")); assertEquals(mapOf(25 to 23, 50 to 33, 75 to 38, 98 to 43), x.adapter(d, 4, "nba2k26"))
        for (base in listOf(d, mapOf(25 to 11, 50 to 22, 75 to 33, 98 to 41), mapOf(25 to 30, 50 to 34, 75 to 38, 98 to 43), mapOf(25 to 5, 50 to 8, 75 to 11, 98 to 14))) for (n in 1..4) { val r = x.adapter(base, n, "fc24")
            assertEquals(x.FINS[n], r.getValue(98)); assertTrue("$base $n $r", r.getValue(25) >= 2 && r.values.zipWithNext().all { (a, b) -> b - a >= 3 })
            assertEquals(11, AnglesSticks.parAngles(r.mapValues { CourseSticks.pourcent(it.value) }).size) }
    }
}

/** 17.6 : les préréglages refaits pour toutes les couches. */
class PresetsNeufs1760Test {
    @Test
    fun lesVifsSontVifsLeDouxNeBougePas() {
        val x = PresetsNeufs; val h = HauteurSticks
        assertEquals("passe", x.repere("fc24", 0)!!.id); assertEquals("placement", x.repere("nba2k26", 0)!!.id); assertEquals("lointain", x.repere("nba2k26", 1)!!.id); assertEquals("doux", x.repere("horizon", 1)!!.id)
        val fA = Fermete.niveaux.copyOf()
        try { for (fm in listOf(0, 4, 6)) { Fermete.niveaux[0] = fm; Fermete.niveaux[1] = fm
            for (j in DegresFoot.JEUX) for (s in 0..1) for (p in DegresFoot.tous(j, s).filter { it.demis.size == 4 }) { x.jeux = emptySet(); val a = h.regler(p, j, s).demis; x.jeux = setOf(j); val n = h.regler(p, j, s).demis
                assertTrue("$j ${p.id} $a $n", n.values.zipWithNext().all { (u, v) -> v - u >= 3 }); assertTrue("jamais plus lent : $j ${p.id} $a $n", n.all { (k, v) -> v <= a.getValue(k) })
                assertEquals(11, DegresFoot.appliquer(h.regler(p, j, s)).size); if (p.id == x.repere(j, s)!!.id) assertEquals("le repère ne bouge pas", a, n) }
            if (fm == 6) { val c = DegresFoot.CHEVILLES; x.jeux = emptySet(); val a = h.regler(c, "nba2k26", 1).demis; x.jeux = setOf("nba2k26"); assertTrue(h.regler(c, "nba2k26", 1).demis.getValue(98) < a.getValue(98)); assertEquals("|pn", x.signature("nba2k26")); assertEquals("", x.signature("fc24")) } }
        } finally { x.jeux = emptySet(); fA.copyInto(Fermete.niveaux) }
    }
}

/** 17.8 : la force tombe d'un coup au lâcher. */
class LacherLourd1780Test {
    @Test
    fun plusLourdCoupePlusTot() {
        val x = LacherLourd; val r = "fc24:tq_arretlarge"
        assertNull(x.courbe(0, r, 0)); assertNull("stick droit : rien", x.courbe(1, r, 2)); assertNull("autre courbe : rien", x.courbe(0, "fc24:tq_large", 2)); assertNull(x.courbe(0, null, 2))
        for ((n, a, b) in listOf(Triple(1, 62, 76), Triple(2, 68, 80))) for (j in listOf("fc24:tq_arretlarge", "nba2k26:tq_arretnet", "dav:tq_arretlarge")) { val c = x.courbe(0, j, n)!!
            assertEquals(11, c.size); assertTrue(CurvePoints.at(c, a) <= 3); assertEquals(100, CurvePoints.at(c, b)); assertEquals("rien ne change au bord", 100, CurvePoints.at(c, 90)); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0, 11) + c.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())) }
        try { x.niveau = 2; assertEquals("|ll2", x.signature(0)); assertEquals("", x.signature(1)) } finally { x.niveau = 0 }
    }
}

/** 17.9 : le lâcher lourd de la caméra et de R2. */
class LacherLourd1790Test {
    @Test
    fun laCameraEtR2TombentDUnCoup() {
        val x = LacherLourd; val cam = "dav:tq_cameranette"
        assertNull(x.courbe(1, cam, 0)); assertNull("le geste de FC 24 garde le sien", x.courbe(1, "fc24:tq_gesteimmediat", 2)); assertNull(x.courbe(0, cam, 2))
        for (n in 1..2) { val c = x.courbe(1, cam, n)!!; assertEquals(100, CurvePoints.at(c, 90)); assertTrue(CurvePoints.at(c, 60) <= 3)
            val g = x.gachette(n)!!; assertEquals(11, g.size); assertEquals("posée assez enfoncée pour ne rien couper", 100, CurvePoints.at(g, x.minimumR2(n))); assertTrue(CurvePoints.at(g, 50) <= 3) }
        assertNull(x.gachette(0)); assertEquals(0, x.minimumR2(0)); assertTrue(x.minimumR2(2) <= 88)
        try { x.r2 = 1; x.droit = 2; assertEquals("|lr1", x.signatureG(1)); assertEquals("", x.signatureG(0)); assertEquals("|ll2", x.signature(1)); assertEquals("", x.signature(0)) } finally { x.r2 = 0; x.droit = 0 }
    }
}

/** 18.0 : le stick à glissement limité. */
class Sgl1800Test {
    @Test
    fun deuxPaliersEtLeMaximumReste() {
        val x = Sgl; val d = mapOf(25 to 24, 50 to 29, 75 to 32, 98 to 35); val c = x.courbe(d)!!; assertEquals(11, c.size)
        assertTrue("premier palier", (44..53).all { CurvePoints.at(c, it) in 33..37 }); assertTrue("second palier", (58..71).all { CurvePoints.at(c, it) in 63..67 }); assertTrue(CurvePoints.at(c, 78) >= 98); assertTrue("début ferme", CurvePoints.at(c, 38) <= 4)
        val fA = Fermete.niveaux.copyOf()
        try { for (fm in 0..7) { Fermete.niveaux[0] = fm; for (j in DegresFoot.JEUX) for (p in DegresFoot.tous(j, 0).filter { it.demis.size == 4 }) x.courbe(HauteurSticks.regler(p, j, 0).demis)?.let { k -> assertEquals(11, k.size); assertTrue("$j ${p.id} $k", k.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second }) } }
            x.actif = true; assertTrue(x.agit(0, "fc24", "fc24:tq_large")); assertFalse("droit", x.agit(1, "fc24", null)); assertFalse("volant", x.agit(0, "f1", null)); assertFalse(x.agit(0, "cp2077", VolantAPart.regle("cp2077"))) ; assertEquals("|sgl", x.signature(0)); assertEquals("", x.signature(1))
        } finally { x.actif = false; fA.copyInto(Fermete.niveaux) }
    }
}

/** 18.1 : les palettes de L2 et de R2 écrites d'avance sur leur profil. */
class PalettesPretes1810Test {
    private val x = PalettesPretes
    private fun table(p: Int, vararg e: Triple<Int, Int, Int>): ByteArray = byteArrayOf(0x19, 0, 0, p.toByte(), 9, 9, 9, 9, e.size.toByte()) + e.flatMap { (t, etat, s) -> if (etat == 1) listOf(t, 1, s) else if (etat == 0) listOf(t, 0) else listOf(t, 2, 1, 2, 3, 4) }.map { it.toByte() }.toByteArray()
    private fun pl(p: Int, t: Int) = ToucheL2.Place(p, t)
    @Test
    fun lesPalettesDAvanceSontInvisibles() {
        val joue = table(0, Triple(0x14, 1, 6), Triple(0x15, 0, 0), Triple(0x16, 2, 0), Triple(0x17, 1, 7)); val pret = table(1, Triple(0x14, 1, 3), Triple(0x15, 1, 5), Triple(0x16, 2, 0), Triple(0x17, 1, 7))
        val note = mapOf(pl(1, 0x14) to PalettesPretes.Avance(3, 6), pl(1, 0x15) to PalettesPretes.Avance(5, 0)); assertFalse(assignationsIdentiques(joue, pret))
        assertTrue("mêmes boutons pour le reste de l'appli", assignationsIdentiques(joue, x.masquer(1, pret, joue, note))); assertTrue("sans la table du profil joué, l'origine notée", assignationsIdentiques(joue, x.masquer(1, pret, null, note)))
        assertArrayEquals("autre profil : intact", pret, x.masquer(2, pret, joue, note)); val change = table(1, Triple(0x14, 1, 9), Triple(0x15, 0, 0), Triple(0x16, 2, 0), Triple(0x17, 1, 7)); assertArrayEquals("changée par quelqu'un d'autre : montrée telle quelle", change, x.masquer(1, change, joue, note))
        assertEquals(note, x.lire(x.ecrire(note))); assertTrue(x.lire(null).isEmpty()); assertTrue(x.lire("9,1,2,3;abc").isEmpty())
    }
    @Test
    fun onPoseCeQuiManqueEtOnRemetLeReste() {
        val v = mapOf(pl(1, 0x14) to 3, pl(1, 0x15) to 5); val n = mapOf(pl(1, 0x14) to PalettesPretes.Avance(3, 6), pl(1, 0x15) to PalettesPretes.Avance(5, 0))
        x.plan(true, v, emptyMap(), emptySet(), 0).let { assertEquals(v, it.poser); assertTrue(it.remettre.isEmpty()) }
        x.plan(true, v, n, n.keys, 0).let { assertTrue("tout est prêt", it.poser.isEmpty() && it.remettre.isEmpty()) }
        assertEquals("pas confirmée : reposée", setOf(pl(1, 0x15)), x.plan(true, v, n, setOf(pl(1, 0x14)), 0).poser.keys)
        x.plan(false, emptyMap(), n, n.keys, 0).let { assertEquals("option éteinte : tout est remis", n.keys.toList(), it.remettre); assertTrue(it.poser.isEmpty()) }
        assertTrue("profil pas encore reconstruit : on attend", x.plan(true, emptyMap(), n, n.keys, 0).remettre.isEmpty())
        assertEquals("jamais sur le profil joué", n.keys.toList(), x.plan(true, emptyMap(), n, n.keys, 1).remettre); assertTrue(x.plan(true, v, emptyMap(), emptySet(), 1).poser.isEmpty())
        assertEquals("une palette retirée de la carte", listOf(pl(1, 0x15)), x.plan(true, mapOf(pl(1, 0x14) to 3), n, n.keys, 0).remettre)
    }
}

/** 18.2 : après une écriture comme avant (L2 et R2 ensemble), les palettes d'avance sont toutes reposées. */
class PalettesPretes1820Test {
    @Test
    fun plusRienNEstSurApresUneEcritureNormale() {
        val x = PalettesPretes; val p = ToucheL2.Place(1, 0x14); val v = mapOf(p to 3); val n = mapOf(p to PalettesPretes.Avance(3, 6))
        try { x.sures.add(p); assertTrue(x.plan(true, v, n, x.sures, 0).poser.isEmpty()); palettesPretesPerdues(); assertEquals(v, x.plan(true, v, n, x.sures, 0).poser) } finally { x.sures.clear() }
    }
}

/** 18.3 : une fonction qui ne sert pas dans ce jeu dit où elle marche. */
class Ailleurs1830Test {
    @Test
    fun laRaisonEstEcrite() { val r = ailleurs(FlecheNette.JEUX); assertTrue(r, r.startsWith("Pas dans ce jeu") && r.count { it == ',' } == 2); assertTrue(ailleurs(JEUX_CACHE_GACHETTES).contains("aventure")) }
}

/** 18.4 : FC 24, le profil 3 porte le sprint. */
class Sprint1840Test {
    @Test
    fun leSprintPrendLesReglagesDuStickPousse() {
        val p = { s: Int -> if (s == 0) "fc24:tq_jockey" else "fc24:tq_explosif" }
        assertEquals(listOf(Triple(false, 0, "fc24:tq_jockey"), Triple(false, 1, "fc24:tq_explosif")), reglesSprint(emptyList(), p))
        assertEquals("ce que R2 donne déjà à L2 passe avant", listOf(Triple(false, 0, "fc24:x"), Triple(false, 1, "fc24:tq_explosif")), reglesSprint(listOf(Triple(false, 0, "fc24:x")), p)); assertTrue(reglesSprint(emptyList()) { null }.isEmpty())
        assertEquals("le profil prêt n'est pas réécrit", listOf(0, 1), profilsAEcrire(listOf(0, 1, 2), setOf(2), 0)); assertEquals("sauf si on joue dessus", listOf(0, 1, 2), profilsAEcrire(listOf(0, 1, 2), setOf(2), 2)); assertTrue(ailleurs(JEUX_CACHE_GACHETTES - "f1" + "fc24").endsWith("FC 24"))
    }
}

/** 18.6 : la force centrifuge du stick gauche. */
class Centrifuge1860Test {
    private fun x(a: Double, r: Double = 1.0) = (r * Math.cos(Math.toRadians(a))).toFloat()
    private fun y(a: Double, r: Double = 1.0) = (r * Math.sin(Math.toRadians(a))).toFloat()
    @Test
    fun unVirageNEstPasUnLacher() {
        val s = SuiviVirage(); var t = 1000L; for (k in 0..9) { assertEquals(0, s.suivre(x(178.0), y(178.0), true, t)); t += 16 }
        var debut = 0; for (k in 1..4) { if (s.suivre(x(178.0 + 6 * k), y(178.0 + 6 * k), true, t) == 1) debut++; t += 16 }; assertEquals("il passe par 180° sans se tromper", 1, debut); assertTrue(s.actif)
        assertEquals("stick immobile : pas encore", 0, s.fin(s.dernier + 999)); assertEquals(2, s.fin(s.dernier + 1000)); assertEquals(0, s.fin(s.dernier + 1200))
        s.vider(); for (r in listOf(1.0, 0.9, 0.75, 0.62, 0.4, 0.1)) { assertEquals("retour tout droit", 0, s.suivre(x(30.0, r), y(30.0, r), true, t)); t += 16 }
        s.vider(); s.suivre(x(0.0), y(0.0), true, t); assertEquals("après un trou, on ne compare pas", 0, s.suivre(x(90.0), y(90.0), true, t + 200)); assertEquals("pas à fond : rien", 0, s.suivre(x(120.0), y(120.0), false, t + 216)); assertFalse(s.actif)
    }
    @Test
    fun laCourbeEtSaRegle() {
        val c = Centrifuge; assertEquals(11, c.COURBE.size); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0, 11) + c.COURBE.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())); assertTrue(CurvePoints.at(c.COURBE, 57) >= 98)
        for (n in 1..2) { val l = LacherLourd.courbe(0, "fc24:tq_arretlarge", n)!!; for (k in 0..100) assertTrue("jamais moins de force qu'avec le lâcher lourd ($n, $k)", CurvePoints.at(c.COURBE, k) >= CurvePoints.at(l, k) - 1) }
        val l = reglagesCentrifuge(); assertEquals(DoubleLarge.JEUX.toSet(), l.map { it.jeu }.toSet()); assertFalse(l.any { it.jeu == "f1" }); for (r in l) assertTrue(CourseSticks.aFond("${r.jeu}:${r.id}", emptyList()))
        assertTrue(c.possible("fc24:tq_arretlarge", 1)); assertFalse("sans lâcher lourd", c.possible("fc24:tq_arretlarge", 0)); assertFalse(c.possible("fc24:tq_large", 1)); assertFalse(c.possible(null, 1))
        assertEquals("|cg", c.signature(c.REGLAGE)); assertEquals("", c.signature("tq_arretlarge")); assertTrue(estPrioritaire(c.RAISON)); assertFalse(estPrioritaire("fin de virage"))
    }
}

/** 18.7 : l'anti-rebond de R2 suit le jeu. */
class RebondSelonJeu1870Test {
    @Test
    fun completEnSportEtLegerEnAventure() {
        val x = RebondG; val av = IntArray(2) { x.niveaux.get(it) }; val on = x.selonJeu
        try { x.selonJeu = true
            for (n in 2..3) { x.niveaux.set(0, n); x.niveaux.set(1, n); for (j in listOf("fc24", "nba2k26")) { assertEquals(n, x.niveau(1, j)); assertTrue(x.dansLeJeu(1, j)) }
                for (j in ArretNet.AVENTURE) { assertEquals(j, 1, x.niveau(1, j)); assertFalse(x.dansLeJeu(1, j)); assertEquals("", x.signature(1, j)); assertEquals("la course en deux étages part du début", 6, DeuxEtages.pied(1, j)); assertEquals("L2 ne change pas", n, x.niveau(0, j)) } }
            x.niveaux.set(1, 0); assertEquals("coupé reste coupé", 0, x.niveau(1, "dav")); x.niveaux.set(1, 2); x.selonJeu = false; assertEquals(2, x.niveau(1, "dav")); assertTrue(x.dansLeJeu(1, "dav")); assertFalse(x.dansLeJeu(1, "f1"))
        } finally { x.selonJeu = on; for (i in 0..1) x.niveaux.set(i, av[i]) }
    }
}

/** 18.8 : le lâcher lourd de L2. */
class LacherL21880Test {
    @Test
    fun memeForceAFondEtChuteAuLacher() {
        val x = LacherL2; val c = x.COURBE; assertEquals(11, c.size); assertEquals("posée sans couper l'appui", 100, CurvePoints.at(c, x.minimum(null))); assertTrue(CurvePoints.at(c, 52) <= 3)
        assertEquals(68, x.minimum(null)); assertEquals("attend le maximum du joueur", 80, x.minimum(80)); assertFalse("f1" in x.JEUX); assertEquals(11, x.JEUX.size)
        val l = reglagesLacherL2(); assertEquals(x.JEUX.toSet(), l.map { it.jeu }.toSet()); for (r in l) { assertEquals(0, r.side); assertTrue(x.est("${r.jeu}:${r.id}")); assertTrue(REGLAGES_GACHETTES.any { it.jeu == r.jeu && it.side == 0 && it.id == r.id }) }
        assertFalse(x.est("fc24:tq_jockey__fc24postes")); assertFalse(x.est(null))
        val av = x.actif; try { x.actif = true; assertEquals("|l2l", x.signature(0)); assertEquals("", x.signature(1)); x.actif = false; assertEquals("", x.signature(0)) } finally { x.actif = av }
    }
}

/** 18.9 : le test de la zone à deux états. */
class TestZone1890Test {
    @Test
    fun unStickBloqueSeVoit() {
        val g = GardeStick(); g.noter(1f, 0f, 1f, 1000); assertFalse(g.fige(4999)); assertTrue("la même position pendant 4 s", g.fige(5000)); g.reprendre(5000); assertFalse(g.fige(5100)); g.noter(0.99f, 0.01f, 1f, 5200); assertFalse(g.fige(9000))
        g.noter(0.01f, 0f, 0.6f, 9100); assertFalse(g.forceBloquee(9500)); assertTrue("au centre, la force sort encore", g.forceBloquee(9600)); g.noter(0.01f, 0f, 0f, 9700); assertFalse(g.forceBloquee(20000)); assertFalse("immobile au centre : normal", g.fige(20000))
    }
    @Test
    fun leProfilDEssaiEstNoteEtRemis() {
        val z = TestZone; assertEquals(6, z.autreZone(16)); assertEquals(16, z.autreZone(7)); val b = byteArrayOf(0, 16, 0, 2, 5); assertEquals(listOf<Byte>(0, 6, 0, 2, 5), z.avecZone(b, 6).toList()); assertEquals("l'original ne bouge pas", 16, b[1].toInt())
        val m = mapOf(0x63 to byteArrayOf(11, -1, 100), 0x11 to b); val l = z.lire(z.ecrire(2, 0, m))!!; assertEquals(2, l.first); assertEquals(0, l.second); assertArrayEquals(m[0x63], l.third[0x63]); assertArrayEquals(b, l.third[0x11])
        for (x in listOf(null, "", "1|1|17=00", "3|0|17=00", "1|0|98=00", "1|0|17=0", "1|0|17=zz")) assertNull("$x", z.lire(x))
        assertTrue(texteTestZone(null, false, 1500, 0, 40, listOf(6, 7, 8), listOf(20, 30, 40)).let { it.startsWith("✅") && "7 % de course, 30 ms" in it }); assertTrue(texteTestZone("bloqué", true, 12, 0, 0, emptyList(), emptyList()).startsWith("❌"))
        for (c in z.CODES) assertTrue("un code connu", (c + 1) in ScufProtocol.ECRITURES_CONNUES)
    }
}

/** 19.0 : le test de la zone lit les blocs courts, et le lâcher lourd du stick droit dans 2K26. */
class LacherNba1900Test {
    @Test
    fun unBlocCourtEstLisible() {
        val z = TestZone; assertEquals(listOf<Byte>(0, 16), z.donnees(0x11, byteArrayOf(0x11, 0, 0, 0, 16))!!.toList()); assertEquals(listOf<Byte>(0, 16, 0, 0), z.donnees(0x11, byteArrayOf(0x11, 0, 0, 0, 16, 0, 0))!!.toList())
        assertEquals(1, z.donnees(0x13, byteArrayOf(0x13, 0, 0, 5))!!.size); assertNull(z.donnees(0x11, byteArrayOf(0x11, 0, 0, 0))); assertNull(z.donnees(0x13, byteArrayOf(0x13, 0, 0))); assertNull("refusé par la manette", z.donnees(0x11, byteArrayOf(0x11, 0, 1, 0, 16))); assertNull(z.donnees(0x11, null))
    }
    @Test
    fun leTirVersLeBasPeutEtreLourd() {
        val x = LacherLourd; val a = x.nba; val n = TirAPart.niveau
        try { TirAPart.niveau = TirAPart.QUATRE; x.nba = 0; assertNull(x.tir()); assertEquals(TirAPart.quatre(), TirAPart.points(TirAPart.REGLE)); val s = TirAPart.signature(1)
            for (k in 1..2) { x.nba = k; val c = TirAPart.points(TirAPart.REGLE)!!; assertEquals(x.tir(), c); assertEquals(11, c.size); assertEquals("à fond : toute la force", 100, CurvePoints.at(c, 85)); assertTrue(CurvePoints.at(c, 60) <= 4); assertTrue("réécrit", TirAPart.signature(1) != s); assertNull("les autres tirs ne changent pas", TirAPart.points("nba2k26:tir_stepback__fin")); assertEquals("", TirAPart.signature(0)) }
        } finally { x.nba = a; TirAPart.niveau = n }
    }
}

/** 19.1 : le stick droit au maximum. */
class DroitAuMaximum1910Test {
    @Test
    fun lePlusDurPossible() {
        val f = Fermete; assertEquals(7, f.dernier(1)); assertEquals("19.2 : le gauche aussi", 7, f.dernier(0)); assertEquals(7, f.NOMS_G.size); assertEquals(f.MAX, f.NOMS.size - 1); assertEquals(f.MAX, AntiRebond.ZONES.size - 1); assertEquals(AntiRebond.ZONES.size, AntiRebond.NOMS.size)
        val h = HauteurSticks; for (j in DegresFoot.JEUX) for (s in 0..1) for (q in DegresFoot.tous(j, s).filter { it.demis.size == 4 }) for (t in listOf(160, 220, 324)) { val d = h.adapter(q.demis, 160, t, h.GESTE); val r = f.adapter(d, f.MAX); val v = listOf(25, 50, 75, 98).map { r.getValue(it) }
            assertTrue("$j ${q.id} $v", v.zipWithNext().all { (a, b) -> b - a >= 3 } && v[3] >= 43); val e = f.adapter(d, 6); assertTrue("plus dur que extrême + : $v / $e", v[0] >= e.getValue(25) && v[1] >= e.getValue(50) && v[2] >= e.getValue(75)) }
        assertEquals(mapOf(25 to 26, 50 to 33, 75 to 38, 98 to 43), f.adapter(mapOf(25 to 7, 50 to 15, 75 to 22, 98 to 28), f.MAX))
        assertEquals(Longitude.NORMALE, f.longitude(f.MAX, 0)); assertEquals(4, f.longitude(f.MAX, 4)); assertEquals(0, f.longitude(6, 0)); assertEquals(25, AntiRebond.avec(null, f.MAX, "nba2k26")); assertNull(AntiRebond.avec(null, f.MAX, "f1"))
    }
    @Test
    fun lesDribblesSuivent() {
        val a = Fermete.niveaux[1]; val x = DribbleDeux; assertEquals(11, x.COURBE_DURE.size); assertTrue(x.COURBE_DURE.zipWithNext().all { (u, v) -> v.first > u.first && v.second >= u.second })
        for (k in 0..100) assertTrue("jamais plus de force qu'avant à $k", CurvePoints.at(x.COURBE_DURE, k) <= CurvePoints.at(x.COURBE, k))
        try { Fermete.niveaux[1] = 6; assertEquals(x.COURBE, x.courbe()); Fermete.niveaux[1] = Fermete.MAX; assertEquals(x.COURBE_DURE, x.courbe()) } finally { Fermete.niveaux[1] = a }
    }
}

/** 19.3 : la visée précise a sa propre courbe. */
class ViseePrecise1930Test {
    @Test
    fun laForceMonteSansACoup() {
        val x = Visee; for (z in AntiRebond.ZONES + 0) { val c = x.courbe(z); assertEquals(11, c.size); assertTrue("$z $c", c.zipWithNext().all { (a, b) -> b.first > a.first && b.second >= a.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1, 11) + c.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray()))
            assertTrue("presque rien au bord de la zone", CurvePoints.at(c, maxOf(z, 2)) <= 1); assertTrue(CurvePoints.at(c, 92) >= 98); for (k in 5..95) assertTrue("jamais de saut ($z, $k)", CurvePoints.at(c, k) - CurvePoints.at(c, k - 1) <= 5) }
    }
    @Test
    fun seulementPourLaVisee() {
        val x = Visee; val a = x.precise; try { x.precise = true; for (r in listOf("horizon:tq_camvisee", "horizon:tq_arc__complet")) assertEquals(DeclicVisee.pour(x.courbe(AntiRebond.zonePour(1, "horizon")), "horizon"), x.precisePour("horizon", r)); assertNull(x.precisePour("horizon", "horizon:tq_camexploration")); assertNull(x.precisePour("f1", "f1:tq_camvisee")); assertNull(x.precisePour(null, null)); assertTrue("|vp" in x.signature(1)); assertFalse("|vp" in x.signature(0))
            x.precise = false; assertNull(x.precisePour("horizon", "horizon:tq_camvisee")); assertFalse("|vp" in x.signature(1)) } finally { x.precise = a }
    }
}

/** 19.4 : la visée se règle seule. */
class ViseeSeule1940Test {
    /** Des corrections de 0,3 s séparées de 0,2 s ; [sens] : 1 ou -1. */
    private fun viser(m: MesureVisee, sens: List<Int>, pic: Float = 0.5f) { var t = 1000L; for (s in sens) { for (r in listOf(0.05f, 0.3f, pic, 0.3f, 0.05f)) { m.noter(s * r, 0f, t); t += 60 }; t += 200 } }
    @Test
    fun elleJugeLePouce() {
        val a = MesureVisee(); viser(a, List(8) { if (it % 2 == 0) 1 else -1 }); assertNull("pas assez", a.avis()); val b = MesureVisee(); viser(b, List(9) { if (it % 2 == 0) 1 else -1 }); assertEquals(8, b.depasses); assertEquals("il dépasse toujours : plus lente", 1, b.avis())
        val c = MesureVisee(); viser(c, List(9) { 1 }); assertEquals(8, c.courts); assertEquals("toujours trop court : plus rapide", -1, c.avis())
        val d = MesureVisee(); viser(d, List(9) { if (it / 2 % 2 == 0) 1 else -1 }); assertNull("partagé : elle attend", d.avis()); val e = MesureVisee(); viser(e, List(17) { if (it / 2 % 2 == 0) 1 else -1 }); assertEquals("moitié-moitié : bien réglée", 0, e.avis())
        val f = MesureVisee(); for (k in 0..20) f.noter(if (k % 2 == 0) 0.12f else -0.12f, 0f, 1000L + k * 60); assertEquals("trop petit pour compter", 0, f.depasses + f.courts); val g = MesureVisee(); viser(g, listOf(1)); g.coupure(); viser(g, listOf(-1)); assertEquals("deux visées ne se comparent pas", 0, g.depasses)
    }
    @Test
    fun lAntiRebondDroitSuitLeJeu() {
        val x = AntiRebond; val av = IntArray(2) { x.niveaux.get(it) }; val on = x.selonJeu
        try { x.selonJeu = true; for (s in 0..1) x.niveaux.set(s, 6); for (j in ArretNet.AVENTURE) { assertEquals(8, x.zonePour(1, j)); assertEquals("le gauche garde le sien", 16, x.zonePour(0, j)) }; for (j in listOf("nba2k26", "fc24", null)) assertEquals(16, x.zonePour(1, j))
            x.niveaux.set(1, 0); assertEquals("coupé reste coupé", 0, x.niveau(1, "horizon")); x.niveaux.set(1, 7); x.selonJeu = false; assertEquals(25, x.zonePour(1, "horizon")) } finally { x.selonJeu = on; for (s in 0..1) x.niveaux.set(s, av[s]) }
    }
    @Test
    fun chaqueCranEstPlusLent() {
        val v = ViseeSeule; for (z in AntiRebond.ZONES + 0) for (n in 0 until v.CRANS) { val c = Visee.courbe(z, n); assertEquals(11, c.size); assertTrue(c.zipWithNext().all { (p, q) -> q.first > p.first && q.second >= p.second }); assertTrue(CurvePoints.at(c, 92) >= 98)
            if (n > 0) for (k in 0..100) assertTrue("$z $n $k", CurvePoints.at(c, k) <= CurvePoints.at(Visee.courbe(z, n - 1), k)) }
        val s = ViseeSeule.Sens(); assertTrue(s.suivre(1)); assertTrue(s.suivre(1)); assertFalse("un seul avis contraire ne suffit pas", s.suivre(-1)); assertFalse(s.suivre(0)); assertFalse("il faut deux de suite", s.suivre(-1)); assertTrue(s.suivre(-1)); assertTrue(s.suivre(-1))
        assertEquals(v.DEPART, v.cran("inconnu")); assertEquals(v.DEPART, v.cran(null)); assertTrue(v.passe(true).not()); assertTrue(v.passe(false)); assertFalse(v.passe(false))
    }
}

/** 19.6 : le réglage du tir tenu n'attend plus dans 2K26. */
class PlafondFond1960Test {
    @Test
    fun jamaisPlusDeDeuxDixiemesDansNba() { assertEquals(200L, plafondFond("nba2k26.nbapostes", 500L)); assertEquals(182L, plafondFond("nba2k26.nbapostes", 182L)); assertEquals(500L, plafondFond("horizon.complet", 500L)); assertEquals(500L, plafondFond("", 500L)) }
}

class CodesJumeaux1980Test {
    @Test
    fun unSeulCodeParNom() { val x = CodesJumeaux
        val j = x.trouver(mapOf(0x81 to "R3", 0x0e to "R3", 0x0b to "L3", 0x82 to "PS")); assertEquals(mapOf(0x81 to 0x0e), j); assertTrue(x.trouver(mapOf(0x81 to "R3")).isEmpty()); assertTrue(x.trouver(mapOf(0x0e to "R3", 0x81 to "Muet")).isEmpty())
        assertEquals("19:14;21:14;129:5", x.corriger("19:129;21:14;129:5", j)); assertEquals("", x.corriger("", j)); assertEquals(j, x.lire(x.ecrire(j)))
        assertEquals(14, ToucheL2.lireTout(x.corriger("19:129", j)).single().action)
        for (c in listOf("toucheL2_horizon", "toucheR2_got", "toucheL2R2_fc24", "toucheStickG_f1", "palettesMiennes", "touchesVoulues")) assertTrue(c, x.estRegle(c)); for (c in listOf("toucheL2Sale", "palettesPretesNote", "touchesPause")) assertFalse(c, x.estRegle(c))
        for (c in listOf("tenuL2_horizon", "tenu2L2R2_fc24")) assertTrue(c, x.estRole(c)); assertFalse(x.estRole("tenue")) }
    @Test
    fun clicsDesSticksEteints() { assertEquals(listOf(0x0b, 0x0e), CodesJumeaux.clicsEteints(listOf(EntreeBouton(0x0b, 0, null), EntreeBouton(0x0c, 1, 0x0c), EntreeBouton(0x0e, 0, null), EntreeBouton(0x14, 0, null)))); assertTrue(CodesJumeaux.clicsEteints(listOf(EntreeBouton(0x0e, 1, 0x0e))).isEmpty()) }
}

class ModeStable1990Test {
    @Test
    fun uneEcritureRefuseeEstRefaite() { val r = Reprise; assertTrue(r.refaire(1)); assertTrue(r.refaire(2)); assertFalse(r.refaire(3))
        assertFalse("réponse partie avant le retour", r.redemanderRetour(300L, 0)); assertTrue(r.redemanderRetour(3000L, 0)); assertTrue(r.redemanderRetour(3000L, 1)); assertFalse(r.redemanderRetour(3000L, 2)); assertFalse("choisi par le joueur", r.redemanderRetour(20_000L, 0)) }
}

class PorteVeilleuse2010Test {
    @Test
    fun elleAttendUneHeure() { val r = Reprise; assertTrue(r.veille(0L)); assertTrue(r.veille(3_600_000L)); assertFalse(r.veille(3_600_001L)); assertEquals(500L, r.delaiVeille(false)); assertEquals(15_000L, r.delaiVeille(true)); assertFalse("elle prend le relais après les essais", r.encore(r.MAX)) }
}

class Rebrancher2020Test {
    @Test
    fun uneAutreVitessePuisLaSienne() { for (o in 0..3) { val a = Rebrancher.autre(o); assertTrue("$o", a != o && a in 0..2); assertNull(ScufProtocol.refus(ScufProtocol.read(ScufProtocol.WRITE_POLLING, a))) } }
}

class PalettesFixes2030Test {
    private fun e(c: Int, s: Int?) = EntreeBouton(c, if (s == null) 0 else 1, s)
    @Test
    fun unePaletteVideGardeSaTechnique() { val x = PalettesFixes; val t = listOf(e(0x13, 0x0e), e(0x15, null), e(0x16, null), e(0x0b, null))
        assertEquals(mapOf(0x15 to 0x0e), x.possibles(t, listOf(RegleL2(0x15, 0x0e), RegleL2(0x13, 0x09), RegleL2(0x0b, 0x0e)))); assertTrue("deux actions : au joueur de choisir", x.possibles(t, listOf(RegleL2(0x16, 1), RegleL2(0x16, 2))).isEmpty()); assertTrue(x.possibles(t, listOf(RegleL2(0x15, 0x81))).isEmpty())
        val apres = listOf(e(0x13, 0x0e), e(0x15, 0x0e)); assertEquals(listOf(0x13), x.coupees(apres, listOf(RegleL2(0x15, 0x0e), RegleL2(0x13, 0x09))).map { it.palette }) }
    @Test
    fun lesProfilsSansJeuSuivent() { val x = PalettesFixes; val joue = listOf(e(0x0e, 0x0e), e(0x14, null), e(0x18, 1)); assertEquals(mapOf(0x0e to 0x0e, 0x14 to 0), x.ecarts(joue, listOf(e(0x0e, 0x81), e(0x14, 8), e(0x18, 1)))); assertEquals(emptyMap<Int, Int>(), x.ecarts(joue, joue)); assertNull(x.ecarts(joue, listOf(EntreeBouton(0x18, 2, null)))) }
}

class ViseeGyro2040Test {
    @Test
    fun leStickEstPlusRapideEtLaViseeNormaleNeBougePas() { val x = ViseeGyro; val v = ViseeSeule; val av = x.actifs.toSet(); val cr = HashMap(x.crans)
        try { x.actifs.clear(); x.crans.clear(); val normal = v.cran("horizon"); val a = Visee.courbe(8, normal); val s0 = v.signature(); x.actifs.add("horizon"); val b = Visee.courbe(8, v.cran("horizon"))
            assertEquals(1.15, v.exposant(v.cran("horizon")), 0.001); for (r in listOf(20, 35, 50, 70)) assertTrue("$r %", CurvePoints.at(b, r) > CurvePoints.at(a, r)); assertEquals("même zone", a[1], b[1]); assertEquals("même maximum", a.last(), b.last()); assertTrue(b.zipWithNext().all { (p, q) -> q.first > p.first && q.second >= p.second })
            assertTrue("la courbe est réécrite", v.signature() != s0); assertEquals("les autres jeux gardent la leur", v.DEPART, v.cran("jeuInconnu")); assertEquals("3 sur 10", v.texte("horizon", v.cran("horizon"))); x.actifs.clear(); assertEquals(normal, v.cran("horizon")); assertEquals(s0, v.signature()) }
        finally { x.actifs.clear(); x.actifs.addAll(av); x.crans.clear(); x.crans.putAll(cr) } }
}

class EffetGyro2050Test {
    @Test
    fun approchePuisPose() { val s = SuiviPose(); var t = 1000L; fun p(r: Float): Int { t += 17; return s.suivre(r, t) }
        assertEquals(0, p(0.05f)); assertEquals(0, p(0.4f)); assertEquals(0, p(0.6f)); assertEquals(0, p(0.3f)); assertEquals("fin de l'approche", 1, p(0.05f)); assertTrue(s.pose)
        assertEquals(0, p(0.3f)); assertEquals(0, p(0.3f)); assertEquals(0, p(0.3f)); assertEquals("les corrections restent fines", 0, p(0.02f)); assertEquals(0, s.calme(t + 500)); assertEquals("0,6 s de calme", 2, s.calme(t + 600)); assertEquals("une seule fois", 0, s.calme(t + 700))
        t += 700; p(0.5f); assertEquals("un sursaut ne compte pas", 0, p(0.05f)); s.vider(); assertFalse(s.pose) }
    @Test
    fun laPoseEstPlusFineQueLApproche() { val e = EffetGyro; val a = e.actif; val g = ViseeGyro.actifs.toSet()
        try { e.actif = true; ViseeGyro.actifs.clear(); for (j in e.JEUX) for (n in 0 until ViseeSeule.CRANS) { val ap = Visee.courbe(8, e.cranApproche(j, "$j:tq_camvisee", n)); val po = Visee.courbe(8, e.cranPose(n)); assertTrue("$j $n", CurvePoints.at(ap, 40) > CurvePoints.at(po, 40)); assertEquals("même zone", ap[1], po[1])
                assertNull(ScufProtocol.refus(ScufProtocol.read(0x64, 1, 1, *EnLigne.octets(po).map { it.toInt() and 0xFF }.toIntArray()))) }
            assertEquals("les autres visées ne changent pas", 2, e.cranApproche("horizon", "horizon:tq_arc__complet", 2)); for (j in listOf("kcd2", "w3")) assertTrue(j, e.agit(j)); for (j in listOf("nba2k26", "fc24", "f1")) assertFalse(j, e.agit(j)); assertEquals("tq_camexploration", e.technique("w3")); assertEquals("tq_camvisee", e.technique("kcd2")); for (n in 0 until ViseeSeule.CRANS) assertTrue("à fond, pareil", CurvePoints.at(Visee.courbe(8, e.cranPose(n)), 92) >= 98); ViseeGyro.actifs.add("horizon"); assertFalse("le vrai gyroscope passe devant", e.agit("horizon"))
            e.actif = false; assertEquals(2, e.cranApproche("horizon", "horizon:tq_camvisee", 2)) } finally { e.actif = a; ViseeGyro.actifs.clear(); ViseeGyro.actifs.addAll(g) } }
}

class PoseSport2070Test {
    @Test
    fun seulsLesPetitsMouvementsFaiblissent() { val x = PoseSport; for (c in listOf(DribbleDeux.COURBE, DribbleDeux.COURBE_DURE, Centrifuge.COURBE)) { val b = EnLigne.octets(c); val d = x.adoucir(b)!!; assertEquals(b.size, d.size)
            for (i in c.indices) { assertEquals("mêmes courses", b[1 + 2 * i], d[1 + 2 * i]); if (c[i].second >= 50) assertEquals(b[2 + 2 * i], d[2 + 2 * i]) else assertTrue(d[2 + 2 * i] <= b[2 + 2 * i]) }
            assertNull(ScufProtocol.refus(ScufProtocol.read(0x64, 0, 0, *d.map { it.toInt() and 0xFF }.toIntArray()))) }
        assertNull(x.adoucir(ByteArray(0))); assertNull(x.adoucir(byteArrayOf(11, 0))) }
    @Test
    fun seulementApresUnVraiGeste() { val s = SuiviRetour(); var t = 0L; fun p(r: Float): Boolean { t += 17; return s.suivre(r, t) }
        for (r in listOf(0.05f, 0.4f, 0.9f, 0.4f)) assertFalse(p(r)); assertTrue(p(0.05f)); assertFalse(p(0.04f)); for (r in listOf(0.2f, 0.3f, 0.2f)) assertFalse(p(r)); assertFalse("un rebond n'en relance pas un autre", p(0.05f)) }
}

class PoseGauche2090Test {
    @Test
    fun leGauchePartoutSaufEnF1() { val x = PoseSport; for (j in ArretNet.AVENTURE) { assertTrue(j, x.agit(j, 0, false)); assertFalse("$j : en visant, rien", x.agit(j, 0, true)); assertFalse("$j : le droit a son propre effet", x.agit(j, 1, false)) }
        for (j in x.JEUX) for (s in 0..1) assertTrue(j, x.agit(j, s, true)); for (s in 0..1) assertFalse(x.agit("f1", s, false)); assertFalse(x.agit(null, 0, false)); assertEquals(11, x.GAUCHE.size) }
}

class LacherTranquille2080Test {
    @Test
    fun seulementEnAventure() { val x = LacherTranquille; assertTrue(x.agit("horizon.complet")); assertTrue(x.agit("dav")); for (j in listOf("fc24.fc24postes", "nba2k26", "f1", "", null)) assertFalse("$j", x.agit(j)) }
}

class ApprocheAdaptee2100Test {
    @Test
    fun leHautEstRetenuLeBasGardeSaVitesse() { val e = EffetGyro; val a = e.actif; val d = e.adapte; val g = ViseeGyro.actifs.toSet()
        try { ViseeGyro.actifs.clear(); e.actif = true; for (z in AntiRebond.ZONES.filter { it >= 2 }) for (n in 0 until ViseeSeule.CRANS) { e.adapte = false; val b = e.approche("horizon", "horizon:tq_camvisee", z, n); e.adapte = true; val c = e.approche("horizon", "horizon:tq_camvisee", z, n)
                assertTrue("$z $n", c.zipWithNext().all { (p, q) -> q.first > p.first && q.second >= p.second }); for (i in 0..5) assertTrue("bas", c[i].second >= b[i].second); for (i in 6..8) assertTrue("haut", c[i].second < b[i].second); assertEquals("à fond", b[9], c[9]); assertEquals(b[10], c[10]) }
            val c = e.approche("horizon", "horizon:tq_camvisee", 8, 1); assertEquals(67.0, CurvePoints.at(c, 75).toDouble(), 2.0); assertEquals("les autres visées", Visee.courbe(8, 1), e.approche("horizon", "horizon:tq_arc__complet", 8, 1)); val s = e.signature(); e.adapte = false; assertTrue(s != e.signature()) }
        finally { e.actif = a; e.adapte = d; ViseeGyro.actifs.clear(); ViseeGyro.actifs.addAll(g) } }
}

class LigneGyro2110Test {
    @Test
    fun tousLesJeuxOntLaLigne() { val x = LigneGyro; val m = JEUX_REGLAGE.associate { it.id to x.genre(it.id) }; assertEquals(12, m.size); assertEquals(9, m.values.count { it == LigneGyro.Genre.VISEE }); assertEquals(setOf("nba2k26", "fc24"), m.filterValues { it == LigneGyro.Genre.SPORT }.keys); assertEquals(setOf("f1"), m.filterValues { it == LigneGyro.Genre.VOLANT }.keys) }
}

class SensGyro2120Test {
    private fun geste(s: SuiviSens, x: Float, y: Float): Boolean { val d = s.suivre(x * 0.3f, y * 0.3f); s.suivre(x, y); s.suivre(x * 0.3f, y * 0.3f); s.suivre(0f, 0f); return d }
    @Test
    fun memeSensSeulement() { val s = SuiviSens(); assertEquals(false, geste(s, 0.8f, 0f)); assertEquals(true, geste(s, 0.7f, 0.1f)); assertEquals(false, geste(s, -0.6f, 0f)); assertEquals(true, geste(s, -0.6f, 0f)); assertEquals(false, geste(s, 0f, 0.7f)); s.vider(); assertEquals(false, geste(s, 0f, 0.7f)) }
    @Test
    fun laPoseReprendApresUneRelance() { val p = SuiviPose(); var t = 1000L; fun v(r: Float): Int { t += 20; return p.suivre(r, t) }
        v(0.5f); v(0.8f); v(0.5f); assertEquals(1, v(0f)); v(0.5f); assertTrue(p.pose); p.relancer(); v(0.8f); v(0.5f); assertEquals(1, v(0f)); assertEquals(2, p.calme(t + 700)) }
}

class FreinSatellite2130Test {
    @Test
    fun leFreinAttendLaPousseeLongue() { val p = SuiviPose(); assertEquals(0L, p.duree(1000L)); p.suivre(0.5f, 1000L); assertEquals(340L, p.duree(1340L)); p.suivre(0f, 1400L); assertEquals(0L, p.duree(1500L))
        val e = EffetGyro; val avant = e.adapte; e.adapte = true
        assertEquals(false, e.freine("horizon", false, 340L)); assertEquals(true, e.freine("horizon", false, 350L)); assertEquals(false, e.freine("horizon", true, 900L)); assertEquals(false, e.freine("w3", false, 900L))
        e.adapte = false; assertEquals(false, e.freine("horizon", false, 900L)); e.adapte = avant }
}

class FreinAppris2140Test {
    private var t = 1000L
    private fun MesureFrein.geste(x: Float, ms: Long, rapide: Boolean) { t += 200; noter(x, 0f, t, rapide, 350L); t += ms; noter(0f, 0f, t, rapide, 350L) }
    @Test
    fun seulesLesLonguesPousseesComptent() { val m = MesureFrein(); m.geste(0.8f, 200, true); m.geste(-0.5f, 200, false); assertEquals(0, m.depasses + m.courts)
        repeat(12) { m.geste(0.8f, 500, true); m.geste(-0.5f, 200, false); t += 2000 }; assertEquals(12, m.depasses); assertEquals(1, m.avis())
        val c = MesureFrein(); repeat(11) { c.geste(0.8f, 500, true); c.geste(0.5f, 200, true); t += 2000 }; assertEquals(null, c.avis()); c.geste(0.8f, 500, true); c.geste(0.5f, 200, true); assertEquals(-1, c.avis()) }
    @Test
    fun leMomentResteDansSesBornes() { val f = FreinAppris; assertEquals(300L, f.suivant(350L, 1)); assertEquals(400L, f.suivant(350L, -1)); assertEquals(200L, f.suivant(200L, 1)); assertEquals(700L, f.suivant(700L, -1)); assertEquals(350L, f.moment("jeu inconnu")); assertEquals("0,40 s", f.texte(null)); assertEquals(false, f.apprend("kcd2")); assertEquals(false, f.apprend("w3")); assertTrue(f.apprend("swo")) }
}

class MemoireEtCotes2150Test {
    @Test
    fun laMemoireDureUneSeconde() { val m = MemoireVisee(); assertEquals(false, m.valable(500L)); m.garder(1000L); assertEquals(true, m.valable(2000L)); assertEquals(false, m.valable(2001L)); assertEquals(false, m.active) }
    @Test
    fun leSensEstGardePendantLaPause() { val s = SuiviSens(); s.suivre(0.5f, 0f); s.suivre(0.9f, 0f); assertEquals(1, s.cote); s.pause(); assertEquals(true, s.suivre(0.5f, 0f)); s.pause(); assertEquals(false, s.suivre(-0.5f, 0f)); assertEquals(-1, s.cote); s.vider(); assertEquals(0, s.cote)
        val p = SuiviPose(); p.reprendre(5000L); assertTrue(p.pose); assertEquals(0, p.calme(5500L)); assertEquals(2, p.calme(5600L)) }
    @Test
    fun unSeulCoteFreinePlusTot() { val f = FreinAppris; assertEquals(null, f.avisCotes(intArrayOf(19, 0, 10, 10))); assertEquals(1, f.avisCotes(intArrayOf(18, 2, 10, 10))); assertEquals(-1, f.avisCotes(intArrayOf(8, 12, 16, 4))); assertEquals(0, f.avisCotes(intArrayOf(27, 12, 34, 25)))
        assertEquals(100L, f.avance(2, -1)); assertEquals(0L, f.avance(2, 1)); assertEquals(50L, f.avance(-1, 1)); assertEquals(0L, f.avance(-1, -1)); assertEquals(0L, f.avance(3, 0)); assertEquals(350L, f.moment("inconnu", -1)) }
    @Test
    fun lesCotesSontComptes() { val m = MesureFrein(); var t = 1000L; fun g(x: Float, ms: Long, r: Boolean) { t += 200; m.noter(x, 0f, t, r, 350L); t += ms; m.noter(0f, 0f, t, r, 350L) }
        g(-0.8f, 500, true); g(0.5f, 200, false); t += 2000; g(0.8f, 500, true); g(0.5f, 200, true); assertEquals(listOf(1, 0, 0, 1), m.cotes.toList()) }
}

class HautBas2160Test {
    @Test
    fun hautEtBasSontComptesApart() { val m = MesureFrein(); var t = 1000L; fun g(x: Float, y: Float, ms: Long, r: Boolean) { t += 200; m.noter(x, y, t, r, 350L); t += ms; m.noter(0f, 0f, t, r, 350L) }
        g(0f, -0.8f, 500, true); g(0f, 0.5f, 200, false); t += 2000; g(0f, 0.8f, 500, true); g(0f, 0.5f, 200, true); assertEquals(listOf(1, 0, 0, 1), m.hautBas.toList()); assertEquals(listOf(0, 0, 0, 0), m.cotes.toList()) }
    @Test
    fun chaqueAxeASonEcart() { val f = FreinAppris; f.ecarts["essai"] = 1; f.ecarts[f.vertical("essai")] = -2; try { assertEquals(300L, f.moment("essai", -1)); assertEquals(350L, f.moment("essai", 1)); assertEquals(350L, f.moment("essai", -2)); assertEquals(250L, f.moment("essai", 2)); assertEquals(350L, f.moment("essai", 0)) } finally { f.ecarts.clear() }
        val s = SuiviSens(); s.suivre(0f, -0.6f); assertEquals(-2, s.cote); s.vider(); assertEquals(0, s.cote) }
}

class TirSansSecousse2170Test {
    @Test
    fun leDebutDevientMuetLeResteNeChangePas() { val x = TirSansSecousse; for (cran in 0..6) { val c = Visee.courbe(8, cran); val b = EnLigne.octets(c); val d = x.adoucir(b)!!; val p = (0 until d[0].toInt()).map { (d[1 + 2 * it].toInt() and 0xFF) to (d[2 + 2 * it].toInt() and 0xFF) }
            assertEquals(c.size, p.size); assertTrue(p.zipWithNext().all { (a, z) -> a.first < z.first && a.second <= z.second }); assertTrue(p.filter { it.first <= 20 }.all { it.second <= 1 }); assertEquals(c.filter { it.first >= 32 }, p.filter { it.first >= 32 }) }
        assertEquals(null, x.adoucir(byteArrayOf(1, 0, 0))) }
    @Test
    fun ilSAllumeLaOuIlYADesSecousses() { val x = TirSansSecousse; assertEquals(null, x.avis(39, 39)); assertEquals(true, x.avis(40, 6)); assertEquals(null, x.avis(40, 5)); assertEquals(false, x.avis(40, 3)); assertEquals(false, x.petit(0.05f)); assertEquals(true, x.petit(0.2f)); assertEquals(false, x.petit(0.25f))
        assertTrue(x.allume("horizon", 1)); assertEquals(false, x.allume("horizon", 0)); assertEquals(false, x.allume("nba2k26", 1)); x.allumes["f1:0"] = true; assertEquals(false, x.allume("f1", 0)); x.allumes.clear() }
    @Test
    fun uneAutreCourbeProvisoireEstAdoucieEtGardee() { val x = TirSansSecousse; val b = EnLigne.octets(Visee.courbe(8, 2)); val e = x.episodes[1]; e.ou = 1; try { assertTrue(x.filtrer(1, 1, b).contentEquals(x.adoucir(b)!!)); assertTrue(e.retour!!.contentEquals(b)); assertTrue(x.filtrer(2, 1, b).contentEquals(b)) } finally { e.ou = -1; e.retour = null; x.provisoires.clear() } }
}

class Toupie2180Test {
    @Test
    fun laDeuxiemeMarcheVientApresLeFrein() { val e = EffetGyro; val avant = e.adapte; e.adapte = true
        assertEquals(false, e.ralentit("horizon", false, 749L, 1)); assertEquals(true, e.ralentit("horizon", false, 750L, 1)); assertEquals("pas avant le frein", false, e.ralentit("horizon", false, 900L, 0)); assertEquals("une seule fois", false, e.ralentit("horizon", false, 900L, 2))
        assertEquals(false, e.ralentit("horizon", true, 900L, 1)); assertEquals(false, e.ralentit("w3", false, 900L, 1))
        FreinAppris.moments["essai"] = 500L; try { assertEquals(false, e.ralentit("essai", false, 899L, 1)); assertEquals(true, e.ralentit("essai", false, 900L, 1)) } finally { FreinAppris.moments.clear() }; e.adapte = avant }
}

class FiletCourbes2190Test {
    @Test
    fun onRelitStickCalmeEtPasTropSouvent() { val f = FiletCourbes; assertEquals("trop tôt après l'écriture", false, f.pret(1000L, null, 1699L)); assertEquals(true, f.pret(1000L, null, 1700L)); assertEquals("relue il y a moins de 10 s", false, f.pret(20_000L, 15_000L, 24_999L)); assertEquals(true, f.pret(20_000L, 15_000L, 25_000L)) }
}

class ArcBande2200Test {
    @Test
    fun ilFautUneSecondeEtCaDureJusquAuTir() { val a = ArcBande(); assertEquals(true, a.suivre(0.5f, 1000L)); assertEquals(false, a.suivre(1f, 1100L)); assertEquals(false, a.bande(1999L)); assertEquals(true, a.bande(2000L)); a.suivre(0f, 3000L); assertEquals("la flèche part", true, a.bande(3399L)); assertEquals(false, a.bande(3400L))
        a.suivre(1f, 5000L); a.suivre(0f, 5500L); assertEquals("un tir bref ne compte pas", false, a.bande(5600L)); a.suivre(1f, 6000L); a.vider(); assertEquals(false, a.bande(9000L)) }
    @Test
    fun laPoseResteTantQueLArcEstBande() { val p = SuiviPose(); p.reprendre(1000L); p.retenue = true; assertEquals(0, p.calme(5000L)); assertTrue(p.pose); p.retenue = false; assertEquals(2, p.calme(5000L)) }
}

class ArcTenu2220Test {
    @Test
    fun laForceTientSousLaMoitie() { val x = ArcTenu; val c = x.COURBE; assertEquals(11, c.size); for (k in 44..100) assertEquals("$k", 100, CurvePoints.at(c, k)); assertTrue(CurvePoints.at(c, 30) <= 4); for (n in 1..2) assertTrue("le lâcher lourd avait déjà coupé", CurvePoints.at(LacherLourd.gachette(n)!!, 50) <= 5)
        assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x66, 0, 1, 0, 11) + c.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())) }
    @Test
    fun seulementLesJeuxALArc() { val l = reglagesArcTenu(); assertEquals(setOf("horizon", "got", "kcd2"), l.map { it.jeu }.toSet()); for (r in l) { assertEquals(1, r.side); assertTrue(ArcTenu.est("${r.jeu}:${r.id}")); assertTrue(REGLAGES_GACHETTES.any { it.jeu == r.jeu && it.side == 1 && it.id == r.id }) } }
}

class EnvoiPartie2240Test {
    private fun o(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    @Test
    fun onNEnvoieQueLaSuite() { val jeu = "JEU:horizon.complet".toByteArray(); val b = o(0, 100, 0, 1, 1, 1, 1, 0, 0) + o(1, 50, 0, jeu.size) + jeu + o(0, 200, 0, 2, 2, 2, 2, 0, 0) + o(0, 10, 0, 3, 3, 3, 3, 0, 0)
        val c = coupeAuTemps(b, b.size, 150L); assertEquals(9 + 4 + jeu.size, c.place); assertEquals(150L, c.ms); assertEquals("horizon.complet", c.pack); assertEquals(0, coupeAuTemps(b, b.size, 99L).place); assertEquals(b.size, coupeAuTemps(b, b.size, 9_999L).place) }
    @Test
    fun unEnvoiAnnuleNePerdRien() { val x = EnvoiPartie; assertEquals(null, x.depuis(0L, 0L, 5_000_000L)); assertEquals(5_000_000L, x.depuis(5_000_000L, 1_000L, 5_000_000L + x.REPRISE_MS)); assertEquals("refait tout de suite : même début", 1_000L, x.depuis(5_000_000L, 1_000L, 5_060_000L)); assertEquals(null, x.depuis(5_000_000L, 0L, 5_060_000L))
        assertTrue(x.NOM.matches("partie-manette-2026-12-29-0800.zip")); assertFalse(x.NOM.matches("../etat.xml")) }
    @Test
    fun laBatterieSeCompteDebranchee() { val b = BatteriePartie(); var t = 0L; for (i in 0..60) { b.noter(80 - i / 12, false, i % 2 == 0, t); t += 30_000L }; assertEquals(5, b.perdus); assertEquals(1_800_000L, b.ms); assertTrue(b.texte().startsWith("5 % en 30 min, soit 10,0 % par heure"))
        b.noter(90, true, true, t); b.noter(90, false, true, t + 30_000L); assertEquals("branché : rien compté", 1_800_000L, b.ms) }
    @Test
    fun lArcTientAussiEnCourseCourte() { val c = ArcTenu.COURTE; assertEquals(11, c.size); assertTrue(CurvePoints.at(c, 2) == 100); assertTrue(CurvePoints.at(c, 1) <= 20); assertEquals(ArcTenu.COURBE, ArcTenu.courbe(true)); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x66, 0, 1, 0, 11) + c.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())) }
}

class VitesseChoisie2250Test {
    @Test
    fun chaqueVitesseASonNumero() { assertEquals("1 · la plus rapide", nomVitesse(0, 7)); assertEquals("2 · rapide", nomVitesse(1, 7)); assertEquals("7 · la plus lente", nomVitesse(6, 7)); assertEquals("1 · la plus rapide", nomVitesse(0, 10)); assertEquals("5 · rapide", nomVitesse(4, 10)); assertEquals("10 · la plus lente", nomVitesse(9, 10)); assertTrue(aideVitesse(2, 7, 27).endsWith("27 % de la vitesse")); val m = (0..6).map { CurvePoints.at(Visee.courbe(8, it), 50) }; assertTrue(m.zipWithNext().all { (a, b) -> a > b }); assertEquals("5 sur 7", ViseeSeule.texte("horizon", 4)); assertEquals("2 sur 7", ViseeSeule.texte("horizon", 1)) }
}

class Vitesses2270Test {
    @Test
    fun laQuatreNeChangeRien() { val x = Vitesses; for (c in listOf(Centrifuge.COURBE, Visee.courbe(8, 2), LacherLourd.gachette(1)!!)) { assertEquals(c, x.courbe(c, x.NORMALE))
            for (n in 0..6) { val d = x.courbe(c, n); assertEquals(c.map { it.first }, d.map { it.first }); assertTrue("$n", d.zipWithNext().all { (a, b) -> a.second <= b.second }); for ((a, b) in c.zip(d)) { if (a.second <= 3 || a.second >= 98) assertEquals(a, b); if (n < 3) assertTrue(b.second >= a.second) else assertTrue(b.second <= a.second) } } }
        assertEquals(listOf(66, 61, 55, 50, 44, 37, 30), (0..6).map { x.force(50, it) }) }
    @Test
    fun lesCourbesQuiCoupentRestent() { val x = Vitesses; assertFalse(x.gachetteLibre(ArcTenu.regle("horizon"))); assertFalse(x.gachetteLibre(LacherL2.regle("fc24"))); assertFalse(x.gachetteLibre("horizon:" + FlecheNette.REGLAGE)); assertTrue(x.gachetteLibre("horizon:tq_arc")); assertEquals("", x.signature("horizon", 1)); assertEquals(x.NORMALE, x.de(null, 0)) }
}

class ScoreVitesse2280Test {
    private var t = 1000L
    private fun MesureScore.geste(ms: Long, pause: Long) { noter(0.5f, t); t += ms; noter(0f, t); t += pause }
    @Test
    fun poseeDUnCoupOuEnPlusieurs() { val m = MesureScore(); m.geste(200, 1000); m.geste(200, 300); m.geste(200, 1000); m.geste(200, 100); m.coupure(t); assertEquals(3 to 2, m.prendre()); assertEquals(0 to 0, m.prendre())
        m.noter(0.5f, t); t += 100; m.coupure(t); assertEquals("L2 lâchée en plein geste", 1 to 1, m.prendre()); m.geste(10, 700); m.coupure(t); assertEquals("trop court pour un geste", 0 to 0, m.prendre()) }
    @Test
    fun leScoreAttendQuaranteCibles() { val x = ScoreVitesse; assertEquals("", x.texte(null)); assertTrue(x.texte(39 to 20).contains("39 cibles sur 40")); assertTrue(x.texte(60 to 25).contains("42 % des cibles posées d'un coup, sur 60")); assertEquals(205 to 100, x.ajouter(400 to 195, 10 to 5)); assertEquals(null, x.lire("3,9")); assertEquals(9 to 3, x.lire("9,3")) }
    @Test
    fun laVitesseDuStickDroitLaisseLaVisee() { val x = Vitesses; assertFalse(x.droitLibre("horizon:tq_camvisee")); assertTrue(x.droitLibre("horizon:tq_camexploration")); assertFalse(x.droitLibre(TirAPart.REGLE)); assertFalse(x.droitLibre(null)); assertEquals("Caméra", x.nom("horizon", 3)); assertEquals("Dribbles et feintes", x.nom("nba2k26", 3)); assertEquals("L2", x.nom("fc24", 1)) }
}

class DemiCourse2290Test {
    private fun bonne(c: List<Pair<Int, Int>>) { assertEquals(11, c.size); assertEquals(0, c.first().first); assertEquals(100, c.last().first); assertTrue(c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second })
        assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x66, 0, 1, 0, 11) + c.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())) }
    @Test
    fun touteLaForceAuMilieu() { val x = DemiCourse; val droite = (0..10).map { it * 10 to it * 10 }; for (c in listOf(droite, LacherLourd.gachette(1)!!, LacherLourd.gachette(2)!!, LacherL2.COURBE, DeuxEtages.longue(1, 1, 6, 6)!!, DeuxEtages.longue(0, 2, 10, 0)!!)) { val d = x.courbe(c); bonne(d); assertTrue("$d", CurvePoints.at(d, 50) >= 98); assertTrue(x.MINIMUM > d.first { it.second >= 98 }.first) }
        assertTrue("un doigt au milieu n'est pas coupé", CurvePoints.at(LacherLourd.gachette(2)!!, 55) < 10); assertEquals(ArcTenu.COURBE, x.courbe(ArcTenu.COURBE)) }
    @Test
    fun jeuParJeu() { val x = DemiCourse; x.allumees.add(x.cle("horizon", 1)); try { assertTrue(x.agit("horizon", 1)); assertFalse(x.agit("horizon", 0)); assertFalse(x.agit("f1", 1)); assertFalse(x.agit(null, 1)); assertEquals("|dc", x.signature("horizon", 1)) } finally { x.allumees.clear() } }
}

class DemiStick2300Test {
    @Test
    fun lesCourbesDesSticksAussi() { val x = DemiCourse; for (c in listOf(Centrifuge.COURBE, LacherLourd.courbe(0, "fc24:tq_arretlarge", 1)!!, LacherLourd.courbe(0, "fc24:tq_arretlarge", 2)!!, Visee.courbe(8, 2), Visee.courbe(25, 0))) { val d = x.courbe(c); assertEquals(11, d.size); assertEquals(0, d.first().first); assertEquals(100, d.last().first); assertTrue("$d", d.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertTrue(CurvePoints.at(d, 50) >= 98) } }
    @Test
    fun laViseeGardeSaCourse() { val x = DemiCourse; assertFalse(x.stickLibre(1, "horizon:tq_camvisee")); assertTrue(x.stickLibre(1, "horizon:tq_camexploration")); assertFalse(x.stickLibre(1, TirAPart.REGLE)); assertTrue(x.stickLibre(0, null)) }
}

class MonReglage2320Test {
    @Test
    fun laF1GardeSonVolant() { val x = MonReglage; val c = x.copie("f1", listOf(0, 1, 2, 3), listOf(true, true, true, true), 2); assertFalse(Vitesses.cle("f1", 0) in c); assertFalse(DemiCourse.cle("f1", 2) in c); assertEquals(1, c.getValue(Vitesses.cle("f1", 1)).nombre); assertEquals(6, c.size)
        assertFalse("f1" in x.cibles("horizon", false)); assertTrue("f1" in x.cibles("horizon", true)); assertFalse("horizon" in x.cibles("horizon", true)); assertEquals(10, x.cibles("horizon", false).size) }
    @Test
    fun laViseeSeulementSiDemandee() { val x = MonReglage; assertEquals(8, x.copie("swo", listOf(0, 0, 0, 0), listOf(true, true, true, false), null).size); assertEquals(6, x.copie("swo", listOf(0, 0, 0, 0), listOf(true, true, true, false), 6).getValue(ViseeSeule.CLE + "swo").nombre); assertEquals(8, x.copie("fc24", listOf(0, 0, 0, 0), listOf(true, true, true, false), 6).size) }
    @Test
    fun onRevientEnArriere() { val x = MonReglage; val m = linkedMapOf<String, Any?>("a" to 3, "b" to true, "c" to false, "d" to null); assertEquals(m, x.lire(x.ecrire(m))); assertTrue(x.lire("").isEmpty()) }
}

class Declic2330Test {
    @Test
    fun deplusEnPlusMuetPuisToutAuMilieu() { val x = Declic; assertNull(x.courbe(0)); val l = (1..4).map { x.courbe(it)!! }
        for (c in l) { assertEquals(11, c.size); assertEquals(100, c.last().first); assertEquals(100, CurvePoints.at(c, 50)); assertTrue(c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0, 11) + c.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())) }
        assertTrue(l.zipWithNext().all { (a, b) -> (20..46).all { CurvePoints.at(a, it) >= CurvePoints.at(b, it) } }); assertEquals(5, x.TITRES.size); assertEquals(5, x.AIDES.size); assertEquals(0, x.de("horizon")); assertEquals("", x.signature("horizon", 1)) }
}

class VitesseTir2340Test {
    @Test
    fun plusLaVitesseMontePlusLaForceTientLongtemps() { val x = VitesseTir; val l = (0..6).map { x.courbe(it)!! }; for (c in l) { assertEquals(11, c.size); assertEquals(0, c.first().first); assertEquals(100, c.last().first); assertEquals(100, CurvePoints.at(c, 95)); assertTrue("$c", c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1, 11) + c.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())) }
        assertTrue(l.zipWithNext().all { (a, b) -> (0..100).all { CurvePoints.at(a, it) <= CurvePoints.at(b, it) + 1 } }); assertTrue(x.MS.zipWithNext().all { (a, b) -> a < b }) }
    @Test
    fun laTroisEstSonLacherTresLourd() { val x = VitesseTir; val avant = LacherLourd.nba; LacherLourd.nba = 2; try { assertEquals(LacherLourd.tir(), x.courbe(2)); assertNull(x.niveau); assertEquals(LacherLourd.tir(), TirAPart.points(TirAPart.REGLE)); x.niveau = 5; assertEquals(x.courbe(5), TirAPart.points(TirAPart.REGLE)); assertNull(TirAPart.points("nba2k26:autre")) } finally { LacherLourd.nba = avant; x.niveau = null }
        assertEquals(2, x.enPlace(null, 2)); assertEquals(null, x.enPlace(null, 0)); assertEquals(6, x.enPlace(6, 2)) }
}

class DeclicLacher2350Test {
    @Test
    fun laForceTombeDePlusEnPlusTot() { val x = DeclicLacher; assertNull(x.courbe(0)); val l = (1..4).map { x.courbe(it)!! }
        for (c in l) { assertEquals(11, c.size); assertEquals(0 to 0, c.first()); assertEquals(100, c.last().first); assertTrue("$c", c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertEquals(100, CurvePoints.at(c, 80)); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1, 11) + c.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())) }
        assertTrue(l.zipWithNext().all { (a, b) -> (0..100).all { CurvePoints.at(b, it) <= CurvePoints.at(a, it) + 1 } }) }
    @Test
    fun seulementLesReglagesQuiCoupent() { val x = DeclicLacher; assertTrue(x.stick(0, "horizon:tq_arretlarge")); assertTrue(x.stick(1, "horizon:${ArretNet.REGLAGE_CAMERA}")); assertTrue(!x.stick(0, "horizon:${Centrifuge.REGLAGE}")); assertTrue(!x.stick(1, TirAPart.REGLE)); assertTrue(!x.stick(0, "f1:tq_arretlarge")); assertTrue(!x.stick(0, null)) }
}

class Acceleration2370Test {
    @Test
    fun touteLaForceDePlusEnPlusTot() { val x = Acceleration; assertNull(x.courbe(0)); val l = (1..4).map { x.courbe(it)!! }
        for ((i, c) in l.withIndex()) { assertEquals(11, c.size); assertEquals(0 to 0, c.first()); assertEquals(100 to 100, c.last()); assertEquals(100, CurvePoints.at(c, x.COURSES[i + 1])); assertTrue("$c", c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x66, 0, 0, 1, 11) + c.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())) }
        assertTrue(l.zipWithNext().all { (a, b) -> (0..100).all { CurvePoints.at(b, it) >= CurvePoints.at(a, it) - 1 } }) }
    @Test
    fun chacunSonCranSaufF1() { val x = Acceleration; x.niveaux[x.cle("f1", 0)] = 4; x.niveaux[x.cle("horizon", 1)] = 2; x.niveaux[x.cle("horizon", 3)] = 3; try { assertEquals(0, x.de("f1", 0)); assertEquals(0, x.de(null, 0)); assertEquals("|ac2", x.signature("horizon", 1)); assertEquals("", x.signature("horizon", 0))
        assertEquals(x.courbe(3), x.stick(1, "horizon:tq_camexploration")); assertNull(x.stick(1, "horizon:tq_camvisee")); assertNull(x.stick(1, TirAPart.REGLE)); assertNull(x.stick(0, "horizon:tq_arretlarge")); assertNull(x.stick(1, null)); assertNull(x.gachette(1, LacherL2.regle("horizon"))); assertNull(x.gachette(1, "horizon:${FlecheNette.REGLAGE}")) } finally { x.niveaux.clear() } }
}

class Vitesses2400Test {
    private val base = listOf(LacherLourd.gachette(1)!!, Declic.courbe(3)!!, Declic.courbe(4)!!, Acceleration.courbe(4)!!, DemiCourse.courbe((0..10).map { it * 10 to it * 10 }), (0..10).map { it * 10 to it * 10 })
    @Test
    fun chaqueNiveauDeplaceLeMaximum() { val x = Vitesses; for (c in base) { assertEquals(c, x.entiere(c, x.NORMALE)); val pleins = (0..6).map { n -> val d = x.entiere(c, n); assertEquals("$c $n $d", 11, d.size); assertEquals(0 to 0, d.first()); assertEquals(100, d.last().first); assertTrue("$d", d.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second })
            assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1, 11) + d.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())); d.first { it.second >= 98 }.first }
        assertTrue("$pleins", pleins.zipWithNext().all { (a, b) -> a <= b }); assertTrue("$pleins", pleins.first() >= x.PLUS_TOT) }
        assertEquals(listOf(30, 36, 43, 50, 56, 63, 70), (0..6).map { n -> x.entiere(Declic.courbe(3)!!, n).first { it.second >= 98 }.first }) }
    @Test
    fun laTenueAttendLeMaximum() { val x = Vitesses; x.niveaux[x.cle("horizon", 2)] = 6; x.niveaux[x.cle("fc24", 2)] = 0; try { assertEquals(74, x.seuil("horizon", 2, 53)); assertEquals(95, x.seuil("horizon", 2, 75)); assertEquals(53, x.seuil("fc24", 2, 53)); assertEquals(53, x.seuil("f1", 2, 53)); assertEquals(53, x.seuil(null, 2, 53)) } finally { x.niveaux.clear() } }
}

class Vitesses2410Test {
    @Test
    fun dixNiveauxTousDifferents() { val x = Vitesses; assertEquals(x.COMBIEN, x.TITRES.size); assertEquals(x.COMBIEN, x.COURSES.size); assertEquals(x.COMBIEN, x.TITRES.toSet().size); assertEquals((1..10).toList(), (x.MIN..x.MAX).map { x.numero(it) }); assertEquals(7, x.numero(x.NORMALE)); assertEquals("normale", x.titre(x.NORMALE))
        val pleins = (x.MIN..x.MAX).map { n -> val d = x.entiere(Declic.courbe(3)!!, n); assertEquals(11, d.size); assertEquals(100, d.last().first); assertTrue("$d", d.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1, 11) + d.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray())); d.first { it.second >= 98 }.first }
        assertTrue("$pleins", pleins.zipWithNext().all { (a, b) -> a < b }); assertTrue(pleins.first() >= x.PLUS_TOT)
        for (n in x.MIN until x.MAX) assertTrue(x.force(50, n) > x.force(50, n + 1)); assertTrue(x.aide(x.MIN).contains("75 % plus tôt")) }
    @Test
    fun lesVitessesRapidesPassentPartout() { val x = Vitesses; for (c in listOf(LacherLourd.gachette(1)!!, Acceleration.courbe(4)!!, Acceleration.courbe(1)!!, (0..10).map { it * 10 to it * 10 })) for (n in x.MIN..x.MAX) { val d = x.entiere(c, n); assertEquals(11, d.size); assertTrue("$n $d", d.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }) } }
}

class DeclicVisee2420Test {
    @Test
    fun finAuDebutPuisToutDUnCoup() { val x = DeclicVisee; for (z in AntiRebond.ZONES.filter { it >= 2 }) for (cran in ViseeGyro.MIN until ViseeSeule.CRANS) { val c = Visee.courbe(z, cran); assertEquals(c, x.courbe(c, 0)); var avant = c
        for (n in 1..4) { val d = x.courbe(c, n); assertEquals("$z $cran $n $d", 11, d.size); assertEquals(100 to 100, d.last()); assertTrue("$d", d.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1, 11) + d.flatMap { listOf(it.first.toByte(), it.second.toByte()) }.toByteArray()))
            for (p in 0..40) assertEquals("$z $cran $n $p", CurvePoints.at(c, p).toDouble(), CurvePoints.at(d, p).toDouble(), 2.0); assertEquals(100, CurvePoints.at(d, 90)); assertTrue((60..95).all { CurvePoints.at(d, it) >= CurvePoints.at(avant, it) - 2 }); avant = d } } }
    @Test
    fun seulementLesJeuxQuiVisent() { val x = DeclicVisee; assertEquals(x.DEPART, x.de("horizon")); assertEquals(0, x.de("kcd2")); assertEquals(0, x.de("f1")); assertEquals(0, x.de("nba2k26")); assertEquals(0, x.de(null)); x.niveaux["horizon"] = 0; try { assertEquals(0, x.de("horizon")); assertTrue("horizon0" in x.signature()) } finally { x.niveaux.clear() } }
}

class SlowMotion2430Test {
    @Test
    fun relacherUnPeuPuisRenfoncer() { val s = SuiviSlow(); assertEquals("l'appui monte, rien", 0, s.suivre(0.55f, 0)); assertEquals(0, s.suivre(0.55f, 400)); assertEquals(0, s.suivre(1f, 500)); assertEquals(0, s.suivre(0.55f, 1000)); assertEquals(0, s.verifier(1100)); assertEquals(1, s.verifier(1145)); assertEquals("une seule fois", 0, s.verifier(1300)); assertEquals(0, s.suivre(0.65f, 1400)); assertEquals(2, s.suivre(0.8f, 1500)); assertFalse(s.en)
        assertEquals(0, s.suivre(0.9f, 1600)); assertEquals(0, s.suivre(0.5f, 2000)); assertEquals("lâchée d'un coup", 0, s.suivre(0.1f, 2060)); assertEquals(0, s.verifier(2300)); assertEquals("pas repassée à fond", 0, s.suivre(0.5f, 2400)); assertEquals(0, s.verifier(2700))
        s.suivre(1f, 3000); s.suivre(0.5f, 3100); assertEquals(1, s.suivre(0.5f, 3300)); assertEquals("L2 lâchée", 2, s.suivre(0f, 3400)) }
    @Test
    fun toutesLesForcesBaissent() { val x = SlowMotion; for (c in listOf(Visee.courbe(8, 6), DeclicVisee.courbe(Visee.courbe(8, 6), 2), Acceleration.courbe(3)!!)) for (n in 0..3) for (s in 0..1) { val b = EnLigne.octets(c); val d = x.ralentir(b, x.part(s, n))!!; assertEquals(b.size, d.size); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, s.toByte()) + d)); assertEquals(x.part(s, n), d.last().toInt())
            for (i in 0 until 11) { assertEquals(b[1 + 2 * i], d[1 + 2 * i]); assertTrue(d[2 + 2 * i] <= b[2 + 2 * i]); if (i > 0) assertTrue(d[2 + 2 * i] >= d[2 * i]) } }
        assertEquals(40, x.part(0, 3)); assertEquals(15, x.part(1, 3)); assertNull(x.ralentir(byteArrayOf(), 50)); assertFalse("kcd2" in x.JEUX); assertFalse("dav" in x.JEUX); assertTrue("horizon" in x.JEUX) }
}

class ViseeLente2440Test {
    @Test
    fun touteLaCourseRalentit() { val x = ViseeLente; assertEquals(x.COMBIEN + 1, x.PARTS.size); for (z in AntiRebond.ZONES.filter { it >= 2 }) for (dv in 0..4) { val c = DeclicVisee.courbe(Visee.courbe(z, ViseeSeule.CRANS - 1), dv); assertEquals(c, x.courbe(c, 0)); var avant = c
        for (n in 1..3) { val d = x.courbe(c, n); assertEquals(x.PARTS[n], d.last().second); assertEquals(0 to 0, d.first()); assertTrue(d.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertTrue((0..100).all { CurvePoints.at(d, it) <= CurvePoints.at(avant, it) }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1) + EnLigne.octets(d))); avant = d } } }
    @Test
    fun apresLaSept() { val x = ViseeLente; val v = ViseeSeule; val c = v.crans["horizon"]; val g = ViseeGyro.actifs.toSet(); ViseeGyro.actifs.clear(); try { v.crans["horizon"] = 6; assertEquals("7 sur 10", x.texte("horizon")); x.niveaux["horizon"] = 2; assertEquals("9 sur 10", x.texte("horizon")); assertEquals(2, x.de("horizon")); v.crans["horizon"] = 3; assertEquals("seulement après la 7", 0, x.de("horizon")); assertEquals("4 sur 10", x.texte("horizon")); assertEquals(0, x.de("kcd2")); assertTrue(x.texte("kcd2").endsWith("sur 7")) }
        finally { x.niveaux.clear(); if (c == null) v.crans.remove("horizon") else v.crans["horizon"] = c; ViseeGyro.actifs.addAll(g) } }
}

class CameraSeule2450Test {
    @Test
    fun laCameraResteLaCamera() { val x = CameraSeule; for (j in TripleCamera.EXPLORATION) assertTrue(j, x.est("$j:tq_camexploration")); assertTrue(x.est("horizon:tq_camexploration__complet")); for (r in listOf(null, "", "nba2k26:tir_x", "fc24:tq_camexploration", "kcd2:tq_camexploration", "horizon:tq_arc__complet", "tq_camexploration")) assertFalse("$r", x.est(r)) }
    @Test
    fun apresUnTirSeulementEnVisant() { val x = CameraSeule; assertTrue(x.apresTir("horizon:tq_camexploration", true)); assertFalse(x.apresTir("horizon:tq_camexploration", false)); assertTrue("Dragon Age vise avec R2", x.apresTir("dav:tq_camexploration", false)); assertTrue(x.apresTir("nba2k26:tir_x", false)); assertTrue(x.apresTir(null, false)) }
}

class TroisReglages2460Test {
    @Test
    fun chaqueJeuASesTroisReglages() { val x = TroisReglages; for (g in JEUX_REGLAGE) for (t in 0..2) { val v = x.valeurs(g.id, t); assertEquals(4, v.vitesses.size); assertTrue(v.vitesses.all { it in 1..Vitesses.COMBIEN }); assertTrue(v.declic in 0..4 && v.lacher in 0..4); val m = x.ecritures(g.id, t); assertTrue(m.size >= 14); assertEquals(m.keys, x.ecritures(g.id, 0).keys)
            if (g.id == "f1") assertFalse("jamais au volant", v.demis[2] || v.demis[3]) else assertEquals(listOf(t == 1, t == 1, t > 0, t > 0), v.demis); for (i in 0..3) assertEquals(0, m[Acceleration.cle(g.id, i)]!!.nombre) }
        for (g in JEUX_REGLAGE.filter { it.id != "f1" }) { val a = x.valeurs(g.id, 1); val b = x.valeurs(g.id, 2); assertEquals("mêmes sticks", listOf(a.vitesses[0], a.vitesses[3]), listOf(b.vitesses[0], b.vitesses[3])) } }
    @Test
    fun celuiQuiEstEnPlaceEstReconnu() { val x = TroisReglages; val v = Vitesses.niveaux.toMap(); val d = DemiCourse.allumees.toSet(); val c = Declic.niveaux.toMap(); val l = DeclicLacher.niveaux.toMap(); val a = Acceleration.niveaux.toMap()
        try { for (g in JEUX_REGLAGE) for (t in 0..2) { Vitesses.niveaux.clear(); DemiCourse.allumees.clear(); Declic.niveaux.clear(); DeclicLacher.niveaux.clear(); Acceleration.niveaux.clear(); val r = x.valeurs(g.id, t)
                for (i in 0..3) { Vitesses.niveaux[Vitesses.cle(g.id, i)] = r.vitesses[i] + Vitesses.MIN - 1; if (r.demis[i]) DemiCourse.allumees.add(DemiCourse.cle(g.id, i)) }; Declic.niveaux[g.id] = r.declic; DeclicLacher.niveaux[g.id] = r.lacher
                assertEquals("${g.id} $t", t, x.enPlace(g.id)); Declic.niveaux[g.id] = 4; assertNull(x.enPlace(g.id)) } }
        finally { Vitesses.niveaux.clear(); Vitesses.niveaux.putAll(v); DemiCourse.allumees.clear(); DemiCourse.allumees.addAll(d); Declic.niveaux.clear(); Declic.niveaux.putAll(c); DeclicLacher.niveaux.clear(); DeclicLacher.niveaux.putAll(l); Acceleration.niveaux.clear(); Acceleration.niveaux.putAll(a) } }
    @Test
    fun lesSymbiosesSuivent() { val x = TroisReglages; assertEquals(-1, x.nuance("sabre")); assertEquals(1, x.nuance("arc")); assertEquals(0, x.nuance("complet")); assertEquals(0, x.nuance(null)); assertEquals(0, x.pourTous("f1", 2)); assertEquals(2, x.pourTous("got", 2))
        for ((j, l) in Symbiose.JEUX) for (a in l) for (t in 0..2) { val v = x.valeurs(j, t, x.nuance(a.id)); val b = x.valeurs(j, t); assertTrue(v.vitesses.all { it in 1..Vitesses.COMBIEN }); assertEquals(b.demis, v.demis); if (t == 2) assertEquals("gâchettes courtes", b.vitesses.subList(1, 3), v.vitesses.subList(1, 3)) }
        assertTrue("deux nuances au moins presque partout", Symbiose.JEUX.values.all { l -> l.map { x.nuance(it.id) }.toSet().size >= 2 }) }
    @Test
    fun linterrupteurAuDos() { val x = TroisReglages; assertNull(x.interrupteur(0, true, true)); assertNull(x.interrupteur(2, false, false)); assertTrue(x.interrupteur(1, false, true)!!.contains("L2 sur longue")); assertTrue(x.interrupteur(2, true, true)!!.contains("L2 et R2 sur courte")) }
}

class JouerRange2470Test {
    @Test
    fun leTitreAnnonceCeQuiAttend() { assertEquals("🎛️ Affiner mes réglages", titreFins(0)); assertTrue(titreFins(1).endsWith("1 proposition")); assertTrue(titreFins(3).endsWith("3 propositions")) }
}

class GyroDur2480Test {
    @Test
    fun plusLeCranMontePlusLeStickResiste() { val x = GyroDur; for (c in listOf(Visee.courbe(8, 6), Visee.courbe(2, 0), DeclicVisee.courbe(Visee.courbe(8, 6), 2), ViseeLente.courbe(Visee.courbe(8, 6), 2), Declic.courbe(3)!!, Vitesses.entiere(Declic.courbe(4)!!, Vitesses.MIN), Acceleration.courbe(4)!!)) { assertEquals(c, x.durcir(c, 0)); var avant = c
        for (n in 1..4) { val d = x.durcir(c, n); assertEquals(c.size, d.size); assertEquals(c.first(), d.first()); assertEquals("le maximum ne bouge pas", c.last(), d.last()); assertTrue("$d", d.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertTrue((0..100).all { CurvePoints.at(d, it) <= CurvePoints.at(avant, it) + 1 }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1) + EnLigne.octets(d))); assertTrue(EnLigne.octets(d).contentEquals(x.octets(EnLigne.octets(c), n))); avant = d } } }
    @Test
    fun viseeEtCameraSeulement() { val x = GyroDur; val a = EffetGyro.actif; try { EffetGyro.actif = true; assertTrue(x.camera("horizon", 1, false)); assertFalse(x.camera("horizon", 1, true)); assertFalse(x.camera("horizon", 0, false)); for (j in listOf("nba2k26", "fc24", "f1")) assertFalse(x.camera(j, 1, false)); assertEquals(0, x.de("f1")); assertFalse("la sienne", x.camera("w3", 1, false)); assertEquals(x.DEPART, x.de("w3")); EffetGyro.actif = false; assertEquals(0, x.de("horizon")) } finally { EffetGyro.actif = a } }
}

class ToutAutomatique2490Test {
    @Test
    fun chaqueJeuRecoitTout() { val x = TroisReglages; for (g in JEUX_REGLAGE) for (t in 0..2) for (n in -1..1) { val m = x.ecritures(g.id, t, n); assertEquals("tout est numéro ou oui/non", 0, m.values.count { it.nombre == null && it.oui == null }); assertEquals(g.id == "f1", DepartFerme.cle(g.id, 0) !in m); assertEquals(g.id in GyroDur.JEUX, GyroDur.cle(g.id) in m)
            if (g.id in TripleCamera.VISEE) { val c = m[ViseeSeule.CLE + g.id]!!.nombre!!; assertTrue(c in 0 until ViseeSeule.CRANS); val l = m[ViseeLente.cle(g.id)]?.nombre ?: 0; assertTrue(l in 0..ViseeLente.COMBIEN); assertEquals(x.visee(g.id, t, n), c + 1 + l); assertTrue("lente seulement après la 7", l == 0 || c == ViseeSeule.CRANS - 1) } else assertTrue(ViseeSeule.CLE + g.id !in m) }
        assertEquals(8, x.visee("horizon", 0, 0)); assertEquals(7, x.visee("kcd2", 0, 1)); assertEquals(5, x.visee("got", 1, -1)) }
    @Test
    fun leDepartFermeGardeLeMaximum() { val x = DepartFerme; val e = listOf(0 to 0, 11 to 6, 22 to 25, 33 to 50, 41 to 75, 52 to 100, 60 to 100, 70 to 100, 80 to 100, 90 to 100, 100 to 100)
        for (c in listOf(e, Vitesses.entiere(e, 1), Declic.courbe(3)!!, Vitesses.entiere(Declic.courbe(4)!!, Vitesses.MIN), Acceleration.courbe(4)!!)) { assertEquals(c, x.courbe(c, 0)); for (n in 1..4) { val d = x.courbe(c, n); assertEquals(c.map { it.second }, d.map { it.second }); val p = c.first { it.second >= 98 }; assertTrue(p in d); assertTrue("$d", d.zipWithNext().all { (a, b) -> a.first < b.first }); assertTrue((0..100).all { CurvePoints.at(d, it) <= CurvePoints.at(c, it) + 2 }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0) + EnLigne.octets(d))) } }
        x.niveaux[x.cle("f1", 0)] = 2; try { assertEquals(0, x.de("f1", 0)) } finally { x.niveaux.clear() } }
    @Test
    fun ceQuiEstGardeSAllonge() { val a = MonReglage.ecrire(mapOf("a" to 1, "b" to null)); val b = a + ";" + MonReglage.ecrire(mapOf("c" to true)); assertEquals(mapOf("a" to 1, "b" to null, "c" to true), MonReglage.lire(b)) }
}

class NuanceTechnique2500Test {
    @Test
    fun uneVitesseParTechnique() { val x = NuanceTechnique; assertEquals(1, x.de("precis")); assertEquals(-1, x.de("reactif")); assertEquals(-1, x.de("fond")); assertEquals(0, x.de("equilibre")); assertEquals(0, x.de(null)); for (n in Vitesses.MIN..Vitesses.MAX) for (o in listOf("precis", "reactif", "equilibre")) assertTrue(x.vitesse(n, o) in Vitesses.MIN..Vitesses.MAX)
        assertTrue(x.camera("horizon:tq_camexploration")); assertFalse(x.camera("horizon:tq_sprint__complet")); assertFalse(x.camera(null))
        val c = Declic.courbe(3)!!; val l = listOf("reactif", "equilibre", "precis").map { o -> Vitesses.entiere(c, x.vitesse(0, o)).first { it.second >= 98 }.first }; assertTrue("$l", l[0] < l[1] && l[1] < l[2]) }
    @Test
    fun lesDeuxTempsAMiCourse() { for (c in listOf(DribbleDeux.COURBE, DribbleDeux.COURBE_DURE)) { val d = DemiCourse.courbe(c); assertEquals(11, d.size); assertTrue("$d", d.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertTrue("à fond avant la moitié", CurvePoints.at(d, 50) >= 98); assertTrue("le palier reste", (0..50).count { CurvePoints.at(d, it) in 20..32 } >= 8); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1) + EnLigne.octets(d))) } }
}

class DeclicSeul2510Test {
    private fun ok(d: List<Pair<Int, Int>>) { assertEquals(11, d.size); assertEquals(0 to 0, d.first()); assertEquals(100 to 100, d.last()); assertTrue("$d", d.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1) + EnLigne.octets(d))) }
    @Test
    fun finPuisDeclic() { val x = DeclicSeul; for (f in 1..10) for (n in Vitesses.MIN..Vitesses.MAX) ok(x.etages(f, Vitesses.part(n) / Vitesses.part(2))); val c = x.etages(6, 1f); assertTrue(CurvePoints.at(c, 30) in 6..13); assertTrue(CurvePoints.at(c, 45) in 16..20); assertEquals(100, CurvePoints.at(c, 60)); assertTrue(CurvePoints.at(x.etages(10, 1f), 40) < CurvePoints.at(x.etages(1, 1f), 40)); assertEquals(6, x.FINESSES.indexOf(15)) }
    @Test
    fun uneSeuleCourbeDansLesJeuxDAventure() { val x = DeclicSeul; val on = x.actif; val a = DemiCourse.allumees.toSet(); val d = Declic.niveaux.toMap(); try { x.actif = true; for (g in JEUX_REGLAGE) { Declic.niveaux[g.id] = 3; for (s in 0..3) DemiCourse.allumees.add(DemiCourse.cle(g.id, s)) }
            for (g in JEUX_REGLAGE) for (s in 0..1) { val v = g.id in x.JEUX; assertEquals(g.id, v, x.stick(g.id, s)); assertEquals(v, x.signatureStick(g.id, s) != null); if (v) { ok(x.courbeStick(g.id, s)); ok(x.courbeGachette(g.id, s)) } }
            assertFalse(x.stick("f1", 1)); assertTrue(x.stick("fc24", 1) && x.stick("nba2k26", 1)); assertFalse("gâchette courte", x.gachette("horizon", 0, false)); DemiCourse.allumees.clear(); assertFalse("en Dosage, comme avant", x.stick("horizon", 0)); x.actif = false; assertNull(x.signatureStick("horizon", 0)) }
        finally { x.actif = on; DemiCourse.allumees.clear(); DemiCourse.allumees.addAll(a); Declic.niveaux.clear(); Declic.niveaux.putAll(d) } }
}

class DribbleEtTir2520Test {
    @Test
    fun leTirSeLacheAuMemeEndroit() { val x = DeclicSeul; fun moitie(c: List<Pair<Int, Int>>) = (0..100).first { CurvePoints.at(c, it) >= 50 }
        for (n in 0..6) for (d in listOf(true, false)) { val c = x.dribbleEtTir(VitesseTir.coupe(n), d); assertEquals(11, c.size); assertEquals(0 to 0, c.first()); assertEquals(100, c.last().first); assertTrue("$n $c", c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1) + EnLigne.octets(c)))
            assertEquals("vitesse $n", moitie(VitesseTir.courbe(n)!!).toDouble(), moitie(c).toDouble(), 2.0); assertTrue(CurvePoints.at(c, 95) == 100) }
        val c = x.dribbleEtTir(VitesseTir.coupe(2), true); assertTrue("le palier", CurvePoints.at(c, 50) in 24..32 && CurvePoints.at(c, 65) in 26..32) }
}

class ArretAuto2540Test {
    private fun tenue(m: MesureArret, t0: Long, creux: Float?): Float? { m.suivre(1f, t0); m.suivre(1f, t0 + 400); if (creux != null) { m.suivre(creux, t0 + 450); m.suivre(0.97f, t0 + 500) }; m.suivre(1f, t0 + 600); m.suivre(0.4f, t0 + 640); return m.suivre(0.05f, t0 + 680) }
    @Test
    fun leLacherNEstPasUnCreux() { val m = MesureArret(); assertEquals(1f, tenue(m, 1000, null)); assertEquals(0.6f, tenue(m, 3000, 0.6f)); m.suivre(1f, 6000); assertNull("trop court", m.suivre(0f, 6100)); assertNull(m.suivre(0f, 6200)) }
    @Test
    fun ilTrouveSonCran() { val x = ArretAuto; val mou = ArretAuto.Compte(); repeat(240) { x.noter(mou, if (it % 5 == 0) 0.52f else 1f) }; assertEquals("il mollit souvent : prudent", 1, mou.cran); val sur = ArretAuto.Compte(); repeat(60) { x.noter(sur, 1f) }; assertEquals("il tient bien : net", 4, sur.cran)
        val lui = ArretAuto.Compte(); var fois = 0; repeat(1200) { if (x.noter(lui, if (it % 25 < 2) 0.6f else if (it % 25 == 2) 0.67f else 1f)) fois++ }; assertTrue("il ne saute pas sans arrêt : $fois", fois <= 1); val tour = ArretAuto.Compte(); repeat(60) { x.noter(tour, 0.2f) }; assertEquals("changer de sens n'est pas mollir", 0, tour.coupes.sum())
        val c = ArretAuto.lire(x.ecrire(lui))!!; assertEquals(x.ecrire(lui), x.ecrire(c)); assertNull(x.lire("9,1,1,1,1,1,1")); assertNull(x.lire("a")); assertNull(x.lire(null)) }
}

class DeclicsEnsemble2550Test {
    private fun moitie(c: List<Pair<Int, Int>>) = (0..100).first { CurvePoints.at(c, it) >= 50 }
    private fun ok(c: List<Pair<Int, Int>>) { assertEquals(11, c.size); assertTrue("$c", c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1) + EnLigne.octets(c))) }
    @Test
    fun laMemeForcePartoutSansBougerLArretNiLeTir() { val x = DeclicsEnsemble; val fs = listOf(1.6f, 1.3f, 1f, 0.6f)
        for (f in fs) { for (n in 1..4) { val c = DeclicLacher.courbe(n, f)!!; ok(c); assertEquals("arrêt $n $f", moitie(DeclicLacher.courbe(n)!!).toDouble(), moitie(c).toDouble(), 2.0) }
            for (n in 0..6) { val c = DeclicSeul.dribbleEtTir(x.resserrer(VitesseTir.coupe(n), f), true); ok(c); assertEquals("tir $n $f", moitie(VitesseTir.courbe(n)!!).toDouble(), moitie(c).toDouble(), 2.5) }
            for (v in 1..10) for (p in Vitesses.MIN..Vitesses.MAX) ok(DeclicSeul.etages(v, Vitesses.part(p) / Vitesses.part(2), f)) }
        assertEquals(DeclicLacher.courbe(3), DeclicLacher.courbe(3, 1f)); val e = fs.map { DeclicSeul.etages(6, 1f, it) }.map { c -> c.first { it.second == 100 }.first - c.first { it.second == 18 }.first }; assertTrue("$e", e.zipWithNext().all { (a, b) -> a > b }) }
    @Test
    fun laLargeurSuitLaForce() { val x = DeclicsEnsemble; val a = Declic.niveaux.toMap(); try { Declic.niveaux["horizon"] = 3; assertEquals(1f, x.largeur("horizon")); Declic.niveaux["horizon"] = 4; assertTrue(x.largeur("horizon") < 1f); assertEquals(1f, x.largeur(null)) } finally { Declic.niveaux.clear(); Declic.niveaux.putAll(a) } }
}

class DeclicTechnique2600Test {
    private fun ok(c: List<Pair<Int, Int>>) { assertEquals(11, c.size); assertEquals(0 to 0, c.first()); assertEquals(100 to 100, c.last()); assertTrue("$c", c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0) + EnLigne.octets(c))) }
    @Test
    fun unEtageParTechnique() { val x = DeclicTechnique; for (l in listOf(1.6f, 1.3f, 1f, 0.6f)) for (n in Vitesses.MIN..Vitesses.MAX) { val p = Vitesses.part(n) / Vitesses.part(0); ok(x.marcheCourse(p, l)); ok(x.franc(p, l)) }
        val c = x.marcheCourse(1f, 1f); for (r in 26..35) assertTrue("palier à $r", CurvePoints.at(c, r) in 28..35); assertEquals(100, CurvePoints.at(c, 46)); val f = x.franc(1f, 1f); assertTrue(CurvePoints.at(f, 32) <= 6); assertEquals(100, CurvePoints.at(f, 45)) }
    @Test
    fun chaqueJeuALeSien() { val x = DeclicTechnique; for (g in JEUX_REGLAGE) { assertTrue(x.texte(g.id).isNotEmpty()); assertEquals(g.id, g.id != "f1", g.id in x.ETAGES); x.ETAGES[g.id]?.let { assertEquals(4, it.size) }; assertEquals(g.id in x.ETAGES, g.id in DeclicSeul.JEUX) } }
}

class GyroDansLeDeclic2610Test {
    @Test
    fun laDureteFaitLePremierEtage() { val x = GyroDur; val a = EffetGyro.actif; val n = x.niveaux.toMap(); try { EffetGyro.actif = true; x.niveaux.clear(); assertEquals("au départ, rien ne change", 1f, x.etage("horizon")); assertEquals(1f, x.etage("nba2k26")); assertEquals(1f, x.etage(null)); val f = (0..4).map { x.niveaux["horizon"] = it; x.etage("horizon") }; assertTrue("$f", f.zipWithNext().all { (p, q) -> p > q }); EffetGyro.actif = false; assertEquals(1f, x.etage("horizon"))
            for (d in f) for (v in 1..10) { val c = DeclicSeul.etages(v, 1f, 1f, d); assertEquals(11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); assertEquals(100, CurvePoints.at(c, 60)); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1) + EnLigne.octets(c))) } }
        finally { EffetGyro.actif = a; x.niveaux.clear(); x.niveaux.putAll(n) } }
}

class GyroPartout2620Test {
    @Test
    fun deuxKEtFcAussi() { for (g in JEUX_REGLAGE) assertEquals(g.id, g.id != "f1", g.id in GyroDur.JEUX)
        for (d in listOf(1.25f, 1f, 0.75f, 0.5f, 0.3f)) { for (n in 0..6) { val c = DeclicSeul.dribbleEtTir(VitesseTir.coupe(n), true, d); assertEquals(11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); val b = DeclicSeul.dribbleEtTir(VitesseTir.coupe(n), true); assertEquals("le tir ne bouge pas", (0..100).first { CurvePoints.at(b, it) >= 51 }, (0..100).first { CurvePoints.at(c, it) >= 51 }) }
            for (v in Vitesses.MIN..Vitesses.MAX) { val c = DeclicSeul.etages(6, 0.6f * Vitesses.part(v) / Vitesses.part(0), 1f, d); assertEquals(11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }) } } }
}

class ReglageAffine2640Test {
    @Test
    fun affinerNEteintPasLeReglage() { val x = TroisReglages; for (g in JEUX_REGLAGE) for (t in 0..2) for (n in -1..1) { val pose = x.simples(x.ecritures(g.id, t, n)); assertEquals("aller-retour", pose, MonReglage.lire(MonReglage.ecrire(pose)))
            assertTrue(x.retouches(pose, pose).isEmpty()); val k = Vitesses.cle(g.id, 3); val d = Declic.cle(g.id); val change = pose + mapOf(k to 5, d to 4); val r = x.retouches(pose, change)
            assertTrue(r.keys.all { it == k || it == d }); assertEquals(4, r[d]); assertEquals("remises par-dessus", change, pose + r) } }
    @Test
    fun leReglageDejaAffineEstRetrouve() { val x = TroisReglages; for (g in JEUX_REGLAGE.filter { it.id != "f1" }) for (t in 0..2) for (n in -1..1) { val pose = x.simples(x.ecritures(g.id, t, n)); assertEquals("${g.id} $t", t, x.proche(g.id, n, pose)); assertEquals("${g.id} $t", t, x.proche(g.id, n, pose + mapOf(Declic.cle(g.id) to 4, DeclicLacher.cle(g.id) to 1))) }
        assertNull(x.proche("horizon", 0, emptyMap<String, Any?>())) }
}

class GyroOu2650Test {
    @Test
    fun ilChoisitLeStick() { val x = GyroDur; val a = EffetGyro.actif; val l = x.lieux.toMap(); val n = x.niveaux.toMap(); val j = "horizon"
        try { EffetGyro.actif = true; x.niveaux[j] = 3; x.lieux.clear(); assertEquals("à droite au départ", 0.5f, x.etage(j)); assertEquals(1f, x.etage(j, 0)); x.lieux[j] = 1; assertEquals(1f, x.etage(j)); assertEquals(0.5f, x.etage(j, 0)); x.lieux[j] = 2; assertEquals(0.5f, x.etage(j)); assertEquals(0.5f, x.etage(j, 0))
            for (s in listOf("fc24", "nba2k26", "f1")) { x.lieux[s] = 1; assertFalse(x.choixOu(s)); assertEquals(1f, x.etage(s, 0)) }; x.niveaux["fc24"] = 3; assertEquals(0.5f, x.etage("fc24")) }
        finally { EffetGyro.actif = a; x.lieux.clear(); x.lieux.putAll(l); x.niveaux.clear(); x.niveaux.putAll(n) } }
    @Test
    fun laCourseNeBougePas() { val d = DeclicTechnique; val r = d.marcheCourse(1f, 1f); for (f in listOf(1.25f, 1f, 0.75f, 0.5f, 0.3f)) { val c = d.marcheCourse(1f, 1f, f); assertEquals(11, c.size); assertEquals("mêmes endroits", r.map { it.first }, c.map { it.first }); assertEquals("même course", r.filter { it.second >= 60 }, c.filter { it.second >= 60 })
            assertTrue("$c", c.zipWithNext().all { (u, v) -> u.first < v.first && u.second <= v.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x63, 0, 0, 0) + EnLigne.octets(c))); if (f < 1f) assertTrue(CurvePoints.at(c, 30) < CurvePoints.at(r, 30)) } }
}

class AnneauGauche2660Test {
    /** Des tenues d'une seconde à cette hauteur ; rend le dernier niveau trouvé. */
    private fun jouer(s: TenueStick, haut: Float, combien: Int, depart: Int, t0: Long): Int { var t = t0; var n = depart; repeat(combien) { for (k in 0..9) { s.suivre(haut, t, n)?.let { x -> n = x }; t += 100 }; s.suivre(0f, t, n)?.let { x -> n = x }; t += 300 }; return n }
    @Test
    fun lAnneauEstReconnuPuisOublie() { val s = TenueStick(); assertEquals(0, jouer(s, 0.99f, 30, 0, 1000L)); assertEquals(0, jouer(s, 0.66f, 8, 0, 100000L)); assertEquals(65, jouer(s, 0.66f, 20, 0, 200000L)); assertEquals("un peu plus haut : rien ne bouge", 65, jouer(s, 0.71f, 30, 65, 300000L)); assertEquals("anneau enlevé", 0, jouer(s, 0.99f, 24, 65, 400000L)) }
    @Test
    fun lesPetitsGestesNeComptentPas() { val s = TenueStick(); var t = 1000L; repeat(60) { s.suivre(0.6f, t, 0); t += 100; assertNull(s.suivre(0f, t, 0)); t += 100 } }
    @Test
    fun larretNetSuitLAnneau() { val x = AnneauGauche; val a = x.niveau; val c = LacherLourd.coupe(62, 76)!!
        try { x.niveau = 0; assertEquals(c, x.courbe(c)); assertEquals(0.84f, x.seuil(0.84f)); assertEquals(0.75f, x.course(0.75f)); assertEquals("", x.signature(0, "fc24"))
            for (n in listOf(50, 55, 60, 65, 70, 75, 80, 85)) { x.niveau = n; val r = x.courbe(c); assertEquals(11, r.size); assertEquals(c.map { it.second }, r.map { it.second }); assertTrue("$r", r.zipWithNext().all { (u, v) -> u.first < v.first }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x63, 0, 0, 0) + EnLigne.octets(r)))
                assertEquals("toute la force avant le seuil", 100, CurvePoints.at(r, (x.seuil(0.84f) * 100).toInt())); assertTrue("rendue sous le seuil", x.course(0.75f) < x.seuil(0.84f)); assertTrue(x.signature(0, "fc24").isNotEmpty()); assertEquals("", x.signature(1, "fc24")); assertTrue(x.signature(0, "f1").isNotEmpty()) } }
        finally { x.niveau = a } }
}

class AnneauVisible2670Test {
    @Test
    fun laLigneDitToujoursOuElleEnEst() { assertTrue(texteAnneau(0, 0).first.endsWith("j'apprends")); assertTrue(texteAnneau(0, 7).second.startsWith("7 courses vues sur 16")); assertTrue(texteAnneau(0, 16).first.endsWith("non")); assertTrue(texteAnneau(65, 0).first.endsWith("oui")); assertTrue(AnneauGauche.DEPART in 50..85) }
}

class TirAnneau2700Test {
    /** Un tir : du centre à [haut] en [aller] ms, tenu, puis lâché en 100 ms. */
    private fun tirer(s: SuiviTir, haut: Float, aller: Int, tenue: Int, sens: Float = -1f, depart: Long = 1000L): TirVu? { var r: TirVu? = null; var t = depart
        fun pos(a: Float) { s.suivre(0f, sens * a, t, true, 0.72f, 0.56f)?.let { r = it }; t += 10 }
        pos(0f); for (k in 1..aller / 10) pos(haut * k * 10 / aller); repeat(tenue / 10) { pos(haut) }; for (k in 9 downTo 0) pos(haut * k / 10); return r }
    @Test
    fun leTirEstMesure() { val r = tirer(SuiviTir(), 1f, 200, 700)!!; assertEquals(100, r.haut); assertTrue("bas ${r.bas}", r.bas in 140..190); assertTrue("plein ${r.mi}", r.mi in 70..120 && r.mi < r.bas); assertTrue("tenue ${r.tenue}", r.tenue in 680..740); assertTrue("retour ${r.retour}", r.retour in 60..110); assertTrue(r.vu)
        assertTrue("reconnu à 80 %", tirer(SuiviTir(), 0.80f, 300, 700)!!.vu); assertFalse(tirer(SuiviTir(), 0.68f, 300, 700)!!.vu); assertNull("petit geste", tirer(SuiviTir(), 1f, 100, 100)); assertNull("vers le haut", tirer(SuiviTir(), 1f, 100, 700, 1f)) }
    @Test
    fun plusieursTirsDeSuite() { val s = SuiviTir(); var n = 0; for (i in 0..5) if (tirer(s, 1f, 150, 500, -1f, 1000L + i * 5000L) != null) n++; assertEquals(6, n) }
    @Test
    fun leCranAvanceLaForce() { val x = TirAnneau; val a = x.cran; val l = listOf(DribbleDeux.COURBE, DribbleDeux.COURBE_DURE, Vitesses.entiere(DribbleDeux.COURBE_DURE, 4), Vitesses.entiere(DribbleDeux.COURBE_DURE, -3), Declic.courbe(3)!!, List(11) { it * 10 to it * 10 })
        try { for (c in l) { x.cran = 0; assertEquals(c, x.courbe(c, false)); var avant = c.first { it.second >= 98 }.first; for (n in 1..10) { x.cran = n; val r = x.courbe(c, false); assertEquals("$r", 11, r.size); assertEquals(100, r.last().first); assertTrue("$r", r.zipWithNext().all { (u, v) -> u.first < v.first && u.second <= v.second })
                    assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0) + EnLigne.octets(r))); val p = r.first { it.second >= 98 }.first; assertTrue("cran $n : $p après $avant", p <= maxOf(avant, 59)); avant = p } }
            x.cran = 6; for (c in l) assertEquals("même endroit", 42, x.courbe(c, false).first { it.second >= 98 }.first); assertEquals(42, x.courbe(Vitesses.entiere(DribbleDeux.COURBE_DURE, 4), false).first { it.second >= 98 }.first) } finally { x.cran = a } }
    @Test
    fun leTirTenuNEstPasCoupe() { val x = TirAnneau; val a = x.cran; try { x.cran = 3; for (n in 0..6) { val c = x.courbe(VitesseTir.courbe(n)!!, true); assertEquals("vitesse $n", 100, CurvePoints.at(c, 70)); assertEquals(11, c.size); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0) + EnLigne.octets(c))) }; assertEquals("la 7 ne bouge pas", VitesseTir.courbe(6), x.courbe(VitesseTir.courbe(6)!!, true))
            assertEquals(0.72f, x.seuil(true, 0.95f)); assertEquals(0.95f, x.seuil(false, 0.95f)); assertEquals("|tn3", x.signature(1, "nba2k26")); assertEquals(listOf(0, 2, 4, 6, 8, 9), (0..5).map { x.depuis5(it) }); assertEquals("", x.signature(1, "fc24")); x.cran = 0; assertEquals(0.95f, x.seuil(true, 0.95f)) } finally { x.cran = a } }
    @Test
    fun leBilanSeGarde() { val x = TirAnneau; val l = List(6) { TirVu(100 + it, 200 + it, 95, 700 + 10 * it, 80, it > 2) }; val r = x.lire(x.ecrire(l)); assertEquals(l.map { it.l }, r.map { it.l }); assertNull(x.bilan(l.take(4))); val b = x.bilan(r)!!; assertEquals(6, b.n); assertEquals(50, b.vus); assertTrue(x.lire(null).isEmpty() && x.lire("x").isEmpty())
        assertTrue(x.texte(x.AVANT).startsWith("Le jeu reçoit toute la force après 0,13 s")); assertEquals(6, x.texte(x.AVANT).lines().size); assertEquals(11, x.AIDES.size); assertEquals(11, x.RECU.size); assertTrue(x.RECU.zipWithNext().all { (u, w) -> u > w }) }
}

class PaliersDeForce2710Test {
    @Test
    fun enEclairLePalierAgitAussi() { val x = TirAnneau; val a = x.cran; try { x.cran = 0; assertNull(x.coupeSeule()); val sans = DeclicSeul.courbeStick("nba2k26", 1); var avant = 100
            for (n in 1..10) { x.cran = n; val c = DeclicSeul.courbeStick("nba2k26", 1); assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (u, v) -> u.first < v.first && u.second <= v.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0) + EnLigne.octets(c)))
                val p = c.first { it.second >= 98 }.first; assertTrue("palier $n : $p après $avant", p < avant && p <= 60); avant = p }; x.cran = 0; assertEquals(sans, DeclicSeul.courbeStick("nba2k26", 1)) } finally { x.cran = a } }
    @Test
    fun leVolantVaAuBoutAvecLAnneau() { val x = AnneauGauche; val a = x.niveau; val l = listOf(List(11) { it * 10 to it * 10 }, listOf(0 to 0, 14 to 10, 26 to 25, 40 to 40, 52 to 55, 64 to 68, 72 to 76, 80 to 85, 86 to 92, 92 to 100, 100 to 100))
        try { for (c in l) { x.niveau = 0; assertEquals(c, x.volant(c)); for (n in listOf(50, 65, 85)) { x.niveau = n; val r = x.volant(c); assertEquals("$r", 11, r.size); assertEquals(100, r.last().first); assertTrue("$r", r.zipWithNext().all { (u, v) -> u.first < v.first && u.second <= v.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x63, 0, 0, 0) + EnLigne.octets(r)))
                    assertTrue("au bout", CurvePoints.at(r, n) >= 98); assertEquals("début inchangé", CurvePoints.at(c, 10), CurvePoints.at(r, 10)) } } } finally { x.niveau = a } }
}

class VersionsAnneau2720Test {
    @Test
    fun lesTroisReglagesOntUneVersionAnneau() { val x = TroisReglages; for (g in JEUX_REGLAGE) for (t in 0..2) for (n in -1..1) { val s = x.valeurs(g.id, t, n); val a = x.valeurs(g.id, t, n, true); assertEquals("gâchettes", s.vitesses.subList(1, 3), a.vitesses.subList(1, 3)); assertEquals(s.demis, a.demis)
            if (g.id == "f1") assertEquals(s.vitesses, a.vitesses) else for (i in listOf(0, 3)) assertTrue("${g.id} $t", a.vitesses[i] in 1..s.vitesses[i] && s.vitesses[i] - a.vitesses[i] <= 1)
            val e = x.ecritures(g.id, t, n); val f = x.ecritures(g.id, t, n, true); assertEquals(if (g.id == "nba2k26") e.keys + TirAnneau.CLE10 else e.keys, f.keys) }
        assertEquals(4, x.ecritures("nba2k26", 0, 0, true)[TirAnneau.CLE10]!!.nombre); assertFalse(TirAnneau.CLE10 in x.ecritures("nba2k26", 0)); assertEquals("retouchesTrois_fc24_2", x.cleRetouches("fc24", 2)); assertEquals("retouchesTrois_fc24_2a", x.cleRetouches("fc24", 2, true)) }
}

class SansAide2730Test {
    @Test
    fun rienNEcritToutSeul() { val d = listOf(java.io.File("src/main/java/com/vonmi/manetteconfig"), java.io.File("app/src/main/java/com/vonmi/manetteconfig")).first { it.isDirectory }; val c = java.io.File(d, "ChangementsAuto.kt").readText()
        for (f in listOf("demanderStick", "demanderAction", "appliquerVoulues")) { val i = c.indexOf("internal fun MainActivity.$f("); assertTrue(f, i >= 0); assertTrue("$f est fermée", c.substring(i).lines()[1].contains("SansAide.actif")) }
        val m = java.io.File(d, "MainActivity.kt").readText(); assertTrue("avant tout suivi des sticks", m.indexOf("if (SansAide.actif)") in 1 until m.indexOf("suiviFinition()")); assertTrue("avant tout suivi des gâchettes", m.lastIndexOf("if (SansAide.actif)") < m.indexOf("suiviSlowMotion(b[0]")) }
    @Test
    fun laGachetteTenueEstVue() { assertFalse(SansAide.tenue(false, 0.2f)); assertTrue(SansAide.tenue(false, 0.4f)); assertTrue(SansAide.tenue(true, 0.2f)); assertFalse(SansAide.tenue(true, 0.05f)) }
}

class RienPerdu2740Test {
    @Test
    fun dosageGardeSesTechniquesSansAide() { val x = SansAide; val a = x.actif; val avant = Declic.niveaux.toMap(); try { for (g in DeclicSeul.JEUX) { Declic.niveaux[g] = 3; x.actif = false; assertEquals(g, DemiCourse.agit(g, 2), DeclicSeul.stick(g, 0)); x.actif = true; assertTrue(g, DeclicSeul.stick(g, 0) && DeclicSeul.stick(g, 1)) }; assertFalse("le volant de la F1 garde sa courbe", DeclicSeul.stick("f1", 0)) }
        finally { x.actif = a; Declic.niveaux.clear(); Declic.niveaux.putAll(avant) } }
    @Test
    fun larretNetEstDansLaCourbe() { for (j in listOf("fc24", "nba2k26")) { val n = Vitesses.MIN - 1 + TroisReglages.valeurs(j, 0, 0, true).vitesses[0]; val c = DeclicTechnique.gauche(j, n); assertEquals(11, c.size); assertTrue("$c : toute la force avant l'anneau", CurvePoints.at(c, 50) == 100); assertTrue("$c : coupée dès que le pouce revient", CurvePoints.at(c, 26) < 25) } }
}

class AstucesVoix2750Test {
    @Test
    fun leCombatPuisLesMainsPosees() { val m = MomentJeu(); var t = 1_000_000L; for (i in 1..6) { m.gachettes(t, 1f, 1f); m.gachettes(t + 200, 1f, 0f); assertNull(m.tic(t, 0.5f, 0.5f, 1f, 0f)); t += 2000 }
        assertNull("les mains bougent encore", m.tic(t, 0.9f, 0f, 0f, 0f)); assertNull(m.tic(t + 3000, 0f, 0f, 0f, 0f)); assertEquals(true, m.tic(t + 4000, 0f, 0f, 0f, 0f)); assertNull("une seule astuce", m.tic(t + 9000, 0f, 0f, 0f, 0f)) }
    @Test
    fun cinqTirsNeSuffisentPas() { val m = MomentJeu(); var t = 1_000_000L; for (i in 1..5) { m.gachettes(t, 1f, 1f); m.gachettes(t + 200, 1f, 0f); t += 2000 }; for (i in 1..20) assertNull(m.tic(t + i * 1000, 0f, 0f, 0f, 0f)) }
    @Test
    fun laLongueCourseEtLEcart() { val m = MomentJeu(); var t = 1_000_000L; val vues = ArrayList<Long>(); repeat(1300) { if (m.tic(t, 1f, 0f, 0f, 0f) == false) vues.add(t); t += 1000 }; assertEquals(3, vues.size); assertTrue(vues.zipWithNext().all { (a, b) -> b - a >= 600_000L }) }
    @Test
    fun jamaisParLeHautParleur() { val x = AstucesVoix; for (n in listOf("", "Bose QC35")) { assertFalse(x.permis(2, n, setOf("Bose QC35"))); assertFalse(x.permis(1, n, setOf("Bose QC35"))) }; assertTrue(x.permis(3, "", emptySet())); assertFalse(x.permis(8, "Enceinte", setOf("Bose QC35"))); assertTrue(x.permis(8, "Bose QC35", setOf("Bose QC35"))) }
    @Test
    fun toutesLesAstucesPassentAvantDeRecommencer() { for (c in listOf(true, false)) { val l = AstucesHorizon.liste(c); var d = emptySet<Int>(); val s = ArrayList<Int>(); repeat(l.size) { val (i, e) = AstucesVoix.suivante(l.indices.toList(), l.indices.toList(), d) { n -> n / 2 }; s.add(i); d = e }; assertEquals(l.indices.toSet(), s.toSet()); assertEquals(1, AstucesVoix.suivante(l.indices.toList(), l.indices.toList(), d) { 0 }.second.size); assertTrue(l.all { it.length < 150 }) } }
}

class AstucesAvancee2760Test {
    private fun machines(l: List<Int>): Set<String> { val x = AstucesHorizon; val g = x.COMBAT.size - x.MACHINES.size; return l.filter { it >= g }.map { x.MACHINES[it - g].first }.toSet() }
    @Test
    fun lesMachinesSuiventLAvancee() { val x = AstucesHorizon; assertEquals(x.MACHINES.size, x.NIVEAUX.size); assertEquals(10, x.niveau(2, emptyList())); assertEquals(30, x.niveau(2, listOf("Reached Level 20", "Reached Level 30"))); assertEquals(50, x.niveau(JALONS.getValue("horizon").size - 1, emptyList()))
        val debut = machines(x.choix(true, 10).second); assertEquals(setOf("Le Galop-griffe"), debut); assertFalse("Le Massacrépine" in machines(x.choix(true, 30).second)); assertEquals(x.MACHINES.size, machines(x.choix(true, 50).second).size); assertFalse("Le Galop-griffe" in machines(x.choix(true, 50).first))
        assertEquals("compte non relié : tout", x.COMBAT.size, x.choix(true, null).second.size); assertEquals(x.EXPLORATION.size - 1, x.choix(false, 30, listOf("All Tallnecks Overridden")).second.size) }
    @Test
    fun lesMieuxPlaceesDAbord() { var d = emptySet<Int>(); val s = ArrayList<Int>(); repeat(4) { val (i, e) = AstucesVoix.suivante(listOf(3, 4), listOf(1, 2, 3, 4), d) { 0 }; s.add(i); d = e }; assertEquals(listOf(3, 4, 1, 2), s); assertEquals(3 to setOf(3), AstucesVoix.suivante(listOf(3, 4), listOf(1, 2, 3, 4), d) { 0 }) }
}

class AppelAstuce2770Test {
    @Test
    fun seulementLeCasqueReconnu() { val x = AppelAstuce; val c = setOf("Bose QC35"); assertTrue(x.canal(7, "Bose QC35", c)); assertFalse(x.canal(7, "Voiture", c)); assertFalse("haut-parleur", x.canal(2, "Bose QC35", c)); assertFalse("écouteur du téléphone", x.canal(1, "Bose QC35", c)) }
}

class EcouteMachine2780Test {
    @Test
    fun lesNomsSontReconnus() { val x = MachinesHorizon; assertEquals(37, x.TOUTES.size); for (m in x.TOUTES) { for (t in listOf(m.nom, "un " + m.nom.lowercase(), m.nom.replace("-", " "), "c'est le ${m.nom}")) assertEquals(t, m.nom, x.reconnaitre(listOf(t))?.nom); assertTrue(m.reponse().length < 160) }
        for ((t, n) in listOf("traqueurs" to "Traqueur", "griffes de gel" to "Griffe de gel", "griffe de feu" to "Griffe de feu", "mastodontes" to "Mastodonte", "raz optère" to "Razoptère", "gueule d'orage" to "Gueule-d'orage", "brise vague" to "Brisevague", "brise roc" to "Brise-roc")) assertEquals(n, x.reconnaitre(listOf(t))?.nom) }
    @Test
    fun leResteNEstPasDevine() { val x = MachinesHorizon; for (t in listOf("", "oui", "passe-moi le sel", "griffe", "je ne sais pas", "bonjour tout le monde")) assertNull(t, x.reconnaitre(listOf(t))); assertEquals("la deuxième possibilité compte", "Ravageur", x.reconnaitre(listOf("rat vache", "ravageur"))?.nom) }
    @Test
    fun laVoixResteSurLeTelephone() { val d = listOf(java.io.File("src/main/java/com/vonmi/manetteconfig"), java.io.File("app/src/main/java/com/vonmi/manetteconfig")).first { it.isDirectory }; for (f in d.listFiles()!!.filter { it.extension == "kt" }) assertFalse(f.name, "SpeechRecognizer.createSpeechRecognizer" in f.readText()); assertTrue(REGLES_CONFIDENTIALITE.any { "micro" in it.first }) }
}

class GuideVoix2790Test {
    private fun guides() = GuideVoix.lire(java.io.File("src/main/assets/guides/horizon.txt").readText())
    @Test
    fun lesNeufRuines() { val (lien, l) = guides(); assertTrue(lien!!.startsWith("https://guidejv.com/")); assertEquals(9, l.count { it.nom.startsWith("Ruine") || it.nom.startsWith("Quête") }); assertTrue(l.all { it.etapes.size in 4..10 && it.etapes.all { e -> e.length <= 210 } })
        for ((n, c) in listOf("Couards" to "1, 7, 0, 5", "Nul Homme" to "2, 2, 0, 4", "Weald" to "1, 9, 2, 3", "aiguilles" to "2, 1, 0, 9, 1, 0, 9", "Stemmur" to "7, 3, 9, 1, 3, 5")) assertTrue(n, l.first { n in it.nom }.etapes.any { c in it }) }
    @Test
    fun lesReponses() { val x = GuideVoix; for ((t, r) in listOf("oui" to 'O', "La suite" to 'O', "vas-y" to 'O', "c'est fait" to 'O', "répète" to 'R', "encore" to 'R', "pas encore" to 'N', "non" to 'N', "retour" to 'P', "stop" to 'S', "arrête" to 'S')) assertEquals(t, r, x.reponse(listOf(t))); assertNull(x.reponse(listOf("passe le pain"))); assertEquals('O', x.reponse(listOf("huit", "oui"))) }
    @Test
    fun laQuestionAttendQuIlRejoue() { val x = GuideVoix; var t = 1_000_000L; x.occupe = false; x.dit(t); repeat(60) { t += 1000; assertFalse(x.tic(t, false)) }; repeat(5) { t += 1000; assertFalse(x.tic(t, true)) }; repeat(6) { t += 1000; assertFalse(x.tic(t, false)) }; assertTrue(x.tic(t + 1000, false)); x.dit(t); assertFalse(x.tic(t + 1000, false)) }
    @Test
    fun lesEtapesDesTropheesSontPropres() { for (m in ETAPES.values) for (c in m.values) for (e in c.etapes) { val p = GuideVoix.propre(e); assertTrue(e, p.isNotEmpty() && !p.startsWith("§") && !p.startsWith("@")) } }
}

class ViseeSouple2800Test {
    @Test
    fun lesCourbesPassentEtMontentSansSaut() { val x = ViseeSouple; for (n in 1..2) for (f in 1..10) for (v in Vitesses.MIN..Vitesses.MAX) for (d in listOf(1f, 0.8f, 0.6f, 1.4f)) { val c = x.courbe(n, f, Vitesses.part(v) / Vitesses.part(2), d); assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertEquals(100 to 100, c.last()); assertNull("$c", ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0) + EnLigne.octets(c))) }
        fun pente(c: List<Pair<Int, Int>>) = c.zipWithNext().maxOf { (a, b) -> (b.second - a.second).toFloat() / (b.first - a.first) }
        val p = listOf(DeclicSeul.etages(6, 1f), x.courbe(1, 6, 1f), x.courbe(2, 6, 1f)).map { pente(it) }; assertTrue("$p", p.zipWithNext().all { (a, b) -> a > b * 1.2f }) }
    @Test
    fun seulsLesJeuxDAventure() { val x = ViseeSouple; val a = x.niveau; try { x.niveau = 0; val sans = listOf("nba2k26", "fc24", "kcd2", "horizon").map { DeclicSeul.courbeStick(it, 1) }; val g = DeclicSeul.courbeStick("horizon", 0); x.niveau = 2; val avec = listOf("nba2k26", "fc24", "kcd2", "horizon").map { DeclicSeul.courbeStick(it, 1) }
            assertEquals(sans.take(3), avec.take(3)); assertTrue(sans[3] != avec[3]); assertEquals(g, DeclicSeul.courbeStick("horizon", 0)) } finally { x.niveau = a } }
}

class ViseeAPart2810Test {
    @Test
    fun seulementStickAuCentre() { val x = ViseeAPart; assertNull(x.voulu(false, true, 500, 0.4f, 60)); assertNull(x.voulu(false, true, 20, 0f, 60)); assertEquals(true, x.voulu(false, true, 80, 0.05f, 60)); assertNull(x.voulu(true, true, 5000, 0f, 60)); assertNull(x.voulu(true, false, 100, 0.5f, 60)); assertEquals(false, x.voulu(true, false, 0, 0.05f, 60)); assertEquals(false, x.voulu(true, false, 1600, 0.9f, 60)); assertNull(x.voulu(false, false, 0, 0f, 60)) }
    @Test
    fun plusDeCoursePourDoser() { val v = ViseeSouple.courbe(3, 6, 1f); val s = ViseeSouple.courbe(1, 6, 1f); val a = { c: List<Pair<Int, Int>>, y: Int -> (0..100).first { CurvePoints.at(c, it) >= y } }; assertTrue("$v $s", a(v, 28) - a(v, 3) > a(s, 28) - a(s, 3) + 6); assertTrue(a(v, 100) <= 80)
        for (f in 1..10) for (n in Vitesses.MIN..Vitesses.MAX) for (d in listOf(1f, 0.6f, 1.4f)) { val c = ViseeSouple.courbe(3, f, Vitesses.part(n) / Vitesses.part(2), d); assertEquals(11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0) + EnLigne.octets(c))) } }
    @Test
    fun laCameraRevientPareille() { val x = ViseeAPart; try { val base = DeclicSeul.courbeStick("horizon", 1); x.enVisee = true; assertEquals("éteinte : rien", base, DeclicSeul.courbeStick("horizon", 1)); x.actif = true; assertTrue(base != DeclicSeul.courbeStick("horizon", 1)); assertEquals(DeclicSeul.courbeStick("nba2k26", 1), run { x.enVisee = false; DeclicSeul.courbeStick("nba2k26", 1) }); assertEquals(base, DeclicSeul.courbeStick("horizon", 1)) } finally { x.actif = false; x.enVisee = false } }
}

class BoiteVitesses2850Test {
    @Test
    fun quatreVitessesDansTousLesReglages() { val x = ViseeSouple; assertEquals(x.NOMS.size, x.AIDES.size); assertEquals(x.NOMS.size, x.NIVEAUX.size); for (f in 1..10) for (v in Vitesses.MIN..Vitesses.MAX) for (d in listOf(1f, 0.6f, 1.4f)) { val c = x.courbe(x.BOITE, f, Vitesses.part(v) / Vitesses.part(2), d); assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertEquals(100 to 100, c.last()); assertNull("$c", ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0) + EnLigne.octets(c))) } }
    @Test
    fun laVitesseTientDansUnCran() { val c = ViseeSouple.courbe(ViseeSouple.BOITE, 6, 1f); for ((a, b) in listOf(9 to 23, 28 to 39, 44 to 55, 61 to 99)) assertTrue("$c", CurvePoints.at(c, b) - CurvePoints.at(c, a) <= 2); assertTrue(CurvePoints.at(c, 16) in 5..8); assertTrue(CurvePoints.at(c, 34) in 16..19); assertTrue(CurvePoints.at(c, 50) in 38..46) }
}


class CeQuiReste2870Test {
    private val lieux = CeQuiReste.lieux(java.io.File("src/main/assets/lieux/horizon.txt").readText())
    @Test
    fun lesComptes() { val t = lieux.flatMap { it.aFaire }.distinctBy { it.cle }; assertEquals(6, t.count { it.genre == 'G' }); assertEquals(4, t.count { it.genre == 'C' }); assertEquals(8, t.count { it.genre == 'R' }); assertEquals(6, t.count { it.genre == 'K' }); assertEquals(4, t.count { it.genre == 'Z' }); assertTrue(t.all { (it.genre in CeQuiReste.TROPHEES || it.genre == 'T') && it.genre in CeQuiReste.GENRES }); assertTrue(t.count { it.genre == 'A' } >= 4 && t.count { it.genre == 'U' } >= 2); assertTrue(lieux.all { it.aFaire.isNotEmpty() }) }
    @Test
    fun seulementCeQuiManque() { val x = CeQuiReste; val t = lieux.flatMap { it.aFaire }.distinctBy { it.cle }; val r = x.reste(t, setOf("C:mu"), listOf("Completed 3 Relic Ruins", "Couards sauvés")).map { it.cle }; assertTrue("G:cinabre" in r && "Z:couards" in r); assertTrue(r.none { it == "C:mu" || it.startsWith("R:") || it.startsWith("T:") }); assertTrue(x.reste(t, t.map { it.cle }.toSet(), emptyList()).isEmpty()) }
    @Test
    fun chaqueRuineASonGuide() { val g = GuideVoix.lire(java.io.File("src/main/assets/guides/horizon.txt").readText()).second.map { it.nom.substringAfter(": ") }; for (r in lieux.flatMap { it.aFaire }.filter { it.genre == 'R' }) assertTrue(r.nom, g.any { r.nom.endsWith(it) }) }
}

class CochesSeules2880Test {
    private val lieux = CeQuiReste.lieux(java.io.File("src/main/assets/lieux/horizon.txt").readText())
    private val tout = lieux.flatMap { it.aFaire }.distinctBy { it.cle }
    @Test
    fun leDernierSeCoche() { val x = CeQuiReste; assertEquals(setOf("C:chi"), x.cochesSeules(tout, setOf("C:mu", "C:iota", "C:kappa"), mapOf('C' to 1), false)); assertEquals(setOf("G:etincelantes"), x.cochesSeules(tout, emptySet(), emptyMap(), true)) }
    @Test
    fun dansLeDouteRien() { val x = CeQuiReste; assertTrue(x.cochesSeules(tout, emptySet(), mapOf('G' to 1), false).isEmpty()); assertTrue(x.cochesSeules(tout, setOf("C:mu", "C:iota"), mapOf('C' to 1), false).isEmpty()) }
    @Test
    fun lesTropheesDansLesDeuxLangues() { val x = CeQuiReste; for ((n, g) in listOf("All Tallnecks Overriden" to 'G', "Tous les Grands-cous piratés" to 'G', "Tous les noyaux piratés" to 'C', "Asera vaincue" to 'K', "3 galons gagnés dans toutes les zones de chasse" to 'Z', "3 ruines de relique terminées" to 'R', "2 courses éclairs remportées" to 'U', "Série de défis d'Arène terminée" to 'D', "Premier ensemble de contrats de récupération terminé" to 'S', "4 avant-postes rebelles terminés" to 'A')) assertEquals(n, g, x.genreDe(n)); for (n in listOf("Premier Grand-cou piraté", "Premier camp de rebelles terminé", "3 galons gagnés dans une zone de chasse", "Reached Level 20")) assertNull(n, x.genreDe(n)) }
}

class LieuxDesJeux2890Test {
    private fun texte(j: String) = java.io.File("src/main/assets/lieux/$j.txt").readText()
    private fun tout(j: String) = CeQuiReste.lieux(texte(j)).flatMap { it.aFaire }.distinctBy { it.cle }
    @Test
    fun chaqueJeuASaCarte() { for (j in CeQuiReste.JEUX) { val l = CeQuiReste.lieux(texte(j)); val c = CeQuiReste.carte(texte(j)); assertTrue(j, l.size >= 4); assertTrue(j, l.all { it.aFaire.isNotEmpty() && it.nom.length >= 3 }); assertTrue(j, l.flatMap { it.aFaire }.all { it.genre in c.noms && (it.genre == 'T' || it.genre in c.trophees) }); assertEquals(j, l.size, l.map { it.nom }.toSet().size); } }
    @Test
    fun lesComptes() { fun n(j: String, g: Char) = tout(j).count { it.genre == g }
        assertEquals(20, n("cp2077", 'V')); assertEquals(7, n("cp2077", 'T')); assertEquals(8, n("got", 'P')); assertEquals(16, n("got", 'S')); assertEquals(11, n("w3", 'C')); assertEquals(19, n("swo", 'R')); assertEquals(15, n("swo", 'N')); assertEquals(4, n("swo", 'B')); assertEquals(23, n("wolong", 'P')); assertEquals(21, n("wolong", 'G'))
        assertEquals(setOf('V'), CeQuiReste.carte(texte("cp2077")).complets); assertEquals(setOf('P', 'S'), CeQuiReste.carte(texte("got")).complets); assertTrue(CeQuiReste.carte(texte("dav")).complets.isEmpty()); assertTrue(CeQuiReste.carte(texte("banishers")).complets.isEmpty()) }
    @Test
    fun unTropheeGagneRetireSaLigne() { val c = CeQuiReste.carte(texte("cp2077")); val p = tout("cp2077"); assertEquals(p.size - 1, CeQuiReste.reste(p, emptySet(), listOf("Greetings from Pacifica!"), c).size); assertTrue(CeQuiReste.reste(p, emptySet(), listOf("The Wandering Fool"), c).none { it.genre == 'V' })
        val k = CeQuiReste.carte(texte("kcd2")); val t = tout("kcd2"); for (n in listOf("My Shoes!", "Hic-Hic-Boom", "A Knight's Word", "Rock and Stone!")) assertEquals(n, t.size - 1, CeQuiReste.reste(t, emptySet(), listOf(n), k).size) }
    @Test
    fun unGenreIncompletNeDevinePasLeDernier() { val t = tout("dav"); val c = CeQuiReste.carte(texte("dav")); val d = t.filter { it.genre == 'D' }.map { it.cle }; assertTrue(CeQuiReste.cochesSeules(t, d.drop(1).toSet(), mapOf('D' to 1), false, c.complets).isEmpty()) }
}


class GuidesSurPlace2910Test {
    private val guides = GuideVoix.lire(java.io.File("src/main/assets/guides/horizon.txt").readText()).second
    private val lieux = CeQuiReste.lieux(java.io.File("src/main/assets/lieux/horizon.txt").readText())
    @Test
    fun chaqueChoseASonGuide() { val tout = lieux.flatMap { it.aFaire }.distinctBy { it.cle }; val cles = guides.flatMap { it.cles }; assertEquals(cles.size, cles.toSet().size); assertTrue(cles.all { c -> tout.any { it.cle == c } }); for (a in tout.filter { it.genre in "GCKR" && it.cle != "G:etincelantes" }) assertTrue(a.cle, a.cle in cles); assertTrue(guides.none { "|" in it.nom }) }
}

class SansLocalisation2940Test {
    @Test
    fun plusDeLocalisation() { val l = java.io.File("src/main/java/com/vonmi/manetteconfig").listFiles()!!.filter { it.extension == "kt" }; for (f in l) { val s = f.readText(); for (m in listOf("Je suis ici", "Montre-moi ton personnage", "CarteIcones", "Localiser.")) assertFalse("${f.name} : $m", m in s) }; assertFalse(java.io.File("src/main/assets/lieux/horizon_carte.txt").exists()) }
}

class MonPlan2950Test {
    private val l = MonPlan.lire(java.io.File("src/main/assets/plans/horizon.txt").readText())
    @Test
    fun lePlanEstComplet() { assertEquals(listOf("1", "2", "3", "4", "5"), l.map { it.id }); assertTrue(l.all { it.conseil.length > 40 }); assertEquals(listOf(7, 8, 13, 24, 0), l.map { it.choses.size }); val ids = l.flatMap { it.choses }.map { it.id }; assertEquals(ids.size, ids.toSet().size); assertTrue(l.flatMap { it.choses }.flatMap { it.trophees }.all { it == CeQuiReste.plat(it) }) }
    @Test
    fun unTropheeGagneCocheSaLigne() { val c = l.flatMap { it.choses }; val a = listOf("Recovered AETHER", "All Tallnecks Overriden", "Healed the Land-gods", "Recovered Alva's Data").map { CeQuiReste.plat(it) }; assertEquals(setOf("ciel", "kulrut", "grandscous", "dieux", "alva"), c.filter { MonPlan.gagne(it, a) }.map { it.id }.toSet()); assertTrue(c.none { MonPlan.gagne(it, listOf("first tallneck overridden", "obtained 3 stripes at a hunting ground", "reached level 20")) }) }
    @Test
    fun laProchaineChose() { assertEquals("arc", MonPlan.prochaine(l, emptySet(), emptyList())?.id); assertEquals("kalla", MonPlan.prochaine(l, setOf("arc"), listOf("recovered aether"))?.id); assertNull(MonPlan.prochaine(l, l.flatMap { it.choses }.map { it.id }.toSet(), emptyList())) }
}

class PlansSport2960Test {
    private val noms = mapOf("nba2k26" to "Steal Worker|Baron Breaker|Hardwood Hero|Can't Stop, Won't Stop|Co-Op Completionist|Trial Terror|A Successful Beginning|Young and Hungry|Championship Material|Proving Myself|Prelude Perfection|Cashing In|Full Potential|Establishing a Dynasty|FIBA Finisher|The G.O.A.T.|The Ultimate Dynasty|It's All About the W|Watch Me Work|Favorites|Run It|All-Star|Hacks|Naismith|The W|Got'em|House Party|Early Bird|Bid Snipe|Busted|Zer0|Sealed|Dominated|Hide and Seek|Animated|Shoe Head|Noir|Team Exchange|Winning|Keep Your Distance|Spreading The Love|Big Timer|All Timer|Well-Traveled|Arcade Master|Combine Ready|League Certified|All-Star Potential", "fc24" to "Bullseye|PlayStyles+|Surgical Aim|Bring it On|Dead-ball Specialist|Intuition and Execution|Power Shot|European Legend|Golden Generation|An Ace Up Your Sleeve|Best of Five|Do Your Homework|Football is Everything|Dazzling Personality|Top of the Pyramid|Winning in Style|Fashion Icon|First of Many|Make the Grade|Precious Advice|Walk the Walk|Record Breaker|Campeones|Defensive Masterclass|End of the Line|Graduation Day|Seasoned Veteran|Welcome to the Big Leagues!|Level Up!|One Moment Please!|Squad Building Completionist|The Alchemist|Trust Me, I’m a Manager|We're Going Up|We're in the Game!|Full Wardrobe|On the Way Up|Shop Till You Drop|Teamwork Works|Volta's Best", "f1" to "Brand Loyalty|All Systems Go|Research, Develop, Assemble|Locked In|Sponsor Sleuth|Brand Buddy|The Owner's Manual|Meet The New Boss|First Steps|People's Hero|Talk of the Paddock|Master Planner|Lucrative Alliance|Signature Success|Seasoned Strategist|Feeling Special|Closing the Gap|A Matter of Perspective|Highs and Lows|Mending Fences|At Long Last...|Hello World|Tech Milestone|In the Zone|Goal Digger|Teamwork, Dream work|License to Drive|First of Many|Circuit King|Perk-tacular|Sign On The Dotted Line|Friends for Life|Top Driver|Following Orders|Prepare to Drive|Online Ovation|Net Racer|Race Fanatic|Frequent Flyer|Newcomer|MVP|One For The Team|In The Spotlight|Smooth Driver|Art In Motion|Time Lord")
    @Test
    fun chaqueTropheeAUneSeuleLigne() { for ((j, s) in noms) { val c = MonPlan.lire(java.io.File("src/main/assets/plans/$j.txt").readText()).flatMap { it.choses }; assertEquals(c.size, c.map { it.id }.toSet().size); for (n in s.split("|")) assertEquals("$j $n", 1, c.count { MonPlan.gagne(it, listOf(CeQuiReste.plat(n))) }); assertEquals(j, s.split("|").size, c.count { it.trophees.isNotEmpty() }) } }
    @Test
    fun chaquePlanSeLit() { for (j in MonPlan.JEUX) { val l = MonPlan.lire(java.io.File("src/main/assets/plans/$j.txt").readText()); assertEquals(l.indices.map { "${it + 1}" }, l.map { it.id }); assertTrue(j, l.all { it.conseil.length > 40 }); assertTrue(j, l.dropLast(1).all { it.choses.isNotEmpty() }); assertTrue(j, l.last().choses.isEmpty()) } }
    @Test
    fun leJeuEnLigneEstAPart() { for ((j, n) in mapOf("nba2k26" to 40, "fc24" to 31, "f1" to 44)) { val l = MonPlan.lire(java.io.File("src/main/assets/plans/$j.txt").readText()); assertEquals(j, 1, l.count { it.enLigne }); val hors = l.filter { !it.enLigne }.flatMap { it.choses }; assertEquals(j, n, hors.size); assertNull(j, MonPlan.prochaine(l, hors.map { it.id }.toSet(), emptyList())) } }
}

class PlansAventure2980Test {
    private fun lire(j: String) = MonPlan.lire(java.io.File("src/main/assets/plans/$j.txt").readText())
    @Test
    fun chaqueTropheeUneFois() { for ((j, n) in mapOf("cp2077" to 44, "swo" to 49, "got" to 51, "w3" to 52, "dav" to 52, "kcd2" to 48, "wolong" to 50, "banishers" to 42)) { val c = lire(j).flatMap { it.choses }; val t = c.flatMap { it.trophees }; assertEquals(j, n, t.size); assertEquals(j, c.size, c.map { it.id }.toSet().size); for (x in t) { val nom = x.removePrefix("="); assertEquals(nom, CeQuiReste.plat(nom)); assertEquals("$j $nom", 1, t.count { MonPlan.vise(it, nom) }) } } }
    @Test
    fun ilFautTousLesTrophees() { val c = lire("got").flatMap { it.choses }.first { it.id == "izuhara" }; assertFalse(MonPlan.gagne(c, listOf("hero of the people"))); assertEquals(1, MonPlan.combien(c, listOf("hero of the people"))); assertTrue(MonPlan.gagne(c, listOf("hero of the people", "a fight for the isle of tsushima"))) }
    @Test
    fun tousLesJeuxOntUnPlan() { assertEquals(12, MonPlan.JEUX.toSet().size); assertTrue(MonPlan.JEUX.all { j -> JEUX_REGLAGE.any { it.id == j } }) }
}

class Championnats2990Test {
    private val l = MonPlan.lire(java.io.File("src/main/assets/plans/${MonPlan.TITRES}.txt").readText())
    @Test
    fun lesChampionnats() { assertEquals(listOf(7, 5, 3, 5, 5, 9, 5, 0), l.map { it.choses.size }); val t = l.filter { !it.enLigne }.flatMap { it.choses }; assertEquals(25, t.size); val ids = l.flatMap { it.choses }.map { it.id }; assertEquals(ids.size, ids.toSet().size); assertTrue(l.flatMap { it.choses }.all { it.trophees.isEmpty() && !MonPlan.gagne(it, listOf("bullseye")) }) }
    @Test
    fun leProchain() { assertEquals("irlande", MonPlan.prochaine(l, emptySet(), emptyList())?.id); assertNull(MonPlan.prochaine(l, l.filter { !it.enLigne }.flatMap { it.choses }.map { it.id }.toSet(), emptyList())) }
}

class Ailier3000Test {
    private val l = MonPlan.lire(java.io.File("src/main/assets/plans/${MonPlan.AILIER}.txt").readText())
    @Test
    fun laFicheDeLAilier() { assertEquals(listOf(5, 4, 4, 5, 2, 7, 0), l.map { it.choses.size }); val c = l.flatMap { it.choses }; assertEquals(c.size, c.map { it.id }.toSet().size); assertTrue(c.all { it.trophees.isEmpty() }); assertEquals("corps", MonPlan.prochaine(l, emptySet(), emptyList())?.id); assertTrue(MonPlan.FICHES.keys.none { it in MonPlan.JEUX }) }
}

class Geralt3010Test {
    private val l = MonPlan.lire(java.io.File("src/main/assets/plans/${MonPlan.GERALT}.txt").readText())
    @Test
    fun laFicheDeGeralt() { assertEquals(listOf(4, 7, 6, 8, 6, 0), l.map { it.choses.size }); val c = l.flatMap { it.choses }; assertEquals(c.size, c.map { it.id }.toSet().size); assertTrue(c.all { it.trophees.isEmpty() }); assertEquals("pouvoir", MonPlan.prochaine(l, emptySet(), emptyList())?.id) }
}

class Suivi3020Test {
    private fun lire(j: String) = MonPlan.lire(java.io.File("src/main/assets/plans/$j.txt").readText())
    @Test
    fun lesFichesSeLisent() { assertEquals(listOf(11, 9, 13, 11, 10, 5, 4, 0), lire(MonPlan.SUIVI_W3).map { it.choses.size }); assertEquals(listOf(5, 6, 5, 4, 4, 3, 0), lire(MonPlan.BUTEUR).map { it.choses.size }); for (f in listOf(MonPlan.SUIVI_W3, MonPlan.BUTEUR)) { val ids = lire(f).flatMap { it.choses }.map { it.id }; assertEquals(f, ids.size, ids.toSet().size) } }
    @Test
    fun lesTropheesSontCeuxDuPlan() { for (f in MonPlan.FICHES.keys) { val plan = lire(MonPlan.jeuDe(f)).flatMap { it.choses }.flatMap { it.trophees }.map { it.removePrefix("=") }; assertTrue(f, MonPlan.jeuDe(f) in MonPlan.JEUX); for (t in lire(f).flatMap { it.choses }.flatMap { it.trophees }) assertEquals("$f $t", 1, plan.count { MonPlan.vise(t, it) }) } }
}

class DeclicSouris3040Test {
    private val x = ViseeSouple
    @Test
    fun laCourbePasseDansTousLesReglages() { for (f in 1..10) for (v in Vitesses.MIN..Vitesses.MAX) for (d in listOf(1f, 0.3f, 0.6f, 1.25f, 1.4f)) { val c = x.courbe(x.SOURIS, f, Vitesses.part(v) / Vitesses.part(2), d); assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); assertEquals(100 to 100, c.last()); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1) + EnLigne.octets(c))) } }
    @Test
    fun leDebutEstDroitPuisLeDeclic() { val c = x.courbe(x.SOURIS, 6, 1f); for (p in 6..48) assertEquals("$p $c", 1 + 17 * (p - 6) / 42.0, CurvePoints.at(c, p).toDouble(), 1.1); assertEquals(18, CurvePoints.at(c, 48)); assertEquals("avant la butée de l'anneau", 100, CurvePoints.at(c, 64)); assertTrue(CurvePoints.at(c, 45) < CurvePoints.at(x.courbe(1, 6, 1f), 45)) }
    @Test
    fun ilNeChangeRienSansSonChoix() { assertEquals(1, ViseeSouple.NIVEAUX[1]); assertEquals(x.NOMS.size, x.NIVEAUX.size); assertEquals(x.NOMS.size, x.AIDES.size); assertEquals("Souris", x.NOMS[x.NIVEAUX.indexOf(x.SOURIS)]) }
}

class SourisStick3060Test {
    private val x = SourisStick
    private fun avec(vararg k: String, f: () -> Unit) { val a = x.actifs.toSet(); try { x.actifs.clear(); x.actifs.addAll(k); f() } finally { x.actifs.clear(); x.actifs.addAll(a) } }
    private fun ok(c: List<Pair<Int, Int>>) { assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 0) + EnLigne.octets(c))) }
    private fun force(c: List<Pair<Int, Int>>, y: Int) = (0..100).first { CurvePoints.at(c, it) >= y }
    @Test
    fun leDeclicNeBougePas() { for (g in DeclicSeul.JEUX) for (s in x.sticks(g)) { avec { assertFalse(x.agit(g, s)) }; var a = emptyList<Pair<Int, Int>>(); avec { a = DeclicSeul.courbeStick(g, s) }; avec(x.cle(g, s)) { val b = DeclicSeul.courbeStick(g, s); ok(b); if (g == "nba2k26" && s == 0) assertEquals("$g $a $b", force(a, 100), force(b, 100)) else { assertEquals("$g $s $a $b", force(a, 51), force(b, 51)); assertEquals("$g $s", force(a, 98), force(b, 98)) } } } }
    @Test
    fun toutesLesVitessesPassent() { for (n in 0..6) for (d in listOf(1.25f, 1f, 0.5f, 0.3f)) for (t in listOf(true, false)) ok(x.redresser(DeclicSeul.dribbleEtTir(VitesseTir.coupe(n), t, d))); for (v in Vitesses.MIN..Vitesses.MAX) for (l in listOf(1.6f, 1.3f, 1f, 0.6f)) { ok(x.redresser(DeclicSeul.etages(6, 0.6f * Vitesses.part(v) / Vitesses.part(0), l))); for (g in listOf("fc24", "horizon")) ok(x.redresser(DeclicTechnique.gauche(g, v))) } }
    @Test
    fun leDebutEstDroit() { val c = x.redresser(DeclicSeul.dribbleEtTir(VitesseTir.coupe(2), true)); val (xa, ya) = c.last { it.second <= 44 }; for (p in 6..xa) assertEquals("$p $c", 1 + (ya - 1) * (p - 6) / (xa - 6.0), CurvePoints.at(c, p).toDouble(), 1.6) }
    @Test
    fun leVolantEstDroit() { val v = Curve.VOLANT; avec { assertEquals(volantTroisZones(0.5f), v.apply(0.5f), 0.001f) }; avec(x.VOLANT) { assertEquals(0.5f, v.apply(0.5f), 0.001f) } }
    @Test
    fun chaqueJeuASaSouris() { assertEquals(listOf(0, 1), x.sticks("nba2k26")); assertEquals(listOf(0, 1), x.sticks("fc24")); assertEquals(listOf(0, 1), x.sticks("kcd2")); assertEquals(listOf(0), x.sticks("horizon")); assertTrue(x.sticks("f1").isEmpty()); assertTrue(x.actifs.isEmpty()) }
}

class LigneSouris3090Test {
    @Test
    fun laLigneSAllonge() { val x = ViseeSouple; val avant = x.ligne; try { assertEquals(4, x.NOMS_LIGNES.size); assertEquals(4, x.AIDES_LIGNES.size); var bout = 0
        for (l in 0..3) { x.ligne = l; for (f in 1..10) for (v in Vitesses.MIN..Vitesses.MAX) for (d in listOf(1f, 0.3f, 0.6f, 1.25f)) { val c = x.courbe(x.SOURIS, f, Vitesses.part(v) / Vitesses.part(2), d); assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x64, 0, 0, 1) + EnLigne.octets(c))) }
            val c = x.courbe(x.SOURIS, 6, 1f); val (a, b) = x.LIGNES[l]; for (p in 6..a) assertEquals("$p $c", 1 + 17 * (p - 6) / (a - 6.0), CurvePoints.at(c, p).toDouble(), 1.1); assertEquals(100, CurvePoints.at(c, b)); assertTrue(a > bout); bout = a } } finally { x.ligne = avant } }
}

class ViseeSourisSansL23120Test {
    private val x = SourisStick
    @Test
    fun laLigneFinitAFond() { for (n in listOf(0) + (50..85)) { val f = x.finVisee(n); val c = x.coude(f); assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); assertEquals(100 to 100, c.last()); assertEquals(100, CurvePoints.at(c, Math.round(0.85f * f))); assertEquals(65.0, CurvePoints.at(c, Math.round(0.55f * f)).toDouble(), 1.0); assertNull(ScufProtocol.refusCourbe(byteArrayOf(0x63, 0, 0, 0) + EnLigne.octets(c))) }; assertEquals(90, x.finVisee(0)); assertEquals(65, x.finVisee(65)) }
    @Test
    fun seulementLeStickGaucheDeFc24() { val a = x.actifs.toSet(); val n = AnneauGauche.niveau; try { AnneauGauche.niveau = 0; x.actifs.clear(); val avant = DeclicSeul.JEUX.flatMap { g -> listOf(0, 1).map { s -> Triple(g, s, DeclicSeul.courbeStick(g, s)) } }; x.actifs.add(x.VISEE_FOOT)
        for ((g, s, c) in avant) { val d = DeclicSeul.courbeStick(g, s); if (g == "fc24" && s == 0) { assertEquals(x.coude(90), d); assertTrue(c != d) } else assertEquals("$g $s", c, d) } } finally { AnneauGauche.niveau = n; x.actifs.clear(); x.actifs.addAll(a) } }
}

class Reaction3130Test {
    private val x = Reaction
    private fun ok(c: List<Pair<Int, Int>>, p: List<Pair<Int, Int>>, z: Int) { assertEquals("$p $c", 11, c.size); assertTrue("$p $c", c.zipWithNext().all { (a, b) -> a.first < b.first && a.second <= b.second }); assertEquals(0, CurvePoints.at(c, 5)); assertTrue("$c", CurvePoints.at(c, 6) >= z); assertEquals(100, c.last().second); assertNull("$c", ScufProtocol.refusCourbe(byteArrayOf(0x63, 0, 0, 0) + EnLigne.octets(c))) }
    @Test
    fun toutesLesCourbesPassent() { val a = SourisStick.actifs.toSet(); val n = ViseeSouple.niveau; try { for (souris in listOf(false, true)) for (v in ViseeSouple.NIVEAUX) { ViseeSouple.niveau = v; SourisStick.actifs.clear(); if (souris) { SourisStick.actifs.add(SourisStick.VISEE_FOOT); for (g in DeclicSeul.JEUX) for (s in 0..1) SourisStick.actifs.add(SourisStick.cle(g, s)) }
        for (g in DeclicSeul.JEUX) for (s in 0..1) for (z in x.ZONES.drop(1)) { val p = DeclicSeul.courbeStick(g, s); val c = x.sauter(p, z); ok(c, p, z); for (k in 6..100) assertEquals("$g $s $z $k $p $c", NeutreJeu.sortie(p, z, k.toDouble()), CurvePoints.at(c, k).toDouble(), 9.0) } } } finally { ViseeSouple.niveau = n; SourisStick.actifs.clear(); SourisStick.actifs.addAll(a) } }
    @Test
    fun eteinteRienNeChange() { val p = (0..10).map { it * 10 to it * 10 }; assertEquals(p, x.sauter(p, 0)); for (z in x.ZONES.drop(1)) ok(x.sauter(p, z), p, z); assertEquals(x.NOMS.size, x.ZONES.size); assertEquals(listOf(0), x.sticks("f1")); for (g in JEUX_REGLAGE) if (g.id != "f1") assertEquals(listOf(0, 1), x.sticks(g.id)) }
}

class SourisVive3140Test {
    private val x = SourisStick
    private fun ok(c: List<Pair<Int, Int>>) { assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); assertNull("$c", ScufProtocol.refusCourbe(byteArrayOf(0x63, 0, 0, 0) + EnLigne.octets(c))) }
    private fun force(c: List<Pair<Int, Int>>, y: Int) = (0..100).first { CurvePoints.at(c, it) >= y }
    @Test
    fun laCoursePartTout() { for (v in Vitesses.MIN..Vitesses.MAX) { val a = DeclicTechnique.gauche("nba2k26", v); val b = x.courseVive(a); ok(b); assertEquals(force(a, 100), force(b, 100)); assertTrue("$a $b", force(b, 10) < force(a, 10)); assertTrue(CurvePoints.at(b, 1) < 5) } }
    @Test
    fun leTirNeBougePas() { for (n in 0..6) for (d in listOf(1.25f, 1f, 0.75f, 0.5f, 0.3f)) for (l in listOf(1f, 0.6f, 1.3f, 1.6f)) { val a = DeclicSeul.dribbleEtTir(DeclicsEnsemble.resserrer(VitesseTir.coupe(n), l), true, d); val b = x.dribbleVif(a); ok(b); for (y in listOf(51, 79, 98)) assertEquals("$a $b", force(a, y), force(b, y)); assertTrue("$a $b", CurvePoints.at(b, a[1].first) >= 20) } }
}

class ForceVisee3150Test {
    @Test
    fun ilDoseEtCourtAFond() { val x = SourisStick; assertEquals(100, x.force); for (n in listOf(0) + (50..85)) { assertEquals(x.coude(x.finVisee(n)), x.visee(n, 100)); for (f in x.FORCES.dropLast(1)) { val c = x.visee(n, f); val b = if (n == 0) 94 else n - 5; assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); assertEquals(100, CurvePoints.at(c, b)); assertTrue("$c", CurvePoints.at(c, b - 8) <= f + 1); assertEquals(100 to 100, c.last()); assertNull("$c", ScufProtocol.refusCourbe(byteArrayOf(0x63, 0, 0, 0) + EnLigne.octets(c))) } } }
}

class SourisPro3160Test {
    private val x = SourisPro
    @Test
    fun sesReglagesReviennentPareils() { val st = setOf("fc24_0", "f1_volant"); val re = x.reactions().associateWith { 0 } + (x.reactions().first() to 3); for (p in listOf(true, false)) { val a = x.lire(x.noter(4, 2, p, st, re))!!; assertEquals(4, a.visee); assertEquals(2, a.ligne); assertEquals(p, a.aPart); assertEquals(st, a.sticks); assertEquals(re, a.reactions) }; val b = x.lire(x.noter(1, 0, false, emptySet(), emptyMap()))!!; assertTrue(b.sticks.isEmpty()); assertNull(x.lire(null)); assertNull(x.lire("1|2")) }
    @Test
    fun ceQuiEstPose() { assertEquals(1, x.ligne(0)); assertEquals(0, x.ligne(65)); val s = x.sticks(setOf("f1_volant", "horizon_0")); assertEquals(setOf("horizon_0", "nba2k26_0", "nba2k26_1", "fc24_visee"), s); assertEquals(s, x.sticks(s)); assertFalse(x.reactions().any { "cp2077" in it || "nba2k26" in it || "fc24" in it || "f1" in it || "kcd2" in it }); assertTrue(x.reactions().any { "horizon" in it }) }
}

class HuitLignes3170Test {
    private val x = SourisStick
    private fun ok(c: List<Pair<Int, Int>>) { assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); assertEquals(100, c.last().second); assertNull("$c", ScufProtocol.refusCourbe(byteArrayOf(0x63, 0, 0, 0) + EnLigne.octets(c))) }
    @Test
    fun lesHuitPartout() { val v = ViseeSouple; val a = listOf(v.ligne, AnneauGauche.niveau, x.longueur, x.force); try { for (n in listOf(0, 50, 65, 85)) { AnneauGauche.niveau = n; val cam = (0..7).map { l -> v.ligne = l; v.courbe(v.SOURIS, 6, 1f) }; val foot = (0..7).map { l -> if (l < 4) x.longueur = l else { x.longueur = -1; x.force = x.FORCES[l - 4] }; assertEquals(l, x.rang); x.foot() }
        for (c in cam + foot) ok(c); assertEquals("les mêmes huit aux deux endroits", cam, foot); assertEquals(8, cam.toSet().size); for (l in 0..7) for (z in Reaction.ZONES.drop(1)) ok(Reaction.sauter(cam[l], z)) } } finally { v.ligne = a[0]; AnneauGauche.niveau = a[1]; x.longueur = a[2]; x.force = a[3] } }
    @Test
    fun chaqueLigneAUnNomEtUneAide() { assertEquals(8, (0..7).map { x.nomLigne(it) }.toSet().size); for (c in listOf(true, false)) assertEquals(8, (0..7).map { x.aideLigne(it, c) }.toSet().size); assertEquals(-1, x.longueur) }
}

class LigneGachette3180Test {
    private val x = LigneGachette
    @Test
    fun lesHuitSontBonnes() { for (l in 0..7) { val c = x.courbe(l); assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); assertEquals("R2 à fond n'envoie que 95 %", 100, CurvePoints.at(c, 95)); assertNull("$c", ScufProtocol.refusCourbe(byteArrayOf(0x63, 0, 0, 0) + EnLigne.octets(c))) }
        assertEquals(8, (0..7).map { x.courbe(it) }.toSet().size); assertEquals(9, (-1..7).map { x.nom(it) }.toSet().size); assertEquals(100, CurvePoints.at(x.courbe(7), 77)) }
    @Test
    fun seulementCelleQuIlChoisit() { val a = x.choix.toMap(); try { x.choix.clear(); val av = JEUX_REGLAGE.flatMap { g -> (0..1).map { s -> Triple(g.id, s, DeclicSeul.signatureGachette(g.id, s, true)) } }; x.choix[x.cle("f1", 1)] = 7
        for ((g, s, v) in av) { val n = DeclicSeul.signatureGachette(g, s, true); if (g == "f1" && s == 1) { assertNull(v); assertNotNull(n); assertEquals(x.courbe(7), DeclicSeul.courbeGachette(g, s)) } else assertEquals("$g $s", v, n) }
        assertNull("interrupteur court : rien", DeclicSeul.signatureGachette("f1", 1, false)) } finally { x.choix.clear(); x.choix.putAll(a) } }
}

class TouteDroite3190Test {
    private val x = SourisStick
    @Test
    fun droiteDuDebutAuBord() { for (n in listOf(0) + (50..85)) for (m in x.DROITES) { val c = x.touteDroite(n, m); val b = if (n == 0) 94 else n - 5; val h = if (m == 100) 95 else m; assertEquals("$c", 11, c.size); assertTrue("$c", c.zipWithNext().all { (p, q) -> p.first < q.first && p.second <= q.second }); for (p in 0..b - 5) assertEquals("$p $c", h * p / (b - 5.0), CurvePoints.at(c, p).toDouble(), 1.6); assertEquals(100, CurvePoints.at(c, b)); assertEquals(c, CurvePoints.clean(c)); assertNull("$c", ScufProtocol.refusCourbe(byteArrayOf(0x63, 0, 0, 0) + EnLigne.octets(c))); for (z in Reaction.ZONES.drop(1)) assertEquals(11, Reaction.sauter(c, z).size) } }
    @Test
    fun auxDeuxEndroits() { val v = ViseeSouple; val a = listOf(v.ligne, AnneauGauche.niveau, x.longueur); try { AnneauGauche.niveau = 0; for (i in 0..2) { v.ligne = 8 + i; x.longueur = 8 + i; assertEquals(8 + i, x.rang); assertEquals(x.touteDroite(0, x.DROITES[i]), x.foot()); assertEquals(x.foot(), v.courbe(v.SOURIS, 6, 1f)) }; assertEquals(11, (0..10).map { x.nomLigne(it) }.toSet().size); for (c in listOf(true, false)) assertEquals(11, (0..10).map { x.aideLigne(it, c) }.toSet().size) } finally { v.ligne = a[0]; AnneauGauche.niveau = a[1]; x.longueur = a[2] } }
}
