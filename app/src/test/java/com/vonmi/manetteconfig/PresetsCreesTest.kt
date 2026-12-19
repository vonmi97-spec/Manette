package com.vonmi.manetteconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests des préréglages créés de zéro (PresetsCrees.kt) : chaque jeu a ses trois packs complets, qui utilisent les dix-huit courbes ajoutées à l'appli (quinze courbes d'essai et trois plateaux),
 * dont l'objectif correspond à la vivacité des courbes, et dont chaque règle vise un réglage qui existe.
 */
class PresetsCreesTest {
    private val ajoutees: List<Curve> = Curve.values().filter { it.ordinal >= Curve.ENHANCED.ordinal && it.ordinal <= Curve.PLATEAU_LEGER.ordinal }
    private val courses = listOf(1, 2, 5, 10, 25, 50, 75, 100)

    /** Vivacité d'une ou deux courbes : moyenne de la sortie pour une entrée de 10 à 90 % (0 = très douce, 1 = instantanée). */
    private fun vivacite(formes: List<Curve>): Double = (1..9).map { i -> formes.fold(i / 10f) { v, c -> c.apply(v) }.toDouble() }.average()

    private fun etatsStick(c: StickCree) = listOfNotNull(c.base, c.l2, c.r2, c.autre)

    private fun etatsGachette(c: GachetteCree) = listOfNotNull(c.base, c.autre, c.stickG, c.stickD)

    @Test
    fun chaqueJeuATroisPacksComplets() {
        // Trois packs par jeu, et un quatrième pour F1 (sans ABS ni antipatinage), pour 2K26 (défense) et pour FC 24 (tirs)
        val supplementaires = mapOf("f1" to listOf(AntiBlocage.PACK), "fc24" to listOf(TirsFc24.PACK), "cp2077" to listOf("piratage"), "dav" to listOf("voleur"), "nba2k26" to listOf("shooteur", "finisseur"), "got" to listOf("pierre", "eau", "vent", "lune", "fantome"))
        assertEquals("trois packs par jeu plus les packs spéciaux", JEUX_REGLAGE.size * 3 + supplementaires.values.sumOf { it.size }, PACKS_CREES.size)
        for (j in JEUX_REGLAGE) {
            val attendus = listOf("competitif", "precision", "tournoi") + supplementaires[j.id].orEmpty()
            assertEquals("${j.id} : packs", attendus, PACKS_CREES.filter { it.jeu == j.id }.map { it.id })
        }
        assertEquals(PACKS_CREES.size, PACKS_JEU.size)
        for (p in PACKS_JEU) {
            val nom = "${p.jeu}|${p.id}"
            assertEquals("$nom : stick gauche", "c_${p.id}", p.sg)
            assertEquals("$nom : stick droit", if (p.jeu == "nba2k26") TirInfiniPrecis.REGLAGE else "c_${p.id}", p.sd)
            assertEquals("$nom : L2", "c_${p.id}", p.l2)
            assertEquals("$nom : R2", "c_${p.id}", p.r2)
            for (side in 0..1) assertTrue("$nom : réglage de gâchette $side absent", REGLAGES_GACHETTES.any { it.jeu == p.jeu && it.side == side && it.id == "c_${p.id}" })
        }
    }

    @Test
    fun lesTroisPlateauxMontentToujoursEtOntUnPlateauAuMilieu() {
        for (c in listOf(Curve.PLATEAU_NET, Curve.PLATEAU_MOYEN, Curve.PLATEAU_LEGER)) {
            assertEquals("$c : départ", 0.0, c.apply(0f).toDouble(), 1e-6)
            assertEquals("$c : arrivée", 1.0, c.apply(1f).toDouble(), 1e-6)
            for (i in 0 until 200) assertTrue("$c : décroît en ${i / 200.0}", c.apply((i + 1) / 200f) > c.apply(i / 200f))
            val pente = { x: Float -> (c.apply(x + 0.01f) - c.apply(x - 0.01f)) / 0.02f }
            assertTrue("$c : le milieu doit être plus plat que le départ", pente(0.5f) < pente(0.05f))
            assertTrue("$c : le milieu doit être plus plat que la fin", pente(0.5f) < pente(0.95f))
        }
        val v = listOf(Curve.PLATEAU_NET, Curve.PLATEAU_MOYEN, Curve.PLATEAU_LEGER).map { c -> (1..9).map { i -> c.apply(i / 10f) }.toList() }
        assertTrue("net et moyen se distinguent", (0..8).any { Math.abs(v[0][it] - v[1][it]) > 0.04 })
        assertTrue("moyen et léger se distinguent", (0..8).any { Math.abs(v[1][it] - v[2][it]) > 0.04 })
    }

    @Test
    fun lesPacksUtilisentLesDixHuitCourbesAjoutees() {
        assertEquals(18, ajoutees.size)
        val utilisees = HashSet<Curve>()
        for (p in PACKS_CREES) {
            val nom = "${p.jeu}|${p.id}"
            val formes = listOf(p.sg, p.sd).flatMap { etatsStick(it) }.map { it.formes } + listOf(p.l2, p.r2).flatMap { etatsGachette(it) }.map { it.formes }
            for (f in formes) {
                assertTrue("$nom : une ou deux courbes", f.size in 1..2)
                for (c in f) { assertTrue("$nom : $c n'est pas une courbe ajoutée", c in ajoutees); utilisees.add(c) }
            }
        }
        for (c in ajoutees) assertTrue("$c : jamais utilisée dans un pack", c in utilisees)
    }

    @Test
    fun lObjectifDUnStickVaAvecLaVivaciteDeSesCourbes() {
        for (p in PACKS_CREES) for ((cote, c) in listOf("gauche" to p.sg, "droit" to p.sd)) for (e in etatsStick(c)) {
            val nom = "${p.jeu}|${p.id}|stick $cote"
            assertTrue("$nom : objectif inconnu (${e.objectif})", e.objectif in listOf("precis", "equilibre", "reactif"))
            val v = vivacite(e.formes)
            when (e.objectif) {
                "precis" -> assertTrue("$nom : précis mais trop vif ($v)", v <= 0.40)
                "equilibre" -> assertTrue("$nom : équilibré hors de sa plage ($v)", v in 0.36..0.60)
                else -> assertTrue("$nom : vif mais trop doux ($v)", v >= 0.60)
            }
        }
    }

    @Test
    fun lActionEtLaCourseDUneGachetteVontAvecSesCourbes() {
        for (p in PACKS_CREES) for ((side, c) in listOf(0 to p.l2, 1 to p.r2)) for (e in etatsGachette(c)) {
            val nom = "${p.jeu}|${p.id}|${if (side == 0) "L2" else "R2"}|${e.action}"
            val action = ACTIONS_GACHETTE.firstOrNull { it.id == e.action }
            assertNotNull("$nom : action inconnue", action)
            assertTrue("$nom : action sans nom dans ce jeu", NOMS_ACTIONS_JEU.containsKey("${p.jeu}|$side|${e.action}"))
            assertTrue("$nom : course ${e.course} hors de la liste", e.course in courses)
            // R2 du pack sans ABS ni antipatinage : course courte et courbe très douce, hors de la règle objectif / course (voir AntiBlocageTest)
            if (p.jeu == "f1" && p.id == AntiBlocage.PACK && side == 1) continue
            val v = vivacite(e.formes)
            when (action?.objectif) {
                "reactif" -> assertTrue("$nom : réactif ($v, course ${e.course})", v >= 0.60 && e.course <= 10)
                "fond" -> assertTrue("$nom : à fond ($v, course ${e.course})", v >= 0.60 && e.course <= 2)
                "precis" -> assertTrue("$nom : précis ($v, course ${e.course})", v <= 0.40 && e.course >= 75)
                else -> assertTrue("$nom : équilibré ($v, course ${e.course})", v in 0.36..0.60 && e.course in 25..50)
            }
        }
    }

    @Test
    fun unEtatDeRechangeDiffereDeSaBase() {
        for (p in PACKS_CREES) {
            val nom = "${p.jeu}|${p.id}"
            for (c in listOf(p.sg, p.sd)) for (e in listOfNotNull(c.l2, c.r2, c.autre))
                assertTrue("$nom : état de stick identique à sa base", e.objectif != c.base.objectif || e.formes != c.base.formes)
            for (c in listOf(p.l2, p.r2)) for (e in listOfNotNull(c.autre, c.stickG, c.stickD))
                assertTrue("$nom : état de gâchette identique à sa base", e.action != c.base.action || e.course != c.base.course || e.formes != c.base.formes)
        }
    }

    @Test
    fun lesReglagesDeStickCreesSontCompletsEtSesReglesVisentDesReglagesQuiExistent() {
        val sticks = reglagesSticksCrees()
        assertEquals("noms en double", sticks.size, sticks.map { "${it.jeu}|${it.side}|${it.nom}" }.toSet().size)
        assertEquals("ids en double", sticks.size, sticks.map { "${it.jeu}|${it.side}|${it.id}" }.toSet().size)
        for (r in sticks) {
            val nom = "${r.jeu}|${r.side}|${r.id}"
            assertTrue("$nom : réglage créé de zéro", r.explicite)
            assertNotNull("$nom : courbes", r.formes)
            assertTrue("$nom : nom avec un séparateur interdit", !r.nom.contains(";") && !r.nom.contains("|"))
            assertEquals("$nom : trois règles (L2, R2, autre stick)", 3, r.regles?.size)
            for (cle in r.regles.orEmpty().filter { it.isNotEmpty() }) {
                assertEquals("$nom : règle d'un autre jeu", r.jeu, cle.substringBefore(":"))
                assertTrue("$nom : $cle n'existe pas", sticks.any { it.jeu == r.jeu && it.side == r.side && it.id == cle.substringAfter(":") })
            }
        }
        for (p in PACKS_CREES) for (side in 0..1) {
            val present = sticks.any { it.jeu == p.jeu && it.side == side && it.id == "c_${p.id}" }
            // sauf le stick droit de 2K26, qui est le réglage « tir infiniment précis »
            if (p.jeu == "nba2k26" && side == 1) assertFalse("${p.jeu}|${p.id}|$side", present) else assertTrue("${p.jeu}|${p.id}|$side", present)
        }
    }

    @Test
    fun chaquePackADesFormesDeStickCompletesEtCroissantesAvecLObjectif() {
        assertEquals("deux sticks par pack", PACKS_CREES.size * 2, FORMES_CREES.size)
        for (p in PACKS_CREES) for (side in 0..1) {
            val cle = "${p.jeu}|$side|${p.id}"
            val v = FORMES_CREES[cle]
            assertNotNull("$cle : formes absentes", v)
            assertEquals("$cle : trois formes (précis, équilibré, vif)", 3, v!!.size)
            for (f in v) assertTrue("$cle : forme $f inconnue de la manette", f in 0..2)
            assertTrue("$cle : plus l'objectif est vif, plus la forme s'ouvre", v[0] <= v[1] && v[1] <= v[2])
        }
    }

    @Test
    fun lesFormesSuiventLeRoleDeChaqueStick() {
        // visée : rond partout en précision, jamais plus ouvert que le carré arrondi
        for (j in listOf("swo", "horizon", "cp2077")) {
            assertTrue("$j : visée ronde en précision", FORMES_CREES.getValue("$j|1|precision").all { it == 0 })
            for (pk in listOf("competitif", "precision", "tournoi")) assertTrue("$j|$pk : visée jamais carrée", FORMES_CREES.getValue("$j|1|$pk").all { it <= 1 })
        }
        // les rapports de F1 gardent la forme qu'ils avaient (rond en précis, carré arrondi, carré en vif)
        for (pk in listOf("competitif", "precision", "tournoi")) assertEquals("f1|1|$pk", listOf(0, 1, 2), FORMES_CREES.getValue("f1|1|$pk").toList())
        // déplacement : carré dès qu'il est vif, pour garder toute la force en diagonale (hors direction de F1)
        for (j in JEUX_REGLAGE.map { it.id }.filter { it != "f1" }) for (pk in listOf("competitif", "tournoi")) assertEquals("$j|0|$pk : vif", 2, FORMES_CREES.getValue("$j|0|$pk")[2])
    }

    @Test
    fun chaqueReglageDeStickCreePorteLaFormeDeSonObjectif() {
        for (r in reglagesSticksCrees()) {
            val pack = PACKS_CREES.first { r.jeu == it.jeu && (r.id == "c_${it.id}" || r.id.startsWith("c_${it.id}_")) }.id
            val attendu = FORMES_CREES.getValue("${r.jeu}|${r.side}|$pack")[when (r.base) { "precis" -> 0; "equilibre" -> 1; else -> 2 }]
            assertEquals("${r.jeu}|${r.side}|${r.id}", attendu, r.forme)
        }
    }

    @Test
    fun lesReglagesDeGachetteCreesVisentDesReglagesQuiExistent() {
        val gachettes = reglagesGachettesCrees()
        assertEquals("noms en double", gachettes.size, gachettes.map { "${it.jeu}|${it.side}|${it.nom}" }.toSet().size)
        for (r in gachettes) {
            val nom = "${r.jeu}|${r.side}|${r.id}"
            assertTrue("$nom : réglage créé de zéro", r.explicite)
            assertNotNull("$nom : course et courbes", r.profil)
            assertNull("$nom : pas de variante du préréglage du jeu", r.variante)
            assertTrue("$nom : nom avec un séparateur interdit", !r.nom.contains(";") && !r.nom.contains("|"))
            for (cle in listOfNotNull(r.cleAutre, r.cleStickG, r.cleStickD)) {
                assertEquals("$nom : règle d'un autre jeu", r.jeu, cle.substringBefore(":"))
                assertTrue("$nom : $cle n'existe pas", gachettes.any { it.jeu == r.jeu && it.side == r.side && it.id == cle.substringAfter(":") })
            }
        }
    }

    @Test
    fun uneRegleStickVersGachetteDUnPackCreePousseVersSonEtatEtRevientAElleMeme() {
        for (r in reglagesGachettesCrees()) {
            val jeu = JEUX_REGLAGE.first { it.id == r.jeu }
            for (src in 0..1) {
                val attendu = if (src == 0) r.cleStickG else r.cleStickD
                val res = stickGachetteJeu(jeu, r.side, r, src)
                if (attendu == null) assertNull("${r.jeu}|${r.side}|${r.id}|$src", res)
                else assertEquals("${r.jeu}|${r.side}|${r.id}|$src", attendu to "${r.jeu}:${r.id}", res)
            }
        }
    }

    @Test
    fun lesPacksCreesNeFontJamaisBougerLeStickDroitDeF1() {
        for (p in PACKS_CREES.filter { it.jeu == "f1" }) {
            assertNull("${p.id} : le stick droit de F1 sert aux rapports", p.sd.l2)
            assertNull("${p.id} : le stick droit de F1 sert aux rapports", p.sd.r2)
            assertNull("${p.id} : le stick droit de F1 sert aux rapports", p.sd.autre)
        }
    }

    @Test
    fun r2DeFc24GardeLeDribbleFinPendantUnGesteDansLesPacksVifs() {
        for (id in listOf("competitif", "tournoi")) {
            val r2 = PACKS_CREES.first { it.jeu == "fc24" && it.id == id }.r2
            assertEquals("fc24|$id : dribble fin au stick droit", "accelfin", r2.stickD?.action)
        }
    }
}
