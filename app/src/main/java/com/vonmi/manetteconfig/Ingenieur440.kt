package com.vonmi.manetteconfig

import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.WindowManager
import java.util.Locale

/*
 * 4.4 : l'ingénieur de course et le tableau de bord, à partir des données envoyées par F1 25.
 * L'ingénieur compare les trois derniers tours au meilleur, trouve ce qui a changé (freinage, vitesse, accélération, roues) et le dit avant l'endroit. Il parle, il ne pilote pas.
 */
internal class Conseil(val metre: Int, val texte: String)

internal class Ingenieur {
    var bavard = true
    private var tours = 0; private var conseils: List<Conseil> = emptyList(); private val dits = HashSet<Int>(); private var tourDit = -1
    private var dernierA = 0L; private val file = ArrayDeque<String>()
    private var meteo = -1; private var drapeau = 0; private var usureDite = 0; private var essenceDite = false; private var position = 0

    /** Prochaine phrase à dire, ou null. Au moins 5 s entre deux phrases (testée). */
    fun suite(e: EtudeF1, t: Long): String? {
        if (e.numeroTour != tourDit) { tourDit = e.numeroTour; dits.clear() }
        if (e.compte != tours) { tours = e.compte; conseils = conseils(e); finDeTour(e) }
        if (e.meteo in 0..5) { if (meteo >= 0) { if (meteo < 3 && e.meteo >= 3) file.addFirst("Il commence à pleuvoir.") else if (meteo >= 3 && e.meteo < 3) file.addFirst("La pluie s'arrête.") }; meteo = e.meteo }
        if (e.drapeau != drapeau) { if (e.drapeau == 3) file.addFirst("Drapeau jaune, prudence.") else if (e.drapeau == 2 && bavard) file.addFirst("Drapeau bleu, laisse passer."); drapeau = e.drapeau }
        val u = e.usure.maxOrNull()?.toInt() ?: 0
        if (u < usureDite - 20) usureDite = 0   // pneus neufs
        for (p in listOf(70, 50)) if (u >= p && usureDite < p) { usureDite = p; file.addLast("Pneus usés à $p pour cent."); break }
        if (e.essence < -0.2f && !essenceDite && e.numeroTour > 1) { essenceDite = true; file.addLast("Essence trop juste, économise.") }
        if (t - dernierA < 5000L) return null
        // Un conseil d'endroit passe avant : il ne sert qu'à temps, et jamais pendant un freinage
        val avance = maxOf(150f, e.vitesse / 3.6f * 4f)
        val c = conseils.firstOrNull { it.metre !in dits && e.distance > it.metre - avance && e.distance < it.metre - 50f }
        if (c != null && e.frein < 0.05f && !e.stand) { dits.add(c.metre); dernierA = t; return "Dans ${maxOf(50, Math.round((c.metre - e.distance) / 50f) * 50)} mètres, ${c.texte}." }
        if (file.isEmpty() || e.frein > 0.05f || Math.abs(e.direction) > 0.25f) return null
        dernierA = t; while (file.size > 4) file.removeLast(); return file.removeFirst()
    }

    private fun finDeTour(e: EtudeF1) {
        if (e.dernierTour <= 0) return
        val m = e.meilleur; val l = StringBuilder(tempsDit(e.dernierTour)); val d = if (m == null) 0 else e.dernierTour - m.total
        if (m != null && d == 0 && e.tours.size > 1) l.append(", meilleur tour !") else if (m != null && d > 0) l.append(", à ${dixiemes(d)} de ton meilleur")
        l.append("."); if (bavard && e.position in 1..22 && e.position != position) l.append(" Tu es ${if (e.position == 1) "premier" else "en position ${e.position}"}."); position = e.position
        file.addLast(l.toString())
    }

    companion object {
        fun dixiemes(ms: Int): String { val n = Math.round(ms / 100f); return if (n <= 0) "moins d'un dixième" else if (n == 1) "un dixième" else if (n < 10) "$n dixièmes" else "${n / 10} seconde${if (n >= 20) "s" else ""}" + (if (n % 10 > 0) " ${n % 10}" else "") }
        fun tempsDit(ms: Int): String { val d = Math.round(ms / 100f); val m = d / 600; val s = d % 600 / 10; return (if (m > 0) "$m minute${if (m > 1) "s" else ""} " else "") + "$s secondes ${d % 10}" }

        /** Pour chaque endroit où du temps est perdu : la cause la plus probable face au meilleur tour (fonction pure, testée). */
        fun conseils(e: EtudeF1): List<Conseil> {
            val best = e.meilleur ?: return emptyList(); val moi = e.tours.lastOrNull { it !== best } ?: return emptyList()
            return e.pertes(3).map { (m, ms) ->
                val z = (m / 50 - 4).coerceAtLeast(0)..(m / 50 + 8).coerceAtMost(EtudeF1.TRANCHES - 1)   // le virage entier : le freinage peut venir après le début de la perte
                fun freinage(t: EtudeF1.Tour) = z.firstOrNull { t.freins[it] > 0.15f }
                fun reprise(t: EtudeF1.Tour, f: Int?) = if (f == null) null else (f + 1..minOf(f + 10, EtudeF1.TRANCHES - 1)).firstOrNull { t.accels[it] > 0.6f && t.freins[it] < 0.1f }
                val fb = freinage(best); val fm = freinage(moi); val bloc = e.blocages.count { it.metre in m - 200..m + 200 }; val pat = e.patinages.count { it.metre in m - 100..m + 300 }
                val rb = reprise(best, fb); val rm = reprise(moi, fm); val vb = z.minOf { best.vitesses[it].let { v -> if (v <= 0) 999 else v } }; val vm = z.minOf { moi.vitesses[it].let { v -> if (v <= 0) 999 else v } }
                val quoi = when {
                    bloc >= 2 -> "freine plus doucement, tes roues bloquent"
                    pat >= 2 -> "accélère plus doucement, ça patine"
                    fb != null && fm != null && fm < fb -> "freine un peu plus tard"
                    fb == null && fm != null -> "essaie sans freiner, ou freine moins"
                    vm < vb - 6 -> "garde plus de vitesse, tu passes ${vb - vm} kilomètres heure moins vite"
                    fb != null && fm != null && fm > fb -> "freine un peu plus tôt pour mieux sortir"
                    rb != null && rm != null && rm > rb -> "accélère plus tôt en sortie"
                    else -> "tu perds ${dixiemes(ms)}, soigne ta trajectoire" }
                Conseil(listOfNotNull(fb, fm).minOrNull()?.let { it * 50 } ?: m, quoi)
            }.distinctBy { it.metre / 100 }.sortedBy { it.metre }
        }
    }
}

private var voix: TextToSpeech? = null
private var voixPrete = false
internal fun fermerVoix() { VoixNaturelle.taire(); try { voix?.shutdown() } catch (_: Throwable) { }; voix = null; voixPrete = false }
internal fun MainActivity.voixF1Active() = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("voixF1", true)

/** Le guetteur : phrase courte, tout de suite, dans l'oreille du bon côté ; elle coupe l'ingénieur. */
internal fun MainActivity.crier(t: String, essai: Boolean = false) {
    if (!essai && !EcouteF1.guette) return
    if (jouerVoix(t, Guetteur.oreille(t))) { try { voix?.stop() } catch (_: Throwable) { }; return }   // 5.1
    VoixNaturelle.taire()
    val v = voix; if (v == null || !voixPrete) { if (v == null) direF1(t, essai = true); return }
    v.speak(t, TextToSpeech.QUEUE_FLUSH, android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_PAN, Guetteur.oreille(t)) }, "guetteur")
}

/** Prépare la voix sans rien dire : le premier « à gauche » ne doit pas attendre. */
internal fun MainActivity.preparerVoix() { if (voix == null && (EcouteF1.guette || voixF1Active())) direF1("", essai = true) }

/** Dit une phrase ; la première fois, la voix du téléphone se prépare d'abord. */
internal fun MainActivity.direF1(t: String, essai: Boolean = false) {
    if (!essai) { if (!voixF1Active()) return; noterJournal("Ingénieur", "dit", t, false) }
    val v = voix
    if (v != null) { if (voixPrete) v.speak(t, TextToSpeech.QUEUE_ADD, null, "f1"); return }
    voix = TextToSpeech(applicationContext) { ok -> main.post {
        val x = voix ?: return@post
        if (ok == TextToSpeech.SUCCESS && x.setLanguage(Locale.FRANCE) >= TextToSpeech.LANG_AVAILABLE) { voixPrete = true; VoixNaturelle.meilleure(x)?.let { m -> x.voice = m }; x.setSpeechRate(1.05f); x.speak(t, TextToSpeech.QUEUE_ADD, null, "f1") }
        else { fermerVoix(); toast("Pas de voix française sur ce téléphone : installe-la dans Réglages, Synthèse vocale") } } }
}

internal fun MainActivity.vuesIngenieur() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val tout = p.getBoolean("voixF1Tout", true); EcouteF1.ingenieur.bavard = tout
    content.addView(card(title("🎧 Ingénieur de course"), switchRow("Il me parle pendant la course", voixF1Active()) { c -> p.edit().putBoolean("voixF1", c).apply() },
        switchRow("Il dit aussi ma position et les drapeaux bleus", tout) { c -> p.edit().putBoolean("voixF1Tout", c).apply(); EcouteF1.ingenieur.bavard = c },
        body("Il lui faut au moins deux tours propres pour donner ses premiers conseils. Il parle avant l'endroit, jamais pendant un freinage."),
        button("Essayer la voix") { direF1("Ici ton ingénieur. Dans 200 mètres, freine un peu plus tard.", essai = true) }))
    content.addView(card(title("👂 Guetteur"), switchRow("Il me dit qui est à côté de moi", EcouteF1.guette) { c -> p.edit().putBoolean("guetteurF1", c).apply(); EcouteF1.guette = c },
        body("« À gauche », « à droite », « des deux côtés », « libre ». Avec un casque ou des écouteurs sur le téléphone, la voix vient du bon côté. Il se tait contre la montre et au stand."),
        twoButtons("Essayer à gauche", { crier(Guetteur.GAUCHE, essai = true) }, "Essayer à droite", { crier(Guetteur.DROITE, essai = true) }),
        switchRow("Inverser gauche et droite, s'il se trompe de côté", EcouteF1.guetteur.inverse) { c -> p.edit().putBoolean("guetteurInverse", c).apply(); EcouteF1.guetteur.inverse = c }))
    content.addView(card(title("📟 Tableau de bord"), body("Pose le téléphone derrière ta manette : rapport, vitesse, écart avec ton meilleur tour, pneus. Touche l'écran pour en sortir."),
        twoButtons("Ouvrir", { ouvrirTableauF1(false) }, "Démonstration", { ouvrirTableauF1(true) })))
}

internal fun MainActivity.ouvrirTableauF1(demo: Boolean) {
    val d = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen); val v = TableauF1(this, demo); v.setOnClickListener { d.dismiss() }
    d.setContentView(v); d.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    try { d.show() } catch (_: Throwable) { }
}

/** Ce que montre le tableau de bord à un instant. */
internal class InstantF1(val rapport: String, val vitesse: Int, val voyants: Int, val ecart: Int?, val temps: Long, val tour: Int, val position: Int, val usure: FloatArray, val frein: Float, val accel: Float, val drs: Boolean, val bloque: Boolean, val vivant: Boolean, val gauche: Boolean = false, val droite: Boolean = false)
internal fun rapportDit(r: Int) = when { r < 0 -> "R"; r == 0 -> "N"; else -> "$r" }
internal fun chronoDit(ms: Long) = "%d:%02d.%d".format(Locale.US, ms / 60000, ms % 60000 / 1000, ms % 1000 / 100)

internal class TableauF1(c: Context, private val demo: Boolean) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = android.graphics.Typeface.DEFAULT_BOLD }; private val r = RectF(); private val debut = System.currentTimeMillis()
    private fun instant(): InstantF1 {
        val t = System.currentTimeMillis()
        if (demo) { val x = (t - debut) / 1000.0; val k = (x % 8) / 8; val fr = k > 0.8; val v = if (fr) 310 - ((k - 0.8) * 1000).toInt() else 110 + (k * 250).toInt(); val g = (v / 42 + 1).coerceIn(1, 8)
            return InstantF1("$g", v, if (fr) 0 else ((v % 42) * 100 / 42), (Math.sin(x / 5) * 400).toInt(), t - debut, 3, 4, floatArrayOf(22f, 25f, 48f, 55f), if (fr) 0.8f else 0f, if (fr) 0f else 1f, k in 0.4..0.7, k in 0.82..0.86, true, k in 0.1..0.3, k in 0.2..0.45) }
        return synchronized(EcouteF1) { val e = EcouteF1.etude; InstantF1(rapportDit(e.rapport), e.vitesse, e.voyants, e.ecart(), e.tempsTour, e.numeroTour, e.position, e.usure.copyOf(), e.frein, e.accel, e.drs, t - e.bloqueA < 700L, t - EcouteF1.dernier < 2000L, EcouteF1.guetteur.gauche, EcouteF1.guetteur.droite) }
    }
    private fun ecrire(c: Canvas, s: String, x: Float, y: Float, taille: Float, couleur: Int, a: Paint.Align = Paint.Align.CENTER) { p.color = couleur; p.textSize = taille; p.textAlign = a; p.style = Paint.Style.FILL; c.drawText(s, x, y, p) }
    private fun bloc(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, couleur: Int) { p.color = couleur; p.style = Paint.Style.FILL; r.set(x0, y0, x1, y1); c.drawRoundRect(r, 10f, 10f, p) }

    override fun onDraw(c: Canvas) {
        val i = instant(); val l = width.toFloat(); val h = height.toFloat(); val u = minOf(l, h); c.drawColor(if (i.bloque) 0xFF5A0010.toInt() else 0xFF000000.toInt())
        val gris = 0xFF9A9CA3.toInt(); val vert = 0xFF1EE05A.toInt(); val rouge = 0xFFFF4040.toInt(); val blanc = 0xFFFFFFFF.toInt()
        // Guetteur : le bord de l'écran s'allume du côté de la voiture
        if (i.gauche) bloc(c, 0f, 0f, l * 0.035f, h, 0xFFFF8A1F.toInt()); if (i.droite) bloc(c, l * 0.965f, 0f, l, h, 0xFFFF8A1F.toInt())
        // Voyants de régime
        val n = 15; val pas = l * 0.9f / n; for (k in 0 until n) { val on = i.voyants * n / 100 > k; bloc(c, l * 0.05f + k * pas + pas * 0.1f, h * 0.04f, l * 0.05f + (k + 1) * pas - pas * 0.1f, h * 0.11f, if (!on) 0xFF222428.toInt() else if (k < 5) vert else if (k < 10) rouge else 0xFF9B6BFF.toInt()) }
        ecrire(c, i.rapport, l / 2, h * 0.62f, u * 0.55f, blanc); ecrire(c, "${i.vitesse} km/h", l / 2, h * 0.76f, u * 0.10f, blanc)
        val e = i.ecart; ecrire(c, if (e == null) "–.–" else (if (e >= 0) "+" else "−") + "%.2f".format(Locale.US, Math.abs(e) / 1000f), l * 0.20f, h * 0.36f, u * 0.17f, if (e == null) gris else if (e <= 0) vert else rouge); ecrire(c, "écart au meilleur tour", l * 0.20f, h * 0.44f, u * 0.045f, gris)
        ecrire(c, chronoDit(i.temps), l * 0.20f, h * 0.64f, u * 0.12f, blanc); ecrire(c, "tour ${maxOf(0, i.tour)}" + if (i.position in 1..22) "  ·  P${i.position}" else "", l * 0.20f, h * 0.73f, u * 0.06f, gris)
        // Pneus : arrière gauche, arrière droit, avant gauche, avant droit
        for ((k, x) in listOf(2 to (0 to 0), 3 to (1 to 0), 0 to (0 to 1), 1 to (1 to 1))) { val x0 = l * (0.70f + 0.13f * x.first); val y0 = h * (0.22f + 0.25f * x.second); val w = i.usure[k]
            bloc(c, x0, y0, x0 + l * 0.11f, y0 + h * 0.21f, if (w < 0) 0xFF222428.toInt() else if (w < 40) 0xFF14532D.toInt() else if (w < 65) 0xFF7A5A00.toInt() else 0xFF7A1020.toInt()); ecrire(c, if (w < 0) "–" else "${w.toInt()} %", x0 + l * 0.055f, y0 + h * 0.135f, u * 0.075f, blanc) }
        ecrire(c, "usure des pneus", l * 0.825f, h * 0.76f, u * 0.045f, gris)
        bloc(c, l * 0.05f, h * 0.84f, l * 0.95f, h * 0.88f, 0xFF222428.toInt()); bloc(c, l * 0.05f, h * 0.84f, l * (0.05f + 0.9f * i.accel.coerceIn(0f, 1f)), h * 0.88f, vert)
        bloc(c, l * 0.05f, h * 0.90f, l * 0.95f, h * 0.94f, 0xFF222428.toInt()); bloc(c, l * 0.05f, h * 0.90f, l * (0.05f + 0.9f * i.frein.coerceIn(0f, 1f)), h * 0.94f, rouge)
        if (i.drs) { bloc(c, l * 0.42f, h * 0.13f, l * 0.58f, h * 0.20f, vert); ecrire(c, "DRS", l / 2, h * 0.185f, u * 0.06f, 0xFF000000.toInt()) }
        if (!i.vivant) ecrire(c, "En attente du jeu…", l / 2, h * 0.82f, u * 0.06f, ACCENT)
        postInvalidateDelayed(33L)
    }
}
