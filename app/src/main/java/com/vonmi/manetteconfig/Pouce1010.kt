package com.vonmi.manetteconfig

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.widget.LinearLayout

/**
 * 10.1 : « Mon pouce » (stick gauche) et « Mon doigt » (L2, R2 en course longue) calculés dans le téléphone, jeu par jeu, puis proposés dans Jouer. Rien ne change sans accord.
 * Le stick droit n'est pas proposé : une seule courbe effacerait la différence entre la visée et la caméra, faite par « Automatique ».
 */
internal class MesureDegres(private val stick: Boolean) {
    /** Millisecondes par % de course, quand il pousse à fond ou garde la gâchette, et quand il dose. */
    val plein = LongArray(101); val dose = LongArray(101); var actif = 0L; var neuf = 0L
    /** Même chose que [plein], depuis la dernière remise à zéro : le suivi du maximum. */
    val recent = LongArray(101)
    private class P(val t: Long, val a: Float, val d: Long)
    private val course = ArrayDeque<P>(); private var debut = 0L; private var avant = 0L; private val fen = ArrayDeque<P>()
    private val tenu = ArrayList<Float>(); private var appui = 0L
    private fun i(a: Float) = (a * 100).toInt().coerceIn(0, 100)

    /** Une position reçue, 0..1. */
    fun noter(a: Float, t: Long) {
        val trou = t - avant; val d = trou.coerceIn(0L, 60L); avant = t
        if (trou > 200L) { course.clear(); debut = 0L; fen.clear() }
        while (fen.isNotEmpty() && t - fen.first().t > 150L) fen.removeFirst()
        fen.addLast(P(t, a, d))
        val pose = t - fen.first().t >= 110L && fen.maxOf { it.a } - fen.minOf { it.a } < 0.06f
        if (stick) {
            if (a > 0.2f) { actif += d; neuf += d }
            if (pose && a > 0.2f && a < 0.75f) dose[i(a)] += d
            // À fond : plus de 0,3 s au-dessus de 75 %, sans les 60 ms du début et de la fin
            if (a > 0.75f) {
                if (debut == 0L) debut = t
                course.addLast(P(t, a, d))
                if (t - debut > 300L) while (course.isNotEmpty() && course.first().t < t - 60L) { val x = course.removeFirst(); if (x.t > debut + 60L) { plein[i(x.a)] += x.d; recent[i(x.a)] += x.d } }
            } else { course.clear(); debut = 0L }
        } else {
            // Gâchette : le niveau où le doigt se pose pendant chaque appui tenu (un appui = 1)
            if (a > 0.05f) { if (appui == 0L) appui = t; actif += d; neuf += d; if (pose && t - appui > 200L) tenu.add(a) }
            else { if (tenu.size >= 5) { tenu.sort(); plein[i(tenu[tenu.size / 2])]++ }; tenu.clear(); appui = 0L }
        }
    }
    fun ecrire(): String = listOf(plein, dose).joinToString("|") { h -> h.indices.filter { h[it] > 0 }.joinToString(",") { "$it:${h[it]}" } } + "|$actif"
    fun lire(s: String?) {
        val p = s?.split("|") ?: return
        for ((k, h) in listOf(plein, dose).withIndex()) p.getOrNull(k)?.split(",")?.forEach { val (x, n) = it.split(":").takeIf { z -> z.size == 2 } ?: return@forEach; val j = x.toIntOrNull() ?: return@forEach; if (j in 0..100) h[j] = n.toLongOrNull() ?: 0L }
        actif = p.getOrNull(2)?.toLongOrNull() ?: 0L
    }
}

internal object MonPouce {
    const val MINUTES = 30; const val APPUIS = 60
    /** % de course sous lequel se trouve la part [p] de l'histogramme (fonction pure, testée). */
    fun quantile(h: LongArray, p: Double): Int { val s = h.sum() * p; var c = 0L; for (i in h.indices) { c += h[i]; if (c > s) return i }; return 100 }
    fun pretStick(m: MesureDegres): Boolean = m.actif >= MINUTES * 60_000L && m.plein.sum() >= 300_000L
    fun pretGachette(m: MesureDegres): Boolean = m.plein.sum() >= APPUIS

    /**
     * Quart, moitié, trois quarts, maximum en demi-degrés. Maximum : la course au-dessus de laquelle il reste 95 % du temps quand il pousse à fond.
     * Les trois autres : la montée la plus douce dans sa zone de dosage, sans raideur avant (fonction pure, testée).
     */
    fun stick(plein: LongArray, dose: LongArray): List<Int> {
        val x = (quantile(plein, 0.05) * 46 / 100).coerceIn(32, 43)
        val assez = dose.sum() >= 20_000L
        val a = (if (assez) quantile(dose, 0.25) else 55).coerceIn(30, 60); val b = (if (assez) quantile(dose, 0.75) else 72).coerceIn(a + 8, maxOf(a + 8, CourseSticks.pourcent(x) - 6))
        var mieux: List<Int> = listOf(11, 22, minOf(32, x - 3), x); var note = Double.MAX_VALUE
        for (q in 9..16) for (m in maxOf(18, q + 6)..26) for (t in m + 6..x - 3) {
            val c = AnglesSticks.parAngles(mapOf(25 to CourseSticks.pourcent(q), 50 to CourseSticks.pourcent(m), 75 to CourseSticks.pourcent(t), 98 to CourseSticks.pourcent(x)))
            if (c.zipWithNext().any { (u, v) -> v.first <= u.first || v.second < u.second }) continue
            fun y(k: Int) = CurvePoints.at(c, k)
            val pente = (y(b) - y(a)).toDouble() / (b - a); val dans = (a..maxOf(a, b - 4)).maxOf { y(it + 4) - y(it) } / 4.0; val tot = (4 until a).maxOf { y(it + 4) - y(it) } / 4.0
            val n = maxOf(0.6, pente) + 0.5 * maxOf(0.8, dans) + 0.3 * maxOf(1.2, tot) + 0.01 * kotlin.math.abs(2 * q - m) + 0.004 * kotlin.math.abs(m - 23)
            if (n < note - 1e-9) { note = n; mieux = listOf(q, m, t, x) }
        }
        return mieux
    }
    /** Gâchette : trois appuis tenus sur quatre atteignent le maximum ; la force monte régulièrement jusque-là (fonction pure, testée). */
    fun gachette(appuis: LongArray): List<Int> { val x = Math.round(quantile(appuis, 0.25) / 2.5f).coerceIn(16, 35); return listOf(Math.round(x * 0.27f), Math.round(x * 0.52f), Math.round(x * 0.76f), x) }
    fun carte(l: List<Int>): Map<Int, Int> = mapOf(25 to l[0], 50 to l[1], 75 to l[2], 98 to l[3])
    fun lire(s: String?): List<Int>? = s?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { l -> l.size == 4 && l[0] > 0 && l[3] <= 44 && l.zipWithNext().all { (a, b) -> b > a } }
    /** Assez différent pour le proposer : au moins 1° sur le maximum, 2° ailleurs (fonction pure, testée). */
    fun change(neuf: List<Int>, actuel: Map<Int, Int>?): Boolean = actuel == null || kotlin.math.abs(neuf[3] - (actuel[98] ?: 0)) >= 2 || listOf(1 to 50, 2 to 75).any { (i, y) -> kotlin.math.abs(neuf[i] - (actuel[y] ?: 0)) >= 4 }

    /** Le maximum avancé de [b] demi-degrés, les autres angles gardés dessous (fonction pure, testée). */
    fun avancer(d: Map<Int, Int>, b: Int): Map<Int, Int> { if (b <= 0 || d.size != 4) return d; val x = d.getValue(98) - b; val t = minOf(d.getValue(75), x - 3); return mapOf(25 to d.getValue(25), 50 to minOf(d.getValue(50), t - 3), 75 to t, 98 to x) }
    const val BAISSE_MAX = 3
    /** Suivi du maximum : de combien l'avancer pour que ce que fait le pouce maintenant l'atteigne ; jamais plus de 1,5° (fonction pure, testée). */
    fun baisse(recent: LongArray, max: Int): Int { val p = quantile(recent, 0.05); return if (p >= CourseSticks.pourcent(max) - 1) 0 else (1..BAISSE_MAX).firstOrNull { p >= CourseSticks.pourcent(max - it) - 1 } ?: BAISSE_MAX }

    /** Degrés acceptés, lus au démarrage : jeu → stick gauche, jeu + côté → gâchette. */
    val sticks = java.util.concurrent.ConcurrentHashMap<String, Map<Int, Int>>(); val doigts = java.util.concurrent.ConcurrentHashMap<String, Map<Int, Int>>()
    @Volatile var baisse = 0; var jeuBaisse = ""; var minute = 0L
    internal val mesures = HashMap<String, MesureDegres>()
    internal var calcul: Pair<String, List<Int>?>? = null
}

private fun MainActivity.poP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireMonPouce() { val p = poP(); for (j in DegresFoot.JEUX) { MonPouce.lire(p.getString("pouceMoi_$j", null))?.let { MonPouce.sticks[j] = MonPouce.carte(it) }
    for (s in 0..1) MonPouce.lire(p.getString("doigtMoi_${j}_$s", null))?.let { MonPouce.doigts["${j}_$s"] = MonPouce.carte(it) } } }
/** [e] : 0 stick gauche, 2 L2, 3 R2. */
private fun MainActivity.mesureDe(jeu: String, e: Int): MesureDegres { val k = "pouceMes_${jeu}_$e"; return MonPouce.mesures.getOrPut(k) { MesureDegres(e == 0).apply { lire(poP().getString(k, null)) } } }

internal fun MainActivity.oublierMesuresPouce() { val e = poP().edit(); for (j in DegresFoot.JEUX) { e.remove("pouceMes_${j}_0"); MonPouce.mesures.remove("pouceMes_${j}_0") }; e.apply(); MonPouce.calcul = null; MonPouce.baisse = 0 }
/** À chaque position reçue. */
internal fun MainActivity.suiviMonPouce(e: Int, a: Float) {
    if (!reglageAutoActif() || bancActif) return
    if (e >= 2 && !gachetteEstLongue(e - 2)) return
    val jeu = jeuADegres() ?: return; val m = mesureDe(jeu, e); val t = System.currentTimeMillis()
    m.noter(a.coerceIn(0f, 1f), t)
    if (m.neuf >= 60_000L) { m.neuf = 0L; poP().edit().putString("pouceMes_${jeu}_$e", m.ecrire()).apply() }
    if (e == 0) suiviMaximum(jeu, m)
}

/** Toutes les 5 minutes de poussée à fond : le maximum de « Mon pouce » suit le pouce, vers le bas seulement, et revient. */
private fun MainActivity.suiviMaximum(jeu: String, m: MesureDegres) {
    val x = MonPouce
    if (x.jeuBaisse != jeu) { x.jeuBaisse = jeu; m.recent.fill(0L); if (x.baisse != 0) { x.baisse = 0; main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 1000L) } }
    if (m.recent.sum() < 300_000L) return
    if (Fixe.actif) { m.recent.fill(0L); return }   // 14.1
    val p = degresJeu(jeu, 0)
    val b = if (!DegresFoot.estPouce(p?.id) || p == null || modePrudent() || !suiviMaximumActif()) 0 else x.baisse(m.recent, p.demis.getValue(98))
    m.recent.fill(0L)
    if (b == x.baisse) return
    x.baisse = b
    noterJournal("Stick gauche", "maximum qui suit le pouce", if (b == 0) "revenu à sa place" else "avancé de ${CourseSticks.texteDegres(b)}", false)
    main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 1000L)
}
internal fun MainActivity.suiviMaximumActif(): Boolean = poP().getBoolean("maximumSuit", true)
internal fun baisseDe(p: DegresFoot.Prereglage?, side: Int): Int = if (side == 0 && DegresFoot.estPouce(p?.id)) MonPouce.baisse else 0

/** Ce que l'appli propose pour cet élément, ou null : pas prêt, pareil, ou déjà refusé. */
private fun MainActivity.proposition(jeu: String, e: Int): List<Int>? {
    val m = mesureDe(jeu, e); val l: List<Int>
    if (e == 0) { if (!MonPouce.pretStick(m)) return null
        val cle = "$jeu:${m.plein.sum() / 300_000L}"; val c = MonPouce.calcul   // un calcul toutes les 5 minutes de poussée au plus
        l = (if (c != null && c.first == cle) c.second else MonPouce.stick(m.plein, m.dose).also { MonPouce.calcul = cle to it }) ?: return null
    } else { if (!MonPouce.pretGachette(m)) return null; l = MonPouce.gachette(m.plein) }
    val actuel = if (e == 0) DegresFoot.pouce(jeu)?.let { HauteurSticks.regler(it, jeu, 0) }?.demis else MonPouce.doigts["${jeu}_${e - 2}"]
    if (!MonPouce.change(l, actuel)) return null
    val non = MonPouce.lire(poP().getString("pouceNon_${jeu}_$e", null))
    return if (non != null && !MonPouce.change(l, MonPouce.carte(non))) null else l
}

private val NOMS_ELEMENTS = mapOf(0 to "Stick gauche", 2 to "L2", 3 to "R2")
private fun MainActivity.actuelTexte(jeu: String, e: Int): String = if (e == 0) degresJeu(jeu, 0)?.let { "${it.nom} : ${DegresFoot.degres(it)}" } ?: "tes propres angles"
    else accordG(jeu, e - 2)?.let { "${it.nom} : " + it.gachette(e - 2).values.joinToString(" · ") { d -> CourseSticks.texteDegres(d) } } ?: "tes propres angles"

/** Cartes de Jouer : une par élément prêt. */
internal fun MainActivity.cartesMonPouce(jeu: String): List<View> = listOf(0, 2, 3).mapNotNull { e -> val l = proposition(jeu, e) ?: return@mapNotNull null
    val nom = if (e == 0) "Mon pouce" else "Mon doigt"
    card(title("👍 $nom est prêt : ${NOMS_ELEMENTS[e]}"),
        body("Proposé : ${l.joinToString(" · ") { CourseSticks.texteDegres(it) }}\nMaintenant : ${actuelTexte(jeu, e)}\n(quart, moitié, trois quarts, maximum)").apply { maxLines = 6 },
        button("Appliquer") { accepterPouce(jeu, e, l) }, button("Non") { poP().edit().putString("pouceNon_${jeu}_$e", l.joinToString(",")).apply(); rebuildKeepScroll() }) }

private fun MainActivity.accepterPouce(jeu: String, e: Int, l: List<Int>) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val ed = poP().edit().remove("pouceNon_${jeu}_$e")
    if (e == 0) { ed.putString("pouceMoi_$jeu", l.joinToString(",")).putString(DegresFoot.cle(jeu, 0), "pouce"); MonPouce.sticks[jeu] = MonPouce.carte(l); MonPouce.baisse = 0
        if (HauteurSticks.gauche > 0) { ed.putInt("pouceMoiD_$jeu", HauteurSticks.gauche); HauteurSticks.pouce[jeu] = HauteurSticks.gauche } }
    else { ed.putString("doigtMoi_${jeu}_${e - 2}", l.joinToString(",")).putString(Symbiose.cleG(jeu, e - 2), Symbiose.DOIGT); MonPouce.doigts["${jeu}_${e - 2}"] = MonPouce.carte(l) }
    ed.apply(); noterJournal(NOMS_ELEMENTS.getValue(e), if (e == 0) "Mon pouce" else "Mon doigt", l.joinToString(" · ") { CourseSticks.texteDegres(it) }, false)
    ecrireCourseGachettes(); toast("${NOMS_ELEMENTS[e]} : appliqué"); rebuildKeepScroll()
}

/** Où en est la mesure, en clair. */
internal fun MainActivity.avancePouce(jeu: String): String { val s = mesureDe(jeu, 0)
    val g = "Stick gauche " + if (MonPouce.pretStick(s)) "prêt" else "${s.actif / 60_000L} min sur ${MonPouce.MINUTES}"
    return g + (0..1).joinToString("") { k -> val n = mesureDe(jeu, k + 2).plein.sum(); " · ${if (k == 0) "L2" else "R2"} " + if (n >= MonPouce.APPUIS) "prête" else if (!gachetteEstLongue(k)) "en course courte" else "$n appuis sur ${MonPouce.APPUIS}" } }
internal fun MainActivity.textePouce(): String { val j = jeuADegres() ?: return "Mon pouce : pas de jeu"; val s = mesureDe(j, 0)
    return "Mon pouce ($j) : ${avancePouce(j)} · à fond au-dessus de ${MonPouce.quantile(s.plein, 0.05)} % 95 % du temps · dosage entre ${MonPouce.quantile(s.dose, 0.25)} et ${MonPouce.quantile(s.dose, 0.75)} % (${s.dose.sum() / 1000} s) · maximum avancé de ${CourseSticks.texteDegres(MonPouce.baisse)}" +
        (0..1).joinToString("") { k -> mesureDe(j, k + 2).let { m -> if (m.plein.sum() == 0L) "" else " · ${if (k == 0) "L2" else "R2"} : appuis tenus à ${listOf(0.25, 0.5, 0.75).joinToString(", ") { q -> "${MonPouce.quantile(m.plein, q)}" }} %" } } }

/**
 * 10.1 : ses degrés en direct. La manette envoie elle-même les deux valeurs : la position du pouce et ce qu'elle donne au jeu ; rien n'est calculé ici.
 */
internal class DegresEnDirect(c: Context) : View(c) {
    private val pos = FloatArray(4); private val sort = FloatArray(4); private val d = resources.displayMetrics.density
    private val fond = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3A3C42.toInt() }; private val bord = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTED; style = Paint.Style.STROKE; strokeWidth = 1.5f * d }
    private val pouce = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT }; private val jeu = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }
    private val nom = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; textSize = 15f * d }; private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTED; textSize = 13f * d }
    /** [i] : 0 stick gauche, 1 stick droit, 2 L2, 3 R2. */
    fun mettre(i: Int, position: Float, sortie: Float) { pos[i] = position.coerceIn(0f, 1f); sort[i] = sortie.coerceIn(0f, 1f); invalidate() }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (4 * 76 * d).toInt())
    override fun onDraw(c: Canvas) {
        val l = 12 * d; val r = width - 12 * d; val noms = listOf("Stick gauche", "Stick droit", "L2", "R2")
        for (i in 0..3) { val y = i * 76 * d
            c.drawText(noms[i], l, y + 20 * d, nom)
            val angle = pos[i] * (if (i < 2) CourseSticks.ANGLE_MAX else 20f)
            val mm = if (i < 2 && HauteurSticks.de(i) > 0) "  " + HauteurSticks.texte(HauteurSticks.de(i), angle) else ""
            val t = "%.1f°%s (%d %%)  →  %d %%".format(java.util.Locale.FRANCE, angle, mm, Math.round(pos[i] * 100), Math.round(sort[i] * 100)); c.drawText(t, r - txt.measureText(t), y + 20 * d, txt)
            for ((k, v) in listOf(pos[i] to pouce, sort[i] to jeu).withIndex()) { val h = y + (30 + k * 16) * d; c.drawRoundRect(l, h, r, h + 11 * d, 5 * d, 5 * d, fond); if (v.first > 0.005f) c.drawRoundRect(l, h, l + (r - l) * v.first, h + 11 * d, 5 * d, 5 * d, v.second) }
        }
    }
}
@Volatile internal var degresEnDirect: DegresEnDirect? = null
internal fun MainActivity.ouvrirDegresEnDirect() {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    val v = DegresEnDirect(this); degresEnDirect = v
    val boite = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(body("Blanc : ton pouce ou ton doigt. Orange : ce que la manette envoie au jeu.").apply { setPadding(dp(12), dp(8), dp(12), dp(8)) }); addView(v) }
    dialogue().setTitle("Mes degrés en direct").setView(boite).setNegativeButton("Fermer", null).setOnDismissListener { if (degresEnDirect === v) degresEnDirect = null }.show()
}
