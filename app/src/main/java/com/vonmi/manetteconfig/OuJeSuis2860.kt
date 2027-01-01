package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 28.6 : « savoir où je me trouve dans les jeux ». La PS5 ne donne pas la position : le joueur ouvre la carte et appuie sur une palette réglée sur Créer. La PS5 envoie la capture, l'appli la lit (ScanPsn) et la voix répond dans le casque.
 * Le lieu connu le plus proche du centre de la carte, là où elle s'ouvre sur le personnage ; sinon la quête à l'écran ; sinon le nom écrit le plus près du centre. Un nom, jamais une position exacte.
 * Lieux d'Horizon recoupés le 31/12/2026 : GameActuality, PSTHC, Gamosaurus, JVFrance, Gameranx, PowerPyx, ProGameGuides. Éteint au départ.
 * 28.9 : huit jeux de plus. Lieux relevés le 01/01/2027 : Etalongame (Cyberpunk), ActuGaming et Game Rant (Ghost of Tsushima), Millenium et PowerPyx (The Witcher 3), Game8 et Trophies.de (Dragon Age), PowerPyx et TheGamer (Star Wars Outlaws),
 * PowerPyx (Kingdom Come 2, Wo Long), Dayngls (Banishers). Dans chaque fichier, « @genre|nom|trophée, noms séparés par /|total » ; le genre T : un trophée par chose à faire, son nom anglais est l'identifiant.
 */
/** Une chose à faire près d'un lieu. [genre] R : ruine, C : creuset, G : Grand-cou, K : camp rebelle, A : avant-poste, Z : zone de chasse, U : course, D : arène, S : contrats de récupération. */
internal class AFaire(val genre: Char, val id: String, val nom: String, val ou: String, val serie: String = id, val rang: String = "") { val cle get() = "$genre:$id" }
/** 28.9 : les trophées d'un jeu. [complets] : genres dont l'appli connaît tous les lieux, les seuls où « le dernier qui reste » a un sens. */
internal class CarteJeu(val trophees: Map<Char, Regex>, val noms: Map<Char, String>, val complets: Set<Char>) { fun genreDe(nom: String): Char? { val n = OuJeSuis.plat(nom); return trophees.entries.firstOrNull { it.value.containsMatchIn(n) }?.key } }
internal class LieuConnu(val nom: String, val autres: List<String>, val aFaire: List<AFaire>)
internal object OuJeSuis { const val CLE = "ouJeSuis2860"; const val PERIODE_MS = 45_000L; const val FRAICHE_MS = 10 * 60_000L; @Volatile var actif = false; var derniere: String? = null; var derniereA = 0L; var repondu = 0L
    /** Un lieu par ligne : nom, autres noms, ce que la voix ajoute (fonction pure, testée). */
    fun lieux(texte: String): List<LieuConnu> = texte.lineSequence().map { it.trim().split("|") }.filter { it.size == 3 }.map { LieuConnu(it[0], it[1].split(";").filter { n -> n.isNotEmpty() }, it[2].split(";").map { e -> e.split(":") }.filter { e -> e.size == 4 }.flatMap { e -> val n = e[1].substringAfter("*", "").toIntOrNull(); val s = e[1].substringBefore("*"); if (n == null) listOf(AFaire(e[0][0], s, e[2], e[3])) else (1..n).map { k -> AFaire(e[0][0], "$s$k", e[2], e[3], s, " ($k sur $n, ${nomSerie(e[3], s)})") } }) }.toList()
    private fun nomSerie(ou: String, s: String) = if (" sur " in ou) ou.substringAfterLast(" sur ") else s
    /** 28.9 : les jeux où l'appli sait lire la carte. */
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
    /** La voix en dit quatre au plus ; le reste est sur le téléphone. */
    const val MAX_DITS = 4; const val LIEU_MS = 3 * 3600_000L
    fun plat(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim()
    fun genreDe(nom: String): Char? { val n = plat(nom); return TROPHEES.entries.firstOrNull { it.value.containsMatchIn(n) }?.key }
    /** 28.8 : ce qui se coche tout seul (fonction pure, testée). [gains] : combien de plus Sony compte par genre depuis la dernière lecture ; [ici] : ce qu'il y avait près du dernier lieu lu. Un doute : rien n'est coché. */
    fun cochesSeules(tout: List<AFaire>, ici: List<AFaire>, faits: Set<String>, gains: Map<Char, Int>, ailes: Boolean, complets: Set<Char> = COMPLETS): Set<String> { val r = HashSet<String>(); if (ailes) r.add("G:etincelantes")
        for ((g, n) in gains) { if (n <= 0) continue; val reste = tout.filter { it.genre == g && it.cle !in faits && it.cle !in r && (it.cle != "G:etincelantes" || ailes) }; val pres = reste.filter { a -> ici.any { it.cle == a.cle } }
            if (g in complets && reste.size <= n) r.addAll(reste.map { it.cle }) else if (n <= pres.size && pres.map { it.serie }.distinct().size == 1) r.addAll(pres.take(n).map { it.cle }) }   // 28.9 : dans une série (trésors, abris), le suivant
        return r - faits }
    /** Ce qui manque encore pour les trophées (fonction pure, testée). [faits] : cochés par le joueur ; [acquis] : trophées gagnés, noms anglais. */
    fun reste(l: List<AFaire>, faits: Set<String>, acquis: Collection<String>, carte: CarteJeu = HORIZON): List<AFaire> { val a = acquis.mapNotNull { carte.genreDe(it) }.toSet(); val noms = acquis.map { plat(it) }.toSet(); return l.filter { it.cle !in faits && it.genre !in a && (it.genre != 'T' || it.id.split("/").none { n -> n in noms }) } }
    fun phrase(x: LieuConnu, faits: Set<String>, acquis: Collection<String>, carte: CarteJeu = HORIZON, debut: String? = null, cote: (AFaire) -> String = { "" }): String { val r = reste(x.aFaire, faits, acquis, carte).distinctBy { "${it.genre}:${it.serie}" }; return (debut ?: "Tu es près ${Localiser.de(x.nom)}.") + " " + if (r.isEmpty()) "Ici, je ne vois plus rien à faire pour tes trophées." else "Il te reste " + r.take(MAX_DITS).joinToString(" ; ") { "${it.nom}, ${it.ou}${cote(it)}" } + "." + (if (r.size > MAX_DITS) " Et ${r.size - MAX_DITS} de plus, sur le téléphone." else "") }
    /** Distance au centre de l'image, de 0 à 1 et plus. */
    private fun loin(l: LigneLue, p: Pair<Float, Float>? = null): Float = if (l.largeur <= 0 || l.hauteur <= 0) 1f else kotlin.math.hypot((l.x + l.w / 2f) / l.largeur - (p?.first ?: 0.5f), l.y.toFloat() / l.largeur - (p?.second ?: (l.hauteur / 2f / l.largeur))) * 2f
    fun centre(l: List<LigneLue>): Pair<Float, Float> = 0.5f to (l.firstOrNull { it.largeur > 0 }?.let { it.hauteur / 2f / it.largeur } ?: 0.28f)
    fun lieu(l: List<LigneLue>, connus: List<LieuConnu>, p: Pair<Float, Float>? = null): LieuConnu? = l.sortedBy { loin(it, p) }.firstNotNullOfOrNull { x -> connus.firstOrNull { c -> (listOf(c.nom) + c.autres).any { n -> PhotoJeu.estNom(x.texte, n) } } }
    /** Le nom écrit le plus près du centre : des lettres, quatre mots au plus, une majuscule au début (fonction pure, testée). */
    fun etiquette(l: List<LigneLue>, p: Pair<Float, Float>? = null): String? = l.filter { loin(it, p) < 0.55f }.sortedBy { loin(it, p) }.map { it.texte.trim() }.firstOrNull { t -> t.length in 5..32 && t[0].isUpperCase() && t.split(Regex("\\s+")).size <= 5 && t.count { it.isLetter() || it == ' ' || it == '\'' || it == '-' || it == '’' } == t.length }
    /** Ce que la voix dit (fonction pure, testée). */
    fun reponse(l: List<LigneLue>, connus: List<LieuConnu>, quete: Pair<String, String?>?, faits: Set<String> = emptySet(), acquis: Collection<String> = emptyList(), carte: CarteJeu = HORIZON, p: Pair<Float, Float>? = null): String { val x = lieu(l, connus, p)
        if (x != null) { val q = p ?: centre(l); val v = Localiser.vus(l, connus, q); val a = v.firstOrNull { it.lieu === x } ?: return phrase(x, faits, acquis, carte); return phrase(x, faits, acquis, carte, Localiser.debut(listOf(a) + v.filter { it !== a }, q)) { Localiser.bonCote(it, a, q) } }   // 29.0
        if (quete != null) return "Je vois la quête ${quete.first}." + (quete.second?.takeIf { it.isNotEmpty() }?.let { " $it" } ?: "")
        return etiquette(l, p)?.let { "Près de toi, je lis $it. Je ne connais pas encore cet endroit : dis-le-moi dans Jouer." } ?: "J'ai reçu ta capture, mais je n'y lis aucun lieu. Ouvre la carte, puis recommence." } }
private fun MainActivity.ojP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireOuJeSuis() { OuJeSuis.actif = ojP().getBoolean(OuJeSuis.CLE, false); if (OuJeSuis.actif) { main.removeCallbacks(ticOuJeSuis); main.postDelayed(ticOuJeSuis, 20_000L) } }
/** Toutes les 45 s, manette connectée : les captures arrivent plus vite que toutes les 2 minutes. */
internal fun MainActivity.unTicOuJeSuis() { if (scuf.ready && jetonsGardes() != null && !ScanPsn.enCours && System.currentTimeMillis() - ScanPsn.vuA > 30_000L) scannerCaptures(false) }
private fun MainActivity.choisirOuJeSuis(on: Boolean) { val x = OuJeSuis; x.actif = on; ojP().edit().putBoolean(x.CLE, on).apply(); main.removeCallbacks(ticOuJeSuis); if (on) main.postDelayed(ticOuJeSuis, 3000L); noterJournal("Réglage", "où je suis", if (on) "allumé" else "éteint", false); toast(if (on) "📍 Fais une capture de la carte, je te réponds" else "📍 Éteint"); rebuildKeepScroll() }
private val fichesLieux = HashMap<String, Pair<List<LieuConnu>, CarteJeu>>()
private fun MainActivity.ficheLieux(jeu: String): Pair<List<LieuConnu>, CarteJeu> = synchronized(fichesLieux) { fichesLieux.getOrPut(jeu) { try { val t = assets.open("lieux/$jeu.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }; OuJeSuis.lieux(t) to OuJeSuis.carte(t) } catch (_: Throwable) { emptyList<LieuConnu>() to OuJeSuis.HORIZON } } }
private fun MainActivity.lieuxDe(jeu: String): List<LieuConnu> = ficheLieux(jeu).first
private fun MainActivity.lieuxFaits(jeu: String): Set<String> = ojP().getStringSet("lieuxFaits_$jeu", null).orEmpty().toSet()
private fun MainActivity.acquisDe(jeu: String) = lus(jeu).orEmpty().filter { it.acquis }.flatMap { listOf(it.nomEn, it.nom) }
/** Un guide à la voix fini : sa ruine est cochée toute seule. */
internal fun MainActivity.guideDeLieuFini(jeu: String, cles: List<String>) { if (cles.isNotEmpty()) ojP().edit().putStringSet("lieuxFaits_$jeu", lieuxFaits(jeu) + cles).apply() }
internal fun MainActivity.lieuxCoches(jeu: String): Set<String> { val a = lieuxDe(jeu).flatMap { it.aFaire }; val r = OuJeSuis.reste(a, lieuxFaits(jeu), acquisDe(jeu), ficheLieux(jeu).second).map { it.cle }.toSet(); return a.map { it.cle }.filter { it !in r }.toSet() }
/** 28.8 : après chaque lecture des trophées, toutes les deux minutes en jeu : un compteur qui monte coche ce qui était près du dernier lieu lu. */
internal fun MainActivity.cocherLieuxSeuls(jeu: String, avant: List<Trophee>, apres: List<Trophee>) { val x = OuJeSuis; val (l, carte) = ficheLieux(jeu); if (l.isEmpty()) return; val tout = l.flatMap { it.aFaire }.distinctBy { it.cle }; val vieux = avant.associateBy { it.id }
    val gains = HashMap<Char, Int>(); for (t in apres) { val g = carte.genreDe(t.nomEn) ?: carte.genreDe(t.nom) ?: continue; val v = vieux[t.id] ?: continue; if (t.fait > v.fait) gains[g] = t.fait - v.fait }
    if (jeu == "horizon") for (t in apres) if (t.acquis && vieux[t.id]?.acquis == false) { val n = x.plat(t.nomEn + " " + t.nom); val g = if ("first tallneck" in n || "premier grand cou" in n) 'G' else if ("first core" in n || "premier noyau" in n) 'C' else if ("first rebel camp" in n || "premier camp de rebelles" in n) 'K' else null; if (g != null && g !in gains) gains[g] = 1 }
    val p = ojP(); val ici = if (System.currentTimeMillis() - p.getLong("dernierLieuA_$jeu", 0L) < x.LIEU_MS) l.firstOrNull { it.nom == p.getString("dernierLieu_$jeu", null) }?.aFaire.orEmpty() else emptyList()
    val ailes = apres.any { it.acquis && "wings of the ten" in x.plat(it.nomEn) }; val n = x.cochesSeules(tout, ici, lieuxFaits(jeu), gains, ailes, carte.complets)
    if (gains.isNotEmpty()) noterJournal("Où je suis", "compteurs", gains.entries.joinToString { "${carte.noms[it.key]} +${it.value}" } + if (n.isEmpty()) " : rien coché, je ne sais pas lequel" else "", false)
    if (n.isEmpty()) return; p.edit().putStringSet("lieuxFaits_$jeu", lieuxFaits(jeu) + n).apply(); noterJournal("Où je suis", "coché tout seul", n.joinToString(), false); if (auPremierPlan) rebuildKeepScroll() }
/** 28.7 : ce qui reste, à cocher. */
internal fun MainActivity.ligneCeQuiReste(jeu: String): View? { val x = OuJeSuis; val carte = ficheLieux(jeu).second; val tout = lieuxDe(jeu).flatMap { it.aFaire }.distinctBy { it.cle }.sortedBy { carte.noms.keys.indexOf(it.genre) }; if (tout.isEmpty()) return null; val a = acquisDe(jeu); val r = x.reste(tout, lieuxFaits(jeu), a, carte); val t = lus(jeu)
    fun compte(g: Char, nom: String): String? = if (g == 'T') null else if (x.reste(tout.filter { it.genre == g }, emptySet(), a, carte).isEmpty()) "$nom ✅" else t?.firstOrNull { (carte.genreDe(it.nomEn) ?: carte.genreDe(it.nom)) == g }?.takeIf { it.but > 1 }?.let { "$nom ${it.fait} sur ${it.but}" }
    return ligne("🏆", "Ce qui me reste ici : ${r.size}", carte.noms.entries.mapNotNull { compte(it.key, it.value) }.joinToString(" · ").ifEmpty { "Coche ce que tu as déjà fait : la voix n'en parlera plus" }) { val v = x.reste(tout, emptySet(), a, carte); if (v.isEmpty()) { toast("Tu as tous ces trophées"); return@ligne }
        val f = lieuxFaits(jeu).toMutableSet(); dialogue().setTitle("🏆 Coche ce que tu as fait").setMultiChoiceItems(v.map { it.nom.replaceFirstChar { c -> c.uppercase() } + it.rang }.toTypedArray(), BooleanArray(v.size) { v[it].cle in f }) { _, i, oui -> if (oui) f.add(v[i].cle) else f.remove(v[i].cle) }.setPositiveButton("OK") { _, _ -> ojP().edit().putStringSet("lieuxFaits_$jeu", f.toSet()).apply(); rebuildKeepScroll() }.setNegativeButton("Annuler", null).show() } }
/** Après un scan : la capture la plus récente du passage, si elle est fraîche. */
internal fun MainActivity.repondreOuJeSuis(l: List<Triple<CapturePsn, List<LigneLue>, LecturePhoto>>) { val x = OuJeSuis; if (!x.actif) return; val t = System.currentTimeMillis()
    val (c, lignes, lu) = l.filter { !it.first.video && t - it.first.date in -300_000L..x.FRAICHE_MS && it.first.date > x.repondu }.maxByOrNull { it.first.date } ?: return; x.repondu = c.date
    if (c.jeu == CarteIcones.JEU && Sos.quelle(lu) == null) { repondreCarte(c, lignes, t); return }   // 29.3
    val connus = avecNomsAppris(c.jeu, lieuxDe(c.jeu)); val p = Localiser.positions.remove(c.id); val quete = Sos.quelle(lu)?.let { it.first to it.third?.note }; if (quete == null) garderInconnus(c.jeu, lignes, connus, p ?: x.centre(lignes))
    val r = x.reponse(lignes, connus, quete, lieuxFaits(c.jeu), acquisDe(c.jeu), ficheLieux(c.jeu).second, p); x.derniere = r; x.derniereA = t
    x.lieu(lignes, connus, p)?.let { ojP().edit().putString("dernierLieu_${c.jeu}", it.nom).putLong("dernierLieuA_${c.jeu}", t).apply() }   // 28.8
    noterJournal("Où je suis", c.jeu, "répondu ${(t - c.date) / 1000} s après l'envoi par la PS5, ${if (p != null) "icône trouvée" else "au centre"} : ${r.take(90)}", false); 
    val q = p ?: x.centre(lignes); val ici = Localiser.vus(lignes, connus, q).firstOrNull()?.let { v -> x.reste(v.lieu.aFaire, lieuxFaits(c.jeu), acquisDe(c.jeu), ficheLieux(c.jeu).second).map { it to Localiser.bonCote(it, v, q) } }.orEmpty()
    if (!proposerGuide(c.jeu, r, ici)) { if (casquePret()) parlerAuCasque(r) else if (auPremierPlan) toast(r) }; if (auPremierPlan) rebuildKeepScroll() }
/** 29.3 : la réponse d'après les icônes : où je suis, ce qu'il y a autour, ce qui est vert coché, et le guide le plus proche. */
private fun MainActivity.repondreCarte(c: CapturePsn, lignes: List<LigneLue>, t: Long) { val x = OuJeSuis; val k = CarteIcones; val l = k.lectures.remove(c.id)
    if (l == null) { val carte = lignes.any { "centrer sur" in x.plat(it.texte) }; noterJournal("Où je suis", c.jeu, if (carte) "carte, mais flèche pas trouvée" else "pas la carte", false); if (carte && casquePret()) parlerAuCasque("Je ne trouve pas ta flèche sur la carte. Appuie sur triangle et refais la capture."); return }
    val neufs = l.finis - lieuxFaits(c.jeu); if (neufs.isNotEmpty()) { ojP().edit().putStringSet("lieuxFaits_${c.jeu}", lieuxFaits(c.jeu) + neufs).apply(); noterJournal("Où je suis", "vert sur la carte, coché", neufs.joinToString(), false) }
    val faits = lieuxFaits(c.jeu); val reste = x.reste(lieuxDe(c.jeu).flatMap { it.aFaire }.distinctBy { it.cle }, faits, acquisDe(c.jeu), ficheLieux(c.jeu).second).associateBy { it.cle }; val r = k.phrase(l, faits, reste.keys); x.derniere = k.phrase(l, faits, reste.keys, 30); x.derniereA = t
    l.village?.takeIf { l.sure }?.let { v -> lieuxDe(c.jeu).firstOrNull { y -> (listOf(y.nom) + y.autres).any { v.repere.nom.endsWith(it) } } }?.let { ojP().edit().putString("dernierLieu_${c.jeu}", it.nom).putLong("dernierLieuA_${c.jeu}", t).apply() }
    noterJournal("Où je suis", c.jeu, "répondu ${(t - c.date) / 1000} s après l'envoi par la PS5, ${l.calage?.let { "${it.accords} icônes reconnues, zoom ${"%.2f".format(it.echelle)}" } ?: "endroit pas reconnu"} : ${r.take(160)}", false)
    val ici = if (l.sure) l.autour.filter { it.distance < 150f && !it.vert }.mapNotNull { a -> reste[a.repere.cle]?.let { it to "" } } else emptyList()
    if (!proposerGuide(c.jeu, r, ici)) { if (casquePret()) parlerAuCasque(r) else if (auPremierPlan) toast(r) }; if (auPremierPlan) rebuildKeepScroll() }
/** 29.2 : « je te donne ma localisation ». Le joueur touche son lieu : pas de capture, pas de compte PlayStation. */
internal fun MainActivity.ligneJeSuisIci(jeu: String): View? { val l = lieuxDe(jeu); if (l.isEmpty()) return null; val d = ojP().getString("dernierLieu_$jeu", null)
    return ligne("📌", "Je suis ici", if (d != null) "Dernier lieu : $d" else "Touche ta région : ce qui reste, et le guide") { dialogue().setTitle("📌 Où es-tu ?").setItems(l.map { it.nom }.toTypedArray()) { _, i -> arriver(jeu, l[i]) }.setNegativeButton("Fermer", null).show() } }
private fun MainActivity.arriver(jeu: String, v: LieuConnu) { val x = OuJeSuis; val t = System.currentTimeMillis(); val carte = ficheLieux(jeu).second; val r = x.phrase(v, lieuxFaits(jeu), acquisDe(jeu), carte); val reste = x.reste(v.aFaire, lieuxFaits(jeu), acquisDe(jeu), carte).distinctBy { "${it.genre}:${it.serie}" }
    x.derniere = r; x.derniereA = t; ojP().edit().putString("dernierLieu_$jeu", v.nom).putLong("dernierLieuA_$jeu", t).apply(); noterJournal("Où je suis", jeu, "choisi à la main : ${v.nom}", false); if (casquePret()) parlerAuCasque(r)
    val g = guidesIci(jeu, reste.map { it.cle }); val m = if (reste.isEmpty()) "Ici, je ne vois plus rien à faire pour tes trophées." else reste.joinToString("\n\n") { "• ${it.nom.replaceFirstChar { c -> c.uppercase() }} : ${it.ou}" }
    val d = dialogue().setTitle("📍 ${v.nom}").setMessage(m).setNegativeButton("Fermer", null)
    if (g.size == 1) d.setPositiveButton("🧭 Lancer le guide") { _, _ -> lancerGuide(jeu, g[0]) } else if (g.size > 1) d.setPositiveButton("🧭 Choisir un guide") { _, _ -> dialogue().setTitle("🧭 Quel guide ?").setItems(g.map { it.nom }.toTypedArray()) { _, i -> lancerGuide(jeu, g[i]) }.setNegativeButton("Fermer", null).show() }
    d.show(); rebuildKeepScroll() }
internal fun MainActivity.lignesApprendre(jeu: String): List<View> = lignesLocaliser(jeu, lieuxDe(jeu))
/** Dans Jouer, pour les jeux dont les captures sont lues. */
internal fun MainActivity.ligneOuJeSuis(): View { val x = OuJeSuis; val lie = jetonsGardes() != null; val d = x.derniere?.takeIf { System.currentTimeMillis() - x.derniereA < 6 * 3600_000L }
    return ligne("📍", "Où je suis : ${if (x.actif) "allumé" else "éteint"}", if (!lie) "Relie d'abord ton compte PlayStation" else if (x.actif && d != null) d else "Une capture de la carte, et la voix te répond") {
        dialogue().setTitle("📍 Où je suis").setMessage("En jeu : ouvre la carte et fais une capture. La voix dit où tu es, dans ton casque.\n\nUne seule fois, sur la PS5, dans Paramètres, Captures et diffusions :\n1. Captures : allume « Téléchargement en amont automatique ».\n2. Raccourcis pour la touche de création : choisis « Captures d'écran faciles ».\n\nEt ici, dans les touches de la manette : donne « Create » à une palette.").setPositiveButton(if (x.actif) "Éteindre" else "Allumer") { _, _ -> if (!lie) toast("Relie d'abord ton compte PlayStation") else choisirOuJeSuis(!x.actif) }.setNeutralButton("Regarder maintenant") { _, _ -> scannerCaptures(true) }.setNegativeButton("Fermer", null).show() } }
