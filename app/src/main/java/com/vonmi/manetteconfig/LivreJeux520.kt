package com.vonmi.manetteconfig

import android.content.Context
import android.view.View
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/*
 * 5.2 : le livre des techniques pour les 10 jeux, à partir des listes de l'appli. Trois sortes de fiches :
 * geste du stick droit et appui de gâchette, que l'appli vérifie à l'entraînement ; le reste (boutons, stick gauche, visée) se coche à la main, car l'appli ne le voit pas.
 * 5.6 : les gestes assez sûrs comptent aussi en jouant, voir Auto560.kt.
 */

/** Un morceau de geste du stick droit : coup dans une direction (rot = 0) ou arc le long du bord. Angles en degrés, 90 = haut, positifs vers la gauche. [face] : direction du stick gauche, s'il est poussé. */
internal class Morceau(val t0: Long, val t1: Long, val angle: Double, val rot: Double, val sommet: Float, val tenu: Long, val face: Double?, val l2: Boolean)

/** Découpe le mouvement du stick droit en morceaux (testée). */
internal class LecteurMorceaux {
    private var t0 = 0L; private var sommet = 0f; private var angleSommet = 0.0; private var an = Double.NaN; private var u = 0.0; private var u0 = 0.0; private var ue = 0.0; private var arcs = 0; private var bordA = 0L; private var bordAngle = 0.0; private var tenu = 0L; private var face: Double? = null; private var l2V = false; private var dernierT = 0L
    private fun ouvrir(t: Long) { t0 = t; sommet = 0f; an = Double.NaN; u = 0.0; u0 = 0.0; ue = 0.0; arcs = 0; bordA = 0L; tenu = 0L; face = null; l2V = false }
    private fun fermer(t: Long): Morceau? { val r = ue - u0; val m = if (abs(r) >= 50.0) Morceau(t0, t, angleSommet, r, sommet, tenu, face, l2V) else if (arcs == 0) Morceau(t0, t, angleSommet, 0.0, sommet, tenu, face, l2V) else null; t0 = 0L; return m }
    fun voir(t: Long, x: Float, y: Float, gx: Float, gy: Float, l2: Boolean): List<Morceau> {
        val a = hypot(x, y); val s = ArrayList<Morceau>(2); if (t - dernierT > 500L) t0 = 0L; dernierT = t
        if (t0 != 0L && a < 0.35f) fermer(t)?.let { s.add(it) }
        if (t0 == 0L) { if (a < 0.45f) return s; ouvrir(t) }
        if (l2) l2V = true; if (face == null && hypot(gx, gy) > 0.5f) face = Math.toDegrees(atan2(gy.toDouble(), gx.toDouble()))
        val n = Math.toDegrees(atan2(y.toDouble(), x.toDouble()))
        if (a > 0.45f) {
            if (!an.isNaN()) { val d = ecart(n, an)
                if (abs(d) > 100.0) { fermer(t)?.let { s.add(it) }; ouvrir(t); if (l2) l2V = true; if (hypot(gx, gy) > 0.5f) face = Math.toDegrees(atan2(gy.toDouble(), gx.toDouble())) }   // passé par le centre entre deux trames
                else u += d }
            an = n
            if (abs(u - u0) > abs(ue - u0)) ue = u
            if (abs(ue - u0) >= 60.0 && abs(u - ue) > 35.0 && (u - ue) * (ue - u0) < 0) { s.add(Morceau(t0, t, angleSommet, ue - u0, sommet, tenu, face, l2V)); arcs++; t0 = t; u0 = ue; ue = u }
        }
        if (a > sommet) { sommet = a; angleSommet = n }
        if (a > 0.85f) { if (bordA == 0L || abs(ecart(n, bordAngle)) > 30.0) { bordA = t; bordAngle = n }; tenu = maxOf(tenu, t - bordA) } else bordA = 0L
        return s
    }
    companion object { fun ecart(a: Double, b: Double) = ((a - b + 540.0) % 360.0 + 360.0) % 360.0 - 180.0 }
}

/** Un appui complet sur une gâchette, au relâchement. [montee] et [descente] : temps entre 15 et 85 % ; [milieu] : temps passé entre 25 et 80 %. */
internal class Appui(val pic: Float, val duree: Long, val montee: Long, val descente: Long, val milieu: Long)
internal class LecteurAppui {
    private var t0 = 0L; private var pic = 0f; private var h = 0L; private var hautA = 0L; private var milieu = 0L; private var pt = 0L
    fun voir(t: Long, v: Float): Appui? {
        val d = (t - pt).coerceIn(0L, 100L); pt = t
        if (t0 == 0L) { if (v < 0.15f) return null; t0 = t; pic = 0f; h = 0L; hautA = 0L; milieu = 0L }
        pic = maxOf(pic, v); if (v >= 0.85f) { if (h == 0L) h = t; hautA = t } else if (v >= 0.7f && h == 0L) hautA = t
        if (v in 0.25f..0.80f) milieu += d
        if (v >= 0.10f) return null
        val a = Appui(pic, t - t0, if (h == 0L) -1L else h - t0, if (hautA == 0L) -1L else t - hautA, milieu); t0 = 0L; return a
    }
}

/** [motif] : vide = à cocher soi-même ; « g:… » = gâchette ([element] 2 ou 3) ; sinon geste du stick droit, voir [Motif]. */
internal class Fiche(val jeu: String, val id: String, val nom: String, val comment: String, val famille: String, val element: Int, val motif: String, val l2: Boolean = false) { val vue: Boolean get() = motif.isNotEmpty() }

/**
 * Geste écrit en morceaux : H avant, B arrière, G et D, S d'un côté ou de l'autre, O l'opposé du morceau d'avant, X n'importe où ; q quart de tour, d demi-tour, t tour complet, r rotation ; « + » = tenu.
 * « ! » devant : directions de l'écran ; sinon, par rapport à la direction où court le joueur (stick gauche), et sans course toutes les orientations vont.
 */
internal object Motif {
    const val ENTRE = 600L; const val TENU = 250L
    fun morceaux(m: String) = m.removePrefix("!").split(" ").filter { it.isNotEmpty() }
    private fun cap(d: String) = DIRS8.indexOf(d).takeIf { it >= 0 }?.let { it * 45.0 }
    private fun unSeul(x: String, e: Morceau, avant: Morceau?, base: Double, tol: Double): Boolean {
        val r = abs(e.rot); val d = x.removeSuffix("+")
        when (d) { "q" -> return r in 55.0..135.0; "d" -> return r in 135.0..240.0; "t" -> return r > 240.0; "r" -> return r >= 55.0 }
        if (r > 0.0 || e.sommet < 0.6f || x.endsWith("+") && e.tenu < TENU) return false
        fun pres(v: Double) = abs(LecteurMorceaux.ecart(e.angle, base + v - 90.0)) <= tol
        return when (d) { "X" -> true; "S" -> pres(0.0) || pres(180.0); "O" -> avant != null && abs(LecteurMorceaux.ecart(e.angle, avant.angle)) >= 145.0; else -> pres(cap(d) ?: return false) }
    }
    private fun suite(m: List<String>, l: List<Morceau>, base: Double, tol: Double) = m.indices.all { i -> (i == 0 || l[i].t0 - l[i - 1].t1 <= ENTRE) && unSeul(m[i], l[i], l.getOrNull(i - 1), base, tol) }
    private fun va(f: Fiche, m: List<String>, l: List<Morceau>): Boolean {
        if (l.size < m.size) return false
        val s = l.takeLast(m.size); if (f.motif.startsWith("!")) return suite(m, s, 90.0, 30.0)
        val face = s.first().face; return if (face != null) suite(m, s, face, 40.0) else (0 until 24).any { suite(m, s, it * 15.0, 30.0) }
    }
    /** "" réussi ; « Continue » en cours de route ; sinon ce qui a été vu à la place (fonction pure, testée). */
    fun juger(f: Fiche, l: List<Morceau>): String {
        val m = morceaux(f.motif); val e = l.last()
        if (va(f, m, l)) return if (f.l2 && l.takeLast(m.size).any { !it.l2 }) "Bon geste, mais tiens L2 pendant." else ""
        for (k in m.size - 1 downTo 1) if (va(f, m.take(k), l)) return Livre.ETAPE + dit(m[k])
        if (e.rot == 0.0 && e.sommet < 0.6f) return "Trop court : pousse jusqu'au bord."
        if (e.rot != 0.0 && m.none { it in listOf("q", "d", "t", "r") }) return "J'ai vu un arc de ${abs(e.rot).toInt()} degrés : repasse par le centre."
        if (e.rot != 0.0) return "J'ai vu un arc de ${abs(e.rot).toInt()} degrés. ${attendu(m)}"
        return "J'ai vu ${if (e.tenu >= TENU) "un coup tenu" else "un petit coup"} vers ${NOMS_DIRS8[LecteurGestes.dir8(Math.cos(Math.toRadians(e.angle)).toFloat(), Math.sin(Math.toRadians(e.angle)).toFloat())]}. ${attendu(m)}"
    }
    private fun attendu(m: List<String>) = "Attendu : ${m.joinToString(", puis ") { dit(it) }}."
    fun dit(x: String): String { val s = when (x.removeSuffix("+")) { "q" -> "un quart de tour (90 degrés)"; "d" -> "un demi-tour (180 degrés)"; "t" -> "un tour complet"; "r" -> "une rotation"; "S" -> "un côté"; "O" -> "le côté opposé"; "X" -> "une direction"; "H" -> "haut"; "B" -> "bas"; else -> NOMS_DIRS8[x.removeSuffix("+")] ?: x }; return if (x.endsWith("+")) "$s, tenu" else s }
    fun dessin(m: String) = morceaux(m).joinToString("  puis  ") { x -> when (x.removeSuffix("+")) { "q" -> "◜ quart de tour"; "d" -> "◠ demi-tour"; "t" -> "⟳ tour complet"; "r" -> "⟳ rotation"; "S" -> "← ou →"; "O" -> "l'opposé"; "X" -> "✥"; "H" -> "↑"; "B" -> "↓"; "G" -> "←"; "D" -> "→"; "HG" -> "↖"; "HD" -> "↗"; "BG" -> "↙"; "BD" -> "↘"; else -> x } + if (x.endsWith("+")) " (tiens)" else "" }

    /** "" réussi, sinon pourquoi (fonction pure, testée). */
    fun gachette(m: String, a: Appui): String = when (m) {
        "tenir" -> if (a.duree < 500L) "Garde-la plus longtemps : ${a.duree} ms, vise 500." else if (a.pic < 0.6f) "Enfonce-la plus : ${pc(a.pic)} %." else ""
        "ecraser" -> if (a.montee < 0) "Va jusqu'au bout : ${pc(a.pic)} %." else if (a.montee > 90L) "Écrase plus vite : ${a.montee} ms, vise moins de 90." else ""
        "fort" -> if (a.montee < 0) "Va jusqu'au bout : ${pc(a.pic)} %." else if (a.montee > 200L) "Freine plus franchement : ${a.montee} ms, vise moins de 200." else ""
        "doser" -> if (a.milieu < 400L) "Reste au milieu de la course : ${a.milieu} ms, vise 400." else ""
        "degressif" -> if (a.descente < 0) "Appuie d'abord fort : ${pc(a.pic)} %, vise 70." else if (a.descente < 350L) "Relâche plus doucement : ${a.descente} ms, vise 350." else ""
        else -> if (a.pic < 0.5f) "Enfonce-la plus : ${pc(a.pic)} %." else if (a.duree > 600L) "Relâche plus vite : ${a.duree} ms, un appui bref suffit." else ""
    }
    private fun pc(v: Float) = Math.round(v * 100)
    fun gachetteDite(m: String) = when (m) { "tenir" -> "Enfonce-la et tiens au moins une demi-seconde."; "ecraser" -> "Écrase-la d'un coup jusqu'au bout."; "fort" -> "Enfonce-la vite et jusqu'au bout."; "doser" -> "Reste au milieu de la course au moins 0,4 seconde."; "degressif" -> "Appuie fort, puis relâche doucement."; else -> "Un appui bref." }
}

internal object LivreJeux {
    /** Gestes de FC 24, d'après la commande écrite dans GestesFc24. L1 et R1 ne sont pas vus par l'appli. */
    val GESTES = mapOf("feintecorps" to "S", "feinteavant" to "B B", "rateau" to "H S", "passement" to "q", "passementinv" to "q", "roulette" to "t", "talonnade" to "H B", "arcenciel" to "B H+ H", "elastico" to "d", "elasticoinv" to "d", "stopgo" to "B H", "croqueta" to "S+",
        "rateauroulette" to "H B", "hocuspocus" to "d d", "rateauarriere" to "B S", "pivot" to "H S", "rateauxrapides" to "B+", "sombrero" to "H H B", "pichenette" to "H+", "petitpont" to "X", "arcencielsimple" to "B H", "doubletalonnade" to "H B H B", "petitspontsintuitifs" to "X", "rateauarrierecrochet" to "B+",
        "pivotgauche" to "r", "feintedepart" to "d", "roulette3temps" to "B S", "roulettetalon" to "B S", "arcencielintuitif" to "B H", "roulettecrochetsticks" to "S+", "elasticol2" to "d", "pichenetterotation" to "H D", "toupie" to "H G", "feintetalonnade" to "S O", "feinterateau" to "S+ O", "roulettefeintecrochet" to "H S",
        "rateautalonnade" to "S+ H", "talonnaderotation" to "H B", "changementdirection" to "H S", "tripleflipflap" to "q d", "tourdumonde" to "t", "flipflapair" to "D G", "flipflapairinv" to "G D", "tautourmonde" to "t H")
    private val FLECHES = mapOf("↑" to "H", "↓" to "B", "←" to "G", "→" to "D", "↖" to "HG", "↗" to "HD", "↙" to "BG", "↘" to "BD")
    /** Techniques du stick droit déjà dans [LIVRE_NBA], avec leur geste vérifié en jouant. */
    private val DEJA = setOf("nba_sizeup", "nba_inandout", "nba_hesitation", "nba_hesitationdeg", "nba_crossover", "nba_combobreakdown", "nba_crossjambes", "nba_crossseparation", "nba_dansledos", "nba_stepback", "nba_stepbackcross", "nba_renverse", "nba_semirenverse", "nba_renverseposte", "nba_renverseposte2", "nba_retourner", "nba_feintepenetration", "nba_feinterenverse", "nba_stepaway", "nba_eviterinterception", "nba_eurostepdir",
        "tir_flotteur", "tir_layup", "tir_dunk", "tir_crochet", "tir_eurostep", "tir_hopstep", "tir_spin", "tir_hesitation", "tir_eurostepdiag", "tir_hopstepdiag", "tir_poste", "tir_fadeposte", "tir_scoop", "tir_stepthrough", "tir_signature", "tir_dunk2mains", "tir_dunkmain", "tir_brasroule")
    /** Réglages de courbe, pas des techniques à apprendre. */
    private val REGLAGES = setOf("tir_layupdiag", "tir_stepbackdiag", "tir_fadeawaydiag", "tir_arcencielplus", "tir_flotteurarc", "tir_layuparc", "tir_ultraprecis", "tir_timing", "tir_doublepas")

    private fun couper(s: String): Pair<String, String> { val i = s.indexOf(" ("); return if (i > 0 && s.trimEnd().endsWith(")")) s.substring(0, i) to s.substring(i + 2).trimEnd().removeSuffix(")") else if (" : " in s) s.substringBefore(" : ") to s.substringAfter(" : ") else s to "" }
    private fun motifGachette(t: TechniqueJeu): String { val m = t.nom.lowercase()
        return if (" + " in m && "stick droit" !in m || "combo" in m) "" else "g:" + if ("moindre appui" in m) "appui" else when (t.base) { "visee", "accel", "sprint" -> "tenir"; "accelfin" -> "doser"; "accelmax" -> "ecraser"; "frein" -> "fort"; "freinfin" -> "degressif"; else -> if ("maintenir" in m) "tenir" else "appui" } }
    private val ELEMENTS = listOf("Stick gauche et boutons", "Stick droit", "Gâchette L2", "Gâchette R2")

    val FICHES: List<Fiche> by lazy {
        val l = ArrayList<Fiche>()
        for ((id, s) in GestesFc24.GESTES) { val (n, c) = s.substringBefore(" : ") to s.substringAfter(" : "); l.add(Fiche("fc24", id, n, c, "Gestes techniques", 1, GESTES.getValue(id.removePrefix("geste_")), "L2" in c)) }
        for (t in TirsFc24.TECHNIQUES) { val (n, c) = couper(t.nom); l.add(Fiche("fc24", t.id, n, c, "Tirs", 1, "")) }
        for (a in ActionsFc24.ACTIONS) { val (n, c) = couper(a.nom); l.add(Fiche("fc24", a.id, n, c, "Jouer avec les coéquipiers", 1, "")) }
        for (t in TECHNIQUES_JEUX) { val (n, c) = couper(t.nom); val f = FLECHES.entries.filter { it.key in t.nom }
            l.add(Fiche(t.jeu, "${t.element}_${t.id}", n, c, ELEMENTS[t.element], t.element, if (t.element >= 2) motifGachette(t) else if (t.element == 1 && f.size == 1) "!" + f[0].value else if (t.element == 1 && f.map { it.value }.toSet() == setOf("G", "D")) "!S" else "")) }
        for (t in TechniquesWoLong.TOUTES) l.add(Fiche("wolong", "c_" + CorrespondanceJeu.normaliser(t.nom.substringBefore(" : ")).replace(' ', '_'), t.nom.substringBefore(" : "), t.touches + (if (" : " in t.nom) " · " + t.nom.substringAfter(" : ") else ""), t.groupe, 0, ""))   // 13.8
        for ((side, x) in listOf(0 to Techniques2K26.GAUCHE, 1 to Techniques2K26.DROIT)) for ((id, nom, fam) in x) if (id !in DEJA) { val (n, c) = couper(nom); l.add(Fiche("nba2k26", id, n, c, when (fam) { "triple" -> "Triple menace"; "poste" -> "Au poste"; "contre", "defense", "defensevive" -> "Défense"; "dribble" -> "Autres dribbles"; else -> "Déplacements et jeu sans ballon" }, side, "")) }
        for ((id, nom) in TirInfiniPrecis.TECHNIQUES) if (id !in DEJA && id !in REGLAGES) { val (n, c) = couper(nom); l.add(Fiche("nba2k26", id, n, c, "Autres tirs et feintes", 1, "")) }
        l
    }
    fun du(jeu: String) = FICHES.filter { it.jeu == jeu }
    const val ACQUIS = 5
    var jeu: String? = null; var exercice: Fiche? = null; var essais = 0; var reussis = 0; var message = ""; var vue: android.widget.TextView? = null
    var lecteur = LecteurMorceaux(); val vus = ArrayList<Morceau>(); var appuis = Array(2) { LecteurAppui() }
    fun fermer() { exercice = null; vue = null; vus.clear() }
    fun texte() = "${message.ifEmpty { "À toi : fais le geste." }}\n\nRéussis : $reussis sur $essais essais"
}

private fun MainActivity.etatP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun cleFiche(f: Fiche) = "fiche_${f.jeu}_${f.id}"
internal fun MainActivity.ficheFaite(f: Fiche): Int = etatP().getInt(cleFiche(f), 0)
/** Techniques acquises et total du livre d'un jeu. */
internal fun MainActivity.avanceLivre(jeu: String): Pair<Int, Int> { val l = LivreJeux.du(jeu); val c = comptesLivre(); val nba = jeu == "nba2k26"
    return (l.count { ficheFaite(it) >= LivreJeux.ACQUIS } + if (nba) LIVRE_NBA.count { Livre.fait(it, c) >= 3 } else 0) to (l.size + if (nba) LIVRE_NBA.size else 0) }

private fun MainActivity.resultatFiche(f: Fiche, r: String) {
    val l = LivreJeux
    if (r.startsWith(Livre.ETAPE)) { l.message = r; l.vue?.text = l.texte(); return }
    l.essais++; if (r.isEmpty()) { l.reussis++; l.vus.clear(); val n = ficheFaite(f) + 1; etatP().edit().putInt(cleFiche(f), n.coerceAtMost(999)).apply(); l.message = if (n >= LivreJeux.ACQUIS) "Acquis ! Bien joué." else "Réussi !" } else l.message = r
    l.vue?.text = l.texte(); if (r.isEmpty() && etatP().getBoolean("voixLivre", false)) crier("Bon", essai = true)
}
/** À chaque trame des sticks. */
internal fun MainActivity.suiviFiche(gx: Float, gy: Float, x: Float, y: Float) {
    val f = LivreJeux.exercice ?: return; if (f.element >= 2 || !f.vue) return
    for (m in LivreJeux.lecteur.voir(System.currentTimeMillis(), x, y, gx, gy, gachetteVal[0] > 0.2f)) { val v = LivreJeux.vus; v.add(m); while (v.size > 6) v.removeAt(0); resultatFiche(f, Motif.juger(f, v)); if (LivreJeux.exercice == null) return }
}
/** À chaque trame des gâchettes. */
internal fun MainActivity.suiviFicheGachette() {
    val f = LivreJeux.exercice ?: return; if (f.element < 2 || !f.vue) return
    LivreJeux.appuis[f.element - 2].voir(System.currentTimeMillis(), gachetteVal[f.element - 2])?.let { resultatFiche(f, Motif.gachette(f.motif.removePrefix("g:"), it)) }
}

internal fun MainActivity.ouvrirFiche(f: Fiche) { val l = LivreJeux; if (f.vue && !scuf.ready) toast("Connecte la manette pour que je voie ton geste"); l.exercice = f; l.essais = 0; l.reussis = 0; l.message = ""; l.vus.clear(); l.lecteur = LecteurMorceaux(); l.appuis = Array(2) { LecteurAppui() }; showTab(ONGLET_LIVRE) }

internal fun MainActivity.buildFiche(f: Fiche) {
    val l = LivreJeux; val v = arrayListOf<View>(title("📕 ${f.nom}"))
    if (f.comment.isNotEmpty()) v.add(texte(f.comment.replaceFirstChar { it.uppercase() }, 15f, ACCENT))
    if (!f.vue) {
        v.add(body("Je ne vois pas cette technique : elle passe par un bouton, une visée ou un déplacement. Essaie-la dans le jeu et coche-la toi-même."))
        v.add(switchRow("Je sais la faire", ficheFaite(f) >= LivreJeux.ACQUIS) { c -> etatP().edit().putInt(cleFiche(f), if (c) LivreJeux.ACQUIS else 0).apply() })
    } else {
        if (f.element >= 2) v.add(body(Motif.gachetteDite(f.motif.removePrefix("g:")))) else v.add(texte(Motif.dessin(f.motif), 24f, TEXT, true))
        val t = texte(l.texte(), 16f, TEXT); l.vue = t; v.add(t)
        val notes = arrayListOf<String>()
        if (f.jeu == "fc24" && f.element == 1) notes.add("↑ = la direction où court ton joueur. À l'arrêt, je n'en tiens pas compte.")
        if (listOf("L1", "R1").any { it in f.comment }) notes.add("Pense à ${listOf("L1", "R1").filter { it in f.comment }.joinToString(" et ")} : je ne vois pas ces boutons.")
        if ("inverse" in f.nom.lowercase() || f.motif == "q" || f.motif == "d") notes.add("Je mesure la longueur de l'arc, pas son sens.")
        notes.add("Je juge ton geste, pas ce que fait le jeu ni si c'était le bon moment."); v.add(body(notes.joinToString("\n")).apply { maxLines = 12; setOnClickListener(null) })
        v.add(body(if (CocheAuto.possible(f)) "Elle se coche aussi toute seule quand tu joues." else "Elle ne se coche qu'ici : en jouant, ce geste ressemble trop à autre chose."))   // 5.6
        v.add(switchRow("Me dire « bon » à voix haute", etatP().getBoolean("voixLivre", false)) { c -> etatP().edit().putBoolean("voixLivre", c).apply() })
    }
    v.add(button("Terminer") { l.fermer(); rebuildKeepScroll() }); content.addView(card(*v.toTypedArray()))
}

internal fun MainActivity.jeuDuLivre(): JeuReglage = JEUX_REGLAGE.firstOrNull { it.id == LivreJeux.jeu } ?: JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) } ?: JEUX_REGLAGE.first { it.id == "nba2k26" }
internal fun MainActivity.boutonAutreLivre() = button("Ouvrir le livre d'un autre jeu") {
    dialogue().setTitle("Quel jeu ?").setItems(JEUX_REGLAGE.map { g -> val (a, n) = avanceLivre(g.id); "${g.emoji} ${g.nom} — $a sur $n" }.toTypedArray()) { _, i -> LivreJeux.jeu = JEUX_REGLAGE[i].id; showTab(ONGLET_LIVRE) }.show() }

/** Les fiches d'un jeu, par famille. */
internal fun MainActivity.famillesFiches(jeu: String) {
    for ((fam, t) in LivreJeux.du(jeu).groupBy { it.famille }) { val v = arrayListOf<View>(title("$fam — ${t.count { ficheFaite(it) >= LivreJeux.ACQUIS }} sur ${t.size}"))
        for (f in t) { val n = ficheFaite(f)
            v.add(texte("${if (n >= LivreJeux.ACQUIS) "✅" else if (n > 0) "🔸" else "⬜"}  ${f.nom}${if (f.vue) "  🎯" else ""}", 15f, TEXT).apply { setPadding(0, dp(9), 0, 0); setOnClickListener { ouvrirFiche(f) } })
            if (f.comment.isNotEmpty()) v.add(body(f.comment.replaceFirstChar { it.uppercase() } + ".").apply { setOnClickListener { ouvrirFiche(f) } }) }
        content.addView(card(*v.toTypedArray())) }
}
internal fun MainActivity.buildLivreJeu(g: JeuReglage) {
    sauverCoches()
    val l = LivreJeux.du(g.id); val (a, n) = avanceLivre(g.id); val vues = l.filter { it.vue }
    content.addView(card(title("📕 ${g.nom} — $a sur $n"), body("🎯 ${vues.size} techniques que je vérifie : 5 réussites, à l'entraînement ou en jouant, et c'est ✅ tout seul. Les autres se cochent avec un trophée lié, ou par toi-même." + (dernieresCoches(g.id).takeIf { it.isNotEmpty() }?.let { "\n\nCochées toutes seules : ${it.joinToString(", ")}." } ?: "")),
        button("Me proposer une technique à apprendre") { ouvrirFiche(l.filter { ficheFaite(it) < LivreJeux.ACQUIS }.let { r -> r.filter { it.vue }.ifEmpty { r } }.ifEmpty { l }.random()) }, boutonAutreLivre()))
    famillesFiches(g.id)
}
