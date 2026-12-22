package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pack Tirs de FC 24 (visée précise, changements selon l'inclinaison des sticks) et préréglages de visée par technique de tir (fonctions pures). */
class TirsFc24Test {
    private fun pack(id: String) = PACKS_CREES.first { it.jeu == "fc24" && it.id == id }

    @Test
    fun unSeulPackPourTousLesPostes() {
        assertEquals(List(3) { PACK_FC24 }, (0..2).map { packParDefaut(it, "fc24") })
        assertEquals(listOf(PACK_FC24), PACKS_CREES.filter { it.jeu == "fc24" }.map { it.id })
        assertNotNull(RESUMES_PACKS["fc24|$PACK_FC24"])
        assertEquals("ancien choix oublié", PACK_FC24, packRetenu("milieu", packParDefaut(1, "fc24"), PACKS_JEU.filter { it.jeu == "fc24" }.map { it.id }))
        assertEquals(null, packBascule("fc24", PACK_FC24)); assertEquals(null, packBascule("f1", "sec"))
        assertTrue(doubleAppui(1000L, 1300L)); assertTrue(!doubleAppui(1000L, 1500L)); assertTrue("premier appui", !doubleAppui(0L, 1300L))
        val p = pack(PACK_FC24)
        assertEquals("tir : stick gauche précis", "precis", p.sg.base.objectif); assertEquals("jockey précis", "precis", p.sg.l2?.objectif)
        assertEquals("départ vif au sprint", "reactif", p.sg.r2?.objectif); assertEquals("gestes instantanés", "reactif", p.sd.base.objectif)
        assertEquals("changement de joueur précis", "precis", p.sd.l2?.objectif)
        val formes = listOf(p.sg, p.sd).flatMap { listOfNotNull(it.base, it.l2, it.r2, it.autre) }.flatMap { it.formes } +
            listOf(p.l2, p.r2).flatMap { listOfNotNull(it.base, it.autre, it.stickG, it.stickD) }.flatMap { it.formes }
        for (c in formes) assertTrue("$c", c in COURBES_HYBRIDES)
    }

    @Test
    fun aucuneTechniqueDesAnciensPacksNEstPerdue() {
        val ids = (GestesFc24.GESTES.map { it.first } + ActionsFc24.ACTIONS.map { it.id }).toSet()
        val utilisees = (gestesFc24Pack(PACK_FC24) + REGLES_POSTES_FC24).map { it.second }.toSet()
        for (t in utilisees) assertTrue(t, t in ids)
        assertTrue("gestes : ${GESTES_PAR_DECLENCHEUR.map { it.second }.toSet() - utilisees}", utilisees.containsAll(GESTES_PAR_DECLENCHEUR.map { it.second }))
        assertTrue(utilisees.containsAll(ActionsFc24.ACTIONS.map { it.id }))
        assertTrue(CHANGEMENTS_FC24.keys.all { it in GESTES_PAR_DECLENCHEUR_CLES })
        assertEquals("fc24:act_coursedir", cacheParDefaut(setOf("fc24:act_changement", "fc24:act_coursedir")))
        assertEquals("evoActive_fc24.fc24postes", nouvelleCleApprise("evoActive_fc24.milieu")); assertEquals(null, nouvelleCleApprise("habit_fc24.milieu_G"))
    }

    @Test
    fun tousLesPacksRemplissentTousLeursMenus() {
        // depuis la 3.405 : aucun menu vide, un état absent est emprunté à un autre pack du jeu
        for (p in PACKS_CREES) assertTrue("${p.jeu}/${p.id} : menus remplis", menusRemplis(p))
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
