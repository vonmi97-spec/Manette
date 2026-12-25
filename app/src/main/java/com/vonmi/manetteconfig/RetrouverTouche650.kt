package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 6.7 : les codes des touches en plus sont connus. Essai du joueur (24/12, 16:48) : SAX gauche = 12, G1 = 18, G5 = 1c. L'ordre de la manette est donc : 12 et 13 les côtés, 14 à 17 les palettes, 18 à 1c les touches G1 à G5, 1d le pavé tactile.
 * L'appli avait retenu 19 pour G5 : c'est G2, fixe en mode PlayStation, et le réglage partait dans le vide. Seul l'ordre des 4 palettes entre elles reste à confirmer : 4 codes, 4 flèches, un appui par palette.
 * G2, G3 et G4 sont fixes en mode PlayStation (notice de SCUF) : l'appli ne les propose plus.
 */
internal object RetrouverTouche {
    val FIXES = setOf("VOLM", "MUTE", "VOLP"); val CODES_FIXES = setOf(0x19, 0x1a, 0x1b)
    val CONNUS = mapOf("SAXG" to 0x12, "SAXD" to 0x13, "G1" to 0x18, "G5" to 0x1c); val PALETTES = (0x14..0x17).toList()
    /**
     * 8.0 : les deux palettes du haut étaient inversées (6.9). Essai de flèches du 24/12, 16:48 : SAX droit (13) et la palette droite haute étaient muets ensemble, donc sur la même flèche, celle de 13 et 17 ;
     * 16 avait la flèche de SAX gauche, qui, elle, bougeait. Et le 25/12, la palette droite haute réglée seule (16) ne faisait rien, alors que les quatre réglées ensemble marchaient.
     */
    val ORDRE = mapOf("P1" to 0x15, "P2" to 0x16, "P3" to 0x17, "P4" to 0x14); val ANCIEN = mapOf("P1" to 0x15, "P2" to 0x17, "P3" to 0x16, "P4" to 0x14); val INVERSER = mapOf(0x16 to 0x17, 0x17 to 0x16)
    /** Palettes d'un jeu : celles posées d'après le nom des palettes suivent leur nom ; celles que le joueur a choisies en les essayant restent (fonction pure, testée). */
    fun inverserJeu(m: Map<Int, Int>, prevu: Map<Int, Int>): Map<Int, Int> = if (PALETTES.any { m[it] != prevu[it] }) m else m.entries.associate { (INVERSER[it.key] ?: it.key) to it.value }
    /** Réglages gardés pour « Remettre mes touches d'avant » : les codes 22 et 23 échangés (fonction pure, testée). */
    fun inverserTexte(s: String) = Regex("(?<![0-9])(22|23)(?=:)").replace(s) { if (it.value == "22") "23" else "22" }
    /** Remet chaque touche à son vrai code ; une palette garde le sien s'il est bien un code de palette, et la dernière inconnue se déduit (fonction pure, testée). */
    fun ranger(phys: Map<String, Int>): Map<String, Int> { val r = LinkedHashMap<String, Int>(); for (k in PalettesJeu.TOUCHES) phys[k]?.let { if (it in PALETTES && it !in r.values) r[k] = it }
        val manque = PalettesJeu.TOUCHES.filter { it !in r }; if (manque.size == 1) r[manque[0]] = PALETTES.first { it !in r.values }; r.putAll(CONNUS); return r }
    /** Ancien code → nouveau, pour les touches qui ont changé (fonction pure, testée). */
    fun deplaces(avant: Map<String, Int>, apres: Map<String, Int>): Map<Int, Int> = avant.mapNotNull { (k, c) -> apres[k]?.takeIf { it != c }?.let { c to it } }.toMap()
    /** Palettes d'après la flèche vue (0 à 3) ; deux fois la même flèche : aucune des deux. Trois trouvées : la quatrième se déduit (fonction pure, testée). */
    fun trier(reponses: Map<String, Int?>): Map<String, Int> { val m = reponses.filter { (_, r) -> r != null && r in 0..3 && reponses.values.count { it == r } == 1 }.mapValues { PALETTES[it.value!!] }; val manque = PalettesJeu.TOUCHES.filter { it !in m }; return if (manque.size == 1) m + (manque[0] to PALETTES.first { it !in m.values }) else m }
    /** Boutons normaux (01 à 10) qui ne font plus leur action (fonction pure, testée). */
    fun changesNormaux(t: List<EntreeBouton>): List<Int> = t.filter { it.entree in 0x01..0x10 && (it.etat != 1 || it.sortie != it.entree) }.map { it.entree }
    /** Les réglages suivent leur touche : ancien code → nouveau ; jamais deux fois la même touche, jamais sur une touche fixe (fonction pure, testée). */
    fun deplacer(l: List<RegleL2>, vers: Map<Int, Int>): List<RegleL2> = l.map { r -> vers[r.palette]?.let { RegleL2(it, r.action) } ?: r }.filter { it.palette !in CODES_FIXES }.distinctBy { it.palette }
}
private const val NOTE_ESSAI = "identTouches"; private const val RANGES = "codesRanges670"; private const val RANGES2 = "codesRanges690"; private const val RANGES3 = "codesRanges800"
private fun MainActivity.rtP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.physBrut(): Map<String, Int> = Identifier.completer(getSharedPreferences("scuf", Context.MODE_PRIVATE).getString("phys", "")!!.split(";").mapNotNull { e -> val p = e.split("=", limit = 2); p.getOrNull(1)?.toIntOrNull()?.let { p[0] to it } }.toMap(), inNames)

/** Une seule fois : les vrais codes sont gardés, et les réglages déjà faits passent dessus. */
internal fun MainActivity.rangerCodes() { rangerG5()
    // 6.9 : seuls les noms des palettes changent ; chaque palette garde ce qu'elle fait
    if (!rtP().contains(RANGES2)) { val avant = physBrut(); garderCodes(emptyMap(), RetrouverTouche.ranger(avant + RetrouverTouche.ANCIEN)); rtP().edit().putBoolean(RANGES2, true).apply() }
    inverserHauts() }
/** 8.0 : une seule fois, et seulement si le joueur n'a pas vérifié ses palettes lui-même : les réglages de L2 et R2 suivent le nom de la palette. */
private fun MainActivity.inverserHauts() { val x = RetrouverTouche; val p = rtP(); if (p.contains(RANGES3)) return; val phys = physBrut(); if (x.ANCIEN.any { (k, c) -> phys[k] != c }) { p.edit().putBoolean(RANGES3, true).apply(); return }
    val e = p.edit().putBoolean(RANGES3, true); val miennes = PalettesJeu.lire(p.getString("palettesMiennes", null))
    if (miennes != null) for (g in JEUX_REGLAGE) { val k = "palettesJeu_${g.id}"; PalettesJeu.lire(p.getString(k, null))?.let { e.putString(k, PalettesJeu.ecrire(x.inverserJeu(it, PalettesJeu.pour(g.id, miennes, phys, nomsBoutons())))) } }
    for ((k, v) in p.all) if (k.startsWith("touchesAvant") && v is String) e.putString(k, x.inverserTexte(v))
    e.remove("palettesPour").apply()
    val e2 = p.edit(); for (g in JEUX_REGLAGE) for (n in ToucheL2.TOUS) { val r = reglesDuJeu(n, g.id); if (r.isNotEmpty()) e2.putString(cleRegles(n, g.id), ToucheL2.ecrireTout(x.deplacer(r, x.INVERSER))) }; e2.apply()
    garderCodes(emptyMap(), x.ranger(phys + x.ORDRE)) }
private fun MainActivity.rangerG5() { if (rtP().contains(RANGES)) return; val avant = physBrut(); garderCodes(avant, RetrouverTouche.ranger(avant)); rtP().edit().putBoolean(RANGES, true).remove("touchesJumelles").apply() }
private fun MainActivity.garderCodes(avant: Map<String, Int>, apres: Map<String, Int>) { val x = RetrouverTouche; val vers = x.deplaces(avant, apres)
    for ((c, n) in inNames.toMap()) if (n in Identifier.ANCIENS) inNames.remove(c); saveNames()
    getSharedPreferences("scuf", Context.MODE_PRIVATE).edit().putString("phys", apres.entries.joinToString(";") { "${it.key}=${it.value}" }).apply(); val e = rtP().edit()
    for (g in JEUX_REGLAGE) for (n in ToucheL2.TOUS) { val r = reglesDuJeu(n, g.id); if (r.isNotEmpty()) e.putString(cleRegles(n, g.id), ToucheL2.ecrireTout(x.deplacer(r, vers))) }
    if (vers.isNotEmpty()) { for (k in rtP().all.keys.filter { it == "palettesMiennes" || it.startsWith("palettesJeu_") }) PalettesJeu.lire(rtP().getString(k, null))?.let { p -> e.putString(k, PalettesJeu.ecrire(p.entries.associate { (vers[it.key] ?: it.key) to it.value })) }; e.remove("palettesPour") }
    e.apply(); ToucheL2.connues.clear(); noterJournal("Boutons", "codes des touches", "avant : ${texteCodes(avant)}\naprès : ${texteCodes(apres)}", false) }
private fun texteCodes(m: Map<String, Int>) = if (m.isEmpty()) "rien" else m.entries.joinToString(", ") { "${it.key} ${"%02x".format(it.value)}" }
/** Dans le journal exporté : quel code a chaque touche. */
internal fun MainActivity.texteCodesTouches(): String = "Codes des touches : " + texteCodes(physMap())

internal fun MainActivity.carteRetrouverTouche(): View { val v = arrayListOf<View>(title("🔧 Une palette fait l'action d'une autre ?").apply { tag = "fixe" }, body("Un appui sur chaque palette dans un menu de la PS5, et l'appli les remet dans l'ordre. Les boutons des côtés, G1 et G5 sont déjà bons.").apply { maxLines = 5 }, button("Vérifier les 4 palettes") { verifierPalettes() })
    // Un essai sur la manette (6.5) a pu changer un bouton normal, ou un seul profil
    val l = if (ToucheL2.enPlace || rtP().contains("toucheL2Sale")) emptyList() else (0..2).flatMap { p -> entreesBoutons(Miroir.remapLu[p])?.let { t -> RetrouverTouche.changesNormaux(t).map { p to it } }.orEmpty() }
    if (l.isNotEmpty()) { v.add(body("⚠ Boutons normaux changés dans la manette : ${l.map { outName(it.second) }.distinct().joinToString(", ")}.").apply { maxLines = 4 }); v.add(button("Les remettre comme à l'origine") { if (!scuf.ready) toast("Connecte d'abord la manette") else { for ((p, c) in l) scuf.send(ScufProtocol.writeRemap(p, c, c)); lireBoutonsDesProfils(); main.postDelayed({ rebuildKeepScroll() }, 2500L) } }) }
    return card(*v.toTypedArray()) }

private fun MainActivity.verifierPalettes() { val x = RetrouverTouche; if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (PalettesJeu.enCours || ToucheL2.enPlace || rtP().contains("toucheL2Sale")) { toast("Lâche L2 et R2, attends 2 secondes et recommence"); return }
    if (rtP().contains(NOTE_ESSAI)) { identRemettre(); toast("Je remets les touches : réessaie dans 3 secondes"); return }
    val pr = scufActive ?: scufProfile; val t = entreesBoutons(Miroir.remapLu[pr])?.associateBy { it.entree }; if (t == null) { lireBoutonsDesProfils(); toast("Je lis les touches : réessaie dans 3 secondes"); return }
    val noms = listOf("Haut", "Droite", "Bas", "Gauche"); val sorties = noms.mapNotNull { stdCode(it) }; if (sorties.size < 4 || x.PALETTES.any { t[it]?.etat !in 0..1 }) { toast("Touches illisibles : reconnecte la manette"); return }
    dialogue().setTitle("Un appui par palette").setMessage("Sur la PS5, ouvre un menu où le curseur va dans les quatre sens, par exemple la bibliothèque de jeux.\n\nPlace-toi au milieu avant chaque appui : au bord, le curseur ne bouge pas.\n\nJe remets tout comme avant à la fin.").setPositiveButton("Je suis prêt") { _, _ ->
        rtP().edit().putString(NOTE_ESSAI, "$pr|" + x.PALETTES.joinToString(",") { c -> "$c:${t[c]?.takeIf { it.etat == 1 }?.sortie ?: Identifier.ETEINTE}" }).apply()
        for ((i, c) in x.PALETTES.withIndex()) scuf.send(ScufProtocol.writeRemap(pr, c, sorties[i])); toast("Je prépare les palettes…"); val rep = LinkedHashMap<String, Int?>(); val ids = PalettesJeu.TOUCHES
        fun fin() { identRemettre { val avant = physMap(); val m = x.trier(rep); val rien = rep.filter { it.value == -1 }.keys.filter { it !in m }
            noterJournal("Boutons", "palettes vérifiées", rep.entries.joinToString(", ") { "${nomSlot(it.key)} : ${it.value?.let { r -> noms.getOrNull(r) ?: "rien" } ?: "ne sait pas"}" }, false)
            val texte = if (m.size == 4) { val change = m.any { avant[it.key] != it.value }; if (change) { garderCodes(avant, x.ranger(m)); suivrePalettes(1000L) }; if (change) "Remises dans l'ordre ✔ Tes réglages ont suivi." else "Les 4 palettes étaient déjà dans le bon ordre ✔" } else "Je n'ai pas pu les distinguer : il me faut au moins 3 palettes avec des flèches différentes. Rien n'a changé." + (if (rien.isEmpty()) "" else "\n\nSans effet : ${rien.joinToString(", ") { nomSlot(it) }}.")
            rebuildKeepScroll(); dialogue().setTitle("Palettes").setMessage(texte).setPositiveButton("OK", null).show() } }
        fun demander(i: Int) { if (i >= ids.size) { fin(); return }
            dialogue().setTitle("Appuie une fois sur « ${nomSlot(ids[i])} »").setItems((noms.map { "Le curseur va : $it" } + "Rien ne bouge" + "Je ne sais pas").toTypedArray()) { _, k -> rep[ids[i]] = if (k < 4) k else if (k == 4) -1 else null; demander(i + 1) }.setCancelable(false).setNegativeButton("Arrêter") { _, _ -> identRemettre { toast("Palettes remises comme avant") } }.show() }
        main.postDelayed({ demander(0) }, 1200L) }.setNegativeButton("Annuler", null).show() }
