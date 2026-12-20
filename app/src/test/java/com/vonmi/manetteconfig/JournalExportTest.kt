package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Export du journal (3.481) : lignes, limite et règles du profil (fonctions pures). */
class JournalExportTest {
    @Test
    fun uneLigneDitToutEtLeJournalGardeLesDerniers() {
        journalExport.clear()
        for (i in 0 until JOURNAL_EXPORT_MAX + 10) noterExport(i.toLong(), 0, "Stick droit", "coup rapide", "fc24:c_attaquant", i % 2 == 0)
        assertEquals(JOURNAL_EXPORT_MAX, journalExport.size)
        assertEquals("les plus anciens partent", 10L, journalExport.first().ms)
        val l = ligneExport(EntreeExport(0L, 2, "L2", "double appui", "fc24:x", false))
        assertTrue(l, l.contains("| P3 | L2 | double appui | fc24:x | rien écrit"))
        journalExport.clear()
    }

    @Test
    fun lesReglesDuProfilSontLesClesDeChangementAutomatique() {
        val prefs = mapOf("sCoup_1_1" to "fc24:a", "tient_1_0" to "fc24:b", "sCoup_0_1" to "fc24:c", "packJeu_1_fc24" to "attaquant", "gFond_1_1_0" to "fc24:d", "vitesseAuto" to 3,
            "sCoupDir_0_1_1" to "dav:x", "sLong_2_1_1" to "dav:y", "stickPre_1_0" to "0:0,15:6,100:100")
        assertEquals(listOf("gFond_1_1_0 = fc24:d", "sCoup_1_1 = fc24:a", "tient_1_0 = fc24:b"), reglesDuProfil(prefs, 1))
    }

    @Test
    fun leFichierPorteLaDateEtLHeure() {
        val n = nomFichierJournal(0L)
        assertTrue(n, n.startsWith("journal-manette-") && n.endsWith(".txt"))
    }

    @Test
    fun aFondSeQuitteSeulementApresUnMomentSous80() {
        assertTrue(!sortieFond(0.84f, 1000L, 2000L))
        assertTrue(!sortieFond(0.70f, 1000L, 1200L))
        assertTrue(sortieFond(0.70f, 1000L, 1300L))
        assertTrue(!sortieFond(0.70f, 0L, 5000L))
    }

    @Test
    fun uneGachetteOuUnStickTenuEstUneAction() {
        assertTrue(manetteTenue(booleanArrayOf(false, false), floatArrayOf(0f, 0.6f), floatArrayOf(0f, 0f)))
        assertTrue(manetteTenue(booleanArrayOf(false, false), floatArrayOf(0f, 0f), floatArrayOf(0.5f, 0f)))
        assertTrue(!manetteTenue(booleanArrayOf(false, false), floatArrayOf(0.02f, 0f), floatArrayOf(0.05f, 0.03f)))
    }

    @Test
    fun leCoupEstAnticipeQuandLeStickPartVite() {
        assertTrue(departRapide(0.45f, 1000L, 1080L))
        assertTrue("trop lent : caméra", !departRapide(0.45f, 1000L, 1200L))
        assertTrue("pas encore assez loin", !departRapide(0.30f, 1000L, 1050L))
        assertTrue("au repos", !departRapide(0.50f, 0L, 1050L))
    }

    @Test
    fun leCoupAnticipeApprendEtSeRegleTout() {
        // l'élan donne la direction : le stick passe à gauche en venant du haut-droite → plutôt à gauche
        val (dx, dy) = directionElan(-0.3f, 0.3f, 0.0f, 0.3f)
        assertTrue(dx < -0.5f && dy > 0f)
        assertEquals(0.45f, seuilApprisAnticipation(0.40f, 5, 12), 1e-5f)
        assertEquals(0.38f, seuilApprisAnticipation(0.40f, 1, 12), 1e-5f)
        assertEquals(0.40f, seuilApprisAnticipation(0.40f, 3, 12), 1e-5f)
        assertEquals("pas assez de coups", 0.40f, seuilApprisAnticipation(0.40f, 5, 6), 1e-5f)
        assertEquals(ANTICIP_SEUIL_MAX, seuilApprisAnticipation(0.64f, 9, 12), 1e-5f)
        assertEquals(120L, delaiAppris(listOf(70L, 80L, 90L)))
        assertEquals(80L, delaiAppris(listOf(10L, 20L, 30L)))
        assertEquals(ANTICIP_MS_MAX, delaiAppris(listOf(300L, 400L)))
    }

    @Test
    fun lesHabitudesEtLesEnchainementsNeComptentQueQuandCestNet() {
        val m = lireComptes("nba2k26:tir_ultraprecis__fin|10;nba2k26:nba_crossover|2")
        assertEquals(2, m.size)
        assertEquals("nba2k26:tir_ultraprecis__fin", habitudeNette(m))
        assertEquals("pas assez de coups", null, habitudeNette(mapOf("a" to 8, "b" to 1)))
        assertEquals("pas assez net", null, habitudeNette(mapOf("a" to 8, "b" to 6)))
        assertEquals("a", habitudeNette(mapOf("a" to 7, "b" to 2), CHAINE_MIN, 0.7))
        assertEquals(m, lireComptes(ecrireComptes(m)))
        assertEquals("tir_ultraprecis", nomCourt("nba2k26:tir_ultraprecis__fin"))
    }

    @Test
    fun rotationsGachettesEtDoublesCoupsSontAnticipes() {
        assertEquals(-1, rotationEnCours(30f))
        assertEquals("horaire", 0, rotationEnCours(-60f))
        assertEquals("antihoraire", 1, rotationEnCours(80f))
        assertEquals(2, rotationEnCours(-150f))
        assertTrue("rapide : 35 % en 20 ms", ecraseeProbable(0.35f, 20L, 100L))
        assertTrue("lente : 35 % en 60 ms", !ecraseeProbable(0.35f, 60L, 100L))
        assertTrue("pas encore assez loin", !ecraseeProbable(0.20f, 5L, 100L))
        assertTrue(doubleFrequent(3, 10))
        assertTrue(!doubleFrequent(2, 10))
        assertTrue("pas assez de coups", !doubleFrequent(3, 6))
    }

    @Test
    fun uneDirectionSouventAnnuleeNEstPlusAnticipee() {
        var h = ""
        for (c in listOf(true, false, false, false)) h = ajouterHistorique(h, c)
        assertEquals("1000", h)
        assertTrue(directionTropAnnulee(h))
        assertTrue("pas assez de coups", !directionTropAnnulee("000"))
        assertTrue(!directionTropAnnulee("1010"))
        h = ajouterHistorique(ajouterHistorique(h, true), true)
        assertEquals("0011", h)
        assertTrue("de nouveau anticipée", !directionTropAnnulee(h))
    }

    @Test
    fun lesDirectionsSApprennentAvecEtSansL2() {
        assertEquals("L2", contexteDirection(true))
        assertEquals("libre", contexteDirection(false))
        assertEquals("R2", contexteDirection(false, true))
        assertEquals("L2 passe avant R2", "L2", contexteDirection(true, true))
        assertTrue(cleDirection("nba2k26.nbashooteur", "L2", 1) != cleDirection("nba2k26.nbashooteur", "libre", 1))
    }

    @Test
    fun petitsAppuisEtMesuresDeLaLiaison() {
        assertTrue(!appuiAssezLong(100L))
        assertTrue(appuiAssezLong(150L))
        assertEquals("aucun envoi mesuré", texteMesuresLiaison(0, 0, 0, 0))
        val t = texteMesuresLiaison(10, 250, 0, 0)
        assertTrue(t, t.contains("Lien rapide : 10 envois, 25 ms") && t.contains("Lien équilibré : aucun envoi"))
    }

    @Test
    fun lesJeuxDeSportAttendent6sAvantLaRemiseALaBase() {
        assertEquals(6000L, delaiInactivitePour("nba2k26", false, 3000L))
        assertEquals(6000L, delaiInactivitePour("fc24", false, 3000L))
        assertEquals(3000L, delaiInactivitePour("dav", false, 3000L))
        assertEquals("réglé à la main", 3000L, delaiInactivitePour("nba2k26", true, 3000L))
    }

    @Test
    fun unBlocDejaEnvoyeTelQuelNEstPasRenvoye() {
        assertTrue(dejaEnvoye(byteArrayOf(1, 2, 3), byteArrayOf(1, 2, 3)))
        assertTrue(!dejaEnvoye(byteArrayOf(1, 2, 3), byteArrayOf(1, 2, 4)))
        assertTrue("jamais envoyé", !dejaEnvoye(null, byteArrayOf(1)))
    }

    @Test
    fun armementEtPrioriteDesGestes() {
        assertEquals("t", techniqueUnique(List(8) { "t" }, "autre"))
        assertEquals(null, techniqueUnique(List(7) { "t" } + "u", null))
        assertEquals(null, techniqueUnique(List(7) { "t" } + null, null))
        assertEquals("sans directions : le coup simple", "c", techniqueUnique(List(8) { null }, "c"))
        assertTrue(estPrioritaire("coup rapide anticipé vers le bas sur le stick droit"))
        assertTrue(estPrioritaire("armement : coup rapide prêt"))
        assertTrue(!estPrioritaire("stick gauche poussé"))
        val f = FileDemandesAuto()
        f.ajouter(DemandeAuto(true, 0, "a", "stick droit poussé"))
        f.ajouter(DemandeAuto(true, 1, "b", "coup rapide anticipé vers la droite"))
        assertEquals("b", f.prendre()?.id)
    }
}
