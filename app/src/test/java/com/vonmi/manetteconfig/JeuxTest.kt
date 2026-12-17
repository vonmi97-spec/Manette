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
    /** Les quinze courbes ajoutées à l'appli, dans l'ordre de Curve : les huit premières (Linéaire à Par paliers) sont les courbes de base. */
    private val COURBES_AJOUTEES: List<Curve> = Curve.values().filter { it.ordinal >= Curve.ENHANCED.ordinal }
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
    fun laCleDeLActionDeBaseEstUnReglageCreeQuandIlEnExiste() {
        for (j in JEUX_REGLAGE) {
            for (side in 0..1) {
                val base = reglagesOrigine(j)["act$side"]
                val crees = REGLAGES_GACHETTES.filter { it.jeu == j.id && it.side == side && it.base == base }
                val cle = cleGachettePourAction(j, side, base)
                if (crees.isEmpty()) assertEquals("${j.id}|$side : le préréglage du jeu en dernier recours", "${j.id}:base", cle)
                else assertTrue("${j.id}|$side : un réglage créé, pas le préréglage du jeu ($cle)", cle != null && cle != "${j.id}:base" && cle.substringAfter(":") in crees.map { it.id })
            }
        }
    }

    @Test
    fun aucunPackNeLaisseUnEmplacementAuPrereglageDuJeu() {
        assertEquals("trois packs par jeu", JEUX_REGLAGE.size * 3, PACKS_JEU.size)
        for (p in PACKS_JEU) {
            val nom = "${p.jeu}|${p.id}"
            assertTrue("$nom : stick gauche vide", p.sg.isNotEmpty())
            assertTrue("$nom : stick droit vide", p.sd.isNotEmpty())
            for ((side, rid) in listOf(0 to p.l2, 1 to p.r2)) {
                assertTrue("$nom : gâchette $side vide", rid.isNotEmpty())
                assertTrue("$nom : réglage de gâchette $side inexistant ($rid)", REGLAGES_GACHETTES.any { it.jeu == p.jeu && it.side == side && it.id == rid })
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
    fun r2DeFc24PasseEnDribbleFinQuandLeStickDroitEstPousse() {
        val fc = JEUX_REGLAGE.first { it.id == "fc24" }
        val base = stickGachetteJeu(fc, 1, null, 1)
        assertNotNull("règle du préréglage de base", base)
        assertEquals("fc24:dribble", base?.first)
        assertTrue("poussé et relâché identiques", base?.first != base?.second)
        val dribble = REGLAGES_GACHETTES.first { it.jeu == "fc24" && it.side == 1 && it.id == "dribble" }
        assertNull("le réglage dribble est déjà celui des gestes", stickGachetteJeu(fc, 1, dribble, 1))
        for (r in REGLAGES_GACHETTES.filter { it.jeu == "fc24" && it.side == 1 && it.id != "dribble" }) {
            val res = stickGachetteJeu(fc, 1, r, 1)
            assertEquals("fc24|1|${r.id} : poussé", "fc24:dribble", res?.first)
            assertEquals("fc24|1|${r.id} : relâché", "fc24:${r.id}", res?.second)
        }
    }

    @Test
    fun seulR2DeFc24ASaReglePourLeStickDroit() {
        for (j in JEUX_REGLAGE) for (side in 0..1) {
            if (j.id == "fc24" && side == 1) continue
            assertNull("${j.id}|$side : pas de règle stick droit", stickGachetteJeu(j, side, null, 1))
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
    fun lesProfilsDeGachettesViennentDesCourbesAjoutees() {
        val courses = listOf(1, 2, 5, 10, 25, 50, 75, 100, CurvePoints.LONGUE, CurvePoints.ULTRA_LONGUE)
        val tous = PROFILS_ACTION.map { "action ${it.key}" to it.value } + PROFILS_JEU.map { it.key to it.value }
        assertEquals("quinze courbes ajoutées", 15, COURBES_AJOUTEES.size)
        for ((nom, p) in tous) {
            assertTrue("$nom : course hors de la liste (${p.course})", p.course in courses)
            assertTrue("$nom : une ou deux formes", p.formes.size in 1..2)
            for (f in p.formes) assertTrue("$nom : $f est une courbe de base", f in COURBES_AJOUTEES)
        }
        for (cle in PROFILS_JEU.keys) assertTrue("$cle : absent de NOMS_ACTIONS_JEU", NOMS_ACTIONS_JEU.containsKey(cle))
        for (id in PROFILS_ACTION.keys) assertTrue("$id : action inconnue", id in actionIds)
        // chacune des quinze courbes ajoutées sert quelque part
        val utilisees = tous.flatMap { it.second.formes }.toSet()
        for (c in COURBES_AJOUTEES) assertTrue("$c : jamais utilisée", c in utilisees)
    }

    @Test
    fun lesPreReglagesDeGachettesCouvrentToutesLesEntrees() {
        val entrees = entreesPresetsGachettes()
        val noms = entrees.map { it.nom }
        assertEquals("noms en double", noms.size, noms.toSet().size)
        for (e in entrees) {
            assertTrue("${e.nom} : séparateur interdit dans un nom", !e.nom.contains(";") && !e.nom.contains("|"))
            assertTrue("${e.nom} : côté", e.side in 0..1)
            assertTrue("${e.nom} : jeu inconnu", e.jeuId == null || JEUX_REGLAGE.any { it.id == e.jeuId })
        }
        // chaque réglage de gâchette d'un jeu a son préréglage, au nom que la carte lui donne
        for (r in REGLAGES_GACHETTES) {
            val g = JEUX_REGLAGE.first { it.id == r.jeu }
            val nom = "${g.nom} — ${r.nom} · ${if (r.side == 0) "L2" else "R2"}"
            assertTrue("$nom : pas de préréglage", nom in noms)
        }
        // chaque jeu a le sien, côté L2 et côté R2, et chaque action existe hors jeu des deux côtés
        for (g in JEUX_REGLAGE) for (side in 0..1) {
            val nom = nomPresetJeu(g, side, false)
            assertTrue("$nom : pas de préréglage de base", nom in noms)
            assertTrue("$nom : doit porter le nom de l'entrée de l'action", nom.startsWith(nomEntreeJeu(g, side, false) + " · "))
            assertTrue("$nom : séparateur interdit", !nom.contains(";") && !nom.contains("|"))
            val nomStick = nomPresetJeu(g, side, true)
            assertTrue("$nomStick : séparateur interdit", !nomStick.contains(";") && !nomStick.contains("|"))
            assertTrue("$nomStick : doit porter le nom de l'entrée de l'action", nomStick.startsWith(nomEntreeJeu(g, side, true) + " · "))
        }
        for (a in ACTIONS_GACHETTE) for (cote in listOf("L2", "R2")) assertTrue("${a.nom} · $cote", "${a.nom} · $cote" in noms)
    }

    @Test
    fun chaqueActionDeLaListeADeCourbe() {
        // Liste « Action de chaque gâchette » hors jeu : une action sans profil retomberait sur les courbes cibles
        for (a in ACTIONS_GACHETTE) assertNotNull("${a.id} : pas de profil", profilGachette("", 0, a.id))
    }

    @Test
    fun chaqueActionNommeeADeSonProfilDansSonJeu() {
        // « Pour chaque jeu » : chaque action nommée d'un jeu a son profil, sans retomber sur celui de l'action hors jeu
        for (cle in NOMS_ACTIONS_JEU.keys) assertTrue("$cle : pas de profil propre au jeu", PROFILS_JEU.containsKey(cle))
        // chaque jeu puise dans au moins cinq courbes différentes
        for (j in JEUX_REGLAGE) {
            val formes = PROFILS_JEU.filterKeys { it.startsWith(j.id + "|") }.values.flatMap { it.formes }.toSet()
            assertTrue("${j.id} : seulement ${formes.size} courbes", formes.size >= 5)
        }
    }

    /** Sortie moyenne (de 0 à 1) du profil sur toute la course : plus elle est haute, plus la gâchette est vive. Sert de repère aux tests. */
    private fun reactivite(p: ProfilGachette): Double {
        val course = when (p.course) {
            CurvePoints.LONGUE -> CurvePoints.longue()
            CurvePoints.ULTRA_LONGUE -> CurvePoints.ultraLongue()
            else -> CurvePoints.travel(p.course)
        }
        var total = 0.0
        for (x in 0..100) {
            var y = x / 100f
            for (c in p.formes) y = c.apply(y)
            total += CurvePoints.at(course, Math.round(y * 100f).coerceIn(0, 100))
        }
        return total / 101.0 / 100.0
    }

    /** Sortie moyenne (de 0 à 1) d'une ou deux courbes de stick appliquées l'une après l'autre. */
    private fun moyenneCourbes(formes: List<Curve>): Double {
        var total = 0.0
        for (x in 0..100) {
            var y = x / 100f
            for (c in formes) y = c.apply(y).coerceIn(0f, 1f)
            total += y
        }
        return total / 101.0
    }

    @Test
    fun lesProfilsDeSticksViennentDesCourbesAjoutees() {
        val echelle = listOf("precis", "equilibre", "reactif")
        // une entrée par jeu, stick et objectif, et rien d'autre
        val attendues = OBJECTIFS_JEU.keys.flatMap { j -> (0..1).flatMap { s -> echelle.map { "$j|$s|$it" } } }.toSet()
        assertEquals(attendues, PROFILS_STICK_JEU.keys)
        assertEquals(echelle.toSet(), PROFILS_STICK_ACTION.keys)
        for ((cle, formes) in PROFILS_STICK_JEU + PROFILS_STICK_ACTION) {
            assertTrue("$cle : une ou deux courbes", formes.size in 1..2)
            for (f in formes) assertTrue("$cle : $f est une courbe de base", f in COURBES_AJOUTEES)
        }
        // chaque stick (dans chaque jeu, puis hors jeu) : précis rond et doux, chaque cran plus vif que le précédent, équilibré du stick droit sous 60 %
        val groupes = OBJECTIFS_JEU.keys.flatMap { j -> (0..1).map { s -> "$j|$s" to echelle.map { PROFILS_STICK_JEU["$j|$s|$it"]!! } } } +
            listOf("hors jeu" to echelle.map { PROFILS_STICK_ACTION[it]!! })
        for ((nom, formes) in groupes) {
            val m = formes.map { moyenneCourbes(it) }
            assertTrue("$nom : précis trop vif (${m[0]}), le stick ne resterait plus rond", m[0] < 0.38)
            assertTrue("$nom : équilibré (${m[1]}) trop près de précis (${m[0]})", m[1] - m[0] >= 0.05)
            assertTrue("$nom : vif (${m[2]}) trop près d'équilibré (${m[1]})", m[2] - m[1] >= 0.05)
            if (nom.endsWith("|1")) assertTrue("$nom : équilibré trop vif pour un stick droit carré arrondi (${m[1]})", m[1] < 0.60)
        }
        // avec les gâchettes, les quinze courbes ajoutées servent quelque part
        val utilisees = (PROFILS_STICK_JEU.values + PROFILS_STICK_ACTION.values).flatten().toSet()
        for (c in COURBES_AJOUTEES) assertTrue("$c : jamais utilisée sur un stick", c in utilisees)
    }

    @Test
    fun leReglageDeBaseDeChaqueJeuVientDesObjectifsEtDesProfils() {
        // numéros de la liste des courses (COURSES) : 1, 2, 5, 10, 25, 50, 75, 100 %, puis longue et ultra longue
        val courses = listOf(1, 2, 5, 10, 25, 50, 75, 100, CurvePoints.LONGUE, CurvePoints.ULTRA_LONGUE)
        val zoneStick = mapOf("precis" to 4, "equilibre" to 5, "reactif" to 6)
        val zoneGachette = mapOf("precis" to 1, "equilibre" to 2, "reactif" to 3)
        for (j in JEUX_REGLAGE) {
            val os = OBJECTIFS_JEU[j.id]!!; val og = OBJECTIFS_GACHETTES[j.id]!!
            assertTrue("${j.id} : l'intensité de courbe doit rester à 0", j.courbes.all { it == 0 })
            for (sd in 0..1) {
                val obj = if (sd == 0) os.first else os.second
                // exception : le stick droit de F1 (rapports) garde sa zone large et sa sensibilité maximale
                val rapports = j.id == "f1" && sd == 1
                assertEquals("${j.id} stick $sd : zone", if (rapports) 10 else zoneStick[obj], j.zones[sd])
                assertEquals("${j.id} stick $sd : sensibilité", if (rapports) 4 else if (obj == "reactif") 2 else 1, j.sens[sd])
                val objG = if (sd == 0) og.first else og.second
                assertEquals("${j.id} gâchette $sd : zone", zoneGachette[objG], j.zones[2 + sd])
                val action = actionPourJeu(j.id, sd, objG)
                assertEquals("${j.id} gâchette $sd : course", profilGachette(j.id, sd, action)!!.course, courses[j.course[sd]])
            }
            assertTrue("${j.id} : résumé vide", resumeDuJeu(j).length > 40)
        }
    }

    @Test
    fun lesZonesEtLaSensibiliteDesPacksSuiventLObjectif() {
        // plus l'objectif est vif, plus la zone est large, et la sensibilité Réactive est réservée aux sticks vifs
        assertTrue(zoneStickObjectif("precis") < zoneStickObjectif("equilibre"))
        assertTrue(zoneStickObjectif("equilibre") < zoneStickObjectif("reactif"))
        assertTrue(zoneGachetteObjectif("precis") < zoneGachetteObjectif("equilibre"))
        assertTrue(zoneGachetteObjectif("equilibre") < zoneGachetteObjectif("reactif"))
        assertEquals(zoneGachetteObjectif("reactif"), zoneGachetteObjectif("fond"))
        assertEquals(2, sensStickObjectif("reactif"))
        assertEquals(1, sensStickObjectif("equilibre"))
        assertEquals(1, sensStickObjectif("precis"))
        // le réglage de base de chaque jeu suit les mêmes règles que les packs (sauf le stick droit de F1, les rapports)
        for (j in JEUX_REGLAGE) {
            val os = OBJECTIFS_JEU[j.id]!!
            for (sd in 0..1) {
                if (j.id == "f1" && sd == 1) continue
                val obj = if (sd == 0) os.first else os.second
                assertEquals("${j.id} stick $sd : zone", zoneStickObjectif(obj), j.zones[sd])
                assertEquals("${j.id} stick $sd : sensibilité", sensStickObjectif(obj), j.sens[sd])
            }
        }
    }

    @Test
    fun lesProfilsRespectentLOrdreDesObjectifs() {
        val echelle4 = listOf("precis", "equilibre", "reactif", "fond")
        // Hors jeu, puis dans chaque jeu et chaque côté : précis moins vif qu'équilibré, moins qu'un vif, moins qu'un « à fond »
        val groupes = ArrayList<Pair<String, Map<String, List<Double>>>>()
        groupes.add("hors jeu" to ACTIONS_GACHETTE.groupBy({ it.objectif }, { reactivite(profilGachette("", 0, it.id)!!) }))
        for (j in JEUX_REGLAGE) for (side in 0..1) {
            val parObjectif = HashMap<String, MutableList<Double>>()
            for (a in ACTIONS_GACHETTE) {
                if (NOMS_ACTIONS_JEU["${j.id}|$side|${a.id}"] == null) continue
                parObjectif.getOrPut(a.objectif) { ArrayList() }.add(reactivite(profilGachette(j.id, side, a.id)!!))
            }
            groupes.add("${j.id}|$side" to parObjectif)
        }
        for ((nom, parObjectif) in groupes) {
            val presents = echelle4.mapNotNull { o -> parObjectif[o]?.let { o to it } }
            for ((bas, haut) in presents.zipWithNext()) {
                assertTrue("$nom : ${bas.first} (${bas.second.maxOrNull()}) doit être moins vif que ${haut.first} (${haut.second.minOrNull()})",
                    (bas.second.maxOrNull() ?: 0.0) < (haut.second.minOrNull() ?: 1.0))
            }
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
