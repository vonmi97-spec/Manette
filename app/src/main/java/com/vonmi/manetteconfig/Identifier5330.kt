package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.33 : identifier les palettes et les touches G. La manette désigne ses touches par des codes et l'appli ne les voit pas s'enfoncer.
 * 5.38 : plus d'essai sur la PS5 (demande de l'utilisateur) : l'appli demande ce que chaque touche fait en jeu, l'action dit le code. Si deux touches libres font la même chose, elle ne devine pas et le dit.
 * La remise en place après l'essai de la 5.37 reste, pour une note encore en attente.
 */
internal object Identifier {
    val IDS = listOf("P1", "P2", "P3", "P4", "SAXG", "SAXD", "G1")   // 6.5 : G2, G3 et G4 sont fixes sur PS5 ; 6.6 : G5 ne répond pas sur sa manette, elle n'est plus demandée
    /** Anciens noms donnés à la main → touche du dessin. */
    val ANCIENS = mapOf("Palette P1 (gauche ext.)" to "P1", "Palette P2 (gauche int.)" to "P2", "Palette P3 (droite int.)" to "P3", "Palette P4 (droite ext.)" to "P4", "SAX gauche" to "SAXG", "SAX droit" to "SAXD", "Touche G1" to "G1", "Touche G2" to "VOLM", "Touche G3" to "MUTE", "Touche G4" to "VOLP", "Touche G5" to "G5")
    /** Ce qui est connu, complété par les anciens noms, sans jamais donner un code à deux touches (fonction pure, testée). */
    fun completer(phys: Map<String, Int>, noms: Map<Int, String>): Map<String, Int> { val r = LinkedHashMap(phys); for ((c, n) in noms) ANCIENS[n]?.let { if (it !in r && c !in r.values) r[it] = c }; return r }
    fun lireNote(s: String?): Pair<Int, List<Pair<Int, Int>>>? { val a = s?.split("|") ?: return null; val p = a[0].toIntOrNull()?.takeIf { it in 0..2 } ?: return null; val l = a.getOrNull(1).orEmpty().split(",").mapNotNull { e -> val x = e.split(":").mapNotNull { it.toIntOrNull() }; if (x.size == 2) x[0] to x[1] else null }; return if (l.isEmpty()) null else p to l }
    /** 6.1 : palettes inversées sur le dessin : les paires à échanger, au choix. */
    val ECHANGES = listOf("Haut et bas, des deux côtés" to listOf("P1" to "P2", "P3" to "P4"), "Gauche et droite" to listOf("P1" to "P3", "P2" to "P4"), "Haut et bas, à gauche seulement" to listOf("P1" to "P2"), "Haut et bas, à droite seulement" to listOf("P3" to "P4"))
    /** Échange les noms : chaque palette garde ce qu'elle fait dans le jeu, seul le nom change (fonction pure, testée). */
    fun echanger(phys: Map<String, Int>, paires: List<Pair<String, String>>): Map<String, Int> { val r = LinkedHashMap(phys); for ((a, b) in paires) { val x = phys[a]; val y = phys[b]; if (y == null) r.remove(a) else r[a] = y; if (x == null) r.remove(b) else r[b] = x }; return r }
    const val ETEINTE = -1
    /** Codes pas encore nommés, par action ([ETEINTE] : désactivées) (fonction pure, testée). */
    fun libres(t: List<EntreeBouton>, pris: Collection<Int>): Map<Int, List<Int>> = t.filter { it.entree >= 0x12 && it.entree !in pris && it.etat in 0..1 }.groupBy({ if (it.etat == 0) ETEINTE else it.sortie ?: ETEINTE }, { it.entree })
    /** Touche → action répondue ; ne garde que les réponses qui ne laissent qu'un seul code possible (fonction pure, testée). */
    fun deduire(libres: Map<Int, List<Int>>, reponses: Map<String, Int>): Map<String, Int> = reponses.filter { (_, a) -> libres[a]?.size == 1 && reponses.values.count { it == a } == 1 }.mapValues { libres[it.value]!![0] }
    /** Codes qui ne sont pas revenus comme avant (fonction pure, testée). */
    fun pasRemis(t: List<EntreeBouton>, note: List<Pair<Int, Int>>): List<Int> { val m = t.associateBy { it.entree }; return note.filter { (c, a) -> val e = m[c]; if (a < 0) e != null && e.etat != 0 else e?.sortie != a }.map { it.first } }
}
private const val NOTE_ID = "identTouches"
private fun MainActivity.idP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.garderTouche(id: String, code: Int) { val m = physMap(); m.entries.removeAll { it.value == code }; m[id] = code; getSharedPreferences("scuf", Context.MODE_PRIVATE).edit().putString("phys", m.entries.joinToString(";") { "${it.key}=${it.value}" }).apply(); noterJournal("Boutons", "touche identifiée", "${nomSlot(id)} = ${"%02x".format(code)}", false) }
internal fun nomSlot(id: String) = ScufLayout.SLOTS.values.flatten().firstOrNull { it.id == id }?.label ?: id
private fun MainActivity.inconnues(): List<String> { val m = physMap(); return Identifier.IDS.filter { it !in m } }

/** Fin d'un groupe, ou connexion après une coupure : les actions d'origine reviennent, puis sont relues. */
internal fun MainActivity.identRemettre(suite: () -> Unit = {}) { val (p, l) = Identifier.lireNote(idP().getString(NOTE_ID, null)) ?: run { suite(); return }; if (!scuf.ready) return
    for ((c, a) in l) scuf.send(if (a < 0) ScufProtocol.writeRemapOff(p, c) else ScufProtocol.writeRemap(p, c, a)); Miroir.remapLu.remove(p); main.postDelayed({ lireBoutonsDesProfils() }, 400L)
    main.postDelayed({ val t = entreesBoutons(Miroir.remapLu[p]); if (t != null) { val r = Identifier.pasRemis(t, l); val actives = r.filter { c -> l.first { it.first == c }.second >= 0 }
            if (actives.isEmpty()) idP().edit().remove(NOTE_ID).apply(); if (r.isNotEmpty()) { noterJournal("Boutons", "essai des touches", "pas remis : ${r.joinToString { "%02x".format(it) }}\n${texteBoutonsBruts()}", false); toast("Une touche n'est pas revenue comme avant : vérifie le dessin") } }; suite() }, 2200L) }

/** Tout est nommé : le joueur coche celles qui sont fausses, elles seules sont oubliées. */
private fun MainActivity.corrigerTouches() { val ids = Identifier.IDS; val faux = HashSet<String>()
    dialogue().setTitle("Tout est identifié. Une erreur ?").setMultiChoiceItems(ids.map { nomSlot(it) }.toTypedArray(), null) { _, i, oui -> if (oui) faux.add(ids[i]) else faux.remove(ids[i]) }
        .setPositiveButton("Refaire les cochées") { _, _ -> if (faux.isNotEmpty()) { val m = physMap(); val codes = faux.mapNotNull { m[it] }; codes.forEach { inNames.remove(it) }; saveNames(); m.keys.removeAll(faux)
            getSharedPreferences("scuf", Context.MODE_PRIVATE).edit().putString("phys", m.entries.joinToString(";") { "${it.key}=${it.value}" }).apply(); identifierDepuis(null) } }.setNegativeButton("Tout est bon", null).show() }

/** 6.1 : sous le dessin de l'arrière. */
internal fun MainActivity.cartePalettesInversees(): View? { val m = physMap(); if (PalettesJeu.TOUCHES.none { it in m }) return null
    return card(title("↔ Palettes inversées ?").apply { tag = "fixe" }, body("Si le dessin ne montre pas la bonne palette, échange-les ici. Gauche : ta main gauche.").apply { maxLines = 3 }, button("Échanger les palettes") {
        dialogue().setTitle("Qu'est-ce qui est inversé ?").setItems(Identifier.ECHANGES.map { it.first }.toTypedArray()) { _, i -> val n = Identifier.echanger(physMap(), Identifier.ECHANGES[i].second)
            for (c in PalettesJeu.TOUCHES.mapNotNull { n[it] }) if (inNames[c] in Identifier.ANCIENS) inNames.remove(c); saveNames()
            getSharedPreferences("scuf", Context.MODE_PRIVATE).edit().putString("phys", n.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
            noterJournal("Boutons", "palettes échangées", Identifier.ECHANGES[i].first, false); rebuildKeepScroll(); toast("Palettes échangées ✔") }.setNegativeButton("Annuler", null).show() }) }

/** Une touche du dessin, ou la carte : tout se passe sur le téléphone, rien n'est écrit dans la manette. */
internal fun MainActivity.identifierDepuis(id: String?) { val ids = inconnues().sortedBy { if (it == id) 0 else 1 }; if (ids.isEmpty()) { corrigerTouches(); return }
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (ToucheL2.enPlace || idP().contains("toucheL2Sale")) { toast("Lâche L2, puis recommence"); return }
    if (idP().contains(NOTE_ID)) { identRemettre(); toast("Je remets les touches : réessaie dans 3 secondes"); return }
    val pr = scufActive ?: scufProfile; val t = entreesBoutons(Miroir.remapLu[pr]); if (t == null) { lireBoutonsDesProfils(); toast("Je lis les touches : réessaie dans 3 secondes"); return }
    val libres = Identifier.libres(t, physMap().values)
    if (libres.values.none { it.size == 1 }) { dialogue().setTitle("Impossible de les distinguer").setMessage("Sur le profil ${pr + 1}, les touches qui restent font toutes la même chose qu'une autre, ou sont désactivées. Donne-leur des actions différentes dans l'appli SCUF, puis reviens ici.").setPositiveButton("OK", null).show(); return }
    val actions = libres.keys.sortedBy { if (it == Identifier.ETEINTE) 999 else it }; val rep = LinkedHashMap<String, Int>()
    fun fin() { val ok = Identifier.deduire(libres, rep); for ((k, c) in ok) garderTouche(k, c); val non = ids.filter { it !in ok }; rebuildKeepScroll()
        val texte = listOfNotNull(if (ok.isEmpty()) null else "Trouvé : ${ok.keys.joinToString(", ") { nomSlot(it) }} ✔", if (non.isEmpty()) null else "Pas trouvé : ${non.joinToString(", ") { nomSlot(it) }}. " + if (non.any { it in rep }) "Plusieurs touches font la même chose, je ne peux pas savoir laquelle c'est." else "Tu pourras répondre plus tard.").joinToString("\n\n")
        dialogue().setTitle("Identification").setMessage(texte).setPositiveButton("OK", null).show() }
    fun demander(i: Int) { if (i >= ids.size) { fin(); return }
        val choix = actions.map { if (it == Identifier.ETEINTE) "Rien (désactivée)" else outName(it) } + "Je ne sais pas"
        dialogue().setTitle("Profil ${pr + 1} : que fait « ${nomSlot(ids[i])} » ?").setItems(choix.toTypedArray()) { _, k -> if (k < actions.size) rep[ids[i]] = actions[k]; demander(i + 1) }.setNegativeButton("Arrêter") { _, _ -> if (rep.isNotEmpty()) fin() }.show() }
    demander(0) }

internal fun MainActivity.carteIdentifier(): View? { val l = inconnues(); if (l.isEmpty()) return null
    return card(title("❓ ${l.size} touche${if (l.size > 1) "s" else ""} à identifier").apply { tag = "fixe" }, body(l.joinToString(", ") { nomSlot(it) } + ". Une question par touche, sur le téléphone.").apply { maxLines = 6 }, button("Identifier") { identifierDepuis(null) }) }
