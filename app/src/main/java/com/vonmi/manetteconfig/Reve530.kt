package com.vonmi.manetteconfig

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import kotlin.math.abs

/*
 * 5.3 : la manette rêve. Téléphone en charge et au repos, l'appli rejoue les parties enregistrées avec des milliers de courbes différentes et garde la plus calme qui ne part pas moins vite.
 * Apprise sur une moitié des mesures, vérifiée sur l'autre ; la vitesse de marche habituelle bouge de quelques points au plus. Elle propose, le joueur décide.
 * Essayé hors de l'appli sur les parties du 22/12/2026 (stick gauche) : environ 20 % de tremblement en moins dans NBA 2K26, départ aussi rapide ; pas assez de mesures dans FC 24.
 */
internal class CibleReve(val cle: String, val nom: String, val element: Int, val gachette: Int, val tenue: Boolean, val fixe: Int, val points: List<Pair<Int, Int>>, val origine: List<Pair<Int, Int>>) {
    fun texte() = listOf(cle, nom, element, gachette, if (tenue) 1 else 0, fixe, Reve.pts(points), Reve.pts(origine)).joinToString("|")
    companion object { fun lire(s: String): CibleReve? { val p = s.split("|"); if (p.size != 8) return null
        return CibleReve(p[0], p[1], p[2].toIntOrNull() ?: return null, p[3].toIntOrNull() ?: return null, p[4] == "1", p[5].toIntOrNull() ?: return null, Reve.lirePts(p[6]) ?: return null, Reve.lirePts(p[7]) ?: return null) } }
}
/** Tremblement en millièmes de la sortie, temps pour recevoir 90 % en ms (−1 : trop peu de départs), mesurés sur la moitié jamais vue. */
internal class ReveTrouve(val cle: String, val mesures: Int, val departs: Int, val calmeAvant: Int, val calmeApres: Int, val msAvant: Int, val msApres: Int, val points: List<Pair<Int, Int>>) {
    val gain: Int get() = if (calmeAvant <= 0) 0 else 100 - 100 * calmeApres / calmeAvant
    val bon: Boolean get() = gain >= Reve.GAIN_MIN && msApres <= msAvant + 4
    fun texte() = listOf(cle, mesures, departs, calmeAvant, calmeApres, msAvant, msApres, Reve.pts(points)).joinToString("|")
    companion object { fun lire(s: String): ReveTrouve? { val p = s.split("|"); if (p.size != 8) return null; val n = p.subList(1, 7).map { it.toIntOrNull() ?: return null }
        return ReveTrouve(p[0], n[0], n[1], n[2], n[3], n[4], n[5], Reve.lirePts(p[7]) ?: return null) } }
}

internal object Reve {
    const val GAIN_MIN = 15; const val MIN_MESURES = 150; const val MIN_DEPARTS = 40; private const val PAS = 4; private const val N = 100; private const val MAX_ECHANTILLONS = 400_000
    const val TOURS = 5; const val ESSAIS = 4000
    private val X0 = intArrayOf(0, 7, 15, 28, 42, 55, 65, 74, 83, 93, 100)
    fun pts(p: List<Pair<Int, Int>>) = p.joinToString(",") { "${it.first}:${it.second}" }
    fun lirePts(s: String): List<Pair<Int, Int>>? = s.split(",").map { e -> val q = e.split(":"); if (q.size != 2) return null; (q[0].toIntOrNull() ?: return null) to (q[1].toIntOrNull() ?: return null) }.let { CurvePoints.clean(it) }

    /** Une suite de positions (0 à 1) d'une commande. */
    class Serie(val t: LongArray, val a: FloatArray)
    /** Relit l'enregistrement pour une commande, dans un seul jeu : le pack de l'en-tête, puis les repères « JEU:… » (fonction pure, testée). */
    fun serie(b: ByteArray, packDebut: String, jeu: String, element: Int, gachette: Int, tenue: Boolean): Serie {
        fun parcourir(voir: (Long, Float) -> Unit) { var i = 0; var x = 0L; var bon = packDebut.substringBefore(".") == jeu
            while (i + 3 < b.size) { x += (b[i + 1].toInt() and 0xFF) or ((b[i + 2].toInt() and 0xFF) shl 8)
                if (b[i].toInt() == 0) { if (i + 9 > b.size) return
                    if (bon && (gachette < 0 || (b[i + 7 + gachette].toInt() and 0xFF) > 51 == tenue)) voir(x, when (element) { 0 -> kotlin.math.hypot(b[i + 3] / 127f, b[i + 4] / 127f); 1 -> kotlin.math.hypot(b[i + 5] / 127f, b[i + 6] / 127f); else -> (b[i + 5 + element].toInt() and 0xFF) / 255f }.coerceIn(0f, 1f))
                    i += 9 }
                else { val n = b[i + 3].toInt() and 0xFF; if (i + 4 + n > b.size) return; if (n in 5..60 && b[i + 4] == 'J'.code.toByte()) { val s = String(b, i + 4, n, Charsets.UTF_8); if (s.startsWith("JEU:")) bon = s.substring(4).substringBefore(".") == jeu }; i += 4 + n } } }
        var n = 0; parcourir { _, _ -> n++ }
        val garde = minOf(n, MAX_ECHANTILLONS); val passer = n - garde; val t = LongArray(garde); val a = FloatArray(garde); var k = 0
        parcourir { x, v -> if (k >= passer) { t[k - passer] = x; a[k - passer] = v }; k++ }   // les plus récents
        return Serie(t, a)
    }
    /** Moments où le pouce dose sans grand mouvement pendant 0,2 s : plus bas, plus haut, moyenne. */
    fun fenetres(s: Serie): List<FloatArray> { val r = ArrayList<FloatArray>(); var i = 0
        while (i < s.t.size) { var j = i; var mi = 1f; var ma = 0f; var so = 0f; var trou = false
            while (j < s.t.size && s.t[j] - s.t[i] < 200L) { if (j > i && s.t[j] - s.t[j - 1] > 150L) trou = true; mi = minOf(mi, s.a[j]); ma = maxOf(ma, s.a[j]); so += s.a[j]; j++ }
            val m = so / (j - i); if (!trou && j - i >= 5 && ma - mi < 0.12f && m > 0.10f && m < 0.90f && (j >= s.t.size || s.t[j] - s.t[j - 1] < 150L)) r.add(floatArrayOf(mi, ma, m)); i = j }
        return r }
    fun departs(s: Serie): List<FloatArray> = OrVivant.departs(Partie(s.t, s.a, s.a)).map { d -> FloatArray(N) { k -> d[minOf(k, d.size - 1)] } }

    private fun table(p: List<Pair<Int, Int>>): FloatArray { val y = FloatArray(101); var k = 1; for (i in 0..100) { while (k < p.size - 1 && p[k].first < i) k++; val (x0, y0) = p[k - 1]; val (x1, y1) = p[k]; y[i] = (y0 + (y1 - y0) * (i - x0).toFloat() / (x1 - x0)) / 100f }; return y }
    private fun lire(y: FloatArray, v: Float): Float { val z = v.coerceIn(0f, 1f) * 100f; val i = z.toInt().coerceAtMost(99); return y[i] + (y[i + 1] - y[i]) * (z - i) }
    /** Course qui donne 90 % de la sortie. */
    private fun plein(y: FloatArray): Float { val i = (0..100).first { y[it] >= 0.9f }; return if (i == 0) 0f else (i - 1 + (0.9f - y[i - 1]) / (y[i] - y[i - 1])) / 100f }
    private class Note(val calme: Double, val moyenMs: Double, val medianMs: Int, val places: FloatArray)
    private fun noter(y: FloatArray, w: List<FloatArray>, d: List<FloatArray>): Note {
        var c = 0.0; val pl = FloatArray(w.size); for (i in w.indices) { c += lire(y, w[i][1]) - lire(y, w[i][0]); pl[i] = lire(y, w[i][2]) }
        val seuil = plein(y)
        val ms = IntArray(d.size) { i -> val k = d[i].indexOfFirst { it >= seuil }; if (k < 0) N * PAS else k * PAS }; val moyen = if (ms.isEmpty()) 0.0 else ms.average(); ms.sort()
        return Note(c / maxOf(1, w.size), moyen, if (ms.isEmpty()) -1 else ms[ms.size / 2], pl)
    }
    private fun ecart(a: FloatArray, b: FloatArray): Double { var s = 0.0; for (i in a.indices) s += abs(a[i] - b[i]); return s / maxOf(1, a.size) }

    /** Cherche une meilleure courbe ; null s'il n'y a pas assez de mesures (testée). [arret] : vrai s'il faut se réveiller. */
    fun chercher(c: CibleReve, s: Serie, graine: Long = 1L, tours: Int = TOURS, essais: Int = ESSAIS, arret: () -> Boolean = { false }): ReveTrouve? {
        val w = fenetres(s); if (w.size < MIN_MESURES) return null; val d0 = departs(s); val d = if (c.element == 0 && d0.size >= MIN_DEPARTS) d0 else emptyList()
        // Par paquets de 20 mesures : une moitié pour apprendre, l'autre pour vérifier
        val wa = w.filterIndexed { i, _ -> i / 20 % 2 == 0 }; val wb = w.filterIndexed { i, _ -> i / 20 % 2 == 1 }; val da = d.filterIndexed { i, _ -> i % 2 == 0 }; val db = d.filterIndexed { i, _ -> i % 2 == 1 }
        val y0 = table(c.points); val yo = table(c.origine); val n0 = noter(y0, wa, da); val no = noter(yo, wa, emptyList()); if (n0.calme <= 0.0) return null
        val penteMax = 1.3 * maxOf((0 until 100).maxOf { y0[it + 1] - y0[it] }, (0 until 100).maxOf { yo[it + 1] - yo[it] })
        val plein0 = plein(y0) + 0.01f
        fun cout(y: FloatArray): Double {
            for (i in 1..c.fixe) if (abs(y[i] - yo[i]) > 0.025f) return 9.0   // le tout début du stick ne bouge pas
            if (plein(y) > plein0) return 9.0   // la pleine vitesse ne s'éloigne pas
            for (i in 0 until 100) { val p = y[i + 1] - y[i]; if (p > penteMax || i < 90 && p < 0.0025f) return 9.0 }
            val n = noter(y, wa, da); val v = if (da.isEmpty()) 1.0 else n.moyenMs / n0.moyenMs
            return n.calme / n0.calme + 0.5 * v + 12 * maxOf(0.0, v - 1) + 8 * maxOf(0.0, ecart(n.places, n0.places) - 0.05) + 8 * maxOf(0.0, ecart(n.places, no.places) - 0.08)
        }
        fun points(q: DoubleArray) = X0.indices.map { X0[it] to if (it == 0) 0 else if (it == 10) 100 else Math.round(q[it]).toInt().coerceIn(0, 100) }
        val r = java.util.Random(graine); var mieux: List<Pair<Int, Int>>? = null; var cm = 1.5
        for (tour in 0 until tours) { var q = DoubleArray(11) { y0[X0[it]] * 100.0 }; var cq = 9.0
            for (e in 0 until essais) { if (arret()) return null
                val z = q.copyOf(); val f = 5.0 * (1.0 - e.toDouble() / essais) + 0.7; z[1 + r.nextInt(9)] += r.nextGaussian() * f; if (r.nextFloat() < 0.3f) z[1 + r.nextInt(9)] += r.nextGaussian() * 3
                for (i in 1..10) z[i] = z[i].coerceIn(z[i - 1], 100.0)
                val p = points(z); val k = cout(table(p)); if (k < cq) { cq = k; q = z; if (k < cm) { cm = k; mieux = p } } } }
        val m = mieux ?: return ReveTrouve(c.cle, w.size, d.size, 0, 0, -1, -1, c.points)
        val a = noter(y0, wb, db); val b = noter(table(m), wb, db)
        return ReveTrouve(c.cle, w.size, d.size, Math.round(a.calme * 1000).toInt(), Math.round(b.calme * 1000).toInt(), a.medianMs, b.medianMs, m)
    }

    @Volatile var bougeA = 0L; @Volatile var enCours = false; var luA = 0L; var pack = ""
    const val JOB = 530; const val CANAL = "reve"

    /** Une nuit de rêve : lit le fichier et les courbes en place, écrit ce qui a été trouvé. Rend le nombre de bonnes courbes, −1 si réveillée. */
    fun nuit(x: Context, arret: () -> Boolean): Int {
        val p = x.getSharedPreferences("etat", Context.MODE_PRIVATE); val f = java.io.File(x.filesDir, "rejeu.bin"); if (enCours) return -1
        enCours = true
        try {
            val b = if (f.exists()) f.readBytes() else ByteArray(0); val pack = p.getString("rejeuPack", "") ?: ""; val l = ArrayList<ReveTrouve>(); var lues = 0
            for (c in p.getString("reveCibles", "").orEmpty().split("\n").mapNotNull { CibleReve.lire(it) }) { if (arret()) return -1
                val jete = p.getInt("reveJete_${c.cle}", -1); if (jete >= 0 && b.size >= jete && b.size - jete < 500_000) continue   // rêve jeté : attendre d'autres parties
                val s = serie(b, pack, c.cle.substringBefore(":"), c.element, c.gachette, c.tenue); if (s.t.isEmpty()) continue
                val r = chercher(c, s, System.currentTimeMillis(), arret = arret) ?: continue; lues++; if (r.bon) l.add(r) }
            if (arret()) return -1
            p.edit().putString("reves", l.joinToString("\n") { it.texte() }).putLong("reveA", System.currentTimeMillis()).putInt("reveLues", lues).putInt("reveTaille", b.size).apply(); return l.size
        } finally { enCours = false }
    }
    fun prevenir(x: Context, n: Int) { try {
        val m = x.getSystemService(NotificationManager::class.java); m.createNotificationChannel(NotificationChannel(CANAL, "La manette rêve", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) })
        val i = PendingIntent.getActivity(x, JOB, Intent(x, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        m.notify(JOB, Notification.Builder(x, CANAL).setSmallIcon(android.R.drawable.star_on).setContentTitle("🌙 Ta manette a rêvé").setContentText(if (n == 1) "Elle a trouvé une courbe plus calme pour toi." else "Elle a trouvé $n courbes plus calmes pour toi.").setContentIntent(i).setAutoCancel(true).build()) } catch (_: Throwable) { } }
    fun programmer(x: Context, oui: Boolean) { try { val j = x.getSystemService(JobScheduler::class.java)
        if (!oui) j.cancel(JOB) else if (j.getPendingJob(JOB) == null) j.schedule(JobInfo.Builder(JOB, ComponentName(x, ReveService::class.java)).setRequiresCharging(true).setRequiresDeviceIdle(true).setPeriodic(12 * 3600_000L).build()) } catch (_: Throwable) { } }
}

/** Lancé par Android quand le téléphone charge et dort. */
class ReveService : JobService() {
    @Volatile private var fini = false
    override fun onStartJob(q: JobParameters): Boolean {
        if (System.currentTimeMillis() - Reve.bougeA < 600_000L) return false   // une partie est en cours
        fini = false
        Thread { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            val n = try { Reve.nuit(this) { fini || System.currentTimeMillis() - Reve.bougeA < 60_000L } } catch (_: Throwable) { -1 }
            if (n > 0) Reve.prevenir(this, n); if (!fini) jobFinished(q, false) }.start()
        return true
    }
    override fun onStopJob(q: JobParameters): Boolean { fini = true; return true }
}

private fun MainActivity.reveP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.reveActif() = reveP().getBoolean("reve", true)
/** Note les courbes en place, pour rêver sans l'appli ouverte. */
internal fun MainActivity.preparerReve() {
    if (testAveugle() != null) return   // la courbe en place est un secret
    val l = JEUX_REGLAGE.flatMap { SurMesure.cibles(it.id) }.filter { !(it.cle.endsWith(":tq_large") && DepartOr.mode(it.jeu) == DepartOr.TOUJOURS) }.map { c -> val o = pointsPlaces(listOf(c.courbe), 0)
        CibleReve(c.cle, c.nom, c.element, c.gachette ?: -1, c.gachetteTenue, Math.round(c.fixe * 100), pointsAcceptes(c.jeu, c.cle.substringAfter(":")) ?: o, o) }
    reveP().edit().putString("reveCibles", l.joinToString("\n") { it.texte() }).apply(); Reve.programmer(this, reveActif())
}
/** À chaque trame : une partie en cours ne rêve pas, et l'enregistrement sait quel jeu tourne. */
internal fun MainActivity.suiviReve(a: Float) {
    val t = System.currentTimeMillis(); if (a > 0.3f) Reve.bougeA = t
    if (t - Reve.luA > 2000L) { Reve.luA = t; val k = jeuAnticipation(); if (k != Reve.pack) { Reve.pack = k; enregistrerEvenementRejeu("JEU:$k") } }
}
/** Rêves encore valables : la courbe en place n'a pas changé depuis. */
internal fun MainActivity.revesDe(jeu: String): List<Pair<CibleMesure, ReveTrouve>> { val c = SurMesure.cibles(jeu)
    return reveP().getString("reves", "").orEmpty().split("\n").mapNotNull { ReveTrouve.lire(it) }.mapNotNull { r -> c.firstOrNull { it.cle == r.cle }?.let { it to r } } }
private fun MainActivity.retirerReve(r: ReveTrouve, jeter: Boolean) { val p = reveP(); val ed = p.edit().putString("reves", p.getString("reves", "").orEmpty().split("\n").filter { it.isNotEmpty() && it != r.texte() }.joinToString("\n"))
    if (jeter) ed.putInt("reveJete_${r.cle}", p.getInt("reveTaille", 0)); ed.apply() }
/** La courbe en place a changé : les rêves faits avec l'ancienne ne valent plus rien. */
internal fun MainActivity.oublierReves(cle: String) { val p = reveP(); p.edit().putString("reves", p.getString("reves", "").orEmpty().split("\n").filter { it.isNotEmpty() && !it.startsWith("$cle|") }.joinToString("\n")).apply() }
internal fun MainActivity.courbeRevee(cle: String) = reveP().contains("reveAvant_$cle")

private fun MainActivity.essayerReve(c: CibleMesure, r: ReveTrouve) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    if (jeuReglageActif(JEUX_REGLAGE.first { it.id == c.jeu }, 0) && !scuf.ready) { toast("Connecte d'abord la manette"); return }
    val p = reveP(); if (!courbeRevee(c.cle)) p.edit().putString("reveAvant_${c.cle}", pointsAcceptes(c.jeu, c.cle.substringAfter(":"))?.let { Reve.pts(it) } ?: "").apply()
    retirerReve(r, false); noterJournal("Rêve", c.nom, "essayé : ${r.gain} % plus calme, ${r.msAvant} → ${r.msApres} ms", false); choisirSurMesure(c, r.points)
}
private fun MainActivity.reveilReve(c: CibleMesure) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    if (jeuReglageActif(JEUX_REGLAGE.first { it.id == c.jeu }, 0) && !scuf.ready) { toast("Connecte d'abord la manette"); return }
    val a = reveP().getString("reveAvant_${c.cle}", "").orEmpty(); reveP().edit().remove("reveAvant_${c.cle}").apply(); noterJournal("Rêve", c.nom, "courbe d'avant remise", false); choisirSurMesure(c, Reve.lirePts(a))
}
internal fun MainActivity.texteReve(): String { val p = reveP(); val a = p.getLong("reveA", 0L)
    return if (a == 0L) "Pas encore rêvé" else "Dernier rêve : ${java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.FRANCE).format(java.util.Date(a))}, ${p.getInt("reveLues", 0)} commandes étudiées, ${p.getString("reves", "").orEmpty().split("\n").count { it.isNotEmpty() }} courbes proposées" }

internal fun MainActivity.carteReve(g: JeuReglage): View {
    val on = reveActif(); val l = revesDe(g.id)
    val v = arrayListOf<View>(title("🌙 La manette rêve"), switchRow("Rêver la nuit, téléphone en charge", on) { c -> reveP().edit().putBoolean("reve", c).apply(); Reve.programmer(this, c) },
        body("Je rejoue tes parties avec ${Reve.TOURS * Reve.ESSAIS} courbes par commande. Je garde celle qui calme le mieux ta main sans te ralentir. Rien ne change sans ton accord."), label(if (Reve.enCours) "Je rêve…" else texteReve()))
    for ((c, r) in l) {
        v.add(title(c.nom)); v.add(CourbeApercu(this).apply { pts = r.points; couleur = 0xFF9B8CFF.toInt(); lisse = false })
        v.add(body("${r.gain} % de tremblement en moins quand tu doses" + (if (r.msAvant >= 0) ", pleine vitesse en ${r.msApres} ms (${r.msAvant} avant)" else "") + ". Calculé sur tes parties, pas encore essayé en main."))
        v.add(button("🎰 Tester à l'aveugle contre ma courbe") { commencerAveugle(c, Reve.pts(r.points), "la courbe rêvée") })
        v.add(twoButtons("La mettre tout de suite", { essayerReve(c, r) }, "Jeter ce rêve", { retirerReve(r, true); rebuildKeepScroll() }))
    }
    for (c in SurMesure.cibles(g.id).filter { courbeRevee(it.cle) }) v.add(button("${c.nom} : remettre ma courbe d'avant") { reveilReve(c) })
    if (!Reve.enCours) v.add(button("Rêver maintenant") { rever() })
    return card(*v.toTypedArray())
}
private fun MainActivity.rever() {
    if (Reve.enCours) return
    if (System.currentTimeMillis() - Reve.bougeA < 60_000L) { toast("Pose la manette une minute d'abord"); return }
    sauverRejeu(); preparerReve(); toast("Je rêve… une minute environ")
    val x = applicationContext
    Thread { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); val n = try { Reve.nuit(x) { System.currentTimeMillis() - Reve.bougeA < 5_000L } } catch (_: Throwable) { -1 }
        main.post { toast(if (n > 0) "J'ai trouvé $n courbe${if (n > 1) "s" else ""}" else if (n == 0) "Rien de mieux que tes courbes pour l'instant" else "Réveillée avant la fin"); if (currentTab == ONGLET_COURBES) rebuildKeepScroll() } }.start()
}
