package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 15.2 : altitude, longitude et latitude trouvées pour lui, stick par stick, d'après l'enregistrement de ses parties. Les 125 mélanges sont essayés sur une moitié des parties et le meilleur est vérifié sur l'autre.
 * Rien ne change sans son accord. Calculé dans le téléphone, sticks posés depuis une minute. Vérifié hors de l'appli sur ses parties (FC 24 388 min, NBA 121, Dragon Age 181) : les deux moitiés donnent le même choix au stick gauche.
 */
internal object Trio {
    const val MIN_FENETRES = 100; const val MIN_POUSSEES = 100; const val GAIN = 0.04
    /** Une suite de positions d'un jeu : temps en ms, course des deux sticks en %. */
    class Serie(val t: LongArray, val g: ByteArray, val d: ByteArray)
    private class Acc { var t = LongArray(4096); var g = ByteArray(4096); var d = ByteArray(4096); var n = 0
        fun plus(x: Long, a: Byte, b: Byte) { if (n == t.size) { t = t.copyOf(2 * n); g = g.copyOf(2 * n); d = d.copyOf(2 * n) }; t[n] = x; g[n] = a; d[n] = b; n++ }
        fun fin() = Serie(t.copyOf(n), g.copyOf(n), d.copyOf(n)) }
    private fun course(x: Byte, y: Byte): Byte = Math.round(kotlin.math.hypot(x / 127f, y / 127f) * 100f).coerceIn(0, 100).toByte()
    /** Relit l'enregistrement, jeu par jeu : le pack du début, puis les repères « JEU:… » (fonction pure, testée). */
    fun series(b: ByteArray, packDebut: String): Map<String, Serie> { val m = LinkedHashMap<String, Acc>(); var jeu = packDebut.substringBefore("."); var i = 0; var x = 0L
        while (i + 3 < b.size) { x += (b[i + 1].toInt() and 0xFF) or ((b[i + 2].toInt() and 0xFF) shl 8)
            if (b[i].toInt() == 0) { if (i + 9 > b.size) break; m.getOrPut(jeu) { Acc() }.plus(x, course(b[i + 3], b[i + 4]), course(b[i + 5], b[i + 6])); i += 9 }
            else { val n = b[i + 3].toInt() and 0xFF; if (i + 4 + n > b.size) break; if (n in 5..60 && b[i + 4] == 'J'.code.toByte()) { val s = String(b, i + 4, n, Charsets.UTF_8); if (s.startsWith("JEU:")) jeu = s.substring(4).substringBefore(".") }; i += 4 + n } }
        return m.mapValues { it.value.fin() } }

    /** Ce qui suffit pour juger n'importe quelle courbe : moments où il dose (plus bas, plus haut, combien de fois), temps moyen pour atteindre chaque course, relâchements par minute sous chaque course. */
    class Resume(val bas: IntArray, val haut: IntArray, val fois: IntArray, val fenetres: Int, val temps: DoubleArray, val poussees: Int, val creux: DoubleArray)
    fun resumer(t: LongArray, r: ByteArray, de: Int, a: Int): Resume {
        val h = IntArray(101 * 101); var nf = 0; var i = de
        while (i < a) { var j = i; var mi = 101; var ma = -1; var trou = false
            while (j < a && t[j] - t[i] < 200L) { if (j > i && t[j] - t[j - 1] > 150L) trou = true; val x = r[j].toInt(); if (x < mi) mi = x; if (x > ma) ma = x; j++ }
            if (!trou && j - i >= 5 && ma - mi < 12 && mi >= 8 && ma < 90) { h[mi * 101 + ma]++; nf++ }; i = j }
        val tf = DoubleArray(101); val cr = DoubleArray(101); var np = 0; var plein = 0L; val f = LongArray(101); i = de + 1
        while (i < a) { if (r[i] < 9 || r[i - 1] >= 9) { i++; continue }
            var j = i; val t0 = if (t[i] - t[i - 1] < 100L) t[i - 1] else t[i] - 17L; var top = 0; f.fill(0L)
            while (j < a && r[j] >= 9 && (j == i || t[j] - t[j - 1] < 1000L)) { val x = r[j].toInt(); while (top < x) { top++; f[top] = t[j] - t0 }; j++ }
            if (top >= 85) { if (f[85] < 600L) { np++; for (k in 0..100) tf[k] += f[minOf(k, top)].toDouble() }
                for (k in 30..95) { var vu = false; var d = -1L; var m = 101
                    for (q in i until j) { val x = r[q].toInt(); if (x >= k) { if (d >= 0L && t[q] - d < 400L && m > 20) cr[k] += 1.0; vu = true; d = -1L; m = 101 } else if (vu) { if (d < 0L) d = t[q]; if (x < m) m = x } } }
                plein += t[j - 1] - t[i] }
            i = maxOf(j, i + 1) }
        for (k in 0..100) { tf[k] /= maxOf(1, np).toDouble(); cr[k] = if (plein <= 0L) 0.0 else cr[k] * 60_000.0 / plein }
        val u = h.indices.filter { h[it] > 0 }
        return Resume(IntArray(u.size) { u[it] / 101 }, IntArray(u.size) { u[it] % 101 }, IntArray(u.size) { h[u[it]] }, nf, tf, np, cr) }

    /** La force pour chaque % de course. */
    fun table(d: Map<Int, Int>, altitude: Int): DoubleArray { val p = AnglesSticks.parAngles(d.mapValues { CourseSticks.pourcent(it.value) }, altitude); val y = DoubleArray(101); var k = 1
        for (x in 0..100) { while (k < p.size - 1 && p[k].first < x) k++; val (x0, y0) = p[k - 1]; val (x1, y1) = p[k]; y[x] = y0 + (y1 - y0) * (x - x0).toDouble() / (x1 - x0) }; return y }
    /** Tremblement, temps jusqu'au maximum, relâchements, passage le plus raide, temps du départ. */
    fun notes(s: Resume, y: DoubleArray): DoubleArray { var c = 0.0; var n = 0; for (i in s.fois.indices) { c += (y[s.haut[i]] - y[s.bas[i]]) * s.fois[i]; n += s.fois[i] }
        val m = y.indexOfFirst { it >= 97.5 }.let { if (it < 0) 100 else it }; val d = y.indexOfFirst { it >= 12.0 }.coerceAtLeast(9)
        fun a(demi: Int): Double { val x = demi * 100.0 / 46; val i = minOf(99, x.toInt()); return y[i] + (y[i + 1] - y[i]) * (x - i) }
        return doubleArrayOf(c / maxOf(1, n), s.temps[maxOf(9, m)], s.creux[m.coerceIn(30, 95)], (0 until 46).maxOf { a(it + 1) - a(it) }, s.temps[d]) }
    /** De combien la force change aux endroits où il dose d'habitude. */
    private fun ecart(s: Resume, y: DoubleArray, y0: DoubleArray): Double { var c = 0.0; var n = 0; for (i in s.fois.indices) { val m = (s.bas[i] + s.haut[i]) / 2; c += Math.abs(y[m] - y0[m]) * s.fois[i]; n += s.fois[i] }; return c / maxOf(1, n) }

    /** Un jeu : ses deux moitiés, et les degrés du stick avant les trois réglages. */
    class Jeu(val id: String, val a: Resume, val b: Resume, val degres: Map<Int, Int>, val regulier: Boolean) { val assez: Boolean get() = listOf(a, b).all { it.fenetres >= MIN_FENETRES && it.poussees >= MIN_POUSSEES }
        fun courbe(n: Niveaux) = table(Longitude.adapter(Latitude.adapter(degres, n.latitude, id), n.longitude, id).let { if (regulier) DegresFoot.lisser(it) else it }, n.altitude) }
    data class Niveaux(val altitude: Int, val longitude: Int, val latitude: Int) { fun ecrire() = "$altitude,$longitude,$latitude"
        fun texte() = "altitude ${Altitude.NOMS[altitude]}, longitude ${Longitude.NOMS[longitude]}, latitude ${Latitude.NOMS[latitude]}"
        companion object { fun lire(s: String?): Niveaux? = s?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { l -> l.size == 3 && l.all { it in 0..4 } }?.let { Niveaux(it[0], it[1], it[2]) } } }
    val TOUS = (0..4).flatMap { a -> (0..4).flatMap { b -> (0..4).map { c -> Niveaux(a, b, c) } } }
    /** 1 : pareil que maintenant ; plus petit : mieux. */
    fun cout(j: Jeu, s: Resume, n: Niveaux, n0: DoubleArray, y0: DoubleArray): Double { val y = j.courbe(n); val v = notes(s, y); fun q(a: Double, b: Double) = if (b <= 0.0) 1.0 else a / b
        return (q(v[0], n0[0]) + 0.7 * q(v[1], n0[1]) + 0.3 * (v[2] + 1) / (n0[2] + 1) + 0.2 * maxOf(v[3], 5.0) / maxOf(n0[3], 5.0) + 0.1 * q(v[4], n0[4])) / 2.3 + 0.02 * maxOf(0.0, ecart(s, y, y0) - 5) }
    /** [tremblement] en % (négatif : moins), [ms] pour arriver au maximum (négatif : plus tôt), mesurés sur la moitié jamais vue. */
    class Trouve(val niveaux: Niveaux, val tremblement: Int, val ms: Int, val jeux: List<String>)
    /** Null : pas assez de parties, ou rien de nettement mieux (fonction pure, testée). */
    fun chercher(jeux: List<Jeu>, actuel: Niveaux): Trouve? { val l = jeux.filter { it.assez }; if (l.isEmpty()) return null
        val y0 = l.map { it.courbe(actuel) }; val na = l.indices.map { notes(l[it].a, y0[it]) }; val nb = l.indices.map { notes(l[it].b, y0[it]) }
        val m = TOUS.minByOrNull { n -> l.indices.sumOf { cout(l[it], l[it].a, n, na[it], y0[it]) } } ?: return null; if (m == actuel) return null
        if (l.indices.sumOf { cout(l[it], l[it].b, m, nb[it], y0[it]) } / l.size > 1 - GAIN) return null
        val v = l.indices.map { notes(l[it].b, l[it].courbe(m)) }
        return Trouve(m, Math.round(l.indices.map { 100 * (v[it][0] / maxOf(1e-6, nb[it][0]) - 1) }.average()).toInt(), Math.round(l.indices.map { v[it][1] - nb[it][1] }.average()).toInt(), l.map { it.id }) }
    @Volatile var enCours = false
}
private fun MainActivity.trP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun niveauxDe(s: Int) = Trio.Niveaux(Altitude.niveaux.get(s), Longitude.niveaux.get(s), Latitude.niveaux.get(s))
private fun cleTrio() = "${tailleEnregistrement() / 1_000_000}|" + (0..1).joinToString("|") { "${niveauxDe(it).ecrire()},${Fermete.niveaux[it]},${HauteurSticks.de(it)}" }

/** Toutes les 30 s ; [calme] : temps sans toucher un stick. */
internal fun MainActivity.chercherTrio(calme: Long, tout: Boolean = false) { val x = Trio; val p = trP(); if (x.enCours || !tout && (calme < 60_000L || p.getString("trioVu", null) == cleTrio())) return
    if (jeuTousEnCours || bancActif) { if (tout) toast("Patiente : un jeu est en train de se régler"); return }
    val (b, pack) = copieEnregistrement(); val cle = cleTrio(); if (b.isEmpty()) { if (tout) toast("Pas encore de partie enregistrée"); return }
    // Les degrés de chaque jeu, avant les trois réglages : lus ici, sur le fil de l'écran
    val bases = (0..1).map { s -> DegresFoot.JEUX.filter { it != "f1" }.mapNotNull { j -> val q = degresBrut(j, s)?.takeIf { it.demis.isNotEmpty() } ?: DegresFoot.tous(j, s).firstOrNull { it.demis.isNotEmpty() } ?: return@mapNotNull null
        j to (Fermete.adapter(HauteurSticks.selonHauteur(q, j, s).demis, Fermete.niveaux[s]) to DegresFoot.regulier(q.id)) }.toMap() }
    val actuels = (0..1).map { niveauxDe(it) }; x.enCours = true; if (tout) toast("Je relis tes parties…")
    Thread { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        val r = try { val l = x.series(b, pack); (0..1).map { s -> val jeux = l.mapNotNull { (j, v) -> val (d, reg) = bases[s][j] ?: return@mapNotNull null; val c = if (s == 0) v.g else v.d; val m = v.t.size / 2; Trio.Jeu(j, x.resumer(v.t, c, 0, m), x.resumer(v.t, c, m, v.t.size), d, reg) }
            (if (jeux.any { it.assez }) "bon" else "peu") to x.chercher(jeux, actuels[s]) } } catch (e: Throwable) { Erreurs.noter(e); null }
        main.post { x.enCours = false; if (r == null || isDestroyed) return@post; val e = p.edit().putString("trioVu", cle)
            for (s in 0..1) { val (etat, t) = r[s]; val neuf = t?.takeIf { it.niveaux.ecrire() != p.getString("trioNon_$s", null) }
                e.putString("trioEtat_$s", etat); if (neuf == null) e.remove("trioRes_$s") else e.putString("trioRes_$s", listOf(neuf.niveaux.ecrire(), actuels[s].ecrire(), neuf.tremblement, neuf.ms, neuf.jeux.joinToString(",")).joinToString("|"))
                noterJournal(if (s == 0) "Stick gauche" else "Stick droit", "les trois réglages", if (t != null) "${if (neuf == null) "déjà refusé" else "proposé"} : ${t.niveaux.texte()}, tremblement ${t.tremblement} %, maximum ${t.ms} ms (${t.jeux.joinToString()})" else if (etat == "peu") "pas assez de parties" else "rien de mieux", false) }
            e.apply(); if (surJouer(currentTab)) rebuildKeepScroll() } }.start() }

private class PropositionTrio(val side: Int, val n: Trio.Niveaux, val tremblement: Int, val ms: Int, val jeux: String)
/** Seulement si les réglages n'ont pas changé depuis le calcul. */
private fun MainActivity.propositionsTrio(): List<PropositionTrio> = (0..1).mapNotNull { s -> val v = trP().getString("trioRes_$s", null)?.split("|") ?: return@mapNotNull null; if (v.size != 5 || v[1] != niveauxDe(s).ecrire()) return@mapNotNull null
    PropositionTrio(s, Trio.Niveaux.lire(v[0]) ?: return@mapNotNull null, v[2].toIntOrNull() ?: 0, v[3].toIntOrNull() ?: 0, v[4].split(",").joinToString(", ") { j -> JEUX_REGLAGE.firstOrNull { it.id == j }?.nom ?: j }) }
private fun MainActivity.poserTrio(l: List<Pair<Int, Trio.Niveaux>>, retour: Boolean) { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    val e = trP().edit(); if (retour) e.remove("trioAvant") else e.putString("trioAvant", (0..1).joinToString(";") { niveauxDe(it).ecrire() })
    for ((s, n) in l) { e.putInt("altitude_$s", n.altitude).putInt("longitude_$s", n.longitude).putInt("latitude_$s", n.latitude).remove("trioRes_$s"); Altitude.niveaux.set(s, n.altitude); Longitude.niveaux.set(s, n.longitude); Latitude.niveaux.set(s, n.latitude)
        noterJournal(if (s == 0) "Stick gauche" else "Stick droit", "les trois réglages", (if (retour) "remis comme avant : " else "acceptés : ") + n.texte(), false) }
    e.apply(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); toast(if (retour) "Tes réglages d'avant sont remis" else "C'est en place"); rebuildKeepScroll() }

internal fun MainActivity.carteTrio(): View? { val l = propositionsTrio(); if (l.isEmpty()) return null
    val v = arrayListOf<View>(title("🧭 Tes trois réglages sont prêts"))
    for (q in l) v.add(body("Stick ${if (q.side == 0) "gauche" else "droit"} : ${q.n.texte()}\nTremblement quand tu doses : ${if (q.tremblement <= 0) "${-q.tremblement} % en moins" else "${q.tremblement} % en plus"}. Maximum : " + (if (q.ms <= -3) "${-q.ms} ms plus tôt" else if (q.ms >= 3) "${q.ms} ms plus tard" else "au même moment") + ".\nCalculé sur ${q.jeux}.").apply { maxLines = 9 })
    v.add(button("Mettre ces réglages") { poserTrio(l.map { it.side to it.n }, false) }); v.add(button("Non, garder les miens") { val e = trP().edit(); for (q in l) e.putString("trioNon_${q.side}", q.n.ecrire()).remove("trioRes_${q.side}"); e.apply(); rebuildKeepScroll() })
    return card(*v.toTypedArray()) }
internal fun MainActivity.detailTrio(): String = if (Trio.enCours) "Je relis tes parties…" else (0..1).joinToString("\n") { s -> (if (s == 0) "Gauche : " else "Droit : ") + if (propositionsTrio().any { it.side == s }) "une proposition t'attend" else when (trP().getString("trioEtat_$s", null)) { "bon" -> "rien de nettement mieux que tes réglages"; "peu" -> "pas encore assez de parties"; else -> "calcul au prochain repos" } }
internal fun MainActivity.ouvrirTrio() { val avant = trP().getString("trioAvant", null)?.split(";")?.mapNotNull { Trio.Niveaux.lire(it) }?.takeIf { it.size == 2 }
    val d = dialogue().setTitle("🧭 Les trois réglages trouvés pour toi").setMessage("Altitude, longitude et latitude, calculées sur tes parties enregistrées. Le calcul se fait tout seul quand tu poses la manette. Rien ne change sans ton accord.\n\n${detailTrio()}")
        .setPositiveButton("Calculer") { _, _ -> chercherTrio(0L, true); rebuildKeepScroll() }.setNegativeButton("Fermer", null)
    if (avant != null) d.setNeutralButton("Remettre ceux d'avant") { _, _ -> poserTrio(avant.mapIndexed { i, n -> i to n }, true) }; d.show() }
