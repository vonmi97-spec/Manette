package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests des données et des règles des jeux (Jeux.kt). Ils tournent en ligne avant la compilation de l'APK et attrapent une faute de frappe,
 * un oubli ou une règle qui va dans le mauvais sens. Ils ne remplacent pas l'essai en jeu : ils vérifient que les tables sont cohérentes entre elles.
 */
class JeuxTest {
    private val echelle = listOf("precis", "equilibre", "reactif")
    private val actionIds = ACTIONS_GACHETTE.map { it.id }
    private val jeuIds = JEUX_REGLAGE.map { it.id }

    @Test
    fun lesIdentifiantsSontUniques() {
        assertTrue(jeuIds.isNotEmpty())
        assertEquals(jeuIds.size, jeuIds.toSet().size)
        assertEquals(actionIds.size, actionIds.toSet().size)
    }

    @Test
    fun chaqueJeuADesDonneesCompletes() {
        for (j in JEUX_REGLAGE) {
            assertEquals("${j.id} : courbes", 4, j.courbes.size)
            assertEquals("${j.id} : zones", 4, j.zones.size)
            assertEquals("${j.id} : sensibilité", 2, j.sens.size)
            assertEquals("${j.id} : course", 2, j.course.size)
            assertNotNull("${j.id} : objectifs des sticks", OBJECTIFS_JEU[j.id])
            assertNotNull("${j.id} : objectifs des gâchettes", OBJECTIFS_GACHETTES[j.id])
            assertNotNull("${j.id} : vitesse conseillée", VITESSE_JEU[j.id])
            for (side in 0..1) {
                val regles = REGLES_DEFAUT["${j.id}|$side"]
                assertNotNull("${j.id}|$side : règles par défaut", regles)
                if (regles != null) {
                    assertEquals("${j.id}|$side : trois règles", 3, regles.size)
                    assertTrue("${j.id}|$side : règle inconnue", regles.all { it in echelle })
                }
            }
        }
    }

    @Test
    fun lesObjectifsSontValides() {
        for ((id, o) in OBJECTIFS_JEU) {
            assertTrue("$id : jeu inconnu", id in jeuIds)
            assertTrue("$id : objectif des sticks", o.first in echelle && o.second in echelle)
        }
        for ((id, o) in OBJECTIFS_GACHETTES) {
            assertTrue("$id : jeu inconnu", id in jeuIds)
            assertTrue("$id : objectif des gâchettes", o.first in echelle && o.second in echelle)
        }
        for (a in ACTIONS_GACHETTE) {
            assertTrue("${a.id} : objectif inconnu (${a.objectif})", a.objectif in echelle || a.objectif == "fond")
        }
    }

    @Test
    fun lesReglagesDeGachettesSontCoherents() {
        assertTrue(REGLAGES_GACHETTES.isNotEmpty())
        val vus = HashSet<String>()
        for (r in REGLAGES_GACHETTES) {
            val nom = "${r.jeu}|${r.side}|${r.id}"
            assertTrue("$nom : jeu inconnu", r.jeu in jeuIds)
            assertTrue("$nom : côté", r.side == 0 || r.side == 1)
            assertTrue("$nom : action de base inconnue (${r.base})", r.base in actionIds)
            val v = r.variante
            if (v != null) {
                assertTrue("$nom : variante inconnue ($v)", v in actionIds)
                assertTrue("$nom : variante identique à la base", v != r.base)
            }
            assertTrue("$nom : identifiant réservé au préréglage", r.id != "base")
            assertTrue("$nom : doublon", vus.add(nom))
        }
    }

    @Test
    fun lesNomsDActionsViennentDeJeuxEtActionsConnus() {
        for (cle in NOMS_ACTIONS_JEU.keys) {
            val p = cle.split("|")
            assertEquals("$cle : forme jeu|côté|action", 3, p.size)
            assertTrue("$cle : jeu inconnu", p[0] in jeuIds)
            assertTrue("$cle : côté", p[1] == "0" || p[1] == "1")
            assertTrue("$cle : action inconnue", p[2] in actionIds)
        }
    }

    @Test
    fun actionPourJeuDonneToujoursUneActionConnue() {
        for (j in jeuIds) {
            for (side in 0..1) {
                for (o in echelle) {
                    assertTrue("$j|$side|$o", actionPourJeu(j, side, o) in actionIds)
                }
            }
        }
    }

    @Test
    fun relacherUneGachetteRendALAutreSonAction() {
        for (j in JEUX_REGLAGE) {
            val o = reglagesOrigine(j)
            for (k in listOf("act0", "act1", "tient0", "tient1", "relache0", "relache1")) {
                val v = o[k]
                assertTrue("${j.id} $k : action absente ou inconnue ($v)", v != null && v in actionIds)
            }
            assertEquals("${j.id} : R2 relâchée, L2 revient à sa base", o["act0"], o["relache1"])
            assertEquals("${j.id} : L2 relâchée, R2 revient à sa base", o["act1"], o["relache0"])
        }
    }

    @Test
    fun laCleDuPrereglageEstCelleDeLaBase() {
        for (j in JEUX_REGLAGE) {
            for (side in 0..1) {
                val base = reglagesOrigine(j)["act$side"]
                assertEquals("${j.id}|$side", "${j.id}:base", cleGachettePourAction(j, side, base))
            }
        }
    }

    @Test
    fun uneActionDonneToujoursUneCleValide() {
        for (j in JEUX_REGLAGE) {
            for (side in 0..1) {
                for (a in actionIds) {
                    val cle = cleGachettePourAction(j, side, a)
                    assertNotNull("${j.id}|$side|$a", cle)
                    if (cle != null && cle.contains(":")) {
                        val rid = cle.substringAfter(":")
                        val existe = rid == "base" || REGLAGES_GACHETTES.any { it.jeu == j.id && it.side == side && it.id == rid }
                        assertTrue("$cle : réglage inexistant", cle.substringBefore(":") == j.id && existe)
                    } else {
                        assertEquals(a, cle)
                    }
                }
                assertNull(cleGachettePourAction(j, side, null))
            }
        }
    }

    /** Objectif (précis, équilibré, vif ou à fond) de ce que désigne une clé de règle : une action seule, ou « jeu:base » / « jeu:réglage ». */
    private fun objectifDeCle(cle: String, side: Int): String {
        if (!cle.contains(":")) return ACTIONS_GACHETTE.first { it.id == cle }.objectif
        val jeu = JEUX_REGLAGE.first { it.id == cle.substringBefore(":") }
        val rid = cle.substringAfter(":")
        val base = if (rid == "base") reglagesOrigine(jeu)["act$side"] else REGLAGES_GACHETTES.first { it.jeu == jeu.id && it.side == side && it.id == rid }.base
        return ACTIONS_GACHETTE.first { it.id == base }.objectif
    }

    @Test
    fun lesReglesStickVersGachetteVontDansLeBonSens() {
        for (j in JEUX_REGLAGE) {
            for (side in 0..1) {
                val pas = GACHETTE_STICK_JEU["${j.id}|$side"] ?: 0
                val reglages: List<ReglageGachette?> = listOf<ReglageGachette?>(null) + REGLAGES_GACHETTES.filter { it.jeu == j.id && it.side == side }
                for (r in reglages) {
                    val nom = "${j.id}|$side|${r?.id ?: "base"}"
                    val res = stickGachetteJeu(j, side, r)
                    val base = r?.base ?: reglagesOrigine(j)["act$side"]
                    val obj = ACTIONS_GACHETTE.firstOrNull { it.id == base }?.objectif
                    val finEchelle = (pas > 0 && obj == "reactif") || (pas < 0 && obj == "precis")
                    if (pas == 0 || obj == null || obj == "fond" || finEchelle) {
                        assertNull("$nom : aucune règle attendue", res)
                    } else if (res != null) {
                        assertTrue("$nom : poussé et relâché identiques", res.first != res.second)
                        val avant = echelle.indexOf(objectifDeCle(res.second, side))
                        val apres = echelle.indexOf(objectifDeCle(res.first, side))
                        assertTrue("$nom : mauvais sens ($avant vers $apres, pas $pas)", (apres - avant) * pas > 0)
                    }
                }
            }
        }
    }

    @Test
    fun chaqueJeuAUneRegleStickVersR2SurAuMoinsUnReglage() {
        for (j in JEUX_REGLAGE) {
            val reglages: List<ReglageGachette?> = listOf<ReglageGachette?>(null) + REGLAGES_GACHETTES.filter { it.jeu == j.id && it.side == 1 }
            assertTrue("${j.id} : aucune règle stick vers R2", reglages.any { stickGachetteJeu(j, 1, it) != null })
        }
    }

    @Test
    fun chaqueJeuAUneRegleStickVersR2SurSonPrereglageDeBase() {
        for (j in JEUX_REGLAGE) {
            assertNotNull("${j.id} : le préréglage de base n'a pas de règle stick vers R2", stickGachetteJeu(j, 1, null))
        }
    }

    @Test
    fun lesObjectifsDesSticksSuiventLesTables() {
        for (j in JEUX_REGLAGE) {
            assertEquals(OBJECTIFS_JEU[j.id]?.first, baseStickDuJeu(j.id, 0))
            assertEquals(OBJECTIFS_JEU[j.id]?.second, baseStickDuJeu(j.id, 1))
        }
        assertNull(baseStickDuJeu("jeu-inconnu", 0))
        assertEquals(listOf("equilibre", "equilibre", "equilibre"), reglesDefaut("jeu-inconnu", 0))
    }

    @Test
    fun laCourseEtLeTexteDesObjectifs() {
        assertEquals(2, courseObjectif("fond"))
        assertEquals(10, courseObjectif("reactif"))
        assertEquals(100, courseObjectif("precis"))
        assertEquals(25, courseObjectif("equilibre"))
        for (o in echelle + "fond") assertTrue(o, objectifTexte(o).isNotEmpty())
    }
}
