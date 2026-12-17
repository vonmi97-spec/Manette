package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le garde-fou d'envoi : seuls les codes connus partent vers la manette. */
class ProtocoleTest {
    private fun trame(code: Int, vararg args: Int) = ScufProtocol.read(code, *args)

    /** Trame d'écriture d'une courbe, comme l'envoie l'appli : profil, côté, nombre de points, puis entrée et sortie de chaque point. */
    private fun courbe(code: Int, pts: List<Pair<Int, Int>>, profil: Int = 0, cote: Int = 0) =
        trame(code, profil, cote, pts.size, *pts.flatMap { listOf(it.first, it.second) }.toIntArray())

    @Test
    fun lesEcrituresConnuesSontExactementCellesDeLaListe() {
        // Ajouter une écriture doit être une décision volontaire : ce test oblige à modifier la liste ici aussi
        assertEquals(setOf(0x0E, 0x10, 0x12, 0x14, 0x16, 0x18, 0x1A, 0x21, 0x64, 0x66), ScufProtocol.ECRITURES_CONNUES)
    }

    @Test
    fun lesLecturesEtLesEcrituresConnuesPartent() {
        for (c in ScufProtocol.LECTURES_CONNUES + ScufProtocol.ECRITURES_CONNUES) {
            val t = when {
                c in ScufProtocol.ECRITURES_COURBE -> courbe(c, CurvePoints.EVEN.map { it to it })
                c == ScufProtocol.WRITE_ACTIVE_PROFILE -> trame(c, 0)
                c == ScufProtocol.WRITE_LIGHTING -> Eclairages.ecriture(0, Eclairages.parDefaut(Eclairages.HORIZON))
                else -> trame(c, 0, 0)
            }
            assertNull("0x%02X devrait partir".format(c), ScufProtocol.refus(t))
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
            val ecriture = lecture + 1
            val t = if (ecriture in ScufProtocol.ECRITURES_COURBE) courbe(ecriture, CurvePoints.EVEN.map { it to it }) else trame(ecriture, 0, 0, 1, 2)
            assertNull("0x%02X devrait partir".format(ecriture), ScufProtocol.refus(t))
            assertTrue(ecriture in ScufProtocol.ECRITURES_CONNUES)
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

    private fun octets(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test
    fun leChangementDeProfilEstExactementCeluiDeLAppliOfficielle() {
        // Trames relevées dans le journal Bluetooth de l'appli officielle (écriture 0x0E puis numéro du profil) : octet pour octet
        assertEquals(octets(0x84, 0x11, 0x02, 0x0E, 0x01, 0x03, 0xC8, 0xCC, 0x00).toList(), ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, 0).toList())
        assertEquals(octets(0x84, 0x11, 0x02, 0x0E, 0x04, 0x01, 0xE9, 0xDC, 0x00).toList(), ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, 1).toList())
        assertEquals(octets(0x84, 0x11, 0x02, 0x0E, 0x04, 0x02, 0x8A, 0xEC, 0x00).toList(), ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, 2).toList())
        // Et la lecture du profil actif qui la confirme
        assertEquals(octets(0x0D, 0x00).toList(), ScufProtocol.cmd(ScufProtocol.ACTIVE_PROFILE).toList())
    }

    @Test
    fun leChangementDeProfilNeAccepteQueLesProfilsUnADeux() {
        for (profil in 0..2) assertNull("profil $profil", ScufProtocol.refus(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, profil)))
        for (profil in listOf(3, 4, 7, 0x0E, 0x80, 0xFF)) assertNotNull("profil $profil", ScufProtocol.refus(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, profil)))
        assertNotNull("sans profil", ScufProtocol.refus(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE)))
        assertNotNull("un octet de trop", ScufProtocol.refus(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, 0, 0)))
        assertNotNull("deux octets de trop", ScufProtocol.refus(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, 1, 0, 0)))
        // Les codes voisins restent refusés
        for (c in listOf(0x0C)) assertNotNull("0x%02X".format(c), ScufProtocol.refus(trame(c, 0)))
    }

    @Test
    fun uneCourbeBienFormeePart() {
        for (code in ScufProtocol.ECRITURES_COURBE) {
            assertNull(ScufProtocol.refus(courbe(code, CurvePoints.EVEN.map { it to it })))
            assertNull(ScufProtocol.refus(courbe(code, CurvePoints.EVEN.map { it to it }, profil = 2, cote = 1)))
        }
    }

    @Test
    fun uneCourbeMalFormeeEstRefusee() {
        val droite = CurvePoints.EVEN.map { it to it }
        val code = 0x64
        assertNotNull("10 points", ScufProtocol.refus(courbe(code, droite.take(10))))
        assertNotNull("12 points", ScufProtocol.refus(courbe(code, droite + (100 to 100))))
        assertNotNull("entrées qui reculent", ScufProtocol.refus(courbe(code, droite.toMutableList().also { it[5] = 30 to 50 })))
        assertNotNull("sortie au-delà de 100", ScufProtocol.refus(courbe(code, droite.toMutableList().also { it[5] = 50 to 101 })))
        assertNotNull("entrée au-delà de 100", ScufProtocol.refus(courbe(code, droite.toMutableList().also { it[10] = 101 to 100 })))
        assertNotNull("profil 3", ScufProtocol.refus(courbe(code, droite, profil = 3)))
        assertNotNull("côté 2", ScufProtocol.refus(courbe(code, droite, cote = 2)))
        assertNotNull("sans points", ScufProtocol.refus(trame(code, 0, 0)))
        assertNotNull("longueur qui ne correspond pas", ScufProtocol.refus(trame(code, 0, 0, 11, 0, 0, 100, 100)))
    }

    @Test
    fun toutesLesCourbesQueLAppliSaitFabriquerPassent() {
        val courbes = mutableListOf<List<Pair<Int, Int>>>()
        for (e in listOf(1, 2, 5, 10, 25, 50, 75, 100)) courbes.add(CurvePoints.travel(e))
        for (e in 60..90) courbes.add(CurvePoints.anneau(e))
        for (p in listOf(80, 100, 120, 140, 200)) courbes.add(CurvePoints.sensitivity(p))
        courbes += listOf(CurvePoints.longue(), CurvePoints.ultraLongue(), CurvePoints.slow(2.5), CurvePoints.slow(4.0), ULTRA_RAIDE, TRES_RAIDE)
        for (t in listOf(-1000, -300, -30, 30, 100, 300, 1000, 5000, 25000, 30000, 39000)) CurvePoints.intensite(t)?.let { courbes.add(it) }
        for (c in Curve.values()) courbes.add(pointsDeFormes(listOf(c)))
        for (c in courbes) {
            for (code in ScufProtocol.ECRITURES_COURBE) assertNull(c.toString(), ScufProtocol.refus(courbe(code, c)))
        }
    }
}
