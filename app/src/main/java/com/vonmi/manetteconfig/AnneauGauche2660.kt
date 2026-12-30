package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 26.6 : un anneau sous le stick gauche (le sien, posé le 30/12) : le stick résiste et le pouce s'arrête vers 65 % au lieu de 99. L'arrêt net attendait 84 % : il ne partait presque plus, et posé il aurait coupé la course.
 * L'appli apprend toute seule où ce stick s'arrête d'habitude et rapproche d'autant le seuil et la courbe de l'arrêt net. Anneau enlevé : elle le voit et tout revient.
 * Rejoué dans FC 24 avec l'anneau, 68 tenues : la force tombe en 44 et 46 ms au lieu de 77 et 105, avec 1 à 3 coupures brèves par minute.
 * Reconnaissance : la position habituelle de 24 tenues d'au moins 0,5 s. Rejouée sur ses parties : anneau vu 5 min après sa pose ; sans anneau, crue à tort 3 min sur 700. Pas en F1 : le volant se dose.
 */
internal class TenueStick { private var en = false; private var t0 = 0L; private var r0 = 0f; private val h = LongArray(21); private val tenues = ArrayDeque<Float>()
    /** À chaque position : le nouveau niveau en %, 0 sans anneau ; null si rien ne change (classe pure, testée). */
    fun suivre(r: Float, t: Long, actuel: Int): Int? {
        if (en && r0 >= DEBUT) h[(minOf(r0, 1f) * 20).toInt()] += (t - t0).coerceIn(0L, 400L)
        r0 = r; t0 = t
        if (!en) { if (r >= DEBUT) { en = true; h.fill(0L) }; return null }
        if (r >= 0.10f) return null
        en = false; val total = h.sum(); if (total < 500L) return null
        var c = 0L; val i = h.indices.first { c += h[it]; c * 2 >= total }; tenues.addLast(minOf(1f, (i + 0.5f) / 20f)); if (tenues.size > COMBIEN) tenues.removeFirst()
        if (tenues.size < MINIMUM) return null
        val m = tenues.sorted()[tenues.size / 2]; val n = if (m < (if (actuel == 0) 0.80f else 0.88f)) maxOf(50, (m * 20 + 0.01f).toInt() * 5) else 0
        return if (n == actuel || n != 0 && actuel != 0 && kotlin.math.abs(n - actuel) <= 5) null else n }
    /** 26.7 : combien de tenues comptées, et combien il en faut. */
    val vues: Int get() = tenues.size
    fun pause() { en = false }
    fun vider() { en = false; tenues.clear() }
    companion object { const val DEBUT = 0.40f; const val COMBIEN = 24; const val MINIMUM = COMBIEN * 2 / 3 } }
internal object AnneauGauche { const val CLE = "anneauGauche"; const val DEPART = 65; @Volatile var niveau = 0; val tenue = TenueStick()
    /** « À fond » avec l'anneau : 85 % de la position habituelle (fonction pure, testée). */
    fun seuil(habituel: Float): Float = if (niveau == 0) habituel else minOf(habituel, 0.85f * niveau / 100f)
    /** Un repère pris sur toute la course, ramené à la course qui reste (fonction pure, testée). */
    fun course(x: Float): Float = if (niveau == 0) x else x * niveau / 100f
    /** La courbe de l'arrêt net, coupée un peu plus bas que la proportion : avec l'anneau, la position bouge plus (fonction pure, testée). */
    fun courbe(c: List<Pair<Int, Int>>): List<Pair<Int, Int>> { if (niveau == 0 || c.size < 3) return c; val k = 0.82f * niveau / 100f; val r = ArrayList<Pair<Int, Int>>()
        for ((i, p) in c.withIndex()) r.add((if (i == 0) p.first else if (i == c.size - 1) 100 else maxOf(Math.round(p.first * k), r.last().first + 1)) to p.second); return r }
    fun signature(side: Int, jeu: String?) = if (side != 0 || niveau == 0) "" else "|an$niveau"
    /** 27.1, F1 : avec l'anneau, le braquage maximum arrive juste avant l'endroit où son stick s'arrête. Le début, jusqu'à 25 % de course, ne bouge pas (fonction pure, testée). */
    fun volant(c: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val h = c.indexOfFirst { it.second >= 98 }; val but = niveau - 4; if (niveau == 0 || h < 1 || c[h].first <= but) return c; val f = c[h].first; val r = ArrayList<Pair<Int, Int>>()
        for (i in 0..h) { val x = c[i].first; r.add((if (i == 0) x else maxOf(if (x <= DOUX) x else Math.round(DOUX + (x - DOUX) * (but - DOUX) / (f - DOUX).toFloat()), r.last().first + 1)) to c[i].second) }
        if (h == c.size - 1) r.removeAt(r.size / 2); val d = r.last().first; val reste = c.size - r.size; for (n in 1..reste) r.add(d + (100 - d) * n / reste to 100); return r }
    const val DOUX = 25 }
private fun MainActivity.agP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireAnneauGauche() { AnneauGauche.niveau = agP().getInt(AnneauGauche.CLE, 0).let { if (it in 50..85) it else 0 } }
/** À chaque position du stick gauche, hors F1. */
internal fun MainActivity.suiviAnneauGauche(r: Float) { val x = AnneauGauche; val jeu = jeuAnticipation().substringBefore("."); if (jeu == "f1" || jeu.isEmpty()) { x.tenue.pause(); return }
    val n = x.tenue.suivre(r, System.currentTimeMillis(), x.niveau) ?: return; changerAnneau(n) }
private fun MainActivity.changerAnneau(n: Int) { val x = AnneauGauche; x.niveau = n; agP().edit().putInt(x.CLE, n).apply()
    noterJournal("Stick gauche", "anneau", if (n == 0) "le stick va de nouveau au bout" else "le stick s'arrête vers $n %", false); poserAnneau(0); if (auPremierPlan) rebuildKeepScroll() }
/** 27.2 : dit par les trois réglages ; un anneau déjà reconnu garde sa mesure. */
internal fun MainActivity.noterAnneau(avec: Boolean) { val x = AnneauGauche; if (avec == (x.niveau > 0)) return; x.tenue.vider(); changerAnneau(if (avec) x.DEPART else 0) }
/** La nouvelle courbe s'écrit quand tout est lâché. */
private fun MainActivity.poserAnneau(essai: Int) { if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours || stickAmplitude.any { it >= 0.1f }) { if (essai < 900) main.postDelayed({ poserAnneau(essai + 1) }, 200L); return }
    oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L) }
/** Affiner mes réglages : toujours là (26.7), avec ce qu'elle a déjà vu. */
internal fun texteAnneau(niveau: Int, vues: Int): Pair<String, String> = if (niveau > 0) "Anneau du stick gauche : oui" to "Ton stick s'arrête vers $niveau %. L'arrêt net et le volant de la F1 suivent tout seuls"
    else "Anneau du stick gauche : " + (if (vues < TenueStick.MINIMUM) "j'apprends" else "non") to (if (vues < TenueStick.MINIMUM) "$vues courses vues sur ${TenueStick.MINIMUM}. Joue, ou touche ici pour le dire tout de suite" else "Ton stick va jusqu'au bout. Touche ici si tu as mis un anneau")
internal fun MainActivity.ligneAnneau(): View { val x = AnneauGauche; val (titre, detail) = if (!SansAide.actif) texteAnneau(x.niveau, x.tenue.vues) else if (x.niveau > 0) "Anneau du stick gauche : oui" to "Le volant de la F1 va au bout avec l'anneau" else "Anneau du stick gauche : non" to "Touche ici si tu as mis un anneau"
    return ligne("⭕", titre, detail) {
        dialogue().setTitle("⭕ Anneau du stick gauche").setItems(arrayOf("J'ai mis un anneau\nl'arrêt net se prépare plus tôt, dès maintenant ; l'appli affine en jouant", "Je n'ai pas d'anneau\nl'arrêt net normal")) { _, i ->
            x.tenue.vider(); changerAnneau(if (i == 0) x.DEPART else 0); toast(if (i == 0) "Anneau noté : l'arrêt net s'adapte" else "Sans anneau : arrêt net normal"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() } }
