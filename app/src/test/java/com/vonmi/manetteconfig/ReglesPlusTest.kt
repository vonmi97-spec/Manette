package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Règles ajoutées en 3.434 : direction du stick, coup rapide, appui long, double appui (fonctions pures et techniques). */
class ReglesPlusTest {
    @Test
    fun leSecteurSuitLAxeLePlusPousse() {
        assertEquals(0, secteurStick(0.1f, 0.9f))
        assertEquals(1, secteurStick(-0.2f, -0.8f))
        assertEquals(2, secteurStick(-0.9f, 0.3f))
        assertEquals(3, secteurStick(0.7f, -0.5f))
    }

    @Test
    fun lesTechniquesDesNouvellesReglesExistentDansLeurJeu() {
        fun existe(jeu: String, element: Int, t: String) = TECHNIQUES_JEUX.any { it.jeu == jeu && it.element == element && it.id == "tq_$t" }
        for ((k, v) in TECHNIQUES_DIRECTION) { assertEquals(4, v.size); for (t in v) assertTrue("$k $t", existe(k.first, k.second, t)) }
        for ((k, t) in TECHNIQUES_COUP) { assertEquals("coup rapide : stick droit seulement", 1, k.second); assertTrue("$k $t", existe(k.first, k.second, t)) }
        for ((k, v) in TECHNIQUES_COUP_DIRECTION) { assertEquals(1, k.second); assertTrue(v.size == 4 || v.size == 8); for (t in v.filter { it != "-" }) assertTrue("$k $t", existe(k.first, k.second, t)) }
        for ((k, v) in TECHNIQUES_LONGUE_STICK) { assertEquals(2, v.size); for (t in v) assertTrue("$k $t", existe(k.first, k.second, t)) }
        for ((k, t) in TECHNIQUES_LONGUE_GACHETTE) assertTrue("$k $t", existe(k.first, k.second + 2, t))
        for ((k, t) in TECHNIQUES_DOUBLE_GACHETTE) assertTrue("$k $t", existe(k.first, k.second + 2, t))
    }

    @Test
    fun lesTirsDes2K26CouvrentToutesLesRegles() {
        for ((pk, l) in TIRS_PAR_DECLENCHEUR_PACK) assertEquals(pk, TIRS_PAR_DECLENCHEUR.size, l.size)
    }

    @Test
    fun leRaccourciDeF1NeReagitQuADroiteEtAGauche() {
        assertEquals(-1, sensRaccourciF1(-0.9f, 0.1f))
        assertEquals(1, sensRaccourciF1(0.85f, -0.2f))
        assertEquals("rapport (haut) : rien", 0, sensRaccourciF1(0.1f, 0.95f))
        assertEquals("rapport (bas) : rien", 0, sensRaccourciF1(-0.2f, -0.9f))
        assertEquals("diagonale : rien", 0, sensRaccourciF1(0.7f, 0.6f))
        assertEquals("pluie", packRaccourciF1(-1))
        assertEquals("sec", packRaccourciF1(1))
        for (id in listOf("pluie", "sec")) assertTrue(PACKS_CREES.any { it.jeu == "f1" && it.id == id })
    }

    @Test
    fun lesDiagonalesCouvrent45Degres() {
        assertEquals(5, diagonaleStick(0.7f, 0.7f))
        assertEquals(4, diagonaleStick(-0.7f, 0.7f))
        assertEquals(6, diagonaleStick(-0.7f, -0.7f))
        assertEquals(7, diagonaleStick(0.7f, -0.7f))
        assertEquals("droite franche", -1, diagonaleStick(0.95f, 0.2f))
        assertEquals("haut franc", -1, diagonaleStick(0.1f, 0.95f))
        assertEquals(8, TECHNIQUES_COUP_DIRECTION.getValue("kcd2" to 1).size)
    }

    @Test
    fun leTempoDuCoupRapideGardeSesValeursDOrigine() {
        assertEquals(listOf(300, 3000, 400, 90, 1500), TEMPO_COUP.map { it.defaut })
        for (t in TEMPO_COUP) assertTrue(t.cle, t.defaut in t.min..t.max)
    }

    @Test
    fun lesTireursSeRetournentPuisVisentPrecis() {
        for (j in listOf("cp2077", "swo", "horizon")) {
            val v = TECHNIQUES_COUP_DIRECTION.getValue(j to 1)
            // 3.468 : ← et → (index 2 et 3) gardent le retournement puis visée précise
            for (t in v.subList(2, 4)) assertEquals("$j $t", "precis", TECHNIQUES_JEUX.first { it.jeu == j && it.element == 1 && it.id == "tq_$t" }.base)
            assertTrue(TECHNIQUES_DOUBLE_COUP.containsKey(j to 1))
        }
    }

    @Test
    fun leCalibrageSuitLeGesteSansLesExtremes() {
        val (duree, seuil) = resultatCalibrage(listOf(120L, 140L, 150L, 160L, 170L, 180L, 190L, 200L, 210L, 600L), listOf(0.5f, 0.86f, 0.9f, 0.92f, 0.95f, 0.97f, 0.98f, 0.99f, 1f, 1f))
        assertEquals("plus long sans le plus lent (210 ms) + 25 %", 262, duree)
        assertEquals("pic le plus faible sans le plus faible (86 %) - 5", 81, seuil)
        val (d2, s2) = resultatCalibrage(List(10) { 600L }, List(10) { 0.3f })
        assertEquals(500, d2); assertEquals(70, s2)
    }

    @Test
    fun enVisantLeCoupRapideResteVisePrecis() {
        for ((k, t) in TECHNIQUES_COUP_L2) assertTrue("$k $t", TECHNIQUES_JEUX.any { it.jeu == k.first && it.element == 1 && it.id == "tq_$t" })
        for (j in listOf("cp2077", "swo", "horizon")) assertEquals("precis", TECHNIQUES_JEUX.first { it.jeu == j && it.element == 1 && it.id == "tq_${TECHNIQUES_COUP_L2.getValue(j to 1)}" }.base)
    }

    @Test
    fun chaqueCoupRapideViseUnReglageQuiExistePourChaquePack() {
        val ids = reglagesSticksTechniquesPacks().map { "${it.jeu}|${it.side}|${it.id}" }.toSet()
        val cartes = listOf(TECHNIQUES_COUP.mapValues { listOf(it.value) }, TECHNIQUES_DOUBLE_COUP.mapValues { listOf(it.value) }, TECHNIQUES_COUP_L2.mapValues { listOf(it.value) },
            TECHNIQUES_COUP_DIRECTION, TECHNIQUES_DIRECTION, TECHNIQUES_LONGUE_STICK)
        for (carte in cartes) for ((k, techs) in carte) for (t in techs.filter { it != "-" }) for (p in PACKS_CREES.filter { it.jeu == k.first })
            assertTrue("${k.first} stick ${k.second} : tq_${t}__${p.id}", "${k.first}|${k.second}|tq_${t}__${p.id}" in ids)
    }

    @Test
    fun chaqueJeuAUnCoupRapideAuStickDroitSaufF1() {
        val tirs = TIRS_PAR_DECLENCHEUR.map { it.first }; val gestes = GESTES_PAR_DECLENCHEUR.map { it.first }
        assertTrue("sCoup_PR" in tirs && "sCoup_PR" in gestes)
        for (j in JEUX_REGLAGE.map { it.id }.filter { it !in listOf("f1", "nba2k26", "fc24") }) assertTrue(j, TECHNIQUES_COUP.containsKey(j to 1))
    }

    @Test
    fun lEsquiveParfaiteEstAuStickDroitSeulement() {
        assertEquals("esquivesd", TECHNIQUES_COUP_PACK[Triple("dav", 1, "esquive")])
        assertEquals(List(4) { "esquivesd" }, TECHNIQUES_COUP_DIRECTION_PACK.getValue(Triple("dav", 1, "esquive")).take(4))
        assertTrue(reglagesSticksTechniquesPacks().any { it.jeu == "dav" && it.side == 1 && it.id == "tq_esquivesd__esquive" })
        for (k in TECHNIQUES_COUP_PACK.keys + TECHNIQUES_COUP_DIRECTION_PACK.keys) assertEquals("stick droit seulement", 1, k.second)
    }

    @Test
    fun tousLesPacksDeVeilguardOntLEsquiveAuCoupRapideDuStickDroit() {
        assertEquals("esquivesd", TECHNIQUES_COUP["dav" to 1])
        assertEquals(List(4) { "esquivesd" }, TECHNIQUES_COUP_DIRECTION.getValue("dav" to 1).take(4))
        for (p in PACKS_CREES.filter { it.jeu == "dav" }) assertTrue(p.id, reglagesSticksTechniquesPacks().any { it.jeu == "dav" && it.side == 1 && it.id == "tq_esquivesd__${p.id}" })
    }

    @Test
    fun lesReglesDe3456ViseDesTechniquesQuiExistent() {
        fun existe(jeu: String, element: Int, t: String) = TECHNIQUES_JEUX.any { it.jeu == jeu && it.element == element && it.id == "tq_$t" }
        for ((k, t) in TECHNIQUES_STABLE + TECHNIQUES_APRES_TIR) assertTrue("$k $t", existe(k.first, k.second, t))
        for ((k, t) in TECHNIQUES_VITE_GACHETTE + TECHNIQUES_MI_GACHETTE) assertTrue("$k $t", existe(k.first, k.second + 2, t))
        for ((k, _) in TECHNIQUES_STABLE) assertTrue(k.first, vivaciteCourbe(formesTechniqueStick(TECHNIQUES_JEUX.first { it.jeu == k.first && it.element == 1 && it.id == "tq_stabilisee" }).first()) <= 0.38)
    }

    @Test
    fun lOrdreDesPrioritesSeModifieSansPerdreDeSource() {
        val ordre = SOURCES_STICK.map { it.first }
        val monte = monterSource(ordre, "stable")
        assertEquals(ordre.size, monte.size)
        assertEquals(ordre.indexOf("stable") - 1, monte.indexOf("stable"))
        assertEquals(ordre, monterSource(ordre, ordre.first()))
    }

    @Test
    fun chaqueFamilleGardeLaClasseDeSonObjectif() {
        val vifs = setOf(Curve.XBOX_INSTANT, Curve.GAUSS_CUMULEE, Curve.RACINE_CUBIQUE)
        val equilibres = setOf(Curve.CODA, Curve.LOGISTIQUE)
        val precis = setOf(Curve.ENHANCED_PLUS, Curve.XBOX_DELAYED)
        for (t in TECHNIQUES_JEUX.filter { it.element < 2 }) {
            val c = courbeParFamille(t) ?: continue
            when (t.base) { "reactif" -> assertTrue(t.id, c in vifs); "equilibre" -> assertTrue(t.id, c in equilibres); else -> assertTrue(t.id, c in precis) }
        }
        assertEquals(Curve.XBOX_INSTANT, courbeParFamille(TECHNIQUES_JEUX.first { it.jeu == "dav" && it.id == "tq_esquivesd" }))
        assertEquals(9, SEUILS_REGLES.size)
    }

    @Test
    fun uneRegleQuiSEmballeResserreSesPropresSeuils() {
        assertEquals(listOf(Triple(1, 1, 100), Triple(1, 0, -5)), seuilsPourRegle("visée stabilisée"))
        assertEquals(listOf(Triple(0, 2, -50)), seuilsPourRegle("double coup rapide sur le stick droit"))
        assertEquals(listOf(Triple(0, 0, -25), Triple(0, 3, 3)), seuilsPourRegle("coup rapide vers la gauche sur le stick droit"))
        assertTrue(seuilsPourRegle("tenue de L2").isEmpty())
        // Les index visés existent
        for (cle in listOf("visée stabilisée", "R2 à mi-course", "L2 écrasée", "R2 tenue longtemps", "L2 tapée deux fois", "après un tir (R2)"))
            for ((l, i, _) in seuilsPourRegle(cle)) assertTrue(cle, i < (if (l == 0) TEMPO_COUP.size else SEUILS_REGLES.size))
    }

    @Test
    fun aucuneEsquiveAuStickGauche() {
        val packs = PACKS_CREES.map { it.jeu to it.id } + JEUX_REGLAGE.map { it.id to null }
        for ((jeu, pack) in packs) techniqueDefaut(jeu, 0, pack)?.let { assertTrue("$jeu $pack : $it", !estEsquive(it)) }
        for ((k, v) in TECHNIQUES_AUTO_STICK) if (k.second == 0) for (t in v) assertTrue("${k.first} $t", !estEsquive(sansEsquiveGauche(k.first, t)))
        for ((k, v) in TECHNIQUES_AUTO_STICK_PACK) if (k.second == 0) for (t in v) assertTrue("$k $t", !estEsquive(sansEsquiveGauche(k.first, t)))
        assertEquals("tq_combat", techniqueDefaut("dav", 0, "voleur"))
        assertTrue(estEsquive("tq_esquivesd"))
    }

    @Test
    fun leCoupRapidePasseAvantLeStickAFond() {
        val ordre = SOURCES_STICK.map { it.first }
        assertTrue(ordre.indexOf("coup") < ordre.indexOf("fond"))
        assertEquals(SOURCES_STICK.size, ordre.toSet().size)
    }

    @Test
    fun lesRetoursNeSontJamaisRetiresParLeNettoyage() {
        val cles = clesReglesStick(0, 1) + clesReglesGachette(0, 1)
        for (k in cles) assertTrue(k, !k.startsWith("sRelache") && !k.startsWith("sRepos") && !k.startsWith("sRetour") && !k.startsWith("relache") && !k.startsWith("gRepos") && !k.startsWith("gRetour"))
        assertTrue("sFond_0_1" in cles && "sCoup_0_1" in cles && "tient_0_0" in clesReglesGachette(0, 1))
    }

    @Test
    fun deuxTechniquesDUnMemeStickOuDUneMemeGachetteNOntJamaisLaMemeCourbe() {
        for ((cle, techs) in TECHNIQUES_JEUX.groupBy { it.jeu to it.element }) {
            val courbes = techs.map { COURBES_UNIQUES.getValue(Triple(it.jeu, it.element, it.id)) }
            assertEquals("$cle : ${techs.map { it.id }} → $courbes", courbes.size, courbes.toSet().size)
            for (t in techs) {
                val v = vivaciteCourbe(COURBES_UNIQUES.getValue(Triple(t.jeu, t.element, t.id)))
                when (classeTechnique(t)) {
                    "precis" -> assertTrue("${t.jeu} ${t.id} précis $v", v <= 0.40)
                    "reactif" -> assertTrue("${t.jeu} ${t.id} vif $v", v >= 0.60)
                    else -> assertTrue("${t.jeu} ${t.id} équilibré $v", v in 0.36..0.60)
                }
            }
        }
    }

    @Test
    fun aucuneTechniqueNePrendUneCourbeDeBase() {
        for ((k, c) in COURBES_UNIQUES) assertTrue("$k : $c", c !in COURBES_DE_BASE)
        for (t in TECHNIQUES_JEUX.filter { it.element < 2 }) for (c in formesTechniqueStick(t)) assertTrue("${t.jeu} ${t.id} : $c", c !in COURBES_DE_BASE)
    }

    @Test
    fun lesTirsDuFinisseurGardentLaFinDuTirInfinimentPrecis() {
        for (c in COURBES_TIR_2K26) {
            for (i in 6..10) { val x = i / 10f; assertEquals("$c en $x", Curve.QUARTIQUE.apply(x), c.apply(x), 1e-5f) }
            assertEquals(0f, c.apply(0f), 1e-6f)
            var avant = -1f
            for (i in 0..100) { val y = c.apply(i / 100f); assertTrue("$c croissante", y >= avant - 1e-6f); avant = y }
        }
        assertTrue("début plus vif que la quartique", Curve.TIR_DEBUT_VIF.apply(0.3f) > Curve.QUARTIQUE.apply(0.3f))
        assertTrue("début plus doux que la quartique", Curve.TIR_DEBUT_DOUX.apply(0.3f) < Curve.QUARTIQUE.apply(0.3f))
        val ids = reglagesTirTechniques().map { it.id }.toSet()
        for (t in TIRS_PAR_DECLENCHEUR_PACK.getValue("nbafinisseur").filter { it.startsWith("tir_") }) assertTrue("${t}__fin", "${t}__fin" in ids)
        assertEquals(PACKS_PAR_PROFIL.getValue("nba2k26").toSet() + "nbashooteurfeinte", TirInfiniPrecis.PACKS_HYBRIDES)
        assertTrue(TIRS_PAR_DECLENCHEUR.map { it.first }.containsAll((4..7).map { "sCoupDir_PR_$it" }))
        for (t in listOf("tir_eurostepdiag", "tir_hopstepdiag", "tir_layupdiag")) assertEquals(Curve.TIR_DEBUT_VIF, TirInfiniPrecis.courbeDebut(t))
    }

    @Test
    fun lesRotationsSontReconnuesParLeurAngleEtLeurSens() {
        assertEquals(-1, typeRotation(50f))
        assertEquals(0, typeRotation(-90f))
        assertEquals(1, typeRotation(100f))
        assertEquals(2, typeRotation(-180f))
        assertEquals(3, typeRotation(200f))
        assertEquals(20f, ecartAngle(170f, -170f), 0.01f)
        assertEquals(-20f, ecartAngle(-170f, 170f), 0.01f)
        assertTrue(TIRS_PAR_DECLENCHEUR.map { it.first }.containsAll((0..3).map { "sRot_PR_$it" }))
        assertTrue(GESTES_PAR_DECLENCHEUR.map { it.first }.containsAll((0..3).map { "sRot_PR_$it" }))
        val tirs = TirInfiniPrecis.TECHNIQUES.map { it.first }.toSet() + Techniques2K26.DROIT.map { it.first }   // 3.488 : dribbles, triple menace, poste
        for (l in TIRS_PAR_DECLENCHEUR_PACK.values + listOf(TIRS_PAR_DECLENCHEUR.map { it.second })) for (t in l) assertTrue(t, t in tirs)
        val gauche = Techniques2K26.GAUCHE.map { it.first }.toSet()
        for ((pk, l) in GAUCHE_PAR_PACK_2K26) { assertTrue(pk, PACKS_CREES.any { it.jeu == "nba2k26" && it.id == pk }); for ((_, t) in l) assertTrue(t, t in gauche) }
    }

    @Test
    fun lesCourbesHybridesSontContinuesCroissantesEtDansLaClasseDeLeurTechnique() {
        for (c in COURBES_HYBRIDES) {
            assertEquals("$c en 0", 0f, c.apply(0f), 1e-5f)
            assertEquals("$c en 1", 1f, c.apply(1f), 1e-4f)
            var avant = -1f
            for (i in 0..200) { val y = c.apply(i / 200f); assertTrue("$c croissante en ${i / 200f}", y >= avant - 1e-5f); avant = y }
            // Sans saut : de part et d'autre de n'importe quel point, l'écart tend vers 0 (la racine cubique part à la verticale, d'où un pas très fin)
            for (i in 1..999) { val x = i / 1000f; assertTrue("$c sans saut en $x", c.apply(x + 1e-6f) - c.apply(x - 1e-6f) < 0.02f) }
        }
        for ((k, c) in HYBRIDES_TECHNIQUES) {
            assertEquals("$k", c, COURBES_UNIQUES[k])
            val t = TECHNIQUES_JEUX.first { it.jeu == k.first && it.element == k.second && it.id == k.third }
            val v = vivaciteCourbe(c)
            when (classeTechnique(t)) { "precis" -> assertTrue("$k $v", v <= 0.40); "reactif" -> assertTrue("$k $v", v >= 0.60); else -> assertTrue("$k $v", v in 0.36..0.60) }
        }
    }

    @Test
    fun chaqueJeuAHuitDirectionsDeCoupRapideAuStickDroit() {
        for (j in listOf("cp2077", "swo", "horizon", "dav", "w3", "got", "kcd2")) assertEquals(j, 8, TECHNIQUES_COUP_DIRECTION.getValue(j to 1).size)
        assertTrue(GESTES_PAR_DECLENCHEUR.map { it.first }.containsAll((0..7).map { "sCoupDir_PR_$it" }))
        assertTrue(TIRS_PAR_DECLENCHEUR.map { it.first }.containsAll((0..7).map { "sCoupDir_PR_$it" }))
    }

    @Test
    fun leTirArcEnCielEstLePlusDouxAuDebutEtGardeLaFinDuTirInfini() {
        assertEquals(Curve.TIR_ARC_EN_CIEL, TirInfiniPrecis.courbeDebut("tir_arcenciel"))
        assertTrue(Curve.TIR_ARC_EN_CIEL.apply(0.4f) < Curve.TIR_DEBUT_DOUX.apply(0.4f))
        for (i in 6..10) assertEquals(Curve.QUARTIQUE.apply(i / 10f), Curve.TIR_ARC_EN_CIEL.apply(i / 10f), 1e-5f)
        assertEquals("tir_arcenciel", TIRS_PAR_DECLENCHEUR.first { it.first == "sRot_PR_3" }.second)
        assertEquals("tir_arcenciel", TIRS_PAR_DECLENCHEUR_PACK.getValue("nbashooteur").last())
        // 3.470
        assertTrue(Curve.TIR_ARC_EN_CIEL_PLUS.apply(0.4f) < Curve.TIR_ARC_EN_CIEL.apply(0.4f))
        for (i in 6..10) assertEquals(Curve.QUARTIQUE.apply(i / 10f), Curve.TIR_ARC_EN_CIEL_PLUS.apply(i / 10f), 1e-5f)
        val fin = TIRS_PAR_DECLENCHEUR_PACK.getValue("nbafinisseur")
        assertEquals("tir_flotteurarc", fin.last()); assertEquals("tir_layuparc", fin[20])
        for (p in listOf("nbashooteur", "nbashooteurfeinte")) assertEquals("tir_arcencielplus", TIRS_PAR_DECLENCHEUR_PACK.getValue(p)[27])
        assertEquals(TIRS_PAR_DECLENCHEUR.indexOfFirst { it.first == "sCoup2_PR" }, 20)
        assertEquals(TIRS_PAR_DECLENCHEUR.indexOfFirst { it.first == "sRot_PR_0" }, 25)
    }

    @Test
    fun leLobALeDebutLePlusDouxEtLaFinDuTirInfini() {
        assertTrue(Curve.TIR_LOB.apply(0.45f) < Curve.TIR_ARC_EN_CIEL_PLUS.apply(0.45f))
        for (i in 6..10) assertEquals(Curve.QUARTIQUE.apply(i / 10f), Curve.TIR_LOB.apply(i / 10f), 1e-5f)
        val i = TIRS_PAR_DECLENCHEUR.indexOfFirst { it.first == "sLong_PR_0" }
        assertEquals(14, i)
        assertEquals("tir_lob", TIRS_PAR_DECLENCHEUR[i].second)
        for ((p, l) in TIRS_PAR_DECLENCHEUR_PACK) assertEquals(p, "tir_lob", l[i])
    }

    @Test
    fun leTirUltraPrecisEstEnTroisMorceauxEtPlusFinAuBout() {
        val c = Curve.TIR_ULTRA_PRECIS
        assertEquals(0f, c.apply(0f), 1e-6f); assertEquals(1f, c.apply(1f), 1e-5f)
        var avant = -1f
        for (i in 0..1000) { val y = c.apply(i / 1000f); assertTrue("croissante en ${i / 1000f}", y >= avant - 1e-6f); avant = y }
        for (i in 40..80) assertEquals(Curve.QUARTIQUE.apply(i / 100f), c.apply(i / 100f), 1e-5f)
        assertTrue("début plus plat", c.apply(0.3f) < Curve.QUARTIQUE.apply(0.3f))
        val penteFin = (c.apply(1f) - c.apply(0.99f)) / 0.01f
        val penteQuartique = (Curve.QUARTIQUE.apply(1f) - Curve.QUARTIQUE.apply(0.99f)) / 0.01f
        assertTrue("fin plus fine : $penteFin < $penteQuartique", penteFin < penteQuartique / 2)
        for (k in listOf(16, 17, 18, 19, 21, 22, 23, 24)) {
            assertEquals("tir_ultraprecis", TIRS_PAR_DECLENCHEUR[k].second)
            for ((p, l) in TIRS_PAR_DECLENCHEUR_PACK) assertEquals(p, "tir_ultraprecis", l[k])
        }
        assertEquals(Curve.TIR_ULTRA_PRECIS, TirInfiniPrecis.courbeDebut("tir_ultraprecis"))
    }

    @Test
    fun lesDureesSAffichentEnSecondes() {
        assertEquals("1,5 s", enSecondes(1500)); assertEquals("0,35 s", enSecondes(350)); assertEquals("3 s", enSecondes(3000)); assertEquals("0,3 s", enSecondes(300))
    }
}
