package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.33 : identifier les palettes et les touches G. La manette désigne ses touches par des codes et l'appli ne les voit pas s'enfoncer. Elle demande donc ce que chaque touche fait en ce moment : l'action dit le code.
 * Deux touches avec la même action : elles reçoivent chacune une direction, le joueur en presse une dans un menu de la PS5, puis tout est remis (note de réparation si la liaison coupe).
 * 5.34 : quand il reste 4 codes au plus, un seul essai suffit : chaque code reçoit une direction et le joueur presse ses touches l'une après l'autre dans un menu de la PS5. Les touches éteintes y gagnent une action (sur les 3 profils, pour garder les caches), avec son accord.
 * Sinon, une touche éteinte ne peut pas être reconnue ainsi, et l'appli n'a pas d'ordre sûr pour éteindre une touche après un essai : il faut lui donner une action une fois dans l'appli SCUF.
 */
internal object Identifier {
    val IDS = listOf("P1", "P2", "P3", "P4", "SAXG", "SAXD", "G1", "VOLM", "MUTE", "VOLP", "G5")
    /** Anciens noms donnés à la main → touche du dessin. */
    val ANCIENS = mapOf("Palette P1 (gauche ext.)" to "P1", "Palette P2 (gauche int.)" to "P2", "Palette P3 (droite int.)" to "P3", "Palette P4 (droite ext.)" to "P4", "SAX gauche" to "SAXG", "SAX droit" to "SAXD", "Touche G1" to "G1", "Touche G2" to "VOLM", "Touche G3" to "MUTE", "Touche G4" to "VOLP", "Touche G5" to "G5")
    /** Ce qui est connu, complété par les anciens noms, sans jamais donner un code à deux touches (fonction pure, testée). */
    fun completer(phys: Map<String, Int>, noms: Map<Int, String>): Map<String, Int> { val r = LinkedHashMap(phys); for ((c, n) in noms) ANCIENS[n]?.let { if (it !in r && c !in r.values) r[it] = c }; return r }
    /** Touches libres (pas encore nommées) par action ; les éteintes à part (fonction pure, testée). */
    fun libres(t: List<EntreeBouton>, pris: Collection<Int>): Pair<Map<Int, List<Int>>, List<Int>> { val l = t.filter { it.entree >= 0x12 && it.entree !in pris }; return l.filter { it.etat == 1 }.groupBy({ it.sortie!! }, { it.entree }) to l.filter { it.etat == 0 }.map { it.entree } }
    fun lireNote(s: String?): Pair<Int, List<Pair<Int, Int>>>? { val a = s?.split("|") ?: return null; val p = a[0].toIntOrNull()?.takeIf { it in 0..2 } ?: return null; val l = a.getOrNull(1).orEmpty().split(",").mapNotNull { e -> val x = e.split(":").mapNotNull { it.toIntOrNull() }; if (x.size == 2) x[0] to x[1] else null }; return if (l.isEmpty()) null else p to l }
    /** Codes de l'essai commun : (code, action d'origine ou null si éteinte) ; null s'il y en a trop ou aucun (fonction pure, testée). */
    fun essai(t: List<EntreeBouton>, pris: Collection<Int>): List<Pair<Int, Int?>>? = t.filter { it.entree >= 0x12 && it.entree !in pris && it.etat in 0..1 }.map { it.entree to it.sortie }.takeIf { it.size in 1..DIRECTIONS.size }
    val DIRECTIONS = listOf("Gauche", "Droite", "Haut", "Bas")
}
private const val NOTE_ID = "identTouches"
private fun MainActivity.idP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.garderTouche(id: String, code: Int) { val m = physMap(); m.entries.removeAll { it.value == code }; m[id] = code; getSharedPreferences("scuf", Context.MODE_PRIVATE).edit().putString("phys", m.entries.joinToString(";") { "${it.key}=${it.value}" }).apply(); noterJournal("Boutons", "touche identifiée", "${nomSlot(id)} = ${"%02x".format(code)}", false) }
internal fun nomSlot(id: String) = ScufLayout.SLOTS.values.flatten().firstOrNull { it.id == id }?.label ?: id
private fun MainActivity.inconnues(): List<String> { val m = physMap(); return Identifier.IDS.filter { it !in m } }

/** Fin d'un essai, ou connexion après une coupure : les actions d'origine reviennent. */
internal fun MainActivity.identRemettre() { val (p, l) = Identifier.lireNote(idP().getString(NOTE_ID, null)) ?: return; if (!scuf.ready) return
    for ((c, a) in l) { scuf.send(ScufProtocol.writeRemap(p, c, a)) }; Miroir.remapLu.remove(p); lireBoutonsDesProfils()
    main.postDelayed({ val t = entreesBoutons(Miroir.remapLu[p])?.associate { it.entree to it.sortie }; if (t != null && l.all { (c, a) -> t[c] == a }) idP().edit().remove(NOTE_ID).apply() }, 2000L) }

internal fun MainActivity.identifier(id: String, suite: List<String> = emptyList()) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (ToucheL2.enPlace || idP().contains("toucheL2Sale")) { toast("Lâche L2, puis recommence"); return }
    if (idP().contains(NOTE_ID)) { identRemettre(); toast("Je remets les touches : réessaie dans 3 secondes"); return }
    val pr = scufProfile; val t = entreesBoutons(Miroir.remapLu[pr]); if (t == null) { lireBoutonsDesProfils(); toast("Je lis les touches : réessaie dans 3 secondes"); return }
    val (actives, eteintes) = Identifier.libres(t, physMap().values); val l = actives.entries.toList(); val nom = nomSlot(id)
    fun apres() { rebuildKeepScroll(); suite.firstOrNull()?.let { identifier(it, suite.drop(1)) } }
    fun trouve(code: Int) { garderTouche(id, code); toast("$nom : c'est noté ✔"); apres() }
    val choix = l.map { "${outName(it.key)}" } + "Rien du tout" + "Je ne sais pas"
    dialogue().setTitle("$nom : elle fait quoi en ce moment ?").setItems(choix.toTypedArray()) { _, i -> when {
        i < l.size -> if (l[i].value.size == 1) trouve(l[i].value[0]) else departager(nom, pr, l[i].key, l[i].value.take(4), ::trouve)
        i == l.size -> if (eteintes.size == 1) trouve(eteintes[0]) else dialogue().setTitle("$nom est éteinte").setMessage(if (eteintes.isEmpty()) "Aucune touche éteinte ne reste à nommer sur ce profil. Vérifie ce qu'elle fait en jeu." else "${eteintes.size} touches sont éteintes : je ne peux pas savoir laquelle c'est. Donne-lui une action une fois dans l'appli SCUF, puis reviens ici.").setPositiveButton("OK") { _, _ -> apres() }.show()
        else -> apres() } }.setNegativeButton("Arrêter", null).show() }

/** Même action sur plusieurs touches : chacune prend une direction, le temps d'un appui. */
private fun MainActivity.departager(nom: String, pr: Int, action: Int, codes: List<Int>, trouve: (Int) -> Unit) {
    val d = Identifier.DIRECTIONS.take(codes.size).map { it to stdCode(it) }; if (d.any { it.second == null }) { toast("Directions inconnues de l'appli"); return }; if (scufActive != null && scufActive != pr) { toast("Passe la manette sur le profil ${pr + 1}"); return }
    idP().edit().putString(NOTE_ID, "$pr|" + codes.joinToString(",") { "$it:$action" }).commit(); for ((i, c) in codes.withIndex()) scuf.send(ScufProtocol.writeRemap(pr, c, d[i].second!!))
    var fini = false; fun clore() { if (!fini) { fini = true; identRemettre() } }
    val b = dialogue().setTitle("Va dans un menu de la PS5").setMessage("${codes.size} touches font ${outName(action)}. Appuie sur $nom : la sélection part de quel côté ?").setCancelable(false)
    val boite = b.setNegativeButton("Rien ne bouge") { _, _ -> clore() }.setPositiveButton("Répondre", null).show()
    boite.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setOnClickListener { dialogue().setTitle("$nom va vers…").setItems(d.map { it.first }.toTypedArray()) { _, i -> boite.dismiss(); clore(); trouve(codes[i]) }.show() }
    main.postDelayed({ if (!fini) { try { boite.dismiss() } catch (_: Throwable) { }; clore() } }, 120_000L) }

/** 5.34 : un essai pour toutes les touches qui restent ; faux : trop de codes, on passe par les questions. */
private fun MainActivity.identifierTout(ids: List<String>): Boolean {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return true }
    if (ToucheL2.enPlace || idP().contains("toucheL2Sale")) { toast("Lâche L2, puis recommence"); return true }
    if (idP().contains(NOTE_ID)) { identRemettre(); toast("Je remets les touches : réessaie dans 3 secondes"); return true }
    val pr = scufProfile; val t = entreesBoutons(Miroir.remapLu[pr]); if (t == null) { lireBoutonsDesProfils(); toast("Je lis les touches : réessaie dans 3 secondes"); return true }
    val l = Identifier.essai(t, physMap().values) ?: return false; val d = Identifier.DIRECTIONS.take(l.size).map { it to (stdCode(it) ?: return false) }
    if (scufActive != null && scufActive != pr) { toast("Passe la manette sur le profil ${pr + 1}"); return true }
    val eteintes = l.count { it.second == null }; var fini = false; val pris = HashSet<Int>(); val trouvees = ArrayList<String>(); var boite: android.app.AlertDialog? = null
    fun clore() { if (fini) return; fini = true; identRemettre(); lireBoutonsDesProfils(); main.postDelayed({ rebuildKeepScroll() }, 1500L); toast(if (trouvees.isEmpty()) "Aucune touche trouvée" else "Trouvé : ${trouvees.joinToString(", ")} ✔") }
    fun demander(i: Int) { if (fini) return; if (i >= ids.size) { clore(); return }; val reste = l.indices.filter { it !in pris }
        boite = dialogue().setTitle("Appuie sur « ${nomSlot(ids[i])} ». Dans le menu PS5, ça va vers…").setItems((reste.map { d[it].first } + "Rien ne bouge").toTypedArray()) { _, k -> if (k < reste.size) { pris.add(reste[k]); garderTouche(ids[i], l[reste[k]].first); trouvees.add(nomSlot(ids[i])) }; demander(i + 1) }.setCancelable(false).setNegativeButton("Arrêter") { _, _ -> clore() }.show() }
    dialogue().setTitle("Trouver ${ids.joinToString(", ") { nomSlot(it) }}").setMessage("Va dans un menu de la PS5. Chaque touche inconnue va faire une direction, et tu me dis laquelle." + if (eteintes > 0) "\n\n$eteintes ${if (eteintes > 1) "sont éteintes : elles garderont" else "est éteinte : elle gardera"} une direction après l'essai. Tu pourras la changer ici, mais pour l'éteindre à nouveau il faut l'appli SCUF." else "")
        .setPositiveButton("Commencer") { _, _ -> val notes = l.filter { it.second != null }; if (notes.isNotEmpty()) idP().edit().putString(NOTE_ID, "$pr|" + notes.joinToString(",") { "${it.first}:${it.second}" }).commit()
            for ((i, c) in l.withIndex()) for (p in if (c.second == null) listOf(pr) + (0..2).filter { it != pr } else listOf(pr)) scuf.send(ScufProtocol.writeRemap(p, c.first, d[i].second)); demander(0); main.postDelayed({ if (!fini) { try { boite?.dismiss() } catch (_: Throwable) { }; clore() } }, 180_000L) }.setNegativeButton("Plus tard", null).show()
    return true }
/** Une touche du dessin, ou la carte : l'essai commun d'abord. */
internal fun MainActivity.identifierDepuis(id: String?) { val l = inconnues().sortedBy { if (it == id) 0 else 1 }; if (l.isNotEmpty() && !identifierTout(l)) { if (id != null) identifier(id) else identifier(l[0], l.drop(1)) } }

internal fun MainActivity.carteIdentifier(): View? { val l = inconnues(); if (l.isEmpty()) return null
    return card(title("❓ ${l.size} touche${if (l.size > 1) "s" else ""} à identifier").apply { tag = "fixe" }, body(l.joinToString(", ") { nomSlot(it) } + ". Un petit essai dans un menu de la PS5, environ une minute.").apply { maxLines = 6 }, button("Identifier") { identifierDepuis(null) }) }
