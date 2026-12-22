package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 4.1 : santé des sticks. Deux temps : sticks lâchés 4 s, puis poussés à fond dans tous les sens et lâchés, 20 s. On mesure l'écart au centre après chaque lâcher
 * et la course dans 8 directions, puis on propose la plus petite zone morte sûre (le pire écart vu + 2 points). Lecture seule tant que le joueur n'accepte pas.
 * Repère : ses parties du 22/12/2026, retour au centre à 1 % en général, 1 à 3 % dans 95 % des cas.
 */
internal class MesureStick {
    var repos = 0f; var retours = 0; val bords = FloatArray(8)
    private var loin = false; private var calmeDepuis = 0L; private var cx = 0f; private var cy = 0f
    /** Une position, à l'instant t (testée). Un écart ne compte que stick immobile depuis 0,3 s et sous 25 %. */
    fun noter(x: Float, y: Float, t: Long) {
        val a = kotlin.math.hypot(x, y)
        if (a > 0.5f) loin = true
        val s = Math.floorMod(Math.round(Math.atan2(y.toDouble(), x.toDouble()) / (Math.PI / 4)).toInt(), 8); if (a > bords[s]) bords[s] = a
        if (a > 0.25f) { calmeDepuis = 0L; return }
        if (calmeDepuis == 0L || kotlin.math.hypot(x - cx, y - cy) > 0.02f) { calmeDepuis = t; cx = x; cy = y; return }
        if (t - calmeDepuis >= 300L) { if (a > repos) repos = a; if (loin) { retours++; loin = false } }
    }
}

internal class ResultatSante(val repos: Int, val bord: Int, val retours: Int, val directions: Int) {
    val complet: Boolean get() = retours >= 5 && directions == 8
    /** Plus petite zone morte sûre, en % ; null si le stick dérive trop pour être masqué sans gêner (fonction pure, testée). */
    val zone: Int? get() = (repos + 2).coerceAtLeast(3).takeIf { it <= 12 }
    val verdict: String get() = when { repos >= 11 -> "usé : il ne revient plus près du centre"; repos >= 6 -> "commence à dériver"; bord < 95 -> "n'atteint plus le bord partout"; else -> "en bon état" }
    fun texte() = "$repos,$bord,$retours,$directions"
}
internal fun resultatSante(m: MesureStick) = ResultatSante(kotlin.math.ceil(m.repos * 100f - 0.01f).toInt(), Math.round(m.bords.filter { it >= 0.6f }.minOrNull()?.let { it * 100f } ?: 0f).coerceAtMost(100), m.retours, m.bords.count { it >= 0.6f })
internal fun lireSante(s: String?): ResultatSante? = s?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 4 }?.let { ResultatSante(it[0], it[1], it[2], it[3]) }

internal object SanteSticks {
    @Volatile var actif = false
    var mesures = arrayOf(MesureStick(), MesureStick()); var debut = 0L
    const val REPOS_MS = 4000L
    const val TOTAL_MS = 24000L
    val x = FloatArray(4); var recu = 0L
    var vue: android.widget.TextView? = null
}

/** Trame des sticks pendant la mesure : vrai = elle lui est réservée. */
internal fun santeRecoit(payload: ByteArray): Boolean {
    if (!SanteSticks.actif) return false
    if (payload[0].toInt() == 8 && payload.size >= 18) {
        fun v(i: Int) = ((payload[2 + i * 2].toInt() and 0xFF) or (payload[3 + i * 2].toInt() shl 8)).toShort() / 32768f
        val s = SanteSticks; s.x[0] = v(0); s.x[1] = v(1); s.x[2] = v(4); s.x[3] = v(5); s.recu = System.currentTimeMillis()
        for (i in 0..1) s.mesures[i].noter(s.x[i * 2], s.x[i * 2 + 1], s.recu)
    }
    return true
}

internal fun MainActivity.lancerSante() {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (jeuTousEnCours || bancActif || prechauffeEnCours || etapesEcriture > 0 || miroirActif() || miroirEnConstruction()) { toast("L'appli prépare le jeu : réessaie dans quelques secondes"); return }
    val s = SanteSticks; s.mesures = arrayOf(MesureStick(), MesureStick()); s.recu = 0L; s.debut = System.currentTimeMillis(); s.actif = true; bancActif = true
    setStreams(3); rebuildKeepScroll(); suivreSante()
}

private fun MainActivity.suivreSante() {
    val s = SanteSticks; if (!s.actif) return
    val t = System.currentTimeMillis(); val e = t - s.debut
    if (!scuf.ready || !auPremierPlan) { arreterSante(); return }
    // Un stick immobile n'envoie pas forcément de trame : sa dernière position compte
    if (s.recu != 0L) for (i in 0..1) s.mesures[i].noter(s.x[i * 2], s.x[i * 2 + 1], t)
    s.vue?.text = if (e < SanteSticks.REPOS_MS) "1/2 · Lâche les deux sticks, ne touche à rien : ${(SanteSticks.REPOS_MS - e) / 1000 + 1} s"
        else "2/2 · Pousse chaque stick à fond et lâche-le, dans tous les sens : ${(SanteSticks.TOTAL_MS - e) / 1000 + 1} s\nGauche : ${s.mesures[0].retours} lâchers, ${s.mesures[0].bords.count { it >= 0.6f }} directions sur 8 · Droit : ${s.mesures[1].retours} lâchers, ${s.mesures[1].bords.count { it >= 0.6f }} sur 8"
    if (e < SanteSticks.TOTAL_MS) { main.postDelayed({ suivreSante() }, 50L); return }
    val r = s.mesures.map { resultatSante(it) }; val sansSignal = s.recu == 0L
    arreterSante()
    if (sansSignal) { toast("La manette n'a envoyé aucune position : relis la manette et recommence"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val ed = p.edit()
    for (i in 0..1) if (r[i].complet) { p.getString("sante_$i", null)?.let { ed.putString("santeAvant_$i", it) }; ed.putString("sante_$i", r[i].texte()) }
    ed.putString("santeDate", java.text.SimpleDateFormat("dd/MM à HH:mm", java.util.Locale.FRANCE).format(java.util.Date())).apply()
    noterJournal("Santé des sticks", "mesure", (0..1).joinToString(" · ") { "${if (it == 0) "gauche" else "droit"} : centre ${r[it].repos} %, bord ${r[it].bord} %, ${r[it].retours} lâchers, ${r[it].directions}/8 directions" }, false)
    if (r.any { !it.complet }) toast("Mesure incomplète pour le stick ${(0..1).filter { !r[it].complet }.joinToString(" et ") { if (it == 0) "gauche" else "droit" }} : pousse-le dans les 8 sens")
    rebuildKeepScroll()
}

internal fun MainActivity.arreterSante() {
    if (!SanteSticks.actif) return
    SanteSticks.actif = false; SanteSticks.vue = null; bancActif = false
    setStreams(modeFor(currentTab)); appliquerVoulues(); rebuildKeepScroll()
}

/** Zone morte acceptée pour un stick : elle remplace celle du jeu, dans tous les jeux. */
internal fun MainActivity.zoneSante(side: Int): Int? = getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("santeZone_$side", -1).takeIf { it in 3..12 }

internal fun MainActivity.choisirZonesSante(on: Boolean) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (jeuTousEnCours || bancActif || etapesEcriture > 0) { toast("Patiente : un jeu est en train de se régler"); return }
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }
    if (g == null) { toast("Active d'abord un jeu"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val ed = p.edit()
    for (i in 0..1) { val z = lireSante(p.getString("sante_$i", null))?.zone; if (on && z != null) ed.putInt("santeZone_$i", z) else ed.remove("santeZone_$i") }
    ed.apply()
    noterJournal("Santé des sticks", "zones mortes", if (on) "gauche ${zoneSante(0) ?: "du jeu"}, droit ${zoneSante(1) ?: "du jeu"}" else "celles du jeu remises", false)
    jeuReglageAvecPack(g, packChoisi(g)); rebuildKeepScroll()
}

internal fun MainActivity.buildSante() {
    val s = SanteSticks; val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (s.actif) {
        val t = texte("", 16f, TEXT); s.vue = t
        content.addView(card(title("🩺 Mesure en cours"), t, button("Arrêter") { arreterSante() })); return
    }
    content.addView(card(title("🩺 Santé des sticks"), body("24 secondes, manette connectée, sans jouer. L'appli regarde si tes sticks reviennent bien au centre et vont bien jusqu'au bord. Rien n'est modifié pendant la mesure."),
        button("Mesurer mes sticks") { lancerSante() }))
    val r = (0..1).map { lireSante(p.getString("sante_$it", null)) }
    if (r.all { it == null }) return
    val v = arrayListOf<View>(title("Résultat du ${p.getString("santeDate", "")}"))
    for (i in 0..1) { val x = r[i] ?: continue; val av = lireSante(p.getString("santeAvant_$i", null))
        v.add(label("Stick ${if (i == 0) "gauche" else "droit"} : ${x.verdict}"))
        v.add(body("Retour au centre à ${x.repos} % près" + (if (av != null) " (${av.repos} % la fois d'avant)" else "") + ", bord atteint à ${x.bord} %.\n" + (x.zone?.let { "Plus petite zone morte sûre : $it %." } ?: "Une zone morte assez grande pour le cacher gênerait le jeu : ce stick est à remplacer."))) }
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }; val pk = g?.let { packChoisi(it) }
    if (g != null && pk != null) { val z = jeuAjusteAuPack(g, pk).zones; v.add(body("Zones mortes en place dans ${g.nom} : ${z[0]} % à gauche, ${z[1]} % à droite.")) }
    val poses = (0..1).any { zoneSante(it) != null }; val nouveau = (0..1).any { r[it]?.zone != zoneSante(it) }
    if (r.any { it?.zone != null } && nouveau) v.add(button("Mettre ces zones dans tous mes jeux") { choisirZonesSante(true) })
    if (poses) v.add(button("Remettre les zones des jeux") { choisirZonesSante(false) })
    v.add(body("Plus petite = le stick réagit plus tôt. Si le personnage ou la caméra bouge tout seul, remets celles des jeux."))
    content.addView(card(*v.toTypedArray()))
}
