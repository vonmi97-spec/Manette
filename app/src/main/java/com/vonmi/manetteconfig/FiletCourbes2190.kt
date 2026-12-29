package com.vonmi.manetteconfig

/**
 * 21.9 : le filet des courbes. Les effets des sticks (gyroscope, frein, deux temps, tir sans secousse) posent une courbe pour un court moment, puis remettent la bonne. Si cette remise se perdait, le stick restait trop doux :
 * jusqu'à 2 min sur le profil joué, et plus longtemps sur le profil prêt d'une gâchette, que personne ne relisait.
 * Maintenant, stick calme et effets finis, l'appli relit la courbe et la réécrit avec réponse si elle est fausse. Une lecture au plus toutes les 10 s par courbe : rien ne part pendant un geste.
 */
internal object FiletCourbes { const val CALME_MS = 700L; const val ECART_MS = 10_000L
    val ecrites = HashMap<String, Long>(); val relues = HashMap<String, Long>(); var enCours = false; var boucle = false; var lectures = 0; var reparees = 0
    /** Le moment de relire cette courbe est-il venu ? (fonction pure, testée) */
    fun pret(ecrite: Long, relue: Long?, maintenant: Long) = maintenant - ecrite >= CALME_MS && (relue == null || maintenant - relue >= ECART_MS)
    fun vider() { ecrites.clear(); relues.clear(); enCours = false } }
private fun provisoireSur(p: Int, side: Int) = SlowMotion.ou[side] == p || side == 1 && EffetGyro.ou == p || PoseSport.cotes[side].ou == p || TirSansSecousse.episodes[side].ou == p
/** La courbe que ce profil doit porter, effets finis. */
private fun MainActivity.courbeVoulue(p: Int, side: Int): ByteArray? = miroirs.firstOrNull { it.slot == p }?.copie?.get("99:$side") ?: courbeEcrite(p, side)
internal fun MainActivity.noterFilet(p: Int, side: Int) { FiletCourbes.ecrites["$p:$side"] = System.currentTimeMillis(); surveillerFilet() }
private fun MainActivity.surveillerFilet() { val f = FiletCourbes; if (f.boucle) return; f.boucle = true
    main.postDelayed({ f.boucle = false; if (!scuf.ready || EnLigne.actif) f.vider() else { passerFilet(); if (f.ecrites.isNotEmpty()) surveillerFilet() } }, 500L) }
private fun MainActivity.passerFilet() { val f = FiletCourbes; if (f.enCours || coupEnCours() || bancActif || jeuTousEnCours || prechauffeEnCours) return; val t = System.currentTimeMillis()
    val k = f.ecrites.entries.firstOrNull { (k, e) -> f.pret(e, f.relues[k], t) && k.split(":").let { stickAmplitude[it[1].toInt()] < 0.1f && !provisoireSur(it[0].toInt(), it[1].toInt()) } }?.key ?: return
    val (p, s) = k.split(":").map { it.toInt() }; val d = courbeVoulue(p, s); val ecrite = f.ecrites.remove(k); if (d == null) return
    f.relues[k] = t; f.enCours = true; f.lectures++
    relireBlocs(p, mapOf("99:$s" to d)) { faux -> f.enCours = false
        if (faux.isEmpty() || !scuf.ready) return@relireBlocs
        if (f.ecrites[k] != null || provisoireSur(p, s) || courbeVoulue(p, s)?.contentEquals(d) != true) { if (f.ecrites[k] == null && ecrite != null) f.ecrites[k] = System.currentTimeMillis(); surveillerFilet(); return@relireBlocs }   // un geste est arrivé entre-temps : on relira
        f.reparees++; envoyerBlocs(p, faux, false); noterJournal(if (s == 0) "Stick gauche" else "Stick droit", "courbe remise en place", "profil $p : la fin d'un effet n'était pas arrivée, la bonne courbe est réécrite", true) } }
