package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Seuls les packs créés pour la manette s'appliquent à un jeu : un ancien choix (Compétitif, Précision, Tournoi, préréglage du jeu…) retombe sur le pack du profil. */
class PacksRetenusTest {
    private val ids = listOf("attaque", "sec", "pluie")

    @Test
    fun leChoixEnregistreEstGarde() {
        assertEquals("pluie", packRetenu("pluie", "attaque", ids))
    }

    @Test
    fun sansChoixLePackDuProfil() {
        assertEquals("sec", packRetenu(null, "sec", ids))
    }

    @Test
    fun unAncienPackRetombeSurLePackDuProfilPuisSurLePremier() {
        assertEquals("sec", packRetenu("competitif", "sec", ids))
        assertEquals("attaque", packRetenu("tournoi", "confort", ids))
    }

    @Test
    fun sansPackDisponibleRienNEstRetenu() {
        assertNull(packRetenu("jeu", "sec", emptyList()))
    }

    @Test
    fun chaqueProfilAUnPackDifferentPourChaqueJeu() {
        for (g in JEUX_REGLAGE) {
            val packs = PACKS_JEU.filter { it.jeu == g.id }.map { it.id }
            val parProfil = (0..2).map { packParDefaut(it, g.id) }
            assertEquals(g.id, if (g.id in JEUX_PACK_UNIQUE) 1 else 3, parProfil.toSet().size)   // 3.573 : 2K26, un seul pack
            for (pr in 0..2) {
                assertTrue("${g.id} / profil $pr", parProfil[pr] in packs)
                for (choix in listOf(null, "jeu", "competitif", "precision", "tournoi") + packs) {
                    val retenu = packRetenu(choix, parProfil[pr], packs) ?: error("${g.id} / $choix : aucun pack retenu")
                    assertTrue("${g.id} / $choix", retenu in packs)
                    if (choix in listOf(null, "jeu", "competitif", "precision", "tournoi")) assertEquals(parProfil[pr], retenu)
                }
            }
        }
    }

    @Test
    fun chaquePackASonResume() {
        assertFalse(RESUMES_PACKS.containsKey("jeu"))
        for (id in listOf("competitif", "precision", "tournoi")) assertFalse(id, RESUMES_PACKS.containsKey(id))
        for (p in PACKS_JEU) assertTrue("${p.jeu}|${p.id}", RESUMES_PACKS.containsKey("${p.jeu}|${p.id}") || RESUMES_PACKS.containsKey(p.id))
    }
}
