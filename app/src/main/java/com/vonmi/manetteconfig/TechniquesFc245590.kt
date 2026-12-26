package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.59 : toutes les techniques à plusieurs touches de FC 24, au choix. Une technique = ce qu'on tient (L1, R1, L2, R2) + un ou deux boutons + parfois un geste du stick, que le joueur fait lui-même.
 * L2 ou R2 tenue devient le bouton à tenir (L1 ou R1), les palettes font le reste. Une gâchette tenue n'a qu'un rôle à la fois : changer ce rôle remplace les techniques de cette gâchette.
 * Touches relevées sur la page d'EA, FIFPlay et FourFourTwo ; [doute] : ces pages ne disent pas la même chose.
 */
internal class TechniqueFc(val groupe: String, val nom: String, val touches: String, val tenir: Set<String> = emptySet(), val boutons: List<String> = emptyList(), val doute: Boolean = false) {
    /** Il y a quelque chose à installer ; sinon la technique se fait déjà avec les touches normales. */
    val aPoser: Boolean get() = tenir.isNotEmpty() && (boutons.isNotEmpty() || "L1" in tenir || "R1" in tenir)
}
/** 6.2 : ce qu'il reste à faire une fois la gâchette tenue, dans l'ordre : un geste du stick, ou null pour un appui sur le bouton suivant (fonction pure, testée). */
internal fun TechniqueFc.etapes(): List<String?> { val r = ArrayList<String?>(); val b = boutons.ifEmpty { listOf("") }
    for (m in touches.split(Regex(" \\+ |, puis "))) { if (m in tenir) continue; if (b.any { it.isNotEmpty() && m.startsWith(it) }) r.add(null) else if (m.startsWith("stick")) r.add(m.replaceFirstChar { it.uppercase() }) else if (r.isNotEmpty() && r.last() != null) r[r.size - 1] = r.last() + ", puis " + m }
    return r }
/** Où tenir : [g] 0 = L2, 1 = R2, 2 = les deux ; [l2], [r2] : ce que la gâchette devient, null : elle-même. */
internal data class PlaceFc(val g: Int, val l2: String? = null, val r2: String? = null) {
    val tenir: Set<String> get() = when (g) { 0 -> setOf(l2 ?: "L2"); 1 -> setOf(r2 ?: "R2"); else -> setOf(l2 ?: "L2", r2 ?: "R2") }
}

/** 6.2 : les techniques d'un jeu ; les règles sont les mêmes pour tous. */
internal abstract class CatalogueTechniques(val jeu: String, val titre: String) {
    abstract val GROUPES: List<String>; abstract val TOUTES: List<TechniqueFc>
    /** Groupe nommé en second quand un bouton sert en attaque et en défense. */
    abstract val defense: String
    abstract val perteL2: String
    /** 6.3 : ce que R2 perd ou garde ; dans les jeux de sport, c'est le sprint. */
    open val perteR2 = "R2 seule ne sprinte plus"; open val gardeR2 = "tu gardes le sprint"; open val perteDeux = "pas de sprint pendant ce temps"
    /** Ce qu'il faut savoir avant de faire la technique. */
    open fun conseilDe(t: TechniqueFc): String = ""
    /** Groupe laissé de côté pour nommer une touche. */
    open val aPart = ""
    /** 6.4 : groupes réservés à une classe de personnage. */
    open val CLASSES: List<String> = emptyList()
    /** 6.4 : ce que « Tout régler en un appui » installe. */
    abstract val PACK: List<PackFc>; open val notePack = ""
    /** Groupes à montrer ; [classe] null : tous (fonction pure, testée). */
    fun visibles(classe: String?): List<String> = GROUPES.filter { classe == null || it !in CLASSES || it == classe }
    /** Ce que l'appli peut régler d'abord (fonction pure, testée). */
    fun liste(groupe: String): List<TechniqueFc> = TOUTES.filter { it.groupe == groupe }.sortedBy { if (it.aPoser) 0 else 1 }
    protected val PLACES_BASE get() = mapOf("Rond" to "P1", "Croix" to "P2", "Carré" to "P3", "Triangle" to "P4")
    open val PLACES: Map<String, String> get() = PLACES_BASE
    protected fun t(g: String, n: String, s: String, tenir: Set<String> = emptySet(), vararg b: String, doute: Boolean = false) = TechniqueFc(g, n, s, tenir, b.toList(), doute)
    /** Les façons de tenir ça avec L2 et R2 (fonction pure, testée). */
    open fun places(tenir: Set<String>): List<PlaceFc> = when (tenir) {
        setOf("L1"), setOf("R1") -> { val b = tenir.first(); listOf(PlaceFc(0, l2 = b), PlaceFc(2, l2 = b), PlaceFc(1, r2 = b)) }
        setOf("L1", "R1") -> listOf(PlaceFc(2, "L1", "R1")); setOf("L2") -> listOf(PlaceFc(0)); setOf("R2") -> listOf(PlaceFc(1)); setOf("L2", "R2") -> listOf(PlaceFc(2))
        else -> if ("L2" in tenir) listOf(PlaceFc(2, r2 = (tenir - "L2").first())) else emptyList() }
    /** Ce que la place coûte pendant qu'on tient. */
    fun prix(p: PlaceFc): String = when (p.g) { 0 -> if (p.l2 != null) perteL2 else ""; 1 -> if (p.r2 != null) perteR2 else ""; else -> if (p.r2 != null) perteDeux else if (p.l2 != null) gardeR2 else "" }
    /** Ce que fait un bouton avec ça tenu ; R2 tenue en plus, c'est le sprint. Attaque puis défense (fonction pure, testée). */
    fun sens(tenir: Set<String>, bouton: String, classe: String? = null): String? { for (s in listOf(tenir, tenir - "R2")) { val l = TOUTES.filter { it.tenir == s && it.boutons.firstOrNull() == bouton && it.groupe != aPart && it.groupe in visibles(classe) }; if (l.isEmpty()) continue
        return listOfNotNull(l.firstOrNull { it.groupe != defense }, l.firstOrNull { it.groupe == defense }).joinToString(", ou ") { it.nom.replaceFirstChar { c -> c.lowercase() } } }; return null }
    /** Ajoute les boutons d'une technique aux palettes déjà réglées ; null si ça ne tient pas (fonction pure, testée). */
    fun poser(boutons: List<String>, deja: List<RegleL2>, base: Map<Int, Int?>, codes: Map<String, Int>, actions: Map<String, Int>): List<RegleL2>? { var l = deja; val miennes = HashSet<Int>()
        for (b in boutons) { val a = actions[b] ?: return null; val la = l.firstOrNull { it.action == a }; if (la != null) { miennes.add(la.palette); continue }
            val prises = l.map { it.palette }; val place = codes[PLACES[b]]; val libres = codes.values.filter { it !in prises }
            val g = TouchesG.TOUCHES.map { codes[it] }; val p = libres.firstOrNull { base[it] == a && it !in g } ?: place?.takeIf { it in libres } ?: libres.firstOrNull() ?: (listOfNotNull(place) + codes.values).firstOrNull { it !in miennes } ?: return null
            miennes.add(p); l = l.filter { it.palette != p } + RegleL2(p, a) }
        return l.takeIf { it.size <= ToucheL2.MAX } }
}

internal object TechniquesFc24 : CatalogueTechniques("fc24", "⚽ Techniques de FC 24") {
    const val TIRS = "Tirs"; const val PASSES = "Passes et centres"; const val DRIBBLE = "Dribbles et appels"; const val DEFENSE = "Défense et gardien"; const val ARRETES = "Coups francs et penaltys"; const val GESTES = "Gestes techniques"
    override val GROUPES = listOf(TIRS, PASSES, DRIBBLE, DEFENSE, ARRETES, GESTES)
    override val defense = DEFENSE; override val aPart = ARRETES
    override val perteL2 = "L2 seule ne défend plus et ne protège plus le ballon"
    override val PACK = listOf(PackFc(PlaceFc(0, l2 = "R1"), listOf("Rond", "Croix", "Carré", "Triangle")), PackFc(PlaceFc(2, l2 = "L1"), listOf("Rond", "Croix", "Carré", "Triangle")), PackFc(PlaceFc(1, r2 = "R1"), listOf("Rond", "Croix", "Carré", "Triangle")))   // 7.8 : R2 seule aussi, demandé ; la 6.4 l'avait oubliée
    private val L1 = setOf("L1"); private val R1 = setOf("R1"); private val L2 = setOf("L2"); private val R2 = setOf("R2"); private val L1R1 = setOf("L1", "R1"); private val L2R2 = setOf("L2", "R2")
    override val TOUTES: List<TechniqueFc> = listOf(
        t(TIRS, "Tir enroulé", "R1 + Rond", R1, "Rond"), t(TIRS, "Tir piqué", "L1 + Rond", L1, "Rond"), t(TIRS, "Tir puissant", "L1 + R1 + Rond", L1R1, "Rond"), t(TIRS, "Tir extérieur du pied", "L2 + Rond", L2, "Rond"),
        t(TIRS, "Tir au bon moment", "Rond, puis Rond"), t(TIRS, "Tête à la demande", "L2 + R2 + Rond", L2R2, "Rond"), t(TIRS, "Feinte de tir", "Rond, puis Croix + stick gauche"),
        t(PASSES, "Passe au sol appuyée", "R1 + Croix", R1, "Croix"), t(PASSES, "Passe au sol levée", "Croix, puis Croix"), t(PASSES, "Une-deux", "L1 + Croix", L1, "Croix"), t(PASSES, "Passe au sol avec effet", "L2 + Croix", L2, "Croix"),
        t(PASSES, "Profondeur précise", "R1 + Triangle", R1, "Triangle"), t(PASSES, "Profondeur précise avec effet", "L2 + R1 + Triangle", setOf("L2", "R1"), "Triangle"), t(PASSES, "Profondeur tendue", "L1 + R1 + Triangle", L1R1, "Triangle"),
        t(PASSES, "Profondeur lobée", "L1 + Triangle", L1, "Triangle"), t(PASSES, "Profondeur levée", "Triangle, puis Triangle"), t(PASSES, "Profondeur avec effet", "L2 + Triangle", L2, "Triangle"),
        t(PASSES, "Longue passe précise", "R1 + Carré", R1, "Carré"), t(PASSES, "Centre ou longue passe tendus", "L1 + R1 + Carré", L1R1, "Carré"), t(PASSES, "Centre haut", "L1 + Carré", L1, "Carré"), t(PASSES, "Centre au sol", "Carré, puis Carré"),
        t(PASSES, "Centre au sol tendu", "L1 + R1 + Carré, puis Carré", L1R1, "Carré"), t(PASSES, "Centre extérieur du pied", "L2 + Carré", L2, "Carré"), t(PASSES, "Passe de la tête à la demande", "L2 + R2 + Croix", L2R2, "Croix"), t(PASSES, "Feinte de passe", "Carré, puis Croix + stick gauche"),
        t(DRIBBLE, "Dribble agile", "L2 + R2 + stick gauche", L2R2), t(DRIBBLE, "Dribble lent", "L2 + R1 + stick gauche", setOf("L2", "R1")), t(DRIBBLE, "Dribble en orbite", "L2 + L1 + stick gauche", setOf("L2", "L1")), t(DRIBBLE, "Dribble de côté", "L1 + stick gauche", L1),
        t(DRIBBLE, "Touche d'effort", "R1 + stick droit", R1), t(DRIBBLE, "Grande poussée de balle", "R2 + stick droit deux fois", R2), t(DRIBBLE, "Laisser passer le ballon", "R1 + stick gauche", R1), t(DRIBBLE, "Appel dirigé", "L1 ou R1 appuyé une fois, puis stick droit"), t(DRIBBLE, "Soutien de deux joueurs", "R1, puis R1"),
        t(DEFENSE, "Défense en sprint", "L2 + R2", L2R2), t(DEFENSE, "Tacle appuyé", "R1 + Rond", R1, "Rond"), t(DEFENSE, "Tacle glissé appuyé", "R1 + Carré", R1, "Carré"), t(DEFENSE, "Pressing partiel", "R1, puis R1 tenu"), t(DEFENSE, "Sortie du gardien sur centre", "Triangle, puis Triangle tenu"),
        t(DEFENSE, "Gardien : relance tendue à la main", "R1 + Croix", R1, "Croix"), t(DEFENSE, "Gardien : dégagement tendu", "R1 + Carré", R1, "Carré"),
        t(ARRETES, "Coup franc, 2e tireur : tir", "L2 + Rond", L2, "Rond"), t(ARRETES, "Coup franc, 2e tireur : passe", "L2 + Croix", L2, "Croix"), t(ARRETES, "Coup franc, 2e tireur : passe piquée", "L2 + Carré", L2, "Carré"), t(ARRETES, "Coup franc, 3e tireur : tir", "R1 + Rond", R1, "Rond"),
        t(ARRETES, "Penalty enroulé", "R1 + Rond", R1, "Rond"), t(ARRETES, "Penalty piqué", "L1 + Rond", L1, "Rond"),
        t(GESTES, "1★ Petit pont", "L1 + R1 + stick droit", L1R1), t(GESTES, "1★ Pont", "R1, puis R1"), t(GESTES, "1★ Jongle à l'arrêt", "L2 + R1", L2, "R1"), t(GESTES, "1★ Tir feinté avec ouverture", "L1 + Rond, puis Croix + stick gauche", L1, "Rond", "Croix"),
        t(GESTES, "1★ Lever pour la volée", "R1 + R3", R1, "R3", doute = true), t(GESTES, "2★ Râteau arrière", "L1 + R1 + stick gauche en bas", L1R1, doute = true),
        t(GESTES, "3★ Talon croisé en course", "L2 + Rond, puis Croix + stick gauche sur le côté", L2, "Rond", "Croix"), t(GESTES, "3★ Feinte hésitante", "L2 + stick droit à gauche, puis à droite", L2),
        t(GESTES, "4★ Saut de balle", "L1 + R3", L1, "R3"), t(GESTES, "4★ Fausse passe à l'arrêt", "R2 + Rond, puis Croix", R2, "Rond", "Croix"), t(GESTES, "4★ Changement de couloir", "L1 + stick droit tenu sur le côté", L1), t(GESTES, "4★ Râteau vers le talon", "L1 + stick droit en bas, puis sur le côté", L1),
        t(GESTES, "4★ Roulette trois touches", "L2 + stick droit en bas, puis sur le côté", L2, doute = true), t(GESTES, "4★ Rotation", "R1 + stick droit en bas, tourné sur le côté", R1, doute = true), t(GESTES, "4★ Roulement de balle tiré", "L1 + stick droit en haut, puis sur le côté", L1),
        t(GESTES, "4★ Demi-tour râteau", "L2 + stick droit tenu en bas", L2), t(GESTES, "4★ Petit pont de style", "L1 + R1 + stick droit", L1R1),
        t(GESTES, "5★ Talonnade tournée", "R1 + stick droit en haut, puis en bas", R1), t(GESTES, "5★ Pichenette tournée", "R1 + stick droit en haut, puis sur le côté", R1), t(GESTES, "5★ Tornade", "L1 + stick droit en haut, puis sur le côté", L1),
        t(GESTES, "5★ Roulement feinté tournant", "L2 + stick droit en haut, puis sur le côté", L2), t(GESTES, "5★ Élastico coupé", "R1 + stick droit d'un côté à l'autre", R1, doute = true), t(GESTES, "5★ Rabona feintée", "L2 + Rond, puis Croix + stick gauche en bas", L2, "Rond", "Croix", doute = true),
        t(GESTES, "5★ Lever du lacet", "L2, puis R1 tenu", L2, "R1"), t(GESTES, "5★ Arc-en-ciel de style", "L1 + stick droit en bas, puis en haut", L1),
        t(GESTES, "Trickster : pichenettes", "R3 + stick gauche"), t(GESTES, "Trickster : roulement à l'arrêt", "L2 + R2", L2R2), t(GESTES, "Trickster : ballon attrapé", "L2 + Rond, puis Croix", L2, "Rond", "Croix"))

}
private fun MainActivity.tfP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal val CATALOGUES: List<CatalogueTechniques> = listOf(TechniquesFc24, TechniquesNba, TechniquesDav, TechniquesW3, TechniquesHorizon, TechniquesWoLong, TechniquesBanishers)
internal fun catalogueDe(jeu: String?) = CATALOGUES.firstOrNull { it.jeu == jeu }
/** Ce que fait la touche d'une carte L2 / R2 ; [rien] : les gâchettes gardent leur rôle. */
internal fun MainActivity.sensTouche(jeu: String, g: Int, action: String, rien: Boolean): String? { val x = catalogueDe(jeu) ?: return TouchesPretes.sens(jeu, g, action)
    return (if (rien && jeu != TechniquesFc24.jeu) TouchesPretes.sens(jeu, g, action) else null) ?: x.sens(placeFc(jeu, g).tenir, action, classeFc(x)) }
/** Le rôle actuel de L2 et R2 dans la carte [g]. */
internal fun MainActivity.placeFc(jeu: String, g: Int): PlaceFc { val n = { k: String -> tfP().getInt(k, 0).takeIf { it > 0 }?.let { outName(it) } }
    return when (g) { 0 -> PlaceFc(0, l2 = n(cleTenu(0, jeu))); 1 -> PlaceFc(1, r2 = n(cleTenu(1, jeu))); else -> PlaceFc(2, n(cleTenu(2, jeu)), n(cleTenu2(jeu))) } }
/** La carte [p] tient déjà ce qu'il faut, avec les boutons de la technique. */
private fun MainActivity.dejaPose(x: CatalogueTechniques, t: TechniqueFc, p: PlaceFc): Boolean = placeFc(x.jeu, p.g) == p && t.boutons.all { b -> reglesDuJeu(p.g, x.jeu).any { it.action == stdCode(b) } }
private fun MainActivity.posee(x: CatalogueTechniques, t: TechniqueFc) = t.aPoser && x.places(t.tenir).any { dejaPose(x, t, it) }
internal fun nomPlaceFc(g: Int) = when (g) { 0 -> "L2 seule"; 1 -> "R2 seule"; else -> "L2 et R2 ensemble" }

internal fun MainActivity.carteTechniquesFc(): View? { val x = catalogueDe(jeuT2()?.id) ?: return null
    val v = arrayListOf<View>(title(x.titre).apply { tag = "fixe" }, body("Un appui installe les plus utiles sur L2 et R2. Ou choisis parmi les ${x.TOUTES.count { it.groupe in x.visibles(classeFc(x)) }} techniques.").apply { maxLines = 4 }, button("✨ Tout régler en un appui") { toutReglerFc(x) }, button("Choisir une technique") { choisirGroupeFc(x) })
    if (x.jeu == "wolong") v.add(2, button("⚔️ Arts martiaux : SAX gauche + une palette") { installerArtsWoLong() })
    if (x.CLASSES.isNotEmpty()) v.add(button("Ma classe : ${classeFc(x) ?: "toutes"}") { choisirClasseFc(x) { rebuildKeepScroll() } })
    tfP().getString(cleTout(x.jeu), null)?.let { a -> v.add(button("Remettre mes touches d'avant") { remettreCartes(x.jeu, a) }) }
    return card(*v.toTypedArray()) }
private fun MainActivity.choisirGroupeFc(x: CatalogueTechniques) { val l = x.visibles(classeFc(x)); dialogue().setTitle("Quel genre de technique ?").setItems(l.map { g -> "$g (${x.TOUTES.count { it.groupe == g }})" }.toTypedArray()) { _, i -> choisirTechniqueFc(x, l[i]) }.setNegativeButton("Annuler", null).show() }
private fun MainActivity.choisirTechniqueFc(x: CatalogueTechniques, groupe: String) { val l = x.liste(groupe)
    dialogue().setTitle(groupe).setItems(l.map { (if (posee(x, it)) "✔ " else "") + it.nom + (if (it.doute) " ⚠" else "") + "\n" + it.touches + (if (it.aPoser) "" else " · touches normales") }.toTypedArray()) { _, i -> techniqueFc(x, l[i]) }.setNegativeButton("Retour") { _, _ -> choisirGroupeFc(x) }.show() }
private fun MainActivity.techniqueFc(x: CatalogueTechniques, t: TechniqueFc) { val note = x.conseilDe(t).let { if (it.isEmpty()) "" else "\n\n$it" } + (if (t.doute) "\n\n⚠ Les guides ne donnent pas tous les mêmes touches : à vérifier en jeu." else "")
    if (!t.aPoser) { dialogue().setTitle(t.nom).setMessage("${t.touches}\n\nRien à régler : ça se fait avec tes touches normales." + (if (t.tenir.isNotEmpty() && placeFc(x.jeu, if (t.tenir.size == 2) 2 else if ("L2" in t.tenir) 0 else 1).tenir != t.tenir) "\n\n⚠ En ce moment, ta gâchette tenue fait un autre bouton. Enlève-le sur sa carte, plus bas, pour faire cette technique." else "") + note).setPositiveButton("OK", null).show(); return }
    val places = x.places(t.tenir); val la = places.firstOrNull { dejaPose(x, t, it) }
    if (la != null) { val d = dialogue().setTitle("${t.nom} ✔").setMessage(modeFc(x, t, la, reglesDuJeu(la.g, x.jeu)) + note).setPositiveButton("OK", null); if (places.size > 1) d.setNeutralButton("Ailleurs") { _, _ -> choisirPlaceFc(x, t, places) }; d.show(); return }
    if (places.size == 1) poserFc(x, t, places[0]) else choisirPlaceFc(x, t, places) }
private fun MainActivity.choisirPlaceFc(x: CatalogueTechniques, t: TechniqueFc, places: List<PlaceFc>) { dialogue().setTitle("${t.nom} : tu tiens quoi ?").setItems(places.map { p -> (if (placeFc(x.jeu, p.g) == p) "⭐ " else "") + nomPlaceFc(p.g) + "\n" + (if (placeFc(x.jeu, p.g) == p) "s'ajoute à tes techniques" else x.prix(p)) }.toTypedArray()) { _, i -> poserFc(x, t, places[i]) }.setNegativeButton("Annuler", null).show() }
/** « Tiens L2, puis P1 (Rond) ». */
private fun MainActivity.modeFc(x: CatalogueTechniques, t: TechniqueFc, p: PlaceFc, l: List<RegleL2>): String { val m = physMap(); val suite = t.boutons.map { b -> val c = l.firstOrNull { it.action == stdCode(b) }?.palette; "${m.entries.firstOrNull { it.value == c }?.let { nomSlot(it.key) } ?: "ta touche"} ($b)" }
    val pas = t.etapes(); var k = 0; var der = ""
    return "Dans le jeu : ${t.touches}\n\nToi :\n1. Tiens ${nomPlaceFc(p.g)}\n" + pas.mapIndexed { i, e -> "${i + 2}. " + (e ?: if (k < suite.size) suite[k++].let { der = it; "Appuie sur $it" } else "Appuie encore sur $der") }.joinToString("\n") }
private fun MainActivity.poserFc(x: CatalogueTechniques, t: TechniqueFc, p: PlaceFc) {
    val (codes, base) = touchesPourFc() ?: return; if (t.boutons.isNotEmpty() && codes.isEmpty()) { toast("Identifie d'abord tes palettes sur cet écran"); return }
    val meme = placeFc(x.jeu, p.g) == p; val avant = reglesDuJeu(p.g, x.jeu); val gardees = if (meme) avant else emptyList()
    val l = x.poser(t.boutons, gardees, base, codes, nomsBoutons()); if (l == null) { toast("${ToucheL2.MAX} touches au plus : retires-en une sur la carte de ${nomG(p.g)}"); return }
    val perdues = avant.filter { a -> l.none { it.palette == a.palette && it.action == a.action } || !meme }.map { a -> x.sens(placeFc(x.jeu, p.g).tenir, outName(a.action)) ?: outName(a.action) }
    val prix = x.prix(p); dialogue().setTitle(t.nom).setMessage(modeFc(x, t, p, l) + (if (prix.isEmpty()) "" else "\n\nAvec ${nomPlaceFc(p.g)} : $prix.") + x.conseilDe(t).let { if (it.isEmpty()) "" else "\n\n$it" } + (if (perdues.isEmpty()) "" else "\n\n⚠ Ça remplace, avec ${nomPlaceFc(p.g)} : ${perdues.joinToString(" ; ")}.") + (if (t.doute) "\n\n⚠ Les guides ne donnent pas tous les mêmes touches : à vérifier en jeu." else ""))
        .setPositiveButton("Installer") { _, _ -> val e = tfP().edit(); if (!tfP().contains(cleTout(x.jeu))) e.putString(cleTout(x.jeu), toutesLesCartes(x.jeu))
            fun role(cle: String, b: String?) { val c = b?.let { stdCode(it) }; if (c == null) e.remove(cle) else e.putInt(cle, c) }
            when (p.g) { 0 -> role(cleTenu(0, x.jeu), p.l2); 1 -> role(cleTenu(1, x.jeu), p.r2); else -> { role(cleTenu(2, x.jeu), p.l2); role(cleTenu2(x.jeu), p.r2) } }; e.apply(); ToucheL2.clignotements.fill(0)
            garderReglesL2(p.g, x.jeu, l, garderRole = true); noterJournal("Boutons", "techniques", "${t.nom} : ${nomPlaceFc(p.g)}", false); toast("C'est prêt ✔") }.setNegativeButton("Annuler", null).show() }
