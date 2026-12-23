package com.vonmi.manetteconfig

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot

/*
 * 5.0 : le livre des techniques (NBA 2K26). Chaque technique au stick droit avec son geste, le nombre de fois où le pouce l'a fait, et un entraînement qui dit pourquoi un geste rate.
 * Commandes relevées sur le guide NBA 2K26 de nba2klab.com (23/12/2026), données pour un ballon en main droite ; en main gauche, gauche et droite s'inversent.
 * L'appli voit le geste et les gâchettes, pas la main du ballon, ni les boutons, ni ce que le jeu a joué : une coche veut dire « geste fait ».
 */
internal const val ONGLET_LIVRE = 23
internal val DIRS8 = listOf("D", "HD", "H", "HG", "G", "BG", "B", "BD")
internal val NOMS_DIRS8 = mapOf("D" to "droite", "HD" to "haut-droite", "H" to "haut", "HG" to "haut-gauche", "G" to "gauche", "BG" to "bas-gauche", "B" to "bas", "BD" to "bas-droite")
internal fun miroirDir(d: String) = d.map { if (it == 'D') 'G' else if (it == 'G') 'D' else it }.joinToString("")

/** type : T rapide, M tenu, R tour, Q quart de tour, RM et QM les mêmes puis tenus, C trop court. */
internal class Geste(val t: Long, val type: String, val dir: String, val gachettes: String, val sommet: Float, val sortie: Float, val tenu: Int, val angle: Int) { val cle: String get() = "$type|$dir|$gachettes" }

/** Reconnaît chaque geste du stick droit, y positif vers le haut (testée). */
internal class LecteurGestes {
    private var debut = 0L; private var m = 0f; private var mx = 0f; private var my = 0f; private var haut = 0L; private var fin = 0L; private var hx = 0f; private var hy = 0f; private var rot = 0.0; private var an = Double.NaN; private var g = ""; private var so = 0f; private var pt = 0L
    fun voir(t: Long, x: Float, y: Float, sortie: Float, l2: Boolean, r2: Boolean): Geste? {
        val a = hypot(x, y); if (t - pt > 1500L) debut = 0L; pt = t
        if (debut == 0L) { if (a <= 0.30f) return null; debut = t; m = 0f; haut = 0L; rot = 0.0; an = Double.NaN; so = 0f; g = (if (l2) "L" else "") + (if (r2) "R" else "") }
        if (a > m) { m = a; mx = x; my = y }; so = maxOf(so, sortie)
        if (a > 0.5f) { val n = Math.toDegrees(Math.atan2(y.toDouble(), x.toDouble())); if (!an.isNaN()) rot += ((n - an + 540.0) % 360.0) - 180.0; an = n }
        if (a > 0.95f) { if (haut == 0L) haut = t; fin = t; hx = x; hy = y }
        if (a >= 0.20f) return null
        val tenu = if (haut != 0L) (fin - haut).toInt() else 0; val r = abs(rot); val d = debut; debut = 0L
        val lent = tenu >= TENU_MS; val dir = if (r >= QUART) "" else if (lent) dir8(hx, hy) else dir8(mx, my)
        val type = if (m < COURT) "C" else (if (r >= TOUR) "R" else if (r >= QUART) "Q" else "") + (if (lent) "M" else if (r < QUART) "T" else "")
        return Geste(d, type, dir, g, m, so, tenu, r.toInt())
    }
    companion object { const val TENU_MS = 230; const val COURT = 0.60f; const val QUART = 65.0; const val TOUR = 200.0
        fun dir8(x: Float, y: Float) = DIRS8[Math.floorMod(Math.round(Math.toDegrees(Math.atan2(y.toDouble(), x.toDouble())) / 45.0).toInt(), 8)] }
}

/** dirs : directions acceptées, ballon en main droite ; type « 2 » : deux gestes rapides de suite. */
internal class Technique500(val id: String, val nom: String, val famille: String, val type: String, val dirs: String, val gachettes: String, val quand: String)
internal val LIVRE_NBA = listOf(
    Technique500("hesi", "Hésitation", "Dribbles", "T", "D", "", "Côté du ballon"),
    Technique500("inout", "Aller-retour (in and out)", "Dribbles", "T", "HD", "", "Fausse feinte de crossover"),
    Technique500("cross", "Crossover", "Dribbles", "T", "HG", "", "Change le ballon de main"),
    Technique500("jambes", "Entre les jambes", "Dribbles", "T", "G", "", "Côté opposé au ballon"),
    Technique500("dos", "Dans le dos", "Dribbles", "T", "BG", "", "Protège du défenseur collé"),
    Technique500("stepback", "Stepback", "Dribbles", "T", "B", "", "Recule pour créer de l'espace"),
    Technique500("sizeup", "Size-up", "Dribbles", "T", "H", "", "Plusieurs fois de suite, en rythme"),
    Technique500("combo", "Combo signature", "Dribbles", "2", "H", "", "En montant le ballon"),
    Technique500("spin", "Spin", "Dribbles", "R", "", "", "Tour complet puis relâche"),
    Technique500("demispin", "Demi-spin", "Dribbles", "Q", "", "", "Quart de cercle : du côté vers le haut"),
    Technique500("hesiR", "Hésitation échappée", "Dribbles avec R2", "T", "D", "R", "Pour partir en vitesse"),
    Technique500("crossR", "Crossover échappé", "Dribbles avec R2", "T", "HG,G", "R", "À l'arrêt, puis explosion"),
    Technique500("stepbackR", "Stepback crossover", "Dribbles avec R2", "T", "B", "R", "Recule en changeant de main"),
    Technique500("breakdown", "Combo breakdown", "Dribbles avec R2", "T", "H", "R", "Enchaînement automatique"),
    Technique500("tir", "Tir, ou flotteur en pénétrant", "Tirs et paniers", "M", "B", "", "Tiens, puis relâche"),
    Technique500("goto", "Tir signature, ou layup", "Tirs et paniers", "M", "H", "", "Tir : stick gauche lâché. Layup : en pénétrant"),
    Technique500("scoop", "Layup en cuillère", "Tirs et paniers", "M", "D", "", "En pénétrant, du côté choisi"),
    Technique500("spinP", "Spin vers le panier", "Tirs et paniers", "RM", "", "", "En pénétrant : tour puis tiens"),
    Technique500("demiP", "Demi-spin vers le panier", "Tirs et paniers", "QM", "", "", "En pénétrant : quart de cercle puis tiens"),
    Technique500("hop", "Hop step", "Tirs et paniers", "TM", "BD,BG", "R", "En pénétrant"),
    Technique500("dunk2", "Dunk à deux mains", "Dunks", "M", "H", "R", "Près du panier"),
    Technique500("dunk1", "Dunk à une main", "Dunks", "M", "D", "R", "Le côté choisit la main"),
    Technique500("dunkS", "Skill dunk", "Dunks", "M", "B", "R", "Suis ensuite la jauge du jeu"),
    Technique500("spinL", "Spin du poste", "Poste (L2)", "R", "", "L", "Autour de l'épaule du défenseur"),
    Technique500("face", "Se remettre face au panier", "Poste (L2)", "T", "H", "L", ""),
    Technique500("protege", "Protéger le ballon", "Poste (L2)", "T", "B", "L", "Contre une interception"),
    Technique500("crochet", "Crochet", "Poste (L2)", "M", "HD", "L", "Stick gauche lâché"),
    Technique500("fade", "Fadeaway du poste", "Poste (L2)", "M", "D", "L", "À l'opposé du panier"),
    Technique500("gotoL", "Tir signature du poste", "Poste (L2)", "M", "H", "L", "Stick gauche lâché"),
    Technique500("feinteLR", "Feinte de départ ou de spin", "Poste (L2 + R2)", "T", "D", "LR", "Vers une épaule"),
    Technique500("stepaway", "Step-away", "Poste (L2 + R2)", "T", "B", "LR", "S'écarte du défenseur"),
    Technique500("shimC", "Crochet avec shimmy", "Poste (L2 + R2)", "M", "HD", "LR", ""),
    Technique500("shimF", "Fadeaway avec shimmy", "Poste (L2 + R2)", "M", "D", "LR", ""))

internal object Livre {
    /** Directions acceptées, ballon dans une main ou dans l'autre (fonction pure, testée). */
    fun directions(k: Technique500): Set<String> = k.dirs.split(",").filter { it.isNotEmpty() }.flatMap { listOf(it, miroirDir(it)) }.toSet()
    private fun types(k: Technique500) = when (k.type) { "2" -> listOf("2"); "TM" -> listOf("T", "M"); else -> listOf(k.type) }
    fun fait(k: Technique500, c: Map<String, Int>): Int = c.entries.sumOf { (cle, n) -> val p = cle.split("|"); if (p.size == 3 && p[0] in types(k) && p[2] == k.gachettes && (k.dirs.isEmpty() || p[1] in directions(k))) n else 0 }
    fun gachettesDites(g: String) = when (g) { "" -> "aucune gâchette"; "L" -> "L2 tenue"; "R" -> "R2 tenue"; else -> "L2 et R2 tenues" }
    fun gesteDit(k: Technique500): String { val d = k.dirs.split(",").filter { it.isNotEmpty() }.joinToString(" ou ") { NOMS_DIRS8.getValue(it) }
        return (if (k.gachettes.isEmpty()) "" else gachettesDites(k.gachettes) + " + ") + when (k.type) { "T" -> "petit coup $d"; "2" -> "deux petits coups $d"; "M" -> "$d, et tiens"; "TM" -> "stick $d"; "R" -> "fais un tour, puis relâche"; "Q" -> "un quart de cercle du côté vers le haut, puis relâche"; "RM" -> "fais un tour, puis tiens"; else -> "un quart de cercle du côté vers le haut, puis tiens" } }

    /** Pourquoi ce geste n'est pas la technique demandée ; null s'il est bon (fonction pure, testée). [sortieLue] : la manette donne bien ce que reçoit le jeu. */
    fun erreur(k: Technique500, g: Geste, sortieLue: Boolean, precedent: Geste? = null): String? {
        if (g.type == "C") return "Trop court : pousse jusqu'au bord."
        if (g.gachettes != k.gachettes) return if (k.gachettes.isEmpty()) "Lâche ${if (g.gachettes == "L") "L2" else if (g.gachettes == "R") "R2" else "L2 et R2"} avant le geste." else "Il faut ${gachettesDites(k.gachettes)} avant de bouger le stick."
        val tour = k.type.startsWith("R") || k.type.startsWith("Q"); val tourne = g.type.startsWith("R") || g.type.startsWith("Q")
        if (tour) { if (k.type.startsWith("R") && !g.type.startsWith("R")) return "Tourne plus : ${g.angle} degrés, il en faut 200."
            if (k.type.startsWith("Q") && g.type.startsWith("R")) return "Tourne moins : un quart de cercle suffit (${g.angle} degrés)."; if (!tourne) return "Dessine l'arc le long du bord : ${g.angle} degrés seulement."
            if (k.type.endsWith("M") && !g.type.endsWith("M")) return "Bon tour, mais garde le stick au bord à la fin."; if (!k.type.endsWith("M") && g.type.endsWith("M")) return "Bon tour, mais relâche tout de suite." }
        else { if (tourne) return "Va tout droit, sans tourner."
            if (g.dir !in directions(k)) return "Parti vers ${NOMS_DIRS8[g.dir]} : vise ${k.dirs.split(",").joinToString(" ou ") { NOMS_DIRS8.getValue(it) }}, ou l'opposé si le ballon est à gauche."
            if ((k.type == "T" || k.type == "2") && g.type == "M") return "Relâche plus vite : tenu ${g.tenu} ms au bord."; if (k.type == "M" && g.type == "T") return "Garde le stick au bord plus longtemps."
            if (k.type == "2" && (precedent == null || precedent.type != "T" || precedent.dir != g.dir || g.t - precedent.t > DOUBLE_MS)) return "Un de plus, tout de suite : il en faut deux de suite." }
        if (sortieLue && g.sortie < 0.5f) return "Ton geste est bon, mais ta courbe l'a étouffé."
        return null
    }
    const val DOUBLE_MS = 450L
    fun lire(s: String?): MutableMap<String, Int> = LinkedHashMap<String, Int>().also { m -> for (e in s.orEmpty().split(";")) { val p = e.split("="); val n = p.getOrNull(1)?.toIntOrNull(); if (p.size == 2 && n != null && n > 0 && p[0].count { it == '|' } == 2) m[p[0]] = n } }
    fun ecrire(m: Map<String, Int>) = m.entries.joinToString(";") { "${it.key}=${it.value}" }

    var lecteur = LecteurGestes(); var comptes: MutableMap<String, Int>? = null; var dernier: Geste? = null; var sortieLue = false; var sauveA = 0L; var actif = false; var luA = 0L; var etouffes = 0
    var exercice: Technique500? = null; var reussis = 0; var essais = 0; var message = ""; var vue: android.widget.TextView? = null
}

internal fun MainActivity.comptesLivre(): MutableMap<String, Int> = Livre.comptes ?: Livre.lire(getSharedPreferences("etat", Context.MODE_PRIVATE).getString("livre_nba2k26", null)).also { Livre.comptes = it }

/** À chaque trame des sticks. */
internal fun MainActivity.suiviLivre(x: Float, y: Float, sortie: Float) {
    val l = Livre; val t = System.currentTimeMillis(); if (t - l.luA > 2000L) { l.luA = t; l.actif = jeuAnticipation().startsWith("nba2k26") }
    if (!l.actif) return
    if (sortie > 0.5f) l.sortieLue = true
    val g = l.lecteur.voir(t, x, y, sortie, gachetteVal[0] > 0.2f, gachetteVal[1] > 0.2f) ?: return
    val avant = l.dernier; l.dernier = g
    val ex = l.exercice
    if (ex != null) {   // l'entraînement ne compte pas comme du jeu
        l.essais++; val e = Livre.erreur(ex, g, l.sortieLue, avant); if (e == null) l.reussis++; l.message = e ?: if (l.reussis >= 5) "Acquis ! ${l.reussis} réussis." else "Réussi !"
        l.vue?.text = texteExercice(); if (getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("voixLivre", false)) crier(if (e == null) "Bon" else e.substringBefore(":").substringBefore(",").trim().removeSuffix("."), essai = true); return
    }
    if (g.type == "C") return
    val c = comptesLivre(); c[g.cle] = (c[g.cle] ?: 0) + 1; if (l.sortieLue && g.sortie < 0.5f) l.etouffes++
    if (avant != null && avant.type == "T" && g.type == "T" && avant.dir == g.dir && avant.gachettes == g.gachettes && g.t - avant.t <= Livre.DOUBLE_MS) { val k = "2|${g.dir}|${g.gachettes}"; c[k] = (c[k] ?: 0) + 1 }
    if (t - l.sauveA > 20_000L) { l.sauveA = t; getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("livre_nba2k26", Livre.ecrire(c)).apply() }
}
private fun texteExercice() = "${Livre.message.ifEmpty { "À toi : fais le geste." }}\n\nRéussis : ${Livre.reussis} sur ${Livre.essais} essais"

/** Dessin du geste : le bord du stick et le trajet du pouce, ballon en main droite. */
internal class DessinGeste(c: Context, private val k: Technique500) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }; private val r = RectF(); private val d = Path()
    override fun onDraw(c: Canvas) {
        val x = width / 2f; val y = height / 2f; val q = minOf(width, height) * 0.38f; p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = 0x55FFFFFF; c.drawCircle(x, y, q, p); p.color = ACCENT; p.strokeWidth = q * 0.13f
        fun pointe(px: Float, py: Float, a: Double) { p.style = Paint.Style.FILL; val s = q * 0.30f; d.reset(); d.moveTo(px + (s * Math.cos(a)).toFloat(), py + (s * Math.sin(a)).toFloat()); for (z in listOf(2.4, -2.4)) d.lineTo(px + (s * Math.cos(a + z)).toFloat(), py + (s * Math.sin(a + z)).toFloat()); d.close(); c.drawPath(d, p) }
        if (k.type.startsWith("R") || k.type.startsWith("Q")) { val balaye = if (k.type.startsWith("R")) 320f else -90f; val r0 = q * 0.82f; r.set(x - r0, y - r0, x + r0, y + r0); c.drawArc(r, 0f, balaye, false, p); val a = Math.toRadians(balaye.toDouble()); pointe(x + (r0 * Math.cos(a)).toFloat(), y + (r0 * Math.sin(a)).toFloat(), a + if (balaye > 0) Math.PI / 2 else -Math.PI / 2) }
        else for (s in k.dirs.split(",")) { val a = -Math.toRadians(DIRS8.indexOf(s) * 45.0); val ex = x + (q * 0.72f * Math.cos(a)).toFloat(); val ey = y + (q * 0.72f * Math.sin(a)).toFloat(); p.style = Paint.Style.STROKE; c.drawLine(x, y, ex, ey, p); pointe(ex, ey, a) }
        if (k.type.endsWith("M") && k.type != "TM") { p.style = Paint.Style.STROKE; p.strokeWidth = q * 0.07f; p.color = CouleursSections.JEUX; c.drawCircle(x, y, q * 1.14f, p) }   // anneau vert : tenir
    }
}

internal fun MainActivity.buildLivre() {
    val g = JEUX_REGLAGE.first { it.id == "nba2k26" }; val l = Livre; val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (!jeuReglageActif(g, 0)) { content.addView(card(title("📕 Le livre des techniques"), body("Il commence par NBA 2K26. Active ce jeu pour l'ouvrir."), button("Mes jeux") { showTab(ONGLET_JEUX) })); return }
    val ex = l.exercice; val c = comptesLivre()
    if (ex != null) {
        val t = texte(texteExercice(), 16f, TEXT); l.vue = t
        content.addView(card(title("📕 ${ex.nom}"), texte(Livre.gesteDit(ex).replaceFirstChar { it.uppercase() }, 15f, ACCENT), DessinGeste(this, ex).apply { layoutParams = android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(150)) },
            body("Dessiné pour un ballon en main droite. Ballon à gauche : inverse gauche et droite."), t, switchRow("Me le dire à voix haute", p.getBoolean("voixLivre", false)) { v -> p.edit().putBoolean("voixLivre", v).apply() }, button("Terminer") { l.exercice = null; l.vue = null; rebuildKeepScroll() }))
        content.addView(card(title("Conseil"), body("Entraîne-toi seul, dans la salle d'entraînement du jeu : tu verras en même temps si la technique sort. L'appli juge ton geste, pas ce que fait le joueur.")))
        return
    }
    val faits = LIVRE_NBA.associateWith { Livre.fait(it, c) }; val acquis = faits.count { it.value >= 3 }
    content.addView(card(title("📕 Le livre des techniques — $acquis sur ${LIVRE_NBA.size}"), body("✅ geste fait au moins 3 fois en jouant · 🔸 essayé · ⬜ jamais. Touche une technique pour t'entraîner."),
        body("L'appli ne sait pas dans quelle main est le ballon : hésitation et « entre les jambes », ou crossover et aller-retour, comptent ensemble." + if (l.etouffes > 0) "\n⚠ ${l.etouffes} bons gestes étouffés par la courbe : envoie-moi le journal." else ""),
        button("Me proposer une technique à apprendre") { ouvrirExercice(LIVRE_NBA.filter { faits.getValue(it) < 3 }.ifEmpty { LIVRE_NBA }.random()) }))
    for ((f, t) in LIVRE_NBA.groupBy { it.famille }) { val v = arrayListOf<View>(title("$f — ${t.count { faits.getValue(it) >= 3 }} sur ${t.size}"))
        for (k in t) { val n = faits.getValue(k); v.add(texte("${if (n >= 3) "✅" else if (n > 0) "🔸" else "⬜"}  ${k.nom}${if (n > 0) " · $n fois" else ""}", 15f, TEXT).apply { setPadding(0, dp(9), 0, 0); setOnClickListener { ouvrirExercice(k) } }); v.add(body(Livre.gesteDit(k).replaceFirstChar { it.uppercase() } + (if (k.quand.isEmpty()) "." else ". ${k.quand}.")).apply { setOnClickListener { ouvrirExercice(k) } }) }
        content.addView(card(*v.toTypedArray())) }
    content.addView(button("Remettre les comptes à zéro") { dialogue().setTitle("Effacer les comptes du livre ?").setPositiveButton("Effacer") { _, _ -> c.clear(); l.etouffes = 0; p.edit().remove("livre_nba2k26").apply(); rebuildKeepScroll() }.setNegativeButton("Annuler", null).show() })
}
private fun MainActivity.ouvrirExercice(k: Technique500) { if (!scuf.ready) toast("Connecte la manette pour que je voie ton geste"); Livre.exercice = k; Livre.reussis = 0; Livre.essais = 0; Livre.message = ""; showTab(ONGLET_LIVRE) }
