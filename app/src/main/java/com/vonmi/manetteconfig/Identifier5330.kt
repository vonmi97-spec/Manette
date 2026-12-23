package com.vonmi.manetteconfig

import android.app.AlertDialog
import android.content.Context
import android.view.View

/*
 * 5.33 : identifier les palettes et les touches G. La manette désigne ses touches par des codes et l'appli ne les voit pas s'enfoncer.
 * 5.37 : un seul essai, par groupes de 4 codes : chaque code reçoit une direction et le joueur presse ses touches l'une après l'autre dans un menu de la PS5. Tout est remis à la fin, touches éteintes comprises
 * (même commande que « Ne rien mettre » sur le dessin). Une note répare si la liaison coupe.
 */
internal object Identifier {
    val IDS = listOf("P1", "P2", "P3", "P4", "SAXG", "SAXD", "G1", "VOLM", "MUTE", "VOLP", "G5")
    /** Anciens noms donnés à la main → touche du dessin. */
    val ANCIENS = mapOf("Palette P1 (gauche ext.)" to "P1", "Palette P2 (gauche int.)" to "P2", "Palette P3 (droite int.)" to "P3", "Palette P4 (droite ext.)" to "P4", "SAX gauche" to "SAXG", "SAX droit" to "SAXD", "Touche G1" to "G1", "Touche G2" to "VOLM", "Touche G3" to "MUTE", "Touche G4" to "VOLP", "Touche G5" to "G5")
    /** Ce qui est connu, complété par les anciens noms, sans jamais donner un code à deux touches (fonction pure, testée). */
    fun completer(phys: Map<String, Int>, noms: Map<Int, String>): Map<String, Int> { val r = LinkedHashMap(phys); for ((c, n) in noms) ANCIENS[n]?.let { if (it !in r && c !in r.values) r[it] = c }; return r }
    fun lireNote(s: String?): Pair<Int, List<Pair<Int, Int>>>? { val a = s?.split("|") ?: return null; val p = a[0].toIntOrNull()?.takeIf { it in 0..2 } ?: return null; val l = a.getOrNull(1).orEmpty().split(",").mapNotNull { e -> val x = e.split(":").mapNotNull { it.toIntOrNull() }; if (x.size == 2) x[0] to x[1] else null }; return if (l.isEmpty()) null else p to l }
    /** Le prochain groupe : (code, action d'origine, -1 si éteinte) ; [vus] : codes déjà essayés (fonction pure, testée). */
    fun groupe(t: List<EntreeBouton>, pris: Collection<Int>, vus: Collection<Int>): List<Pair<Int, Int>> = t.filter { it.entree >= 0x12 && it.entree !in pris && it.entree !in vus && it.etat in 0..1 }.map { it.entree to (it.sortie ?: -1) }.take(DIRECTIONS.size)
    /** Codes qui ne sont pas revenus comme avant (fonction pure, testée). */
    fun pasRemis(t: List<EntreeBouton>, note: List<Pair<Int, Int>>): List<Int> { val m = t.associateBy { it.entree }; return note.filter { (c, a) -> val e = m[c]; if (a < 0) e != null && e.etat != 0 else e?.sortie != a }.map { it.first } }
    val DIRECTIONS = listOf("Gauche", "Droite", "Haut", "Bas")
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

private fun MainActivity.oublierTouches() { inNames.keys.filter { it >= 0x12 }.forEach { inNames.remove(it) }; saveNames(); getSharedPreferences("scuf", Context.MODE_PRIVATE).edit().remove("phys").apply() }
private class EssaiId(val pr: Int, val vus: HashSet<Int> = HashSet(), val trouvees: ArrayList<String> = ArrayList())
/** Une touche du dessin, ou la carte. */
internal fun MainActivity.identifierDepuis(id: String?) { val ids = inconnues().sortedBy { if (it == id) 0 else 1 }; if (ids.isEmpty()) { dialogue().setTitle("Toutes les touches sont identifiées").setMessage("Si l'une est fausse, je peux tout oublier et recommencer l'essai. Leurs actions ne changent pas.").setPositiveButton("Recommencer") { _, _ -> oublierTouches(); identifierDepuis(null) }.setNegativeButton("Non", null).show(); return }
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (ToucheL2.enPlace || idP().contains("toucheL2Sale")) { toast("Lâche L2, puis recommence"); return }
    if (idP().contains(NOTE_ID)) { identRemettre(); toast("Je remets les touches : réessaie dans 3 secondes"); return }
    if (entreesBoutons(Miroir.remapLu[scufProfile]) == null) { lireBoutonsDesProfils(); toast("Je lis les touches : réessaie dans 3 secondes"); return }
    if (scufActive != null && scufActive != scufProfile) { toast("Passe la manette sur le profil ${scufProfile + 1}"); return }
    dialogue().setTitle("Trouver ${ids.size} touche${if (ids.size > 1) "s" else ""}").setMessage("Va dans un menu de la PS5, là où les flèches déplacent la sélection.\n\nJe te demande d'appuyer sur ${ids.joinToString(", ") { nomSlot(it) }}, une par une. Tu me dis de quel côté ça part. Ensuite je remets tout comme avant.")
        .setPositiveButton("J'y suis") { _, _ -> groupeSuivant(EssaiId(scufProfile), ids) }.setNegativeButton("Plus tard", null).show() }

private fun MainActivity.finEssai(x: EssaiId) { toast(if (x.trouvees.isEmpty()) "Aucune touche trouvée" else "Trouvé : ${x.trouvees.joinToString(", ")} ✔"); rebuildKeepScroll() }
private fun MainActivity.groupeSuivant(x: EssaiId, ids: List<String>) {
    val t = entreesBoutons(Miroir.remapLu[x.pr]); val l = if (t == null) emptyList() else Identifier.groupe(t, physMap().values, x.vus); val d = Identifier.DIRECTIONS.map { it to stdCode(it) }
    if (ids.isEmpty() || l.isEmpty() || d.any { it.second == null } || !scuf.ready) { finEssai(x); return }
    var fini = false; val pris = HashSet<Int>(); val reste = ArrayList<String>(); var boite: AlertDialog? = null; x.vus.addAll(l.map { it.first })
    fun clore(suivant: Boolean) { if (fini) return; fini = true; if (suivant) toast("Un instant…"); identRemettre { if (suivant) groupeSuivant(x, reste) else finEssai(x) } }
    fun demander(i: Int) { if (fini) return; if (i >= ids.size || pris.size == l.size) { reste.addAll(ids.drop(i)); clore(true); return }; val libres = l.indices.filter { it !in pris }
        boite = dialogue().setTitle("Appuie sur « ${nomSlot(ids[i])} ». Ça part…").setItems((libres.map { "vers : ${d[it].first}" } + "Rien ne bouge").toTypedArray()) { _, k -> if (k < libres.size) { pris.add(libres[k]); garderTouche(ids[i], l[libres[k]].first); x.trouvees.add(nomSlot(ids[i])) } else reste.add(ids[i]); demander(i + 1) }.setCancelable(false).setNegativeButton("Arrêter") { _, _ -> clore(false) }.show() }
    idP().edit().putString(NOTE_ID, "${x.pr}|" + l.joinToString(",") { "${it.first}:${it.second}" }).commit(); for ((i, c) in l.withIndex()) scuf.send(ScufProtocol.writeRemap(x.pr, c.first, d[i].second!!))
    main.postDelayed({ demander(0) }, 500L); main.postDelayed({ if (!fini) { try { boite?.dismiss() } catch (_: Throwable) { }; clore(false) } }, 180_000L)
}

internal fun MainActivity.carteIdentifier(): View? { val l = inconnues(); if (l.isEmpty()) return null
    return card(title("❓ ${l.size} touche${if (l.size > 1) "s" else ""} à identifier").apply { tag = "fixe" }, body(l.joinToString(", ") { nomSlot(it) } + ". Un petit essai dans un menu de la PS5, environ une minute.").apply { maxLines = 6 }, button("Identifier") { identifierDepuis(null) }) }
