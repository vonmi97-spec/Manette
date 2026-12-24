package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 6.6 : touches qui ne marchent pas (G5 et d'autres). La manette a 12 codes pour 8 touches réglables sur PS5 : quand une action est la même sur plusieurs codes, l'appli avait pu retenir le mauvais, et le réglage partait dans le vide.
 * 1. Une seule touche fausse : pas d'essai. Tous les codes qui ne servent à aucune touche sûre lui sont donnés ensemble ; le vrai est dedans, les autres ne correspondent à rien.
 * 2. Plusieurs : un appui par touche dans un menu de la PS5. Les codes en doute font chacun une flèche ; la flèche vue dit le groupe de codes. Deux touches dans le même groupe : un second appui les sépare.
 * Les actions d'origine reviennent à la fin (note [NOTE_ESSAI], remise aussi à la connexion après une coupure).
 * G2, G3 et G4 sont fixes en mode PlayStation (notice de SCUF) : l'appli ne les propose plus.
 */
internal object RetrouverTouche {
    val FIXES = setOf("VOLM", "MUTE", "VOLP"); val TOUCHES = listOf("P1", "P2", "P3", "P4", "SAXG", "SAXD", "G1", "G5")
    /** Codes en doute : tous ceux des touches en plus, sauf ceux des touches qui marchent (fonction pure, testée). */
    fun suspects(table: List<EntreeBouton>, surs: Collection<Int>): List<Int> = table.filter { it.entree >= 0x12 && it.etat in 0..1 && it.entree !in surs }.map { it.entree }
    /** Une flèche (0 à 3) par code, réparties également dans chaque groupe : au second appui (3 codes au plus par groupe), chaque code du groupe a la sienne (fonction pure, testée). */
    fun fleches(groupes: Collection<List<Int>>): Map<Int, Int> = groupes.distinct().flatMap { g -> g.withIndex().map { it.value to it.index % 4 } }.toMap()
    /** Codes possibles de chaque touche après les réponses ; -1 : rien ne bouge, null : ne sait pas (fonction pure, testée). */
    fun trier(fleches: Map<Int, Int>, reponses: Map<String, Int?>, candidats: Map<String, List<Int>>): Map<String, List<Int>> = reponses.mapNotNull { (id, r) -> if (r == null || r < 0) null else (id to candidats[id].orEmpty().filter { fleches[it] == r }).takeIf { it.second.isNotEmpty() } }.toMap()
    /** Touches qui partagent encore des codes : un second appui (fonction pure, testée). */
    fun enConflit(m: Map<String, List<Int>>): List<String> = m.keys.filter { a -> m.any { (b, l) -> b != a && l.any { it in m.getValue(a) } } }
    /** Boutons normaux (01 à 10) qui ne font plus leur action (fonction pure, testée). */
    fun changesNormaux(t: List<EntreeBouton>): List<Int> = t.filter { it.entree in 0x01..0x10 && (it.etat != 1 || it.sortie != it.entree) }.map { it.entree }
    /** Les réglages suivent leur touche : ancien code → nouveau ; jamais deux fois la même touche (fonction pure, testée). */
    fun deplacer(l: List<RegleL2>, vers: Map<Int, Int>): List<RegleL2> = l.map { r -> vers[r.palette]?.let { RegleL2(it, r.action) } ?: r }.distinctBy { it.palette }
    fun ecrireJumeaux(m: Map<Int, List<Int>>) = m.entries.filter { it.value.isNotEmpty() }.joinToString(";") { "${it.key}=${it.value.joinToString(",")}" }
    fun lireJumeaux(s: String?): Map<Int, List<Int>> = s.orEmpty().split(";").mapNotNull { e -> val a = e.split("="); val k = a[0].toIntOrNull() ?: return@mapNotNull null; val l = a.getOrNull(1).orEmpty().split(",").mapNotNull { it.toIntOrNull() }; if (l.isEmpty()) null else k to l }.toMap()
    /** Chaque réglage est aussi donné aux codes jumeaux de sa touche (fonction pure, testée). */
    fun avecJumeaux(l: List<RegleL2>, m: Map<Int, List<Int>>): List<RegleL2> = (l + l.flatMap { r -> m[r.palette].orEmpty().map { RegleL2(it, r.action) } }).distinctBy { it.palette }
}
private const val NOTE_ESSAI = "identTouches"; private const val JUMEAUX = "touchesJumelles"
private fun MainActivity.rtP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.jumeaux(): Map<Int, List<Int>> = RetrouverTouche.lireJumeaux(rtP().getString(JUMEAUX, null))

internal fun MainActivity.carteRetrouverTouche(): View { val v = arrayListOf<View>(title("🔧 Des touches ne marchent pas ?").apply { tag = "fixe" }, body("Coche celles qui ne font rien : l'appli retrouve leur vrai code." + if (scufSection == 2) " G2, G3 et G4 ne se changent pas sur PS5." else "").apply { maxLines = 4 }, button("Réparer des touches") { reparerTouches() })
    // Un essai sur la manette (6.5) a pu changer un bouton normal, ou un seul profil
    val l = if (ToucheL2.enPlace || rtP().contains("toucheL2Sale")) emptyList() else (0..2).flatMap { p -> entreesBoutons(Miroir.remapLu[p])?.let { t -> RetrouverTouche.changesNormaux(t).map { p to it } }.orEmpty() }
    if (l.isNotEmpty()) { v.add(body("⚠ Boutons normaux changés dans la manette : ${l.map { outName(it.second) }.distinct().joinToString(", ")}.").apply { maxLines = 4 }); v.add(button("Les remettre comme à l'origine") { if (!scuf.ready) toast("Connecte d'abord la manette") else { for ((p, c) in l) scuf.send(ScufProtocol.writeRemap(p, c, c)); lireBoutonsDesProfils(); main.postDelayed({ rebuildKeepScroll() }, 2500L) } }) }
    return card(*v.toTypedArray()) }

private fun MainActivity.reparerTouches() { val x = RetrouverTouche; if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (PalettesJeu.enCours || ToucheL2.enPlace || rtP().contains("toucheL2Sale")) { toast("Lâche L2, R2 et le stick droit, attends 2 secondes et recommence"); return }
    if (rtP().contains(NOTE_ESSAI)) { identRemettre(); toast("Je remets les touches : réessaie dans 3 secondes"); return }
    val pr = scufActive ?: scufProfile; val table = entreesBoutons(Miroir.remapLu[pr]); if (table == null) { lireBoutonsDesProfils(); toast("Je lis les touches : réessaie dans 3 secondes"); return }
    val faux = LinkedHashSet<String>()
    dialogue().setTitle("Lesquelles ne marchent pas ?").setMultiChoiceItems(x.TOUCHES.map { nomSlot(it) }.toTypedArray(), null) { _, i, oui -> if (oui) faux.add(x.TOUCHES[i]) else faux.remove(x.TOUCHES[i]) }
        .setPositiveButton("Suite") { _, _ -> if (faux.isEmpty()) return@setPositiveButton
            val m = physMap(); val j = jumeaux(); val surs = m.filterKeys { it !in faux }.values.flatMap { listOf(it) + j[it].orEmpty() }; val doute = x.suspects(table, surs)
            if (doute.isEmpty()) { toast("Aucun code en doute : coche aussi les touches dont tu n'es pas sûr"); return@setPositiveButton }
            val oubli = x.TOUCHES.filter { it !in faux && it !in m }
            if (faux.size == 1 && oubli.isEmpty()) dialogue().setTitle(nomSlot(faux.first())).setMessage("Toutes les autres marchent : je peux la réparer sans essai.").setPositiveButton("Réparer") { _, _ -> finirReparation(mapOf(faux.first() to doute), emptyList(), emptyList()) }.setNeutralButton("Avec un essai") { _, _ -> essayer(pr, table, faux.toList(), doute) }.setNegativeButton("Annuler", null).show()
            else essayer(pr, table, faux.toList(), doute) }.setNegativeButton("Annuler", null).show() }

private fun MainActivity.essayer(pr: Int, table: List<EntreeBouton>, ids: List<String>, doute: List<Int>) { val origine = table.associateBy { it.entree }
    dialogue().setTitle("Un appui par touche").setMessage("Sur la PS5, ouvre un menu où tu peux aller en haut, en bas, à gauche et à droite.\n\nTu appuieras une fois sur chaque touche et tu me diras où va le curseur. Pars toujours du milieu : au bord, il ne bouge pas.\n\nJe remets tout comme avant à la fin.")
        .setPositiveButton("Je suis prêt") { _, _ -> rtP().edit().putString(NOTE_ESSAI, "$pr|" + doute.joinToString(",") { c -> "$c:${origine[c]?.takeIf { it.etat == 1 }?.sortie ?: Identifier.ETEINTE}" }).apply(); tourEssai(pr, ids.associateWith { doute }, doute, emptyMap(), emptyList(), emptyList(), 1) }.setNegativeButton("Annuler", null).show() }

private fun MainActivity.tourEssai(pr: Int, candidats: Map<String, List<Int>>, tous: List<Int>, acquis: Map<String, List<Int>>, muettes: List<String>, inconnues: List<String>, tour: Int) { val x = RetrouverTouche; val ids = candidats.keys.toList(); val noms = listOf("Haut", "Droite", "Bas", "Gauche"); val sorties = noms.map { stdCode(it) }
    if (sorties.any { it == null } || !scuf.ready) { identRemettre(); toast("Manette pas prête : recommence"); return }
    val f = x.fleches(candidats.values); for (c in tous) scuf.send(f[c]?.let { ScufProtocol.writeRemap(pr, c, sorties[it]!!) } ?: ScufProtocol.writeRemapOff(pr, c))
    toast("Je prépare les touches…"); val rep = LinkedHashMap<String, Int?>()
    fun fin() { val m = x.trier(f, rep, candidats); val muet = muettes + rep.filter { it.value == -1 }.keys; val inc = inconnues + rep.filter { it.key !in m && it.value != -1 }.keys; val conflit = x.enConflit(m); val ok = acquis + m.filterKeys { it !in conflit }
        if (conflit.isNotEmpty() && tour < 2) tourEssai(pr, conflit.associateWith { m.getValue(it) }, tous, ok, muet, inc, tour + 1) else identRemettre { finirReparation(ok, muet, inc + conflit) } }
    fun demander(i: Int) { if (i >= ids.size) { fin(); return }
        dialogue().setTitle("Appuie une fois sur « ${nomSlot(ids[i])} »" + if (tour > 1) " (encore)" else "").setItems((noms.map { "Le curseur va : $it" } + "Rien ne bouge" + "Je ne sais pas").toTypedArray()) { _, k -> rep[ids[i]] = if (k < 4) k else if (k == 4) -1 else null; demander(i + 1) }.setCancelable(false).setNegativeButton("Arrêter") { _, _ -> identRemettre { toast("Touches remises comme avant") } }.show() }
    main.postDelayed({ demander(0) }, 1500L) }

/** Garde les vrais codes ; les réglages de L2, R2, du stick et des palettes de chaque jeu suivent. */
private fun MainActivity.finirReparation(trouves: Map<String, List<Int>>, muettes: List<String>, inconnues: List<String>) { val x = RetrouverTouche; val avant = physMap(); val m = avant.toMutableMap(); val j = jumeaux().toMutableMap(); val vers = HashMap<Int, Int>()
    for ((id, l) in trouves) { val ancien = avant[id]; val code = ancien?.takeIf { it in l } ?: l.first(); if (ancien != null) { j.remove(ancien); if (ancien != code) vers[ancien] = code } }
    val pris = trouves.values.flatten(); m.entries.removeAll { it.key in trouves || it.value in pris }; for (k in j.keys.toList()) { val r = j.getValue(k).filter { it !in pris }; if (r.isEmpty()) j.remove(k) else j[k] = r }
    for ((id, l) in trouves) { val code = avant[id]?.takeIf { it in l } ?: l.first(); m[id] = code; (l - code).takeIf { it.isNotEmpty() }?.let { j[code] = it } }
    for (c in pris + vers.keys) if (inNames[c] in Identifier.ANCIENS) inNames.remove(c); saveNames()
    getSharedPreferences("scuf", Context.MODE_PRIVATE).edit().putString("phys", m.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
    val e = rtP().edit().putString(JUMEAUX, x.ecrireJumeaux(j)); if (vers.isNotEmpty()) { for (g in JEUX_REGLAGE) { for (n in 0..3) { val r = reglesDuJeu(n, g.id); if (r.isNotEmpty()) e.putString(cleRegles(n, g.id), ToucheL2.ecrireTout(x.deplacer(r, vers))) } }
        for (k in rtP().all.keys.filter { it == "palettesMiennes" || it.startsWith("palettesJeu_") }) PalettesJeu.lire(rtP().getString(k, null))?.let { p -> e.putString(k, PalettesJeu.ecrire(p.entries.associate { (vers[it.key] ?: it.key) to it.value })) }; e.remove("palettesPour") }
    e.apply(); ToucheL2.connues.clear()
    noterJournal("Boutons", "touches réparées", (trouves.map { (id, l) -> "${nomSlot(id)} : ${avant[id]?.let { "%02x".format(it) } ?: "inconnu"} → ${l.joinToString("+") { "%02x".format(it) }}" } + muettes.map { "${nomSlot(it)} : muette" } + inconnues.map { "${nomSlot(it)} : pas trouvée" }).joinToString(", ") + "\n" + texteBoutonsBruts(), false)
    val change = trouves.filter { (id, l) -> avant[id] !in l }.keys; val memes = trouves.keys - change
    val texte = listOfNotNull(if (change.isEmpty()) null else "Réparé ✔ ${change.joinToString(", ") { nomSlot(it) }}. L'appli se trompait de code. Tes réglages ont suivi.",
        if (memes.isEmpty()) null else "Code ${if (memes.size > 1) "confirmés" else "confirmé"} : ${memes.joinToString(", ") { nomSlot(it) }}. Essaie encore ; si ça ne marche toujours pas, envoie le journal.",
        if (muettes.isEmpty()) null else "La manette n'envoie rien pour ${muettes.joinToString(", ") { nomSlot(it) }}, quel que soit le réglage.", if (inconnues.isEmpty()) null else "Pas trouvé : ${inconnues.joinToString(", ") { nomSlot(it) }}.").joinToString("\n\n")
    rebuildKeepScroll(); suivrePalettes(1000L); dialogue().setTitle("Résultat").setMessage(texte).setPositiveButton("OK", null).show() }
