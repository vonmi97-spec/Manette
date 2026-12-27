package com.vonmi.manetteconfig

import android.content.Context

/**
 * 10.9 : les degrés des sticks aussi en millimètres : le chemin du haut du stick, d'après sa hauteur (16, 19, 20 ou 22 mm, données par le joueur). Affichage seulement : rien n'est écrit dans la manette.
 * 11.0 : un préréglage par hauteur, au choix du joueur. Les degrés de tous ses préréglages partent de sa hauteur d'habitude et s'adaptent à celle qu'il monte : degrés gardés, même chemin du pouce, ou entre les deux.
 * 11.1 : un capuchon posé sur le stick (4,7, 7,9 ou 10,4 mm, donnés par le joueur) s'ajoute à sa hauteur. Toutes les hauteurs totales sont en dixièmes de millimètre.
 * 11.2 : le point de départ des degrés est le stick seul, jamais avec un capuchon. Avant, un capuchon choisi la première fois devenait « la hauteur d'habitude » : même hauteur des deux côtés du calcul, et les degrés ne bougeaient pas.
 * Approximatif : le stick pivote un peu sous la coque, donc le vrai chemin est un peu plus long.
 */
internal object HauteurSticks {
    /** Sticks, en millimètres ; capuchons, en dixièmes, 0 : aucun. */
    val CHOIX = listOf(16, 19, 20, 22); val CAPUCHONS = listOf(0, 47, 79, 104)
    fun total(stick: Int, capuchon: Int) = if (stick <= 0) 0 else stick * 10 + capuchon
    fun mm(dixiemes: Int): String = (if (dixiemes % 10 == 0) "${dixiemes / 10}" else "${dixiemes / 10},${dixiemes % 10}") + " mm"
    /** « 16 mm + capuchon 7,9 mm ». */
    fun nom(stick: Int, capuchon: Int) = "$stick mm" + (if (capuchon == 0) "" else " + capuchon ${mm(capuchon)}")
    /** Stick et capuchon montés, stick et capuchon d'habitude, par côté. */
    val stick = IntArray(2); val capuchon = IntArray(2); val stickH = IntArray(2); val capuchonH = IntArray(2)
    /** Hauteur totale à gauche et à droite, en dixièmes, 0 : pas choisie. */
    @Volatile var gauche = 0; @Volatile var droit = 0
    fun de(side: Int) = if (side == 0) gauche else droit
    /** Hauteur avec laquelle les degrés ont été faits, et façon de les adapter, par stick. */
    val habitude = IntArray(2); val mode = IntArray(2)
    /** « Mon pouce » accepté sur ce téléphone : la hauteur montée à ce moment-là, par jeu. */
    val pouce = java.util.concurrent.ConcurrentHashMap<String, Int>()
    const val DEGRES = 0; const val MILIEU = 1; const val GESTE = 2
    private const val FIN = 21.5
    private fun sin(d: Double) = Math.sin(Math.toRadians(d))
    /** Part du chemin gardée. Un stick plus court ne peut pas demander plus que sa course ([max] en demi-degrés). */
    private fun facteur(avant: Int, monte: Int, mode: Int, max: Int): Double { if (avant <= 0 || monte <= 0 || mode == DEGRES) return 1.0; val r = avant.toDouble() / monte; val f = if (mode == GESTE) r else (1 + r) / 2
        return if (f <= 1.0) f else maxOf(1.0, minOf(f, sin(FIN) / sin(max / 2.0))) }
    private fun un(demi: Int, f: Double) = Math.round(Math.toDegrees(Math.asin(minOf(1.0, sin(demi / 2.0) * f))) * 2).toInt()
    /** Quart, moitié, trois quarts, maximum pour la hauteur montée, toujours dans l'ordre et séparés d'au moins 1° (fonction pure, testée). */
    fun adapter(d: Map<Int, Int>, avant: Int, monte: Int, mode: Int): Map<Int, Int> { if (d.size != 4 || avant == monte) return d; val f = facteur(avant, monte, mode, d.getValue(98)); if (f == 1.0) return d
        val cles = listOf(25, 50, 75, 98); val v = cles.map { un(d.getValue(it), f) }.toMutableList()
        for (i in 2 downTo 0) v[i] = minOf(v[i], v[i + 1] - 2); v[0] = maxOf(v[0], 3); for (i in 1..3) v[i] = maxOf(v[i], v[i - 1] + 2)
        return cles.zip(v).toMap() }
    /** L'angle de retour de l'arrêt net suit le maximum : sinon il couperait la force d'un stick poussé à fond (fonction pure, testée). */
    fun adapterRetour(demi: Int, avant: Int, monte: Int, mode: Int): Int = if (demi <= 0 || avant == monte) demi else un(demi, minOf(1.0, facteur(avant, monte, mode, 42)))
    fun retour(side: Int, demi: Int) = adapterRetour(demi, habitude[side], de(side), mode[side])
    /** 12.1 : la hauteur, puis la fermeté. */
    /** 17.7 : la dernière étape répartit les 127 niveaux. */
    fun regler(p: DegresFoot.Prereglage, jeu: String, side: Int, regulier: Boolean = DegresFoot.regulier(p.id), niveaux: Trio.Niveaux? = null): DegresFoot.Prereglage { val a = ecartes(p, jeu, side, regulier, niveaux)
        val d = NiveauxReguliers.repartir(a.demis, NiveauxReguliers.actif, jeu); return if (d == a.demis) a else DegresFoot.Prereglage(a.id, a.nom, a.aide, d) }
    /** 17.6 : les couches, puis l'écart avec le préréglage le plus doux du jeu. */
    private fun ecartes(p: DegresFoot.Prereglage, jeu: String, side: Int, regulier: Boolean, niveaux: Trio.Niveaux?): DegresFoot.Prereglage { val a = couches(p, jeu, side, regulier, niveaux)
        val n = PresetsNeufs; if (!n.concerne(jeu, side, p)) return a; val r = n.repere(jeu, side) ?: return a; if (r.id == p.id) return a
        val d = n.ecarter(a.demis, p.demis, r.demis, couches(r, jeu, side, regulier, niveaux).demis); return if (d == a.demis) a else DegresFoot.Prereglage(a.id, a.nom, a.aide, d) }
    private fun couches(p: DegresFoot.Prereglage, jeu: String, side: Int, regulier: Boolean, niveaux: Trio.Niveaux?): DegresFoot.Prereglage { val h = selonHauteur(p, jeu, side); val d = Longitude.adapter(Latitude.adapter(Fermete.adapter(h.demis, Fermete.niveaux[side]), niveaux?.latitude ?: Latitude.niveaux.get(side), jeu), niveaux?.longitude ?: Longitude.niveaux.get(side), jeu).let { if (regulier) DegresFoot.lisser(it) else it }.let { AmplitudeS.adapter(it, AmplitudeS.niveaux.get(side), jeu) }; return if (d == h.demis) h else DegresFoot.Prereglage(h.id, h.nom, h.aide, d) }
    fun selonHauteur(p: DegresFoot.Prereglage, jeu: String, side: Int): DegresFoot.Prereglage { val avant = (if (side == 0 && DegresFoot.estPouce(p.id) && MonPouce.sticks[jeu] != null) pouce[jeu] else null) ?: habitude[side]
        val d = adapter(p.demis, avant, de(side), mode[side]); return if (d === p.demis || d == p.demis) p else DegresFoot.Prereglage(p.id, p.nom, p.aide, d) }
    fun nomMode(h: Int, avant: Int, mode: Int): String = if (h == avant) "degrés d'origine" else when (mode) { DEGRES -> "mêmes degrés, rien ne change"; MILIEU -> "entre les deux"; else -> "même geste du pouce" }
    /** Chemin du haut du stick pour cet angle (fonction pure, testée). */
    fun chemin(hauteur: Int, degres: Float): Double = hauteur / 10.0 * Math.sin(Math.toRadians(degres.toDouble()))
    fun texte(hauteur: Int, degres: Float): String = java.lang.String.format(java.util.Locale.FRANCE, "%.1f", chemin(hauteur, degres)).removeSuffix(",0") + " mm"
    /** « , 2,4 mm » après un angle, vide sans hauteur. */
    fun apres(side: Int, demi: Int): String = if (de(side) == 0 || demi <= 0) "" else ", ${texte(de(side), demi / 2f)}"
}
private fun MainActivity.haP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
/** 11.2 : une seule fois, un capuchon déjà choisi se met à compter, « entre les deux ». */
private fun MainActivity.corrigerCapuchons() { val p = haP(); if (p.contains("hauteur1120")) return; val e = p.edit().putBoolean("hauteur1120", true)
    for (s in 0..1) { e.remove("capuchonHabitude_$s"); val h = p.getInt("hauteurStick_$s", 0); if (h > 0 && !p.contains("hauteurHabitude_$s")) e.putInt("hauteurHabitude_$s", h); if (p.getInt("capuchon_$s", 0) > 0 && p.getInt("hauteurMode_$s", 0) == HauteurSticks.DEGRES) e.putInt("hauteurMode_$s", HauteurSticks.MILIEU) }; e.apply() }
/** 11.3 : une symbiose activée s'adapte à la hauteur montée : « rien ne change » passe à « entre les deux » ; « même geste » est gardé (fonction pure, testée). */
internal fun modePourSymbiose(monte: Int, depart: Int, mode: Int): Int = if (monte > 0 && depart > 0 && monte != depart && mode == HauteurSticks.DEGRES) HauteurSticks.MILIEU else mode
internal fun MainActivity.adapterSymbiose() { val x = HauteurSticks; val e = haP().edit(); for (s in 0..1) e.putInt("hauteurMode_$s", modePourSymbiose(x.de(s), x.habitude[s], x.mode[s])); e.apply(); lireHauteurs() }
/** « gauche 23,9 mm, droit 20,7 mm » : les sticks dont la hauteur change les degrés ; vide sinon. */
internal fun texteHauteursActives(symbiose: Boolean): String { val x = HauteurSticks
    return (0..1).filter { s -> x.de(s) > 0 && x.de(s) != x.habitude[s] && (symbiose || x.mode[s] != x.DEGRES) }.joinToString(", ") { "${nomCote(it)} ${x.mm(x.de(it))}" } }
/** Les degrés d'une symbiose pour les hauteurs montées, comme ils seront posés. */
internal fun degresSymbiose(jeu: String, a: Symbiose.Accord, premiere: Boolean): String { val x = HauteurSticks
    return (0..1).mapNotNull { s -> val id = if (s == 0) (if (premiere && DegresFoot.pouce(jeu) != null) "pouce" else a.gauche) else a.droit; val p = DegresFoot.trouver(id, jeu, s)?.takeIf { it.demis.isNotEmpty() } ?: return@mapNotNull null
        val avant = (if (s == 0 && DegresFoot.estPouce(id) && MonPouce.sticks[jeu] != null) x.pouce[jeu] else null) ?: x.habitude[s]
        "${nomCote(s)} " + Longitude.adapter(Latitude.adapter(Fermete.adapter(x.adapter(p.demis, avant, x.de(s), modePourSymbiose(x.de(s), x.habitude[s], x.mode[s])), Fermete.niveaux[s]), Latitude.niveaux.get(s), jeu), Longitude.niveaux.get(s), jeu).let { if (DegresFoot.regulier(id)) DegresFoot.lisser(it) else it }.values.joinToString(" · ") { CourseSticks.texteDegres(it) } }.joinToString("\n") }
/** Ce que la hauteur change en ce moment aux degrés de ce stick, en clair ; vide si rien. */
internal fun MainActivity.texteAdapte(side: Int): String { val x = HauteurSticks; if (x.de(side) == 0 || x.de(side) == x.habitude[side] || x.mode[side] == x.DEGRES) return ""
    val brut = jeuADegres()?.let { degresBrut(it, side) } ?: return ""
    return "\nAdapté à ${x.mm(x.de(side))}" + (if (brut.demis.isEmpty()) "" else " (sans la hauteur : ${DegresFoot.degres(brut)})") }
internal fun MainActivity.lireHauteurs() { corrigerCapuchons(); val p = haP(); val x = HauteurSticks
    fun h(cle: String): Int { val v = p.getInt(cle, 0); return if (v in x.CHOIX) v else 0 }
    fun c(cle: String): Int { val v = p.getInt(cle, 0); return if (v in x.CAPUCHONS) v else 0 }
    for (s in 0..1) { x.stick[s] = h("hauteurStick_$s"); x.capuchon[s] = c("capuchon_$s"); val hab = h("hauteurHabitude_$s")
        x.stickH[s] = if (hab > 0) hab else x.stick[s]; x.capuchonH[s] = if (hab > 0) c("capuchonHabitude_$s") else x.capuchon[s]
        x.habitude[s] = x.total(x.stickH[s], x.capuchonH[s]); x.mode[s] = p.getInt("hauteurMode_$s", x.DEGRES).coerceIn(0, 2) }
    x.gauche = x.total(x.stick[0], x.capuchon[0]); x.droit = x.total(x.stick[1], x.capuchon[1])
    x.pouce.clear(); for (j in DegresFoot.JEUX) { val d = p.getInt("pouceMoiD_$j", p.getInt("pouceMoiH_$j", 0) * 10); if (d > 0) x.pouce[j] = d } }
private fun nomCote(side: Int) = if (side == 0) "gauche" else "droit"
private fun detailCote(side: Int) = HauteurSticks.let { x -> "${nomCote(side)} ${x.nom(x.stick[side], x.capuchon[side])}" + (if (x.de(side) == x.habitude[side]) "" else ", " + x.nomMode(x.de(side), x.habitude[side], x.mode[side])) }
internal fun detailHauteurs(): String = HauteurSticks.let { if (it.gauche == 0 || it.droit == 0) "Choisis-les, avec ou sans capuchon : un préréglage pour chaque hauteur" else "${detailCote(0)} · ${detailCote(1)}" }

/** Le stick, son capuchon, puis la façon. */
internal fun MainActivity.choisirHauteurs() { val x = HauteurSticks
    fun cote(i: Int) = "Stick " + (if (x.de(i) == 0) "${nomCote(i)} : à choisir" else detailCote(i))
    fun monter(i: Int) = demanderHauteur("Stick ${nomCote(i)} : lequel est monté ?", x.stick[i], x.capuchon[i]) { h, c -> if (x.stickH[i] == 0) { haP().edit().putInt("hauteurHabitude_$i", h).apply(); x.stickH[i] = h; x.habitude[i] = x.total(h, 0) }; choisirFacon(i, h, c) }
    dialogue().setTitle("Hauteur des sticks").setItems(arrayOf(cote(0), cote(1)) + (if (x.stickH[0] == 0 || x.stickH[1] == 0) emptyArray() else arrayOf("Point de départ des degrés\n(gauche ${x.stickH[0]} mm, droit ${x.stickH[1]} mm, sans capuchon)"))) { _, i -> if (i < 2) monter(i) else choisirDepart(0) }.setNegativeButton("Fermer", null).show() }

/** Le stick, puis le capuchon posé dessus. */
private fun MainActivity.demanderHauteur(titre: String, stick: Int, capuchon: Int, fin: (Int, Int) -> Unit) { val x = HauteurSticks
    dialogue().setTitle(titre).setSingleChoiceItems(x.CHOIX.map { "$it mm" }.toTypedArray(), x.CHOIX.indexOf(stick)) { d, i -> d.dismiss(); val h = x.CHOIX[i]
        dialogue().setTitle("Stick de $h mm : quel capuchon ?").setSingleChoiceItems(x.CAPUCHONS.map { c -> if (c == 0) "Aucun : $h mm" else "${x.mm(c)} : ${x.mm(x.total(h, c))} en tout" }.toTypedArray(), if (stick > 0) x.CAPUCHONS.indexOf(capuchon) else -1) { e, k -> e.dismiss(); fin(h, x.CAPUCHONS[k]) }.setNegativeButton("Fermer", null).show() }
        .setNegativeButton("Fermer", null).show() }

private fun MainActivity.hauteurChangee(side: Int, avant: Int) { lireHauteurs()
    if (side == 0 && HauteurSticks.gauche != avant) oublierMesuresPouce()   // les mesures de « Mon pouce » venaient de l'autre hauteur
    main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L); rebuildKeepScroll() }

/** Le stick, sans capuchon, pour lequel les degrés d'origine sont faits. */
private fun MainActivity.choisirDepart(side: Int) { val x = HauteurSticks
    dialogue().setTitle("Stick ${nomCote(side)} : les degrés d'origine sont faits pour…").setSingleChoiceItems(x.CHOIX.map { "$it mm" }.toTypedArray(), x.CHOIX.indexOf(x.stickH[side])) { d, i -> d.dismiss()
        haP().edit().putInt("hauteurHabitude_$side", x.CHOIX[i]).apply(); hauteurChangee(side, x.de(side)); if (side == 0) choisirDepart(1) }.setNegativeButton("Fermer", null).show() }

/** Les trois façons d'adapter les degrés à cette hauteur ; aucune question si c'est celle d'habitude. */
private fun MainActivity.choisirFacon(side: Int, h: Int, c: Int) { val x = HauteurSticks; val avant = x.habitude[side]; val neuf = x.total(h, c); val la = x.de(side); val jeu = jeuADegres(); val ordre = listOf(x.MILIEU, x.GESTE, x.DEGRES)
    fun ici() = jeu?.let { degresJeu(it, side) }?.takeIf { it.demis.isNotEmpty() }?.let { DegresFoot.degres(it) }
    val degresAvant = ici()
    fun poser(m: Int) { if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
        haP().edit().putInt("hauteurHabitude_$side", x.stickH[side]).putInt("hauteurStick_$side", h).putInt("capuchon_$side", c).putInt("hauteurMode_$side", m).apply()
        hauteurChangee(side, la); val t = "${x.nom(h, c)}, ${x.nomMode(neuf, avant, m)}"; noterJournal("Stick ${nomCote(side)}", "préréglage de hauteur", "$t (habitude : ${x.nom(x.stickH[side], x.capuchonH[side])})", false); val apres = ici(); toast("Stick ${nomCote(side)} : " + (if (apres == null || degresAvant == null) t else if (apres == degresAvant) "degrés inchangés, $apres" else "$degresAvant  →  $apres")) }
    if (neuf == avant) { poser(x.DEGRES); return }
    val ex = jeu?.let { j -> degresBrut(j, side)?.takeIf { it.demis.isNotEmpty() } ?: DegresFoot.tous(j, side).firstOrNull { it.demis.isNotEmpty() } }
    dialogue().setTitle("${x.mm(neuf)} au lieu de ${x.mm(avant)}" + (ex?.let { " · ${it.nom}" } ?: "")).setSingleChoiceItems(ordre.map { m -> x.nomMode(neuf, avant, m).replaceFirstChar { it.uppercase() } + (ex?.let { p -> "\n" + x.adapter(p.demis, avant, neuf, m).values.joinToString(" · ") { CourseSticks.texteDegres(it) } } ?: "") }.toTypedArray(), if (neuf == la) ordre.indexOf(x.mode[side]) else -1) { d, i -> d.dismiss(); poser(ordre[i]) }
        .setNegativeButton("Fermer", null).show() }
