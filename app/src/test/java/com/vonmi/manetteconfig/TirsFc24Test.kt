package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pack Tirs de FC 24 (visée précise, changements selon l'inclinaison des sticks) et préréglages de visée par technique de tir (fonctions pures). */
class TirsFc24Test {
    private val pack get() = PACKS_CREES.first { it.jeu == "fc24" && it.id == TirsFc24.PACK }

    @Test
    fun lePackTirsEstPrisDOfficeAvecFc24SurChaqueProfil() {
        assertEquals("tirs", TirsFc24.PACK)
        for (profil in 1..3) assertEquals(TirsFc24.PACK, packParDefaut(profil, "fc24"))
        assertEquals(1, PACKS_CREES.count { it.jeu == "fc24" && it.id == TirsFc24.PACK })
        assertTrue(PACKS_JEU.any { it.jeu == "fc24" && it.id == TirsFc24.PACK })
        assertNotNull(RESUMES_PACKS[TirsFc24.PACK])
        assertEquals("tirs : choisi quand rien n'est enregistré", TirsFc24.PACK, packRetenu(null, packParDefaut(1, "fc24"), PACKS_JEU.filter { it.jeu == "fc24" }.map { it.id }))
    }

    @Test
    fun lesDeuxSticksVisentPrecisEtDeviennentVifsQuandLAutreEstPousse() {
        assertEquals("precis", pack.sg.base.objectif)
        assertEquals("precis", pack.sd.base.objectif)
        assertEquals("reactif", pack.sg.autre?.objectif)
        assertEquals("reactif", pack.sd.autre?.objectif)
        assertEquals("precis", pack.sg.l2?.objectif)
        assertEquals("equilibre", pack.sg.r2?.objectif)
    }

    @Test
    fun lesGachettesSuiventLInclinaisonDesSticks() {
        assertEquals("sprint", pack.r2.base.action)
        assertEquals("sprint progressif quand le stick gauche est incliné", "accel", pack.r2.stickG?.action)
        assertEquals("dribble fin quand le stick droit est incliné", "accelfin", pack.r2.stickD?.action)
        assertEquals("L2 précise en jockey quand le stick gauche est incliné", "visee", pack.l2.stickG?.action)
        assertNotNull(pack.l2.autre)
        assertNotNull(pack.r2.autre)
    }

    @Test
    fun lesFormesDuPackTirsSontRondesEnPrecisPuisSOuvrent() {
        assertEquals(listOf(0, 1, 2), FORMES_CREES.getValue("fc24|0|tirs").toList())
        assertEquals(listOf(0, 1, 2), FORMES_CREES.getValue("fc24|1|tirs").toList())
    }

    @Test
    fun aucunMenuDuPackTirsNeResteVide() {
        val sticks = reglagesSticksCrees().filter { it.jeu == "fc24" && it.id == "c_${TirsFc24.PACK}" }
        assertEquals("un réglage de base par stick", 2, sticks.size)
        for (r in sticks) assertTrue("${r.side} : un menu de stick est vide", r.regles.orEmpty().size == 3 && r.regles.orEmpty().all { it.isNotEmpty() })
        val gachettes = reglagesGachettesCrees().filter { it.jeu == "fc24" && it.id == "c_${TirsFc24.PACK}" }
        assertEquals("un réglage de base par gâchette", 2, gachettes.size)
        for (r in gachettes) {
            assertNotNull("${r.side} : L2/R2 tenue", r.cleAutre)
            assertNotNull("${r.side} : stick gauche incliné", r.cleStickG)
            assertNotNull("${r.side} : stick droit incliné", r.cleStickD)
        }
    }

    @Test
    fun seulLePackTirsRemplitTousSesMenusEnFc24() {
        // seuls les packs qui le demandent (menusRemplis) remplissent les menus avec le réglage lui-même
        assertTrue(menusRemplis(pack))
        for (p in PACKS_CREES.filter { it.jeu == "fc24" && it.id != TirsFc24.PACK }) assertTrue("${p.id} : menus laissés vides quand rien n'est prévu", !menusRemplis(p))
    }

    @Test
    fun chaqueTechniqueDeTirADonSonPreReglageNomme() {
        val liste = reglagesTirsFc24()
        assertEquals(8, TirsFc24.TECHNIQUES.size)
        assertEquals(TirsFc24.TECHNIQUES.size, liste.size)
        assertEquals("identifiants en double", liste.size, liste.map { it.id }.toSet().size)
        assertEquals("noms en double", liste.size, liste.map { it.nom }.toSet().size)
        for (r in liste) {
            val t = TirsFc24.TECHNIQUES.first { it.id == r.id }
            assertEquals("${r.id} : jeu", "fc24", r.jeu)
            assertEquals("${r.id} : stick gauche", 0, r.side)
            assertEquals("${r.id} : objectif", "precis", r.base)
            assertEquals("${r.id} : place", t.ajuste, r.ajuste)
            assertEquals("${r.id} : courbe", listOf(t.courbe), r.formes)
            assertEquals("${r.id} : forme ronde", TirsFc24.FORME, r.forme)
            assertTrue("${r.id} : réglage créé de zéro", r.explicite)
            assertTrue("${r.id} : nom avec un séparateur interdit", !r.nom.contains(";") && !r.nom.contains("|"))
            assertTrue("${r.id} : le nom dit la technique", r.nom.startsWith(t.nom))
            assertEquals("${r.id} : trois menus remplis, qui visent le préréglage lui-même", List(3) { "fc24:${r.id}" }, r.regles)
        }
        val ids = reglagesSticksCrees().filter { it.jeu == "fc24" }.map { it.id }.toSet()
        assertTrue("aucun identifiant ne reprend celui d'un réglage de pack", liste.none { it.id in ids })
    }

    @Test
    fun laCourbeDeChaqueTechniqueEstValideEtMonteJusqua100() {
        for (t in TirsFc24.TECHNIQUES) {
            val pts = pointsPlaces(listOf(t.courbe), placeObjectif("precis") + t.ajuste)
            assertEquals("${t.id} : 11 points", 11, pts.size)
            assertEquals("${t.id} : départ", 0 to 0, pts.first())
            assertEquals("${t.id} : arrivée", 100 to 100, pts.last())
            for (i in 1 until pts.size) {
                assertTrue("${t.id} : sortie qui baisse au point $i", pts[i].second >= pts[i - 1].second)
                assertTrue("${t.id} : entrée qui ne monte pas au point $i", pts[i].first > pts[i - 1].first)
            }
        }
    }

    @Test
    fun lesTechniquesSeDistinguentEtLeTirPuissantSansAideEstLePlusPrecis() {
        val liste = TirsFc24.TECHNIQUES
        assertEquals("deux techniques ne partagent pas les mêmes réglages", liste.size, liste.map { it.courbe to it.ajuste }.toSet().size)
        val puissant = liste.first { it.id == "tir_puissant" }
        for (t in liste) assertTrue("${t.id} : plus précis que le tir puissant (${t.ajuste} contre ${puissant.ajuste})", t.ajuste >= puissant.ajuste)
        for (t in liste) assertTrue("${t.id} : place entre −20 % et la place de l'objectif précis", placeObjectif("precis") + t.ajuste in -20..-10)
    }
}
