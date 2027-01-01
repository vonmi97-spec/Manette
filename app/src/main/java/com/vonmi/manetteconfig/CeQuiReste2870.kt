package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 28.7 : ce qui reste à faire pour les trophées, à cocher, pour les neuf jeux d'aventure. 29.4 : la localisation (28.6 à 29.3) est retirée à la demande du joueur ; cette liste et ce qui y est coché restent.
 * Lieux d'Horizon recoupés le 31/12/2026 : GameActuality, PSTHC, Gamosaurus, JVFrance, Gameranx, PowerPyx, ProGameGuides. Les autres le 01/01/2027 : Etalongame (Cyberpunk), ActuGaming et Game Rant (Ghost of Tsushima), Millenium et PowerPyx (The Witcher 3),
 * Game8 et Trophies.de (Dragon Age), PowerPyx et TheGamer (Star Wars Outlaws), PowerPyx (Kingdom Come 2, Wo Long), Dayngls (Banishers). Dans chaque fichier, « @genre|nom|trophée, noms séparés par /|total » ; le genre T : un trophée par chose à faire, son nom anglais est l'identifiant.
 */
/** Une chose à faire près d'un lieu. [genre] R : ruine, C : creuset, G : Grand-cou, K : camp rebelle, A : avant-poste, Z : zone de chasse, U : course, D : arène, S : contrats de récupération. */
internal class AFaire(val genre: Char, val id: String, val nom: String, val ou: String, val serie: String = id, val rang: String = "") { val cle get() = "$genre:$id" }
/** 28.9 : les trophées d'un jeu. [complets] : genres dont l'appli connaît tous les lieux, les seuls où « le dernier qui reste » a un sens. */
internal class CarteJeu(val trophees: Map<Char, Regex>, val noms: Map<Char, String>, val complets: Set<Char>) { fun genreDe(nom: String): Char? { val n = CeQuiReste.plat(nom); return trophees.entries.firstOrNull { it.value.containsMatchIn(n) }?.key } }
internal class LieuConnu(val nom: String, val autres: List<String>, val aFaire: List<AFaire>)
internal object CeQuiReste {
    /** Un lieu par ligne : nom, autres noms, ce que la voix ajoute (fonction pure, testée). */
    fun lieux(texte: String): List<LieuConnu> = texte.lineSequence().map { it.trim().split("|") }.filter { it.size == 3 }.map { LieuConnu(it[0], it[1].split(";").filter { n -> n.isNotEmpty() }, it[2].split(";").map { e -> e.split(":") }.filter { e -> e.size == 4 }.flatMap { e -> val n = e[1].substringAfter("*", "").toIntOrNull(); val s = e[1].substringBefore("*"); if (n == null) listOf(AFaire(e[0][0], s, e[2], e[3])) else (1..n).map { k -> AFaire(e[0][0], "$s$k", e[2], e[3], s, " ($k sur $n, ${nomSerie(e[3], s)})") } }) }.toList()
    private fun nomSerie(ou: String, s: String) = if (" sur " in ou) ou.substringAfterLast(" sur ") else s
    /** Les jeux qui ont une liste. */
    val JEUX: List<String> get() = Quetes.JEUX + listOf("wolong", "banishers")
    /** Les trophées déclarés en tête du fichier ; Horizon garde les siens (fonction pure, testée). */
    fun carte(texte: String): CarteJeu { val l = texte.lineSequence().map { it.trim() }.filter { it.startsWith("@") }.map { it.substring(1).split("|") }.filter { it.size == 4 }.toList(); if (l.isEmpty()) return HORIZON
        val n = lieux(texte).flatMap { it.aFaire }.distinctBy { it.cle }.groupingBy { it.genre }.eachCount()
        return CarteJeu(l.filter { it[2].isNotEmpty() }.associate { it[0][0] to Regex(it[2].split("/").joinToString("|") { m -> "^${Regex.escape(m)}" }) }, l.associate { it[0][0] to it[1] }, l.filter { it[3].toInt() > 0 && n[it[0][0]] == it[3].toInt() }.map { it[0][0] }.toSet()) }
    /** 28.7 : le trophée de chaque genre, nom anglais ; gagné, le genre n'est plus à faire. */
    val TROPHEES = linkedMapOf('G' to Regex("all tallnecks overrid|tous les grands cous pirates"), 'C' to Regex("all cores overrid|tous les noyaux pirates"), 'K' to Regex("defeated asera|asera vaincue"), 'Z' to Regex("all hunting grounds|toutes les zones de chasse"), 'R' to Regex("3 relic ruins|3 ruines de relique"),
        'U' to Regex("gauntlet run|courses? eclair"), 'D' to Regex("arena challenge|defis d arene"), 'S' to Regex("salvage contract|contrats de recuperation"), 'A' to Regex("rebel outposts|avant postes rebelles"))
    val GENRES = mapOf('G' to "Grands-cous", 'C' to "Creusets", 'K' to "Camps", 'Z' to "Zones de chasse", 'R' to "Ruines", 'U' to "Courses", 'D' to "Arène", 'S' to "Contrats", 'A' to "Avant-postes", 'T' to "Autres trophées")
    val COMPLETS = setOf('G', 'C', 'K', 'Z'); val HORIZON: CarteJeu by lazy { CarteJeu(TROPHEES, GENRES, COMPLETS) }
    fun plat(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim()
    fun genreDe(nom: String): Char? { val n = plat(nom); return TROPHEES.entries.firstOrNull { it.value.containsMatchIn(n) }?.key }
    /** 28.8 : ce qui se coche tout seul (fonction pure, testée). [gains] : combien de plus Sony compte par genre depuis la dernière lecture. Seulement quand il ne reste qu'une réponse possible ; un doute : rien n'est coché. */
    fun cochesSeules(tout: List<AFaire>, faits: Set<String>, gains: Map<Char, Int>, ailes: Boolean, complets: Set<Char> = COMPLETS): Set<String> { val r = HashSet<String>(); if (ailes) r.add("G:etincelantes")
        for ((g, n) in gains) { if (n <= 0 || g !in complets) continue; val reste = tout.filter { it.genre == g && it.cle !in faits && it.cle !in r && (it.cle != "G:etincelantes" || ailes) }; if (reste.size <= n) r.addAll(reste.map { it.cle }) }
        return r - faits }
    /** Ce qui manque encore pour les trophées (fonction pure, testée). [faits] : cochés par le joueur ; [acquis] : trophées gagnés, noms anglais. */
    fun reste(l: List<AFaire>, faits: Set<String>, acquis: Collection<String>, carte: CarteJeu = HORIZON): List<AFaire> { val a = acquis.mapNotNull { carte.genreDe(it) }.toSet(); val noms = acquis.map { plat(it) }.toSet(); return l.filter { it.cle !in faits && it.genre !in a && (it.genre != 'T' || it.id.split("/").none { n -> n in noms }) } }
}
private fun MainActivity.ojP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private val fichesLieux = HashMap<String, Pair<List<LieuConnu>, CarteJeu>>()
private fun MainActivity.ficheLieux(jeu: String): Pair<List<LieuConnu>, CarteJeu> = synchronized(fichesLieux) { fichesLieux.getOrPut(jeu) { try { val t = assets.open("lieux/$jeu.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }; CeQuiReste.lieux(t) to CeQuiReste.carte(t) } catch (_: Throwable) { emptyList<LieuConnu>() to CeQuiReste.HORIZON } } }
private fun MainActivity.lieuxDe(jeu: String): List<LieuConnu> = ficheLieux(jeu).first
private fun MainActivity.lieuxFaits(jeu: String): Set<String> = ojP().getStringSet("lieuxFaits_$jeu", null).orEmpty().toSet()
private fun MainActivity.acquisDe(jeu: String) = lus(jeu).orEmpty().filter { it.acquis }.flatMap { listOf(it.nomEn, it.nom) }
/** Un guide à la voix fini : sa ruine est cochée toute seule. */
internal fun MainActivity.guideDeLieuFini(jeu: String, cles: List<String>) { if (cles.isNotEmpty()) ojP().edit().putStringSet("lieuxFaits_$jeu", lieuxFaits(jeu) + cles).apply() }
internal fun MainActivity.lieuxCoches(jeu: String): Set<String> { val a = lieuxDe(jeu).flatMap { it.aFaire }; val r = CeQuiReste.reste(a, lieuxFaits(jeu), acquisDe(jeu), ficheLieux(jeu).second).map { it.cle }.toSet(); return a.map { it.cle }.filter { it !in r }.toSet() }
/** 28.8 : après chaque lecture des trophées, toutes les deux minutes en jeu : un compteur qui monte coche la dernière chose possible. */
internal fun MainActivity.cocherLieuxSeuls(jeu: String, avant: List<Trophee>, apres: List<Trophee>) { val x = CeQuiReste; val (l, carte) = ficheLieux(jeu); if (l.isEmpty()) return; val tout = l.flatMap { it.aFaire }.distinctBy { it.cle }; val vieux = avant.associateBy { it.id }
    val gains = HashMap<Char, Int>(); for (t in apres) { val g = carte.genreDe(t.nomEn) ?: carte.genreDe(t.nom) ?: continue; val v = vieux[t.id] ?: continue; if (t.fait > v.fait) gains[g] = t.fait - v.fait }
    if (jeu == "horizon") for (t in apres) if (t.acquis && vieux[t.id]?.acquis == false) { val n = x.plat(t.nomEn + " " + t.nom); val g = if ("first tallneck" in n || "premier grand cou" in n) 'G' else if ("first core" in n || "premier noyau" in n) 'C' else if ("first rebel camp" in n || "premier camp de rebelles" in n) 'K' else null; if (g != null && g !in gains) gains[g] = 1 }
    val ailes = apres.any { it.acquis && "wings of the ten" in x.plat(it.nomEn) }; val n = x.cochesSeules(tout, lieuxFaits(jeu), gains, ailes, carte.complets)
    if (gains.isNotEmpty()) noterJournal("Ce qui reste", "compteurs", gains.entries.joinToString { "${carte.noms[it.key]} +${it.value}" } + if (n.isEmpty()) " : rien coché, je ne sais pas lequel" else "", false)
    if (n.isEmpty()) return; ojP().edit().putStringSet("lieuxFaits_$jeu", lieuxFaits(jeu) + n).apply(); noterJournal("Ce qui reste", "coché tout seul", n.joinToString(), false); if (auPremierPlan) rebuildKeepScroll() }
/** 28.7 : ce qui reste, à cocher. */
internal fun MainActivity.ligneCeQuiReste(jeu: String): View? { val x = CeQuiReste; val carte = ficheLieux(jeu).second; val tout = lieuxDe(jeu).flatMap { it.aFaire }.distinctBy { it.cle }.sortedBy { carte.noms.keys.indexOf(it.genre) }; if (tout.isEmpty()) return null; val a = acquisDe(jeu); val r = x.reste(tout, lieuxFaits(jeu), a, carte); val t = lus(jeu)
    fun compte(g: Char, nom: String): String? = if (g == 'T') null else if (x.reste(tout.filter { it.genre == g }, emptySet(), a, carte).isEmpty()) "$nom ✅" else t?.firstOrNull { (carte.genreDe(it.nomEn) ?: carte.genreDe(it.nom)) == g }?.takeIf { it.but > 1 }?.let { "$nom ${it.fait} sur ${it.but}" }
    return ligne("🏆", "Ce qui me reste : ${r.size}", carte.noms.entries.mapNotNull { compte(it.key, it.value) }.joinToString(" · ").ifEmpty { "Coche ce que tu as déjà fait" }) { val v = x.reste(tout, emptySet(), a, carte); if (v.isEmpty()) { toast("Tu as tous ces trophées"); return@ligne }
        val f = lieuxFaits(jeu).toMutableSet(); dialogue().setTitle("🏆 Coche ce que tu as fait").setMultiChoiceItems(v.map { it.nom.replaceFirstChar { c -> c.uppercase() } + it.rang }.toTypedArray(), BooleanArray(v.size) { v[it].cle in f }) { _, i, oui -> if (oui) f.add(v[i].cle) else f.remove(v[i].cle) }.setPositiveButton("OK") { _, _ -> ojP().edit().putStringSet("lieuxFaits_$jeu", f.toSet()).apply(); rebuildKeepScroll() }.setNegativeButton("Annuler", null).show() } }
/** 29.4 : efface ce que la localisation gardait. Ce qui est coché reste. */
internal fun MainActivity.oublierLocalisation() { val p = ojP(); val l = p.all.keys.filter { it == "ouJeSuis2860" || listOf("dernierLieu_", "dernierLieuA_", "nomsAppris_", "nomsInconnus_", "nomsEcartes_", "icone_").any { d -> it.startsWith(d) } }; if (l.isNotEmpty()) { val e = p.edit(); l.forEach { e.remove(it) }; e.apply() } }
