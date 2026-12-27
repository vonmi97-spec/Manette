package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.47 : toute la manette suit le jeu. Chaque jeu a ses palettes normales (sans gâchette tenue) ; elles s'écrivent sur les 3 profils quand le jeu change, une seule fois, puis la manette est relue.
 * Les palettes d'avant (« miennes ») sont gardées : elles servent aux jeux sans réglage prévu, et se remettent d'un appui. Une palette changée sur le dessin est retenue pour le jeu en cours.
 */
internal object PalettesJeu {
    val TOUCHES = listOf("P1", "P2", "P3", "P4")
    private fun esquive(p2: TouchePrete, p3: TouchePrete, p4: TouchePrete) = listOf(TouchePrete("P1", "Rond", "esquive"), p2, p3, p4)
    /** Choisies pour que les touches L2 / R2 toutes prêtes gardent leurs places. NBA, FC et F1 : les palettes du joueur, on n'y touche pas. */
    val JEUX: Map<String, List<TouchePrete>> = mapOf(
        "dav" to esquive(TouchePrete("P2", "Croix", "sauter"), TouchePrete("P3", "Bas", "changer d'arme"), TouchePrete("P4", "Droite", "potion")),
        "got" to esquive(TouchePrete("P2", "R3", "s'accroupir"), TouchePrete("P3", "Bas", "se soigner"), TouchePrete("P4", "Triangle", "attaque lourde")),
        "w3" to esquive(TouchePrete("P2", "Croix", "roulade"), TouchePrete("P3", "Haut", "consommable 1"), TouchePrete("P4", "Bas", "consommable 2")),
        "horizon" to esquive(TouchePrete("P2", "Croix", "sauter"), TouchePrete("P3", "Haut", "se soigner"), TouchePrete("P4", "Bas", "outil")),
        "cp2077" to esquive(TouchePrete("P2", "Croix", "sauter"), TouchePrete("P3", "Haut", "se soigner"), TouchePrete("P4", "Triangle", "changer d'arme")),
        "swo" to esquive(TouchePrete("P2", "Croix", "sauter"), TouchePrete("P3", "Bas", "se soigner"), TouchePrete("P4", "Triangle", "tir du blaster")),
        "wolong" to listOf(TouchePrete("P1", "Rond", "parade"), TouchePrete("P2", "Croix", "sauter"), TouchePrete("P3", "Carré", "attaque normale"), TouchePrete("P4", "Triangle", "attaque d'esprit et coup fatal")),
        "banishers" to esquive(TouchePrete("P2", "Croix", "bannir"), TouchePrete("P3", "Carré", "se soigner"), TouchePrete("P4", "Triangle", "passer de Red à Antea")),
        "kcd2" to listOf(TouchePrete("P3", "Gauche", "armes rapides"), TouchePrete("P4", "Droite", "consommables rapides")))
    /** 14.0, Wo Long : SAX gauche fait R1 en permanence. R1 + Carré, Triangle ou Croix = arts martiaux 1, 2, 3 ; R1 + Rond = contre. Aucune gâchette : L2 vise et change de série d'arts, R2 lance les sorts avec les mêmes palettes. */
    val ARTS = JEUX.getValue("wolong") + TouchePrete("SAXG", "R1", "à tenir pour les arts martiaux")
    /** Les palettes gardées des autres jeux, avec les touches en plus à leur place d'avant : SAX gauche ne reste pas R1 ailleurs (fonction pure, testée). */
    fun completer(m: Map<Int, Int>, avant: Map<Int, Int>): Map<Int, Int> = avant.filterKeys { it !in m } + m
    fun ecrire(m: Map<Int, Int>) = m.entries.joinToString(";") { "${it.key}:${it.value}" }
    /** Code → action, 0 : désactivée ; null si illisible. */
    fun lire(s: String?): Map<Int, Int>? { val m = LinkedHashMap<Int, Int>(); for (e in s?.split(";") ?: return null) { val a = e.split(":").map { it.toIntOrNull() ?: return null }; if (a.size != 2 || a[0] < 0x11 || a[1] < 0) return null; m[a[0]] = a[1] }; return m }
    /** Les palettes d'un jeu : celles du joueur, plus ce que le jeu prévoit (fonction pure, testée). */
    fun pour(jeu: String, miennes: Map<Int, Int>, codes: Map<String, Int>, actions: Map<String, Int>): Map<Int, Int> { val m = LinkedHashMap(miennes); for (t in JEUX[jeu].orEmpty()) { val c = codes[t.touche] ?: continue; val a = actions[t.action] ?: continue; if (c in m) m[c] = a }; return m }
    /** Écritures pour qu'une table fasse ce qu'on veut : code → action (fonction pure, testée). */
    fun aEcrire(t: List<EntreeBouton>, voulu: Map<Int, Int>): Map<Int, Int> { val m = t.associateBy { it.entree }; return voulu.filter { (c, a) -> val e = m[c]; e != null && e.etat != 2 && (if (e.etat == 0) 0 else e.sortie) != a } }
    /** 6.9 : palettes que la manette ne fait pas comme prévu (changées dans l'appli SCUF) : code → ce qu'elle fait, 0 désactivée (fonction pure, testée). */
    fun changees(t: List<EntreeBouton>, voulu: Map<Int, Int>): Map<Int, Int> { val m = t.associateBy { it.entree }; return aEcrire(t, voulu).keys.associateWith { c -> m[c]!!.let { if (it.etat == 0) 0 else it.sortie ?: 0 } } }
    fun memes(a: List<RegleL2>, b: List<RegleL2>) = a.map { it.palette to it.action }.toSet() == b.map { it.palette to it.action }.toSet()
    @Volatile var enCours = false; var attente = 0; var rate = 0
}
private const val MIENNES = "palettesMiennes"; private const val POUR = "palettesPour"; private const val FIN = "palettesFin"; private const val TOUCHES_G = "touchesG700"
private fun clePal(jeu: String) = "palettesJeu_$jeu"
private fun MainActivity.pjP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.nomsActions(): Map<String, Int> = BOUTONS_STANDARD.mapNotNull { n -> stdCode(n)?.let { n to it } }.toMap()
private fun MainActivity.codesPalettes(): Map<String, Int> = physMap().filterKeys { it in PalettesJeu.TOUCHES }
internal fun MainActivity.touchesOccupees() = ToucheL2.enPlace || ToucheL2.luPendant || pjP().contains("toucheL2Sale") || pjP().contains("identTouches")

/** Le jeu a changé, ou les touches viennent d'être lues : les palettes du jeu se mettent en place, une seule fois. */
internal fun MainActivity.suivrePalettes(delai: Long = 0L) { val x = PalettesJeu; if (!pjP().contains(MIENNES)) return; val moi = ++x.attente; main.postDelayed({ if (moi == x.attente) try { suivrePalettesIci(moi, 0) } catch (_: Throwable) { x.enCours = false } }, delai) }
private fun MainActivity.suivrePalettesIci(moi: Int, essai: Int) { val x = PalettesJeu; val p = pjP(); val miennes = x.lire(p.getString(MIENNES, null)) ?: return
    val fin = p.contains(FIN); val g = jeuT2(); if (!fin && g == null) return; val id = if (fin) "-" else g!!.id; if (x.enCours || !scuf.ready || (p.getString(POUR, null) == id && (fin || p.contains(TOUCHES_G)))) return
    val tables = (0..2).map { entreesBoutons(Miroir.remapLu[it]) }
    if (touchesOccupees() || bancActif || jeuTousEnCours || prechauffeEnCours || miroirActif() || tables.any { it == null }) { if (tables.any { it == null } && essai % 5 == 0) lireBoutonsDesProfils(); if (essai < 30) main.postDelayed({ if (moi == x.attente) suivrePalettesIci(moi, essai + 1) }, 2000L); return }
    if (!fin && !p.contains(TOUCHES_G)) { preparerTouchesG(tables[0]!!, miennes); suivrePalettesIci(moi, essai); return }   // 7.0
    if (!fin && id == "banishers" && !p.contains(clePal(id)) && p.contains(clePal("dav"))) semerPalettes(id, miennes, tables[0]!!)   // 15.2 : jeu ajouté après l'installation
    val voulu = if (fin) miennes else x.lire(p.getString(clePal(id), null)) ?: miennes; val plan = tables.map { x.aEcrire(it!!, voulu) }
    fun fini() { x.rate = 0; if (fin) p.edit().remove(MIENNES).remove(FIN).remove(POUR).apply() else p.edit().putString(POUR, id).apply() }
    if (plan.all { it.isEmpty() }) { fini(); return }
    x.enCours = true; ToucheL2.connues.clear(); for (i in 0..2) Miroir.remapLu.remove(i)
    for ((i, m) in plan.withIndex()) for ((c, a) in m) scuf.send(if (a == 0) ScufProtocol.writeRemapOff(i, c) else ScufProtocol.writeRemap(i, c, a))
    main.postDelayed({ lireBoutonsDesProfils() }, 1500L)
    main.postDelayed({ x.enCours = false; val restes = (0..2).map { i -> entreesBoutons(Miroir.remapLu[i])?.let { x.aEcrire(it, voulu) } }; val ok = restes.all { it != null && it.isEmpty() }
        noterJournal("Boutons", "palettes du jeu", if (ok) "$id : en place et vérifiées" else "$id : pas confirmées\n${texteBoutonsBruts()}", ok)
        if (ok) { fini(); toast(if (fin) "Tes palettes d'avant sont remises ✔" else "Palettes de ${g!!.nom} en place ✔") } else if (x.rate++ < 2) suivrePalettes(1000L) else { x.rate = 0; toast("Palettes pas toutes prises : ouvre Avancé, Touches") }
        if (currentTab == 1) rebuildKeepScroll() }, 4000L) }

/** 7.0 : une seule fois, G1 et G5 reçoivent leur action dans chaque jeu ; ce qu'elles faisaient avant est gardé avec les palettes d'avant. */
private fun MainActivity.preparerTouchesG(t: List<EntreeBouton>, miennes: Map<Int, Int>) { val x = PalettesJeu; val p = pjP(); val e = p.edit().putBoolean(TOUCHES_G, true); val actions = nomsActions(); val phys = physMap(); val table = t.associateBy { it.entree }
    val g = TouchesG.TOUCHES.mapNotNull { k -> phys[k]?.takeIf { c -> table[c]?.etat in 0..1 }?.let { k to it } }.toMap(); val faites = g.mapValues { (_, c) -> table[c]!!.let { if (it.etat == 0) 0 else it.sortie ?: 0 } }
    val cotes = listOf("SAXG", "SAXD").mapNotNull { k -> table[phys[k]]?.takeIf { it.etat == 1 }?.sortie }
    for (j in JEUX_REGLAGE) { val m = LinkedHashMap(x.lire(p.getString(clePal(j.id), null)) ?: miennes); for ((k, c) in g) m[c] = faites.getValue(k)
        for (a in TouchesG.choisir(j.id, (m.values + cotes).toSet(), actions, g.keys.filter { faites[it] == 0 })) m[g.getValue(a.touche)] = actions.getValue(a.action)
        e.putString(clePal(j.id), x.ecrire(m)) }
    e.putString(MIENNES, x.ecrire(miennes + g.entries.associate { it.value to faites.getValue(it.key) })).remove(POUR).apply()
    noterJournal("Boutons", "touches G", if (g.isEmpty()) "pas trouvées dans la manette" else "G1 et G5 préparées pour tous les jeux", false) }

/** 7.7 : ce que chaque palette fait dans ce jeu sans rien tenir. */
internal fun MainActivity.palettesDuJeu(): Map<Int, Int> { val p = pjP(); val g = jeuT2() ?: return emptyMap(); val m = PalettesJeu.lire(p.getString(MIENNES, null)) ?: return emptyMap(); return if (p.contains(FIN) || p.getString(POUR, null) != g.id) emptyMap() else PalettesJeu.lire(p.getString(clePal(g.id), null)) ?: m }

/** 16.2 : les palettes sans rien tenir, échangées dans ce jeu. Faux : la manette n'a pas encore été lue. */
internal fun MainActivity.inverserNormales(jeu: String, vers: Map<Int, Int>): Boolean { val x = PalettesJeu; val p = pjP(); val miennes = x.lire(p.getString(MIENNES, null))
    if (miennes != null && !p.contains(FIN)) { p.edit().putString(clePal(jeu), x.ecrire(InverserPalettes.normales(x.lire(p.getString(clePal(jeu), null)) ?: miennes, vers))).remove(POUR).apply(); suivrePalettes(300L); return true }
    // Les palettes ne suivent pas les jeux : elles sont changées telles que la manette les donne, sur les 3 profils
    val tables = (0..2).map { entreesBoutons(Miroir.remapLu[it]) ?: return false }; for ((i, t) in tables.withIndex()) { val ici = t.filter { it.entree in vers && it.etat != 2 }.associate { it.entree to (if (it.etat == 1) it.sortie ?: 0 else 0) }; if (ici.size < 4) continue
        for ((c, a) in x.aEcrire(t, InverserPalettes.normales(ici, vers))) scuf.send(if (a == 0) ScufProtocol.writeRemapOff(i, c) else ScufProtocol.writeRemap(i, c, a)) }
    main.postDelayed({ lireBoutonsDesProfils() }, 1500L); return true }

/** Une palette changée à la main sur le dessin : retenue pour le jeu en cours. */
internal fun MainActivity.noterPaletteChoisie(code: Int, action: Int) { val p = pjP(); val miennes = PalettesJeu.lire(p.getString(MIENNES, null)) ?: return; if (p.contains(FIN) || code !in miennes) return; val g = jeuT2() ?: return
    p.edit().putString(clePal(g.id), PalettesJeu.ecrire((PalettesJeu.lire(p.getString(clePal(g.id), null)) ?: miennes) + (code to action))).apply() }

/** Les touches L2 / R2 toutes prêtes de tous les jeux ; un réglage fait à la main n'est jamais remplacé. [avant] et [apres] : palettes normales de chaque jeu. */
private fun MainActivity.recalculerRegles(base: Map<Int, Int?>, avant: (String) -> Map<Int, Int>, apres: (String) -> Map<Int, Int>, remplirVides: Boolean, seul: String? = null) { val e = pjP().edit(); val codes = physMap(); val actions = nomsActions()
    fun b(m: Map<Int, Int>) = base + m.mapValues { if (it.value == 0) null else it.value }
    for ((jeu, m) in TouchesPretes.JEUX) if (seul == null || jeu == seul) for ((g, l) in m) { val ici = reglesDuJeu(g, jeu); val a = TouchesPretes.preparer(l, codes, actions, b(avant(jeu))).regles
        if (if (ici.isEmpty()) remplirVides else PalettesJeu.memes(ici, a)) { val n = TouchesPretes.preparer(l, codes, actions, b(apres(jeu))).regles; if (n.isEmpty()) e.remove(cleRegles(g, jeu)) else { e.putString(cleRegles(g, jeu), ToucheL2.ecrireTout(n)); TouchesPretes.TENUS[jeu to g]?.takeIf { ici.isEmpty() && !pjP().contains(cleTenu(g, jeu)) }?.let { stdCode(it) }?.let { e.putInt(cleTenu(g, jeu), it) } } } }
    e.apply() }

/** 15.2 : les palettes, G1, G5 et les touches de L2 / R2 d'un seul jeu ; rien n'est touché dans les autres. */
private fun MainActivity.semerPalettes(jeu: String, miennes: Map<Int, Int>, table: List<EntreeBouton>) { val x = PalettesJeu; val p = pjP(); val codes = codesPalettes(); val actions = nomsActions(); val m = LinkedHashMap(x.pour(jeu, miennes, codes, actions)); val phys = physMap()
    val g = TouchesG.TOUCHES.mapNotNull { k -> phys[k]?.takeIf { it in miennes }?.let { k to it } }.toMap()
    for (a in TouchesG.choisir(jeu, m.values.toSet(), actions, g.keys.filter { miennes[g[it]] == 0 })) m[g.getValue(a.touche)] = actions.getValue(a.action)
    p.edit().putString(clePal(jeu), x.ecrire(m)).apply(); recalculerRegles(table.filter { it.etat != 2 }.associate { it.entree to (if (it.etat == 1) it.sortie else null) }, { miennes }, { m }, true, jeu)
    noterJournal("Boutons", "palettes du jeu", "$jeu : préparées", false) }
/** Dans Jouer : Banishers n'a pas encore ses palettes, et la manette ne suit pas les jeux toute seule. */
internal fun MainActivity.cartePalettesManquantes(g: JeuReglage): View? { val p = pjP(); if (g.id != "banishers" || p.contains(clePal(g.id)) || p.contains(clePal("dav")) || p.contains(FIN) || p.getBoolean("palettesNon_${g.id}", false)) return null
    return card(title("🎮 Palettes de ${g.nom}").apply { tag = "fixe" }, body(PalettesJeu.JEUX.getValue(g.id).joinToString("\n") { "${nomSlot(it.touche)} : ${it.sens} (${it.action})" } + "\n\nSeulement dans ce jeu.").apply { maxLines = 8 }, button("Installer") { installerPalettesDe(g) }, button("Non") { p.edit().putBoolean("palettesNon_${g.id}", true).apply(); rebuildKeepScroll() }) }
private fun MainActivity.installerPalettesDe(g: JeuReglage) { val x = PalettesJeu; val p = pjP(); if (!scuf.ready) { toast("Connecte d'abord la manette"); return }; if (touchesOccupees() || x.enCours) { toast("Lâche L2 et R2, attends 2 secondes et recommence"); return }
    val t = entreesBoutons(Miroir.remapLu[scufProfile]); if (t == null) { lireBoutonsDesProfils(); toast(texteLecture()); return }
    val table = t.filter { it.etat != 2 }.associate { it.entree to (if (it.etat == 1) it.sortie ?: 0 else 0) }; val avant = codesPalettes().values.filter { it in table }.associateWith { table.getValue(it) }
    if (avant.size < 4) { dialogue().setTitle("Il me manque des palettes").setMessage("Identifie d'abord tes 4 palettes. Une question par palette.").setPositiveButton("Identifier") { _, _ -> identifierDepuis(null) }.setNegativeButton("Plus tard", null).show(); return }
    val m0 = x.lire(p.getString(MIENNES, null)); val miennes = x.completer(m0.orEmpty(), avant); val e = p.edit().putString(MIENNES, x.ecrire(miennes)).remove(POUR); if (m0 == null) e.putBoolean(TOUCHES_G, true)
    for (j in JEUX_REGLAGE) x.lire(p.getString(clePal(j.id), null))?.let { e.putString(clePal(j.id), x.ecrire(x.completer(it, avant))) }; e.apply()
    semerPalettes(g.id, miennes, t); suivrePalettes(); toast("J'écris les palettes…"); rebuildKeepScroll() }

private fun MainActivity.toutInstaller() { if (!scuf.ready) { toast("Connecte d'abord la manette"); return }; if (touchesOccupees() || PalettesJeu.enCours) { toast("Lâche L2 et R2, attends 2 secondes et recommence"); return }
    val t = entreesBoutons(Miroir.remapLu[scufProfile]); if (t == null) { lireBoutonsDesProfils(); toast(texteLecture()); return }
    val codes = codesPalettes(); val base = t.filter { it.etat != 2 }.associate { it.entree to (if (it.etat == 1) it.sortie else null) }; val miennes = codes.values.filter { it in base }.associateWith { base[it] ?: 0 }
    if (miennes.size < 4) { dialogue().setTitle("Il me manque des palettes").setMessage("Identifie d'abord tes 4 palettes sur cet écran. Une question par palette.").setPositiveButton("Identifier") { _, _ -> identifierDepuis(null) }.setNegativeButton("Plus tard", null).show(); return }
    val exemple = PalettesJeu.JEUX.getValue(jeuT2()?.id?.takeIf { it in PalettesJeu.JEUX } ?: "dav"); val nom = JEUX_REGLAGE.first { it.id == (jeuT2()?.id?.takeIf { i -> i in PalettesJeu.JEUX } ?: "dav") }.nom
    dialogue().setTitle("✨ Toute la manette suit le jeu").setMessage("Pour $nom :\n" + exemple.joinToString("\n") { "• ${nomSlot(it.touche)} : ${it.sens} (${it.action})" } + "\n\nPareil pour les autres jeux d'aventure. NBA, FC et F1 gardent tes palettes actuelles.\n\nLes touches de L2 et R2 s'installent aussi partout, sauf là où tu as fait ton propre réglage.\n\nTes palettes d'avant sont gardées.")
        .setPositiveButton("Tout installer") { _, _ -> val actions = nomsActions(); val e = pjP().edit().putString(MIENNES, PalettesJeu.ecrire(miennes)).remove(TOUCHES_G).remove(FIN).remove(POUR); for (j in PalettesJeu.JEUX.keys) e.putString(clePal(j), PalettesJeu.ecrire(PalettesJeu.pour(j, miennes, codes, actions))); e.apply()
            recalculerRegles(base, { miennes }, { j -> PalettesJeu.pour(j, miennes, codes, actions) }, true); suivrePalettes(); rebuildKeepScroll(); toast("C'est installé. J'écris les palettes du jeu…") }.setNegativeButton("Annuler", null).show() }

/** 14.0 : les arts martiaux de Wo Long sans rien changer pendant le jeu. */
internal fun MainActivity.installerArtsWoLong() { val x = PalettesJeu; val p = pjP(); if (jeuT2()?.id != "wolong") { toast("Active d'abord Wo Long sur l'écran Jouer"); return }
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }; if (touchesOccupees() || x.enCours || p.contains(FIN)) { toast("Lâche L2 et R2, attends 2 secondes et recommence"); return }
    val t = entreesBoutons(Miroir.remapLu[scufProfile]); if (t == null) { lireBoutonsDesProfils(); toast(texteLecture()); return }
    val codes = physMap(); val actions = nomsActions(); val table = t.filter { it.etat != 2 }.associate { it.entree to (if (it.etat == 1) it.sortie ?: 0 else 0) }
    val cibles = x.ARTS.mapNotNull { a -> val c = codes[a.touche]?.takeIf { it in table } ?: return@mapNotNull null; val b = actions[a.action] ?: return@mapNotNull null; c to b }.toMap()
    if (cibles.size < x.ARTS.size) { dialogue().setTitle("Il me manque des touches").setMessage("Identifie d'abord tes 4 palettes et SAX gauche sur cet écran.").setPositiveButton("Identifier") { _, _ -> identifierDepuis(null) }.setNegativeButton("Plus tard", null).show(); return }
    val avant = cibles.keys.associateWith { table.getValue(it) }
    dialogue().setTitle("⚔️ Arts martiaux de Wo Long").setMessage("Tiens SAX gauche, puis appuie sur :\n• Palette droite haute : art martial 1 (R1 + Carré)\n• Palette droite basse : art martial 2 (R1 + Triangle)\n• Palette gauche haute : art martial 3 (R1 + Croix)\n• Palette gauche basse : contre (R1 + Rond)\n\nL2 + SAX gauche : l'autre série d'arts (armes à 5 étoiles).\nR2 + une palette : tes sorts.\n\nSans SAX gauche, les palettes font Carré, Triangle, Croix et Rond.\n\nSeulement dans Wo Long. ${outName(avant.getValue(codes.getValue("SAXG"))).let { if (avant.getValue(codes.getValue("SAXG")) == 0) "" else "SAX gauche ne fait plus $it dans ce jeu : utilise le vrai bouton. " }}Tes touches spéciales de L2 et R2 pour Wo Long sont retirées.")
        .setPositiveButton("Installer") { _, _ -> val m0 = x.lire(p.getString(MIENNES, null)); val miennes = x.completer(m0.orEmpty(), avant); val e = p.edit().putString(MIENNES, x.ecrire(miennes)).remove(POUR); if (m0 == null) e.putBoolean(TOUCHES_G, true)
            for (j in JEUX_REGLAGE) x.lire(p.getString(clePal(j.id), null))?.let { e.putString(clePal(j.id), x.ecrire(x.completer(it, avant))) }
            e.putString(clePal("wolong"), x.ecrire((x.lire(p.getString(clePal("wolong"), null)) ?: miennes) + cibles)).apply()
            for (g in 0..2) garderReglesL2(g, "wolong", emptyList())
            noterJournal("Boutons", "arts martiaux", "wolong : SAX gauche = R1, palettes = Carré, Triangle, Croix, Rond", false); suivrePalettes(); toast("J'écris les touches…"); rebuildKeepScroll() }.setNegativeButton("Annuler", null).show() }

private fun MainActivity.toutRemettrePalettes() { val p = pjP(); val miennes = PalettesJeu.lire(p.getString(MIENNES, null)) ?: return
    dialogue().setTitle("Remettre tes palettes d'avant ?").setMessage("Les mêmes palettes dans tous les jeux, comme avant l'installation. Les touches de L2 et R2 restent.").setPositiveButton("Remettre") { _, _ ->
        val jeux = JEUX_REGLAGE.associate { it.id to (PalettesJeu.lire(p.getString(clePal(it.id), null)) ?: miennes) }; recalculerRegles(physMap().values.associateWith { null }, { j -> jeux[j] ?: miennes }, { miennes }, false)
        val e = p.edit().putBoolean(FIN, true).remove(POUR).remove(TOUCHES_G); for (j in jeux.keys) e.remove(clePal(j)); e.apply(); suivrePalettes(); rebuildKeepScroll() }.setNegativeButton("Annuler", null).show() }

internal fun MainActivity.cartePalettesJeu(): View { val p = pjP(); val t = title("🎮 Toute la manette suit le jeu").apply { tag = "fixe" }; val miennes = PalettesJeu.lire(p.getString(MIENNES, null))
    if (miennes == null) return card(t, body("Tes palettes changent toutes seules avec le jeu : esquive, soin, arme… Et les touches de L2 et R2 s'installent dans tous les jeux d'un coup.").apply { maxLines = 6 }, button("✨ Tout installer") { toutInstaller() })
    if (p.contains(FIN)) return card(t, body(if (scuf.ready) "Je remets tes palettes d'avant…" else "Connecte la manette : je remettrai tes palettes d'avant."))
    val g = jeuT2() ?: return card(t, body("Choisis ton jeu sur l'écran Jouer."), button("Remettre mes palettes d'avant") { toutRemettrePalettes() })
    val m = PalettesJeu.lire(p.getString(clePal(g.id), null)) ?: miennes; val codes = physMap()
    val lignes = (PalettesJeu.TOUCHES + listOf("G1", "G5")).mapNotNull { k -> val c = codes[k] ?: return@mapNotNull null; val a = m[c] ?: return@mapNotNull null; val n = if (a == 0) "rien" else outName(a); "${nomSlot(k)} : $n" + (PalettesJeu.JEUX[g.id]?.firstOrNull { it.touche == k && it.action == n }?.let { " (${it.sens})" } ?: TouchesG.sens(g.id, k, n)?.let { " ($it)" } ?: "") }.joinToString("\n")
    return card(t, texte("${g.emoji} ${g.nom}" + if (p.getString(POUR, null) == g.id) " ✔" else " : pas encore en place", 15f, ACCENT, true), body(lignes).apply { maxLines = 12 }, body("Pour changer une palette, touche-la sur le dessin : c'est retenu pour ce jeu.").apply { maxLines = 3 }, button("Remettre mes palettes d'avant") { toutRemettrePalettes() }) }

/** 6.9 : les palettes ont changé hors de l'appli (appli SCUF) : le joueur choisit lesquelles garder pour ce jeu. */
internal fun MainActivity.cartePalettesAilleurs(): View? { val x = PalettesJeu; val p = pjP(); val g = jeuT2() ?: return null; val miennes = x.lire(p.getString(MIENNES, null)) ?: return null
    if (p.contains(FIN) || p.getString(POUR, null) != g.id || x.enCours || touchesOccupees()) return null
    val t = entreesBoutons(Miroir.remapLu[0]) ?: return null; val voulu = x.lire(p.getString(clePal(g.id), null)) ?: miennes; val c = x.changees(t, voulu); if (c.isEmpty()) return null
    val noms = physMap().entries.associate { it.value to nomSlot(it.key) }; fun n(a: Int?) = if (a == null || a == 0) "rien" else outName(a)
    fun refaire(m: Map<Int, Int>?) { if (!scuf.ready) { toast("Connecte d'abord la manette"); return }; val e = p.edit().remove(POUR); if (m != null) e.putString(clePal(g.id), x.ecrire(m)); e.apply(); suivrePalettes(); toast("J'écris les palettes…"); main.postDelayed({ rebuildKeepScroll() }, 5000L) }
    return card(title("🎮 Palettes changées dans l'appli SCUF").apply { tag = "fixe" }, body(c.entries.joinToString("\n") { (k, a) -> "${noms[k] ?: "Palette"} : ${n(a)} (prévu : ${n(voulu[k])})" }).apply { maxLines = 6 },
        button("Garder celles-ci pour ${g.nom}") { refaire(voulu + c) }, button("Remettre celles du jeu") { refaire(null) }) }
