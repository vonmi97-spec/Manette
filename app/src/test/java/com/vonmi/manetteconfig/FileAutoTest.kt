package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileAutoTest {
    private fun vide(f: FileDemandesAuto): List<DemandeAuto> {
        val res = ArrayList<DemandeAuto>()
        while (true) { res.add(f.prendre() ?: break) }
        return res
    }

    @Test fun lesChangementsPartentDansLOrdreOuIlsSontDemandes() {
        val f = FileDemandesAuto()
        f.ajouter(DemandeAuto(true, 0, "a", "r1"))
        f.ajouter(DemandeAuto(false, 1, "b", "r2"))
        f.ajouter(DemandeAuto(true, 1, "c", "r3"))
        assertEquals(listOf("a", "b", "c"), vide(f).map { it.id })
    }

    @Test fun uneMemeCibleNEstPasEcraseeTantQueLaFileEstCourte() {
        val f = FileDemandesAuto()
        f.ajouter(DemandeAuto(true, 0, "x", "r"))
        f.ajouter(DemandeAuto(true, 0, "y", "r"))
        f.ajouter(DemandeAuto(true, 0, "x", "r"))
        assertEquals(listOf("x", "y", "x"), vide(f).map { it.id })
    }

    @Test fun uneDemandeIdentiqueALaDerniereEnAttenteEstIgnoree() {
        val f = FileDemandesAuto()
        f.ajouter(DemandeAuto(false, 0, "x", "r"))
        f.ajouter(DemandeAuto(false, 0, "x", "r"))
        assertEquals(1, f.taille)
        // même identifiant sur une autre cible : gardé
        f.ajouter(DemandeAuto(false, 1, "x", "r"))
        assertEquals(2, f.taille)
    }

    @Test fun uneFileVideNeDonneRien() {
        val f = FileDemandesAuto()
        assertTrue(f.estVide())
        assertEquals(null, f.prendre())
    }

    @Test fun laFileNeDepassePasSaTailleEtGardeLaDerniereDemandeDeChaqueCible() {
        val f = FileDemandesAuto(8)
        val derniere = HashMap<Pair<Boolean, Int>, String>()
        for (n in 0 until 200) {
            val stick = n % 3 != 0
            val side = (n / 2) % 2
            val id = "id" + (n % 5)
            f.ajouter(DemandeAuto(stick, side, id, "r"))
            derniere[stick to side] = id
            assertTrue(f.taille <= 8)
        }
        val reste = vide(f)
        for ((cible, id) in derniere) {
            val laDerniere = reste.lastOrNull { it.stick == cible.first && it.side == cible.second }
            assertEquals(id, laDerniere?.id)
        }
    }

    @Test fun lOrdreRelatifDesDemandesGardeesEstConserve() {
        val f = FileDemandesAuto(4)
        for (n in 0 until 10) f.ajouter(DemandeAuto(true, 0, if (n % 2 == 0) "x" else "y", "r$n"))
        val raisons = vide(f).map { it.raison.substring(1).toInt() }
        assertEquals(raisons.sorted(), raisons)
        assertEquals("r9", "r" + raisons.last())
    }
}
