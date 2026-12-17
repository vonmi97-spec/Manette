package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le garde-fou d'envoi : seuls les codes connus partent vers la manette. */
class ProtocoleTest {
    private fun trame(code: Int, vararg args: Int) = ScufProtocol.read(code, *args)

    @Test
    fun lesEcrituresConnuesSontExactementCellesDeLaListe() {
        // Ajouter une écriture doit être une décision volontaire : ce test oblige à modifier la liste ici aussi
        assertEquals(setOf(0x12, 0x14, 0x16, 0x18, 0x1A, 0x21, 0x64, 0x66), ScufProtocol.ECRITURES_CONNUES)
    }

    @Test
    fun lesLecturesEtLesEcrituresConnuesPartent() {
        for (c in ScufProtocol.LECTURES_CONNUES + ScufProtocol.ECRITURES_CONNUES) {
            assertNull("0x%02X devrait partir".format(c), ScufProtocol.refus(trame(c, 0, 0)))
        }
        assertNull(ScufProtocol.refus(ScufProtocol.writeRemap(0, 0x18, 0x0B)))
        assertNull(ScufProtocol.refus(ScufProtocol.readRemap(2)))
        assertNull(ScufProtocol.refus(ScufProtocol.handshake()))
    }

    @Test
    fun toutAutreCodeEstRefuse() {
        val connus = ScufProtocol.LECTURES_CONNUES + ScufProtocol.ECRITURES_CONNUES
        for (c in 1..255) {
            if (c !in connus) assertNotNull("0x%02X devrait être refusé".format(c), ScufProtocol.refus(trame(c, 0, 1, 2)))
        }
        // Le code d'écriture des directions opposées existe mais l'appli ne l'utilise pas : il reste refusé
        assertNotNull(ScufProtocol.refus(trame(ScufProtocol.WRITE_SOCD, 0)))
    }

    @Test
    fun chaqueEcritureDeBlocEstLeCodeDeLecturePlusUn() {
        for (lecture in ScufProtocol.SIDE_READS) {
            assertNull(ScufProtocol.refus(trame(lecture + 1, 0, 0, 1, 2)))
            assertTrue(lecture + 1 in ScufProtocol.ECRITURES_CONNUES)
        }
    }

    @Test
    fun uneTrameAbimeeOuAEnteteInconnuEstRefusee() {
        val bonne = trame(0x63, 0, 0)
        val abimee = bonne.copyOf().also { it[it.size - 3] = (it[it.size - 3].toInt() xor 0x55).toByte() }
        assertNotNull(ScufProtocol.refus(abimee))
        assertNotNull(ScufProtocol.refus(byteArrayOf(1, 2)))
        val autreEntete = ScufProtocol.frame(byteArrayOf(0x84.toByte(), 0x22), ScufProtocol.cmd(0x63, 0, 0))
        assertNotNull(ScufProtocol.refus(autreEntete))
    }
}
