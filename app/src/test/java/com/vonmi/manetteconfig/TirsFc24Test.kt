package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pack Tirs de FC 24 (visée précise, changements selon l'inclinaison des sticks) et préréglages de visée par technique de tir (fonctions pures). */
class TirsFc24Test {
    private fun pack(id: String) = PACKS_CREES.first { it.jeu == "fc24" && it.id == id }

    @Test
    fun lesTroisPacksDeFc24SontLesPostes() {
        // 3.478 : Attaquant, Milieu, Défenseur à la place de Dribble, Gestes techniques et Tirs
        assertEquals(listOf("attaquant", "milieu", "defenseur"), (0..2).map { packParDefaut(it, "fc24") })
        assertEquals(listOf("attaquant", "milieu", "defenseur", "attaquanttir"), PACKS_CREES.filter { it.jeu == "fc24" }.map { it.id })
        for (id in listOf("dribble", "gestes", "tirs")) assertTrue(id, PACKS_JEU.none { it.jeu == "fc24" && it.id == id })
        for (id in listOf("attaquant", "milieu", "defenseur", "attaquanttir")) assertNotNull(id, RESUMES_PACKS["fc24|$id"])
        assertEquals("défenseur choisi quand rien n'est enregistré", "defenseur", packRetenu(null, packParDefaut(2, "fc24"), PACKS_JEU.filter { it.jeu == "fc24" }.map { it.id }))
        assertEquals("ancien choix oublié", "attaquant", packRetenu("dribble", packParDefaut(0, "fc24"), PACKS_JEU.filter { it.jeu == "fc24" }.map { it.id }))
    }

    @Test
    fun deuxAppuisSurL2PassentDeLAttaquantAAttaquantPlusTir() {
        assertEquals("attaquanttir", packBascule("fc24", "attaquant"))
        assertEquals("attaquant", packBascule("fc24", "attaquanttir"))
        assertEquals(null, packBascule("fc24", "milieu"))
        assertEquals(null, packBascule("f1", "sec"))
        assertTrue(doubleAppui(1000L, 1300L))
        assertTrue(!doubleAppui(1000L, 1500L))
        assertTrue("premier appui", !doubleAppui(0L, 1300L))
        for ((j, p) in SOUS_PACKS) for (id in listOf(p.first, p.second)) assertTrue("$j|$id", PACKS_CREES.any { it.jeu == j && it.id == id })
    }

    @Test
    fun chaquePosteASonCaractere() {
        assertEquals("attaquant : gestes instantanés", "reactif", pack("attaquant").sd.base.objectif)
        assertEquals("attaquant : départ vif au sprint", "reactif", pack("attaquant").sg.r2?.objectif)
        assertEquals("milieu : conduite fine", "precis", pack("milieu").sg.base.objectif)
        assertEquals("milieu : sprint contrôlé", "sprint", pack("milieu").r2.base.action)
        assertEquals("défenseur : jockey précis", "precis", pack("defenseur").sg.l2?.objectif)
        assertEquals("défenseur : changement de joueur précis", "precis", pack("defenseur").sd.base.objectif)
        assertEquals("défenseur : jockey dosable", "visee", pack("defenseur").l2.stickG?.action)
        // Attaquant + Tir : stick gauche qui vise (précis, rond), le reste de l'Attaquant
        val tir = pack("attaquanttir"); val att = pack("attaquant")
        assertEquals("precis", tir.sg.base.objectif)
        assertEquals(0, FORMES_CREES.getValue("fc24|0|attaquanttir")[0])
        assertEquals(att.sg.r2?.formes, tir.sg.r2?.formes)
        assertEquals(att.sd.base.formes, tir.sd.base.formes)
        assertEquals(att.l2.base.formes, tir.l2.base.formes)
        // uniquement des courbes hybrides
        for (id in listOf("attaquant", "milieu", "defenseur", "attaquanttir")) {
            val p = pack(id)
            val formes = listOf(p.sg, p.sd).flatMap { listOfNotNull(it.base, it.l2, it.r2, it.autre) }.flatMap { it.formes } +
                listOf(p.l2, p.r2).flatMap { listOfNotNull(it.base, it.autre, it.stickG, it.stickD) }.flatMap { it.formes }
            for (c in formes) assertTrue("$id : $c", c in COURBES_HYBRIDES)
        }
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
