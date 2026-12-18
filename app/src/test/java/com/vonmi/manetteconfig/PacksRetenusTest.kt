package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Seuls les packs créés pour la manette s'appliquent à un jeu : plus de préréglage du jeu seul, un ancien choix retombe sur le pack du profil. */
class PacksRetenusTest {
    private val ids = listOf("competitif", "precision", "tournoi")

    @Test
    fun leChoixEnregistreEstGarde() {
        assertEquals("precision", packRetenu("precision", "competitif", ids))
    }

    @Test
    fun sansChoixLePackDuProfil() {
        assertEquals("competitif", packRetenu(null, "competitif", ids))
    }

    @Test
    fun unAncienChoixJeuRetombeSurLePackDuProfil() {
        assertEquals("precision", packRetenu("jeu", "precision", ids))
        assertEquals("competitif", packRetenu("jeu", "competitif", ids))
    }

    @Test
    fun unPackDisparuRetombeSurLePackDuProfilPuisSurTournoi() {
        assertEquals("competitif", packRetenu("dynamique", "competitif", ids))
        assertEquals("tournoi", packRetenu("dynamique", "confort", ids))
    }

    @Test
    fun sansPackDisponibleRienNEstRetenu() {
        assertNull(packRetenu("jeu", "tournoi", emptyList()))
    }

    @Test
    fun chaqueJeuATroisPacksEtUnPackEstToujoursRetenu() {
        for (g in JEUX_REGLAGE) {
            val packs = PACKS_JEU.filter { it.jeu == g.id }.map { it.id }
            // trois packs par jeu, plus « Sans ABS ni antipatinage » pour F1 et « Défense » pour 2K26
            assertEquals(g.id, (ids + listOfNotNull(mapOf("f1" to AntiBlocage.PACK, "nba2k26" to "defense")[g.id])).sorted(), packs.sorted())
            for (choix in listOf(null, "jeu", "dynamique", "confort", "competitif", "precision", "tournoi", AntiBlocage.PACK, "defense")) {
                for (defaut in ids) {
                    val retenu = packRetenu(choix, defaut, packs) ?: error("${g.id} / $choix / $defaut : aucun pack retenu")
                    assertTrue("${g.id} / $choix / $defaut", retenu in packs)
                }
            }
        }
    }

    @Test
    fun ilNeResteAucunResumeDuPreReglageDuJeu() {
        assertFalse(RESUMES_PACKS.containsKey("jeu"))
        for (id in ids + AntiBlocage.PACK + "defense") assertTrue(id, RESUMES_PACKS.containsKey(id))
    }
}
