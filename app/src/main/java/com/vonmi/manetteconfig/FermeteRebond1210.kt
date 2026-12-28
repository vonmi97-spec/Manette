package com.vonmi.manetteconfig

import android.content.Context

/*
 * 12.1 : le stick plus ferme et sans rebond, sans rien ajouter à la manette.
 * 12.7 : l'anti-rebond n'écrit plus rien pendant le jeu. De 12.1 à 12.6, la zone morte changeait pendant que le stick était poussé ; le stick gauche s'est bloqué deux fois dans la manette (débrancher le débloquait).
 * La zone du niveau choisi est maintenant posée une seule fois, avec les réglages. Calculé sur ses enregistrements : au niveau fort, 80 % des rebonds cachés à gauche et 94 % à droite, départ 14 à 22 ms plus tard.
 */
internal object AntiRebond {
    /** 19.1 : un niveau de plus. Stick droit : rebonds cachés de 16 à 25 % : 76 → 84 % (2K26), 96 → 98 (FC 24) ; départ 15 ms plus tard. */
    val ZONES = listOf(0, 7, 8, 10, 12, 14, 16, 25); val NOMS = listOf("coupé", "léger", "normal", "fort", "maximum", "extrême", "extrême +", "au maximum"); val niveaux = java.util.concurrent.atomic.AtomicIntegerArray(intArrayOf(2, 2))
    fun zone(s: Int) = ZONES[niveaux.get(s)]
    /** 19.7 : stick droit des jeux d'aventure, « normal » au plus : c'est la caméra et la visée. Sur 114 visées dans Horizon, la zone de 16 % cachait 25 % du temps de poussée et 108 petits gestes sur 732 ; à 8 %, 8 % du temps. */
    const val CLE_JEU = "rebondDroit_jeu"; const val AVENTURE = 2; @Volatile var selonJeu = true
    /** Niveau qui agit dans ce jeu (fonction pure, testée). */
    fun niveau(s: Int, jeu: String?): Int = niveaux.get(s).let { if (s == 1 && selonJeu && jeu != null && jeu in ArretNet.AVENTURE) minOf(it, AVENTURE) else it }
    fun zonePour(s: Int, jeu: String?) = ZONES[niveau(s, jeu)]
    fun regler(s: Int, n: Int) { niveaux.set(s, n) }
    /** Zone à poser : celle du niveau, jamais plus petite que celle du stick ; F1 et hors jeu, rien ne change (fonction pure, testée). */
    fun avec(base: Int?, niveau: Int, jeu: String?): Int? = if (niveau <= 0 || jeu == null || jeu == "f1") base else maxOf(base ?: 0, ZONES[niveau])
}
private fun MainActivity.frP() = getSharedPreferences("etat", Context.MODE_PRIVATE)

/** À la connexion. 12.7, une seule fois : les réglages préparés avec l'ancienne zone sont oubliés, et la fermeté de L2 et de R2 revient à la normale (les blocages ont commencé avec elle). */
internal fun MainActivity.rebondConnexion() { val p = frP()
    if (!p.contains("rebond1270")) { p.edit().putBoolean("rebond1270", true).remove("antiRebondSale_0").remove("antiRebondSale_1").remove("fermeteG_0").remove("fermeteG_1").apply(); oublierTramesPretes(); noterJournal("L2 et R2", "fermeté", "remise à la normale (12.7)", false) }
    if (!p.contains("r2jeu1870")) { p.edit().putBoolean("r2jeu1870", true).apply(); oublierTramesPretes() }   // 18.7 : les courbes de R2 des jeux d'aventure changent
    if (!p.contains("droitMax1910")) { p.edit().putBoolean("droitMax1910", true).putInt("fermete_1", Fermete.MAX).putInt("rebond_1", Fermete.MAX).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 4000L)   // 19.1 : demandé par le joueur
        noterJournal("Stick droit", "fermeté et anti-rebond", "au maximum (19.1)", false) }
    if (!p.contains("rebond1970")) { p.edit().putBoolean("rebond1970", true).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 4000L) }   // 19.7 : la zone du stick droit change en aventure
    if (!p.contains("visee1930")) { p.edit().putBoolean("visee1930", true).putBoolean(Visee.CLE_PRECISE, true).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 4000L); noterJournal("Stick droit", "visée à part", "précise (19.3)", false) }   // demandé par le joueur
    lireFermete(); lireFermeteG(); lireRebondG(); lireLatitude(); lireLongitude(); lireAltitude(); lireVisee() }

/** Fermeté : le même effet dans le jeu demande un peu plus de pouce, surtout au début, comme un ressort plus dur. Le maximum ne recule presque pas. */
internal object Fermete {
    val niveaux = IntArray(2); val NOMS = listOf("normal", "plus ferme", "très ferme", "ultra ferme", "maximum", "extrême", "extrême +", "au maximum")   // 12.2, 16.7 : deux niveaux de plus à chaque fois
    /** 16.9 : L2 et R2 ont les mêmes niveaux que les sticks. */
    val NOMS_G = NOMS.dropLast(1)
    /**
     * 19.1, à sa demande, le plus dur possible, quart, moitié, trois quarts et maximum à 13, 16,5, 19 et 21,5° au moins. Plus loin, les paliers se toucheraient et le stick deviendrait un bouton.
     * Calculé sur ses 302 gestes de 2K26 : 80 % de force 10 ms plus tard, 3 gestes sur 100 n'y arrivent plus. Une longitude courte rendrait ce que la fermeté prend : à ce niveau, elle compte comme normale.
     */
    const val MAX = 7; val DUR = listOf(26, 33, 38, 43)
    /**
     * Dernier niveau permis. 19.2 : le stick gauche aussi, à sa demande, éteint au départ. Calculé sur ses départs (867 dans 2K26, 872 dans FC 24, 927 dans Dragon Age) : moitié de la force 70 ms plus tard qu'avec ses réglages
     * du 28/12, et 16, 9 et 14 départs sur 100 n'arrivent pas à 80 % de force en 0,6 s. La zone de 25 % ne coûte alors que 4 à 6 ms : rebonds cachés 87 → 93, 82 → 89 et 78 → 89 %.
     */
    fun dernier(@Suppress("UNUSED_PARAMETER") side: Int) = MAX
    fun longitude(niveau: Int, longitude: Int) = if (niveau == MAX) maxOf(longitude, Longitude.NORMALE) else longitude
    private fun dur(d: Map<Int, Int>): Map<Int, Int> { val x = maxOf(d.getValue(98), DUR[3]); val c = minOf(maxOf(d.getValue(75), DUR[2]), x - 3); val b = minOf(maxOf(d.getValue(50), DUR[1]), c - 3); return mapOf(25 to minOf(maxOf(d.getValue(25), DUR[0]), b - 3), 50 to b, 75 to c, 98 to x) }
    /** De combien le maximum recule, en demi-degrés. Au-delà de « maximum », les paliers se touchaient : pour durcir encore, il faut plus de course (16.7). */
    private val RECUL = intArrayOf(0, 1, 2, 3, 4, 8, 13)
    private val PARTS = listOf(null, doubleArrayOf(1.15, 1.10, 1.03), doubleArrayOf(1.30, 1.20, 1.05), doubleArrayOf(1.50, 1.28, 1.08), doubleArrayOf(1.75, 1.36, 1.10), doubleArrayOf(2.10, 1.65, 1.35), doubleArrayOf(2.50, 1.95, 1.55))
    /** Quart, moitié, trois quarts, maximum en demi-degrés, toujours dans l'ordre (fonction pure, testée). */
    fun adapter(d: Map<Int, Int>, niveau: Int): Map<Int, Int> { if (niveau == MAX && d.size == 4) return dur(adapter(d, MAX - 1)); val p = PARTS.getOrNull(niveau) ?: return d; if (d.size != 4) return d
        val x = maxOf(d.getValue(98), minOf(43, d.getValue(98) + RECUL[niveau])); val v = listOf(25, 50, 75).mapIndexed { i, k -> Math.round(d.getValue(k) * p[i]).toInt() }.toMutableList()
        v[2] = maxOf(d.getValue(75), minOf(v[2], x - 3)); v[1] = maxOf(d.getValue(50), minOf(v[1], v[2] - 3)); v[0] = maxOf(d.getValue(25), minOf(v[0], v[1] - 3)); return mapOf(25 to v[0], 50 to v[1], 75 to v[2], 98 to x) }
}
internal fun MainActivity.lireFermete() { val p = frP(); AntiRebond.selonJeu = p.getBoolean(AntiRebond.CLE_JEU, true); for (s in 0..1) Fermete.niveaux[s] = p.getInt("fermete_$s", 0).coerceIn(0, Fermete.dernier(s)); for (s in 0..1) AntiRebond.regler(s, p.getInt("rebond_$s", if (p.getBoolean("antiRebond", true)) 2 else 0).coerceIn(0, Fermete.dernier(s))) }
internal fun detailFermeteSticks(): String = listOf(0 to "Gauche", 1 to "Droit").joinToString("\n") { (s, n) -> "$n : ${Fermete.NOMS[Fermete.niveaux[s]]}, anti-rebond ${AntiRebond.NOMS[AntiRebond.niveaux.get(s)]}" + (if (s == 1 && AntiRebond.selonJeu && AntiRebond.niveaux.get(1) > AntiRebond.AVENTURE) ", sauf en aventure : ${AntiRebond.NOMS[AntiRebond.AVENTURE]}" else "") } 
/** [lignes] : 0 à 3 les sticks, 4 à 7 les gâchettes. */
internal fun MainActivity.choisirFermete(lignes: IntRange = 0..7) { val f = Fermete; val r = AntiRebond
    dialogue().setTitle("Fermeté et rebond").setItems(listOf("Stick gauche, fermeté : ${f.NOMS[f.niveaux[0]]}", "Stick droit, fermeté : ${f.NOMS[f.niveaux[1]]}", "Stick gauche, anti-rebond : ${r.NOMS[r.niveaux.get(0)]}", "Stick droit, anti-rebond : ${r.NOMS[r.niveaux.get(1)]}", "L2, fermeté : ${f.NOMS_G[FermeteG.niveaux[0]]}", "R2, fermeté : ${f.NOMS_G[FermeteG.niveaux[1]]}", "L2, anti-rebond : ${RebondG.NOMS[RebondG.niveaux.get(0)]}", "R2, anti-rebond : ${RebondG.NOMS[RebondG.niveaux.get(1)]}").slice(lignes).toTypedArray()) { _, k -> val i = lignes.first + k; if (i < 2) choisirNiveau(i) else if (i < 4) choisirRebond(i - 2) else if (i < 6) choisirFermeteG(i - 4) else choisirRebondG(i - 6) }.setNegativeButton("Fermer", null).show() }
/** Part des dépassements cachés et retard au départ en ms, calculés sur ses parties, par niveau. */
private val CACHES = listOf(listOf(73, 75, 77, 80, 83, 85, 87, 91), listOf(87, 89, 92, 94, 96, 97, 98, 99)); private val RETARDS = listOf(listOf(0, 7, 13, 22, 30, 37, 43, 65), listOf(0, 4, 8, 14, 19, 24, 29, 45))
private fun MainActivity.choisirRebond(s: Int) { val x = AntiRebond; val cote = if (s == 0) "gauche" else "droit"
    dialogue().setTitle("Stick $cote : anti-rebond\nQuand tu le lâches d'un coup").setSingleChoiceItems(x.NOMS.take(Fermete.dernier(s) + 1).mapIndexed { i, n -> n.replaceFirstChar { it.uppercase() } + "\nenviron ${CACHES[s][i]} % des rebonds cachés" + (if (i == 0) "" else ", départ ${RETARDS[s][i]} ms plus tard, rien ne bouge sous ${CourseSticks.texteDegres(AntiRebond.ZONES[i] * 46 / 100)}") }.toTypedArray(), x.niveaux.get(s)) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        x.regler(s, i); frP().edit().putInt("rebond_$s", i).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick $cote", "anti-rebond", x.NOMS[i], false); toast("Stick $cote, anti-rebond : ${x.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).also { b -> if (s == 1) b.setNeutralButton(if (x.selonJeu) "Pareil partout" else "Selon le jeu") { _, _ ->
            if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setNeutralButton }
            x.selonJeu = !x.selonJeu; frP().edit().putBoolean(x.CLE_JEU, x.selonJeu).apply(); oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
            noterJournal("Stick droit", "anti-rebond selon le jeu", if (x.selonJeu) "allumé" else "éteint", false); toast(if (x.selonJeu) "Stick droit : anti-rebond plus léger en aventure" else "Stick droit : le même anti-rebond partout"); rebuildKeepScroll() } }.show() }
private fun MainActivity.choisirNiveau(s: Int) { val f = Fermete; val jeu = jeuADegres(); val cote = if (s == 0) "gauche" else "droit"
    val ex = jeu?.let { j -> (degresBrut(j, s)?.takeIf { it.demis.isNotEmpty() } ?: DegresFoot.tous(j, s).firstOrNull { it.demis.isNotEmpty() })?.let { HauteurSticks.selonHauteur(it, j, s) } }
    val aides = listOf("comme maintenant", "un peu plus de pouce pour le même effet", "nettement plus de pouce, surtout au début", "le début demande moitié plus de pouce, la fin monte plus vite", "presque tout l'effet arrive à la fin de la course", "il faut aller plus loin pour être à fond", "très dur : il faut pousser presque jusqu'au bord", "le plus dur possible : presque rien avant la moitié, tout à la fin" + if (s == 0) " ; tes départs sont nettement plus lents" else "")
    dialogue().setTitle("Stick $cote : fermeté" + (ex?.let { "\n${it.nom}" } ?: "")).setSingleChoiceItems(f.NOMS.take(f.dernier(s) + 1).mapIndexed { i, n -> "${n.replaceFirstChar { it.uppercase() }}\n${aides[i]}" + (ex?.let { p -> "\n" + f.adapter(p.demis, i).values.joinToString(" · ") { CourseSticks.texteDegres(it) } } ?: "") }.toTypedArray(), f.niveaux[s]) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        frP().edit().putInt("fermete_$s", i).apply(); f.niveaux[s] = i; main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick $cote", "fermeté", f.NOMS[i], false); toast("Stick $cote : ${f.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
