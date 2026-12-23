package com.vonmi.manetteconfig

import android.content.Context
import android.view.View
import kotlin.math.hypot

/*
 * 4.6 : ce que l'adversaire sait de vous (NBA 2K26, FC 24). L'appli observe les deux sticks comme le ferait un défenseur : côté des gestes rapides, côté des gestes tenus
 * (les tirs dans NBA), et côté où l'on tourne après un geste, par rapport à la course d'avant. Elle le dit après la partie, et prévient pendant.
 * Réglé sur la journée du 22/12/2026 (NBA 2K26). Lecture seule : aucune courbe ne change.
 */
internal class Lisible {
    /** Comptes : gestes rapides, gestes tenus, virages après un geste ; gauche puis droite. */
    val cotes = Array(3) { IntArray(2) }; var toutDroit = 0; var demiTour = 0
    /** Ce qui suit un geste rapide : départ, geste tenu, autre geste rapide. */
    val suites = IntArray(3)
    private val recents = Array(3) { ArrayDeque<Int>() }; private var alerteA = Long.MIN_VALUE / 2
    /** Prévenu de chaque geste reconnu : type, côté (−1 sans côté), heure. */
    var surGeste: ((Int, Int, Long) -> Unit)? = null
    private var debut = 0L; private var haut = 0L; private var bas = 0L; private var mx = 0f; private var my = 0f; private var ma = 0f; private var capAvant: Double? = null
    private var cap = 0.0; private var capA = Long.MIN_VALUE / 2; private var attente = 0L; private var capGeste: Double? = null; private var dernierGeste = false; private var dernierT = 0L

    /** Une position des sticks (y positif vers le haut). Rend le type et le côté à signaler, ou null (testée). */
    fun voir(t: Long, lx: Float, ly: Float, rx: Float, ry: Float): Pair<Int, Int>? {
        val a = hypot(rx, ry); val l = hypot(lx, ly); var alerte: Pair<Int, Int>? = null
        if (dernierT != 0L && t - dernierT > 4000L) { debut = 0L; attente = 0L; dernierGeste = false; capA = Long.MIN_VALUE / 2 }
        dernierT = t
        if (debut == 0L && a > 0.6f) { debut = t; haut = 0L; bas = 0L; ma = 0f; capAvant = if (t - capA < 600L) cap else null }
        if (debut != 0L) {
            if (a > ma) { ma = a; mx = rx; my = ry }
            if (a > 0.95f && haut == 0L) haut = t
            if (haut != 0L && a < 0.85f && bas == 0L) bas = t
            if (a < 0.25f) { val tenu = haut != 0L && (if (bas != 0L) bas else t) - haut >= 230L; debut = 0L
                if (dernierGeste) suites[if (tenu) 1 else 2]++
                if (Math.abs(mx) > Math.abs(my)) alerte = compter(if (tenu) 1 else 0, if (mx < 0f) 0 else 1, t) else surGeste?.invoke(if (tenu) 1 else 0, -1, t)
                dernierGeste = !tenu; attente = if (tenu) 0L else t; capGeste = capAvant }
        }
        if (attente != 0L && t - attente > 1200L) { attente = 0L }
        val c = Math.toDegrees(Math.atan2(ly.toDouble(), lx.toDouble()))
        if (attente != 0L && l > 0.85f && t - attente > 60L) { attente = 0L
            if (dernierGeste) { suites[0]++; dernierGeste = false }
            capGeste?.let { v -> val d = ((c - v + 540.0) % 360.0) - 180.0; if (Math.abs(d) < 35.0) toutDroit++ else if (Math.abs(d) > 135.0) demiTour++ else alerte = compter(2, if (d > 0) 0 else 1, t) } }
        if (l > 0.6f) { cap = c; capA = t }
        return alerte
    }
    private fun compter(type: Int, cote: Int, t: Long): Pair<Int, Int>? {
        surGeste?.invoke(type, cote, t); cotes[type][cote]++; val r = recents[type]; r.addLast(cote); if (r.size > 10) r.removeFirst()
        if (r.size < 10 || r.count { it == cote } < 9 || t - alerteA < 180_000L) return null
        alerteA = t; r.clear(); return type to cote
    }

    fun texte() = (cotes.flatMap { it.toList() } + listOf(toutDroit, demiTour) + suites.toList()).joinToString(",")
    fun charger(s: String?) { val v = s?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 11 } ?: return
        for (i in 0..2) for (c in 0..1) cotes[i][c] = v[i * 2 + c]; toutDroit = v[6]; demiTour = v[7]; for (i in 0..2) suites[i] = v[8 + i] }

    /** Habitudes : phrase et force (part du côté préféré en %, ou −1 s'il n'y a pas assez de gestes) (testée). */
    fun habitudes(jeu: String): List<Pair<String, Int>> {
        val noms = listOf("Tes gestes rapides", if (jeu == "nba2k26") "Tes tirs de côté" else "Tes gestes tenus", "Quand tu tournes après un geste, tu pars")
        return (0..2).map { i -> val (g, d) = cotes[i]; val n = g + d; val p = if (n == 0) 0 else maxOf(g, d) * 100 / n; val cote = if (g > d) "gauche" else "droite"
            if (n < MIN) "${noms[i]} : pas assez pour juger ($n sur $MIN)" to -1 else "${noms[i]} : ${dix(p)} fois sur 10 à $cote ($n vus)" to p } +
            suites.let { s -> val n = s.sum(); val k = s.indices.maxByOrNull { s[it] } ?: 0; val p = if (n == 0) 0 else s[k] * 100 / n
                if (n < MIN) "Après un geste rapide : pas assez pour juger ($n sur $MIN)" to -1 else "Après un geste rapide, ${listOf("tu pars", if (jeu == "nba2k26") "tu tires" else "tu fais un geste tenu", "tu refais un geste")[k]} ${dix(p)} fois sur 10 ($n vus)" to p }
    }
    private fun dix(p: Int) = Math.round(p / 10f)
    /** Conseil sur l'habitude la plus forte, à partir de 70 % (testée). */
    fun conseil(jeu: String): String? { val i = (0..2).filter { cotes[it].sum() >= MIN && cotes[it].max() * 100 / cotes[it].sum() >= FORT }.maxByOrNull { cotes[it].max() * 100 / cotes[it].sum() } ?: return null
        val autre = if (cotes[i][0] > cotes[i][1]) "à droite" else "à gauche"
        return "Un bon défenseur l'a déjà compris. Ta meilleure arme : " + listOf("un geste rapide $autre", if (jeu == "nba2k26") "un tir $autre" else "un geste tenu $autre", "partir $autre")[i] + " de temps en temps, surtout dans les moments importants." }
    companion object { const val MIN = 20; const val FORT = 70
        fun alerteDite(a: Pair<Int, Int>, jeu: String): String { val c = if (a.second == 0) "gauche" else "droite"; return when (a.first) { 0 -> "Tu deviens lisible : tes gestes vont tous à $c."; 1 -> if (jeu == "nba2k26") "Tu deviens lisible : tu tires toujours à $c." else "Tu deviens lisible : tu tiens toujours à $c."; else -> "Tu deviens lisible : tu pars toujours à $c." } } }
}

internal object SuiviLisible { val JEUX = listOf("nba2k26", "fc24"); var jeu = ""; var l = Lisible(); var sauveA = 0L; var regardeA = 0L; var actif = false }

/** À chaque trame des sticks. */
internal fun MainActivity.suiviLisible(lx: Float, ly: Float, rx: Float, ry: Float) {
    val s = SuiviLisible; val t = System.currentTimeMillis(); val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (t - s.regardeA > 2000L) { s.regardeA = t; val j = jeuAnticipation().substringBefore("."); s.actif = j in s.JEUX
        if (s.actif && j != s.jeu) { if (s.jeu.isNotEmpty()) p.edit().putString("lisible_${s.jeu}", s.l.texte()).apply(); s.jeu = j; s.l = Lisible().also { it.charger(p.getString("lisible_$j", null)) } } }
    if (!s.actif || bancActif) return
    if (s.l.surGeste == null) s.l.surGeste = SuiviDe.de::geste   // 4.7
    val a = s.l.voir(t, lx, ly, rx, ry)
    suiviDe(t, hypot(lx, ly), hypot(rx, ry))
    if (t - s.sauveA > 30_000L) { s.sauveA = t; p.edit().putString("lisible_${s.jeu}", s.l.texte()).apply() }
    if (a != null) { val x = Lisible.alerteDite(a, s.jeu); noterJournal("Lisible", "alerte", x, false); if (p.getBoolean("voixLisible", false) && !SuiviDe.actif && !(Livre.actif && SuiviAnnonces.actif)) direF1(x, essai = true) }
}

internal fun MainActivity.buildLisible() {
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }; val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (g == null || g.id !in SuiviLisible.JEUX) { content.addView(card(title("🔮 Ce que l'adversaire sait de vous"), body("Active NBA 2K26 ou FC 24."), button("Mes jeux") { showTab(ONGLET_JEUX) })); return }
    val l = if (SuiviLisible.jeu == g.id) SuiviLisible.l else Lisible().also { it.charger(p.getString("lisible_${g.id}", null)) }
    val v = arrayListOf<View>(title("🔮 Ce que l'adversaire sait de toi — ${g.nom}"))
    for ((t, n) in l.habitudes(g.id)) v.add(texte((if (n < 0) "…  " else if (n >= Lisible.FORT) "⚠  " else "✔  ") + t, 14f, if (n >= Lisible.FORT) CouleursSections.ALERTE else TEXT).apply { setPadding(0, dp(5), 0, dp(5)) })
    v.add(body(l.conseil(g.id) ?: "Pas d'habitude assez forte pour te trahir, pour l'instant."))
    v.add(body("Gauche et droite sont ceux du stick. L'appli voit ton pouce, pas le jeu : elle ne sait pas si l'action a réussi."))
    content.addView(card(*v.toTypedArray()))
    content.addView(carteDe(g, l))   // 4.7
    content.addView(card(title("Pendant le match"), switchRow("Me prévenir à voix haute quand je deviens lisible", p.getBoolean("voixLisible", false)) { c -> p.edit().putBoolean("voixLisible", c).apply() },
        body("Quand 9 gestes sur 10 vont du même côté. Au plus une fois toutes les 3 minutes."), button("Essayer la voix") { direF1(Lisible.alerteDite(2 to 1, g.id), essai = true) },
        button("Repartir de zéro") { p.edit().remove("lisible_${g.id}").apply(); SuiviLisible.jeu = ""; SuiviLisible.regardeA = 0L; SuiviLisible.l = Lisible(); rebuildKeepScroll() }))
}
