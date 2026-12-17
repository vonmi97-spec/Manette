package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'éclairage : les trames sont celles de l'appli officielle, relevées dans son journal Bluetooth du 18/12/2026, et rien d'autre ne part. */
class EclairageTest {
    private class Releve(val profil: Int, val eclairage: Eclairage, val hex: String)

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    /** Les 20 écritures relevées, dans l'ordre : le profil, l'éclairage choisi dans l'appli officielle et la trame envoyée à la manette. */
    private val releves = listOf(
        Releve(0, Eclairage(Eclairages.HORIZON, vitesse = 1, direction = 1), "841102100101050701010b0d0102030405060708090ada9d00"),
        Releve(0, Eclairage(Eclairages.HORIZON, vitesse = 0, direction = 1), "841102100101020703010b0d0102030405060708090abbe600"),
        Releve(0, Eclairage(Eclairages.HORIZON, vitesse = 2, direction = 1), "841102100101050702010b0d0102030405060708090a791000"),
        Releve(0, Eclairage(Eclairages.HORIZON, vitesse = 2, direction = 0), "841102100101030702020b0d0102030405060708090a1a5500"),
        Releve(0, Eclairage(Eclairages.SPECTRE, vitesse = 1), "8411021001010402010b0d0102030405060708090aef3600"),
        Releve(0, Eclairage(Eclairages.IMPULSION, vitesse = 1), "841102100101030301020b0d0102030405060708090a0b4300"),
        Releve(0, Eclairage(Eclairages.CHANGEMENT, vitesse = 1), "841102100101030401020b0d0102030405060708090a9c3b00"),
        Releve(0, Eclairage(Eclairages.ARC_EN_CIEL, vitesse = 1), "8411021001010405010b0d0102030405060708090ae94600"),
        Releve(0, Eclairage(Eclairages.VAGUE, vitesse = 1, direction = 1), "841102100101050601010b0d0102030405060708090a263300"),
        Releve(0, Eclairage(Eclairages.STATIQUE, couleurs = listOf(0xFF0000)), "8411021001010301ff01020b0d0102030405060708090a073b00"),
        Releve(0, Eclairage(Eclairages.CHANGEMENT, vitesse = 2), "841102100101030402020b0d0102030405060708090a3fb600"),
        Releve(0, Eclairage(Eclairages.CHANGEMENT, vitesse = 2, couleurs = listOf(0xFF0000, 0x0000FF)), "84110210010105040202ff01010103ff0b0d0102030405060708090a249300"),
        Releve(0, Eclairage(Eclairages.CHANGEMENT, vitesse = 2, couleurs = listOf(0xFF0000, 0xFF8F1C)), "84110210010105040202ff0105ff8f1c0b0d0102030405060708090adda000"),
        Releve(0, Eclairage(Eclairages.VAGUE, vitesse = 2, direction = 1), "841102100101050602010b0d0102030405060708090a85be00"),
        Releve(0, Eclairage(Eclairages.AUCUN), "84110210010101038fc000"),
        Releve(0, Eclairage(Eclairages.STATIQUE, couleurs = listOf(0xFFEB3B)), "8411021001010601ffeb3b0b0d0102030405060708090ae24300"),
        Releve(1, Eclairage(Eclairages.STATIQUE, couleurs = listOf(0xFF0000)), "8411021002010301ff01020b0d0102030405060708090a36cb00"),
        Releve(1, Eclairage(Eclairages.STATIQUE, couleurs = listOf(0xFF8F1C)), "8411021002010601ff8f1c0b0d0102030405060708090a661f00"),
        Releve(2, Eclairage(Eclairages.STATIQUE, couleurs = listOf(0xFF0000)), "8411021002020301ff01020b0d0102030405060708090a44cb00"),
        Releve(2, Eclairage(Eclairages.STATIQUE, couleurs = listOf(0xFF0690)), "8411021002020601ff06900b0d0102030405060708090a376300"),
    )

    @Test
    fun lesTramesSontOctetPourOctetCellesDeLAppliOfficielle() {
        assertEquals(20, releves.size)
        for (r in releves) {
            val trame = Eclairages.ecriture(r.profil, r.eclairage)
            assertEquals("effet ${r.eclairage.effet} profil ${r.profil}", r.hex, hex(trame))
            assertNull("effet ${r.eclairage.effet} devrait partir", ScufProtocol.refus(trame))
        }
    }

    @Test
    fun lesLecturesSontCellesDeLAppliOfficielle() {
        assertEquals("8411020f010201031d9200", hex(Eclairages.lecture(0)))
        assertEquals("8411020f030101032da500", hex(Eclairages.lecture(1)))
        assertEquals("8411020f030201037dfc00", hex(Eclairages.lecture(2)))
    }

    @Test
    fun laReponseRelevee_HorizonMoyenSens1_EstReconnue() {
        // 0f 00 00 01 00 07 01 01 0b 00 01 … 0a : la réponse de la manette relevée pour les trois profils
        val reponse = byteArrayOf(0x0F, 0, 0, 1, 0, 7, 1, 1, 0x0B) + ByteArray(11) { it.toByte() }
        val e = Eclairages.depuisLecture(reponse)
        assertNotNull(e)
        assertEquals(Eclairages.HORIZON, e!!.effet)
        assertEquals(1, e.vitesse)
        assertEquals(1, e.direction)
    }

    @Test
    fun toutReglageDeLAppliOfficielleEstAccepteEtSeRelitIdentique() {
        val tous = mutableListOf<Eclairage>()
        tous.add(Eclairage(Eclairages.AUCUN))
        tous.add(Eclairage(Eclairages.STATIQUE, couleurs = listOf(0x123456)))
        for (vit in 0..2) {
            tous.add(Eclairage(Eclairages.SPECTRE, vitesse = vit))
            tous.add(Eclairage(Eclairages.IMPULSION, vitesse = vit))
            tous.add(Eclairage(Eclairages.ARC_EN_CIEL, vitesse = vit))
            tous.add(Eclairage(Eclairages.CHANGEMENT, vitesse = vit))
            tous.add(Eclairage(Eclairages.CHANGEMENT, vitesse = vit, couleurs = listOf(0xFF0000, 0x00FF00)))
            for (sens in 0..1) {
                tous.add(Eclairage(Eclairages.VAGUE, vitesse = vit, direction = sens))
                tous.add(Eclairage(Eclairages.HORIZON, vitesse = vit, direction = sens))
            }
        }
        for (profil in 0..2) for (e in tous) {
            assertNull("effet ${e.effet} profil $profil", ScufProtocol.refus(Eclairages.ecriture(profil, e)))
            // La réponse de lecture a le format de l'écriture, après le profil
            val o = e.octets(profil)
            val reponse = byteArrayOf(0x0F, 0, 0, 1, 0) + ByteArray(o.size - 2) { o[it + 2].toByte() }
            val relu = Eclairages.depuisLecture(reponse)
            assertNotNull("effet ${e.effet}", relu)
            assertTrue("effet ${e.effet}", Eclairages.identiques(e, relu!!, profil))
        }
    }

    @Test
    fun lesDefautsSontCeuxDeLAppliOfficielle() {
        // Premier choix d'un effet dans l'appli officielle : vitesse moyenne, sens 1, statique rouge
        for (r in listOf(Eclairages.HORIZON, Eclairages.VAGUE, Eclairages.SPECTRE, Eclairages.IMPULSION, Eclairages.CHANGEMENT, Eclairages.ARC_EN_CIEL, Eclairages.STATIQUE, Eclairages.AUCUN)) {
            val e = Eclairages.parDefaut(r)
            assertEquals(1, e.vitesse)
            assertEquals(1, e.direction)
        }
        assertEquals(listOf(Eclairages.ROUGE), Eclairages.parDefaut(Eclairages.STATIQUE).couleurs)
        assertEquals(8, Eclairages.ORDRE.toSet().size)
    }

    private fun ecrire(vararg v: Int) = ScufProtocol.read(ScufProtocol.WRITE_LIGHTING, *v)
    private val fin = Eclairages.QUEUE

    @Test
    fun toutCeQuiNEstPasObserveEstRefuse() {
        val h = Eclairages.HORIZON
        assertNull(ScufProtocol.refus(ecrire(0, 0, h, 1, 1, *fin)))
        assertNotNull("profil 3", ScufProtocol.refus(ecrire(3, 0, h, 1, 1, *fin)))
        assertNotNull("profil 0xFF", ScufProtocol.refus(ecrire(0xFF, 0, h, 1, 1, *fin)))
        assertNotNull("octet réservé", ScufProtocol.refus(ecrire(0, 1, h, 1, 1, *fin)))
        assertNotNull("effet 8", ScufProtocol.refus(ecrire(0, 0, 8, 1, 1, *fin)))
        assertNotNull("effet 0xFF", ScufProtocol.refus(ecrire(0, 0, 0xFF, 1, 1, *fin)))
        assertNotNull("vitesse 3", ScufProtocol.refus(ecrire(0, 0, h, 3, 1, *fin)))
        assertNotNull("vitesse 0xFF", ScufProtocol.refus(ecrire(0, 0, h, 0xFF, 1, *fin)))
        assertNotNull("sens 2", ScufProtocol.refus(ecrire(0, 0, h, 1, 2, *fin)))
        assertNotNull("sans sens", ScufProtocol.refus(ecrire(0, 0, h, 1, *fin)))
        assertNotNull("un réglage de trop", ScufProtocol.refus(ecrire(0, 0, h, 1, 1, 1, *fin)))
        assertNotNull("sans fin de trame", ScufProtocol.refus(ecrire(0, 0, h, 1, 1)))
        assertNotNull("fin de trame tronquée", ScufProtocol.refus(ecrire(0, 0, h, 1, 1, *fin.copyOf(fin.size - 1))))
        assertNotNull("fin de trame modifiée", ScufProtocol.refus(ecrire(0, 0, h, 1, 1, *fin.copyOf().also { it[5] = 0x55 })))
        assertNotNull("fin de trame en trop", ScufProtocol.refus(ecrire(0, 0, h, 1, 1, *fin, 0)))
        // Aucun : seul, sans réglage ni fin de trame
        assertNull(ScufProtocol.refus(ecrire(0, 0, Eclairages.AUCUN)))
        assertNotNull("aucun avec réglage", ScufProtocol.refus(ecrire(0, 0, Eclairages.AUCUN, 1)))
        assertNotNull("aucun avec fin de trame", ScufProtocol.refus(ecrire(0, 0, Eclairages.AUCUN, *fin)))
        assertNotNull("trame trop courte", ScufProtocol.refus(ecrire(0, 0)))
        assertNotNull("sans rien", ScufProtocol.refus(ecrire()))
        // Statique : exactement 3 octets de couleur
        assertNull(ScufProtocol.refus(ecrire(0, 0, Eclairages.STATIQUE, 255, 0, 0, *fin)))
        assertNotNull("couleur à 2 octets", ScufProtocol.refus(ecrire(0, 0, Eclairages.STATIQUE, 255, 0, *fin)))
        assertNotNull("couleur à 4 octets", ScufProtocol.refus(ecrire(0, 0, Eclairages.STATIQUE, 255, 0, 0, 0, *fin)))
        // Spectre aquarelle et arc-en-ciel : la vitesse seule
        for (e in listOf(Eclairages.SPECTRE, Eclairages.ARC_EN_CIEL)) {
            assertNull(ScufProtocol.refus(ecrire(0, 0, e, 2, *fin)))
            assertNotNull("sens en trop", ScufProtocol.refus(ecrire(0, 0, e, 2, 1, *fin)))
            assertNotNull("sans vitesse", ScufProtocol.refus(ecrire(0, 0, e, *fin)))
        }
        // Impulsion : vitesse puis 0
        assertNull(ScufProtocol.refus(ecrire(0, 0, Eclairages.IMPULSION, 1, 0, *fin)))
        assertNotNull("impulsion avec un 1", ScufProtocol.refus(ecrire(0, 0, Eclairages.IMPULSION, 1, 1, *fin)))
        assertNotNull("impulsion sans second octet", ScufProtocol.refus(ecrire(0, 0, Eclairages.IMPULSION, 1, *fin)))
        // Changement de couleur : automatique (0) ou deux couleurs exactement (2)
        val c = Eclairages.CHANGEMENT
        assertNull(ScufProtocol.refus(ecrire(0, 0, c, 1, 0, *fin)))
        assertNull(ScufProtocol.refus(ecrire(0, 0, c, 1, 2, 255, 0, 0, 0, 0, 255, *fin)))
        assertNotNull("une seule couleur annoncée", ScufProtocol.refus(ecrire(0, 0, c, 1, 1, 255, 0, 0, *fin)))
        assertNotNull("trois couleurs annoncées", ScufProtocol.refus(ecrire(0, 0, c, 1, 3, 255, 0, 0, 0, 0, 255, 0, 255, 0, *fin)))
        assertNotNull("deux couleurs tronquées", ScufProtocol.refus(ecrire(0, 0, c, 1, 2, 255, 0, 0, 0, 0, *fin)))
        assertNotNull("automatique avec couleurs", ScufProtocol.refus(ecrire(0, 0, c, 1, 0, 255, 0, 0, 0, 0, 255, *fin)))
    }

    @Test
    fun uneLectureIncomprehensibleNeDonneRien() {
        assertNull(Eclairages.depuisLecture(byteArrayOf()))
        assertNull(Eclairages.depuisLecture(byteArrayOf(0x0F, 0, 1, 1, 0, 7, 1, 1)))
        // Effet inconnu, état en erreur, fin de trame absente
        val queue = ByteArray(12) { if (it == 0) 0x0B else (it - 1).toByte() }
        assertNull(Eclairages.depuisLecture(byteArrayOf(0x0F, 0, 0, 1, 0, 9, 1, 1) + queue))
        assertNull(Eclairages.depuisLecture(byteArrayOf(0x0F, 0, 0x26, 1, 0, 7, 1, 1) + queue))
        assertNull(Eclairages.depuisLecture(byteArrayOf(0x0F, 0, 0, 1, 0, 7, 1, 1)))
        assertNull(Eclairages.depuisLecture(byteArrayOf(0x0F, 0, 0, 1, 0, 7, 3, 1) + queue))
        assertEquals(Eclairages.AUCUN, Eclairages.depuisLecture(byteArrayOf(0x0F, 0, 0, 1, 0, 0))!!.effet)
    }
}
