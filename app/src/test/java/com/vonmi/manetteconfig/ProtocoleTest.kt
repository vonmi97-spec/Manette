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
        assertEquals(setOf(0x12, 0x14, 0x16, 0x18, 0x1A, 0x21, 0x64, 0x66), ScufProtocol.ECRITURES_CONNUES)
    }

    @Test
    fun lesLecturesEtLesEcrituresConnuesPartent() {
        for (c in ScufProtocol.LECTURES_CONNUES + ScufProtocol.ECRITURES_CONNUES) {
            val t = if (c in ScufProtocol.ECRITURES_COURBE) courbe(c, CurvePoints.EVEN.map { it to it }) else trame(c, 0, 0)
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

    @Test
    fun uneCourbeBienFormeePart() {
        for (code in ScufProtocol.ECRITURES_COURBE) {
            assertNull(ScufProtocol.refus(courbe(code, CurvePoints.EVEN.map { it to it })))
            assertNull(ScufProtocol.refus(courbe(code, CurvePoints.EVEN.map { it to it }, profil = 2, cote = 1)))
        }
    }

    @Test
    fun lesPointsDeLEssaiNeSontPermisQuePendantL_essai() {
        val droite = CurvePoints.EVEN.map { it to it }
        val neuf = EssaiPoints.avecMoinsDePoints(droite)!!
        assertEquals(ScufProtocol.POINTS_ESSAI, neuf.size)
        // Fermé par défaut : c'est l'état de l'appli en usage normal
        assertTrue(!ScufProtocol.essaiPointsActif)
        for (code in ScufProtocol.ECRITURES_COURBE) assertNotNull("fermé par défaut", ScufProtocol.refus(courbe(code, neuf)))
        ScufProtocol.essaiPointsActif = true
        try {
            for (code in ScufProtocol.ECRITURES_COURBE) {
                assertNull("${neuf.size} points permis pendant l'essai", ScufProtocol.refus(courbe(code, neuf)))
                assertNull("11 points restent permis", ScufProtocol.refus(courbe(code, droite)))
                assertNotNull("12 points", ScufProtocol.refus(courbe(code, droite + (100 to 100))))
                assertNotNull("10 points", ScufProtocol.refus(courbe(code, droite.take(10))))
                assertNotNull("8 points", ScufProtocol.refus(courbe(code, neuf.take(8))))
            }
            val code = 0x64
            assertNotNull("sortie au-delà de 100", ScufProtocol.refus(courbe(code, neuf.toMutableList().also { it[4] = it[4].first to 101 })))
            assertNotNull("entrées qui reculent", ScufProtocol.refus(courbe(code, neuf.toMutableList().also { it[5] = 0 to it[5].second })))
            assertNotNull("profil 3", ScufProtocol.refus(courbe(code, neuf, profil = 3)))
            assertNotNull("côté 2", ScufProtocol.refus(courbe(code, neuf, cote = 2)))
            assertNotNull("longueur qui ne correspond pas", ScufProtocol.refus(trame(code, 0, 0, neuf.size, 0, 0, 100, 100)))
        } finally {
            ScufProtocol.essaiPointsActif = false
        }
        assertNotNull("refermé après l'essai", ScufProtocol.refus(courbe(0x64, neuf)))
    }

    @Test
    fun lEssaiRetireLesPointsLesMoinsUtilesSansChangerLaForme() {
        val droite = CurvePoints.EVEN.map { it to it }
        // Sur une droite, aucun point ne compte : les neuf restants suivent toujours exactement la droite
        val d = EssaiPoints.avecMoinsDePoints(droite)!!
        assertTrue(d.all { it.first == it.second })
        for (c in Curve.values()) {
            val p = pointsDeForme(c)
            val q = EssaiPoints.avecMoinsDePoints(p) ?: continue
            assertEquals("$c", ScufProtocol.POINTS_ESSAI, q.size)
            assertEquals("$c", 0 to 0, q.first())
            assertEquals("$c", 100 to 100, q.last())
            // Les points gardés sont exactement des points d'origine, dans le même ordre
            var depart = 0
            for (pt in q) {
                val k = p.subList(depart, p.size).indexOf(pt)
                assertTrue("$c $pt n'est pas un point d'origine", k >= 0)
                depart += k + 1
            }
            assertTrue("$c entrées qui avancent $q", q.zipWithNext().all { (a, b) -> b.first > a.first })
            assertTrue("$c sorties qui reculent $q", q.zipWithNext().all { (a, b) -> b.second >= a.second })
            // Chaque point retiré était presque sur la droite entre ses nouveaux voisins (la courbe en escalier se déforme davantage : ses marches sont des sauts)
            val borne = if (c == Curve.STEPPED) 7.0 else 3.0
            for (pt in p) {
                val b = q.indexOfFirst { it.first >= pt.first }
                val y = if (q[b].first == pt.first) q[b].second.toDouble()
                        else q[b - 1].second + (q[b].second - q[b - 1].second) * (pt.first - q[b - 1].first).toDouble() / (q[b].first - q[b - 1].first)
                assertTrue("$c point $pt à ${Math.abs(pt.second - y)} de la courbe réduite", Math.abs(pt.second - y) <= borne)
            }
        }
        assertNull(EssaiPoints.avecMoinsDePoints(droite.take(10)))
        assertNull("n hors de 2 à 10", EssaiPoints.avecMoinsDePoints(droite, 11))
        assertNull("n hors de 2 à 10", EssaiPoints.avecMoinsDePoints(droite, 1))
        assertEquals(5, EssaiPoints.avecMoinsDePoints(droite, 5)!!.size)
    }

    @Test
    fun leVerdictDistingueCeQueLaManetteAGarde() {
        val original = CurvePoints.EVEN.map { it to it }
        val envoye = EssaiPoints.avecMoinsDePoints(original)!!
        assertEquals(VerdictEssai.ACCEPTEE, EssaiPoints.verdict(original, envoye, envoye))
        assertEquals(VerdictEssai.IGNOREE, EssaiPoints.verdict(original, envoye, original))
        assertEquals(VerdictEssai.AJUSTEE, EssaiPoints.verdict(original, envoye, envoye.take(8)))
        assertEquals(VerdictEssai.AJUSTEE, EssaiPoints.verdict(original, envoye, original.map { it.first to minOf(100, it.second + 1) }))
        assertEquals(VerdictEssai.DIFFERENTE, EssaiPoints.verdict(original, envoye, envoye.map { it.first to minOf(100, it.second + 1) }))
        assertEquals(VerdictEssai.SANS_REPONSE, EssaiPoints.verdict(original, envoye, null))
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
