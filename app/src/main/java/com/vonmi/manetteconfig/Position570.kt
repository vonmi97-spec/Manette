package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.7 : où j'en suis. Les trophées d'histoire tombent toujours dans le même ordre : le dernier gagné dit à peu près où en est la partie (ordre relevé le 23/12/2026 sur les guides PowerPyx).
 * L'appli en déduit les ratables à finir avant la suite et la prochaine étape. Le joueur peut corriger, car entre deux trophées elle ne voit rien, et une nouvelle partie n'enlève pas les trophées.
 */
/** [alerte] : à savoir quand ce jalon est le prochain (5.10). */
internal class Jalon(val trophee: String, val nom: String, val avant: List<String> = emptyList(), val alerte: String? = null)
private fun j(t: String, n: String, vararg avant: String) = Jalon(t, n, avant.toList())

internal val JALONS: Map<String, List<Jalon>> = mapOf(
    "w3" to listOf(j("Lilac and Gooseberries", "Prologue fini, à Blanchefleur"), j("Family Counselor", "Velen : l'histoire du Baron est finie"), j("A Friend in Need", "Novigrad : l'enquête est bien avancée"), j("Necromancer", "Skellige : bien avancé"),
        j("Something More", "Île des brumes passée", "Friends With Benefits", "Kingmaker", "Full Crew", "Assassin of Kings", "Fast and Furious", "Card Collector"), j("Xenonaut", "Dernière partie de l'histoire"), j("The King is Dead", "Histoire finie", "Walked the Path")),
    "cp2077" to listOf(j("The Fool", "Prologue fini"), j("The Lovers", "« The Heist » finie"), j("The Hermit", "« Transmission » finie"), j("The Wheel of Fortune", "« Life During Wartime » finie"), j("The High Priestess", "« Search and Destroy » finie", "The Devil"),
        j("The World", "Histoire finie", "The Sun", "The Star", "Temperance", "Bushido and Chill", "Life of the Road", "Judy vs Night City", "To Protect and Serve", "To Bad Decisions!", "Breathtaking")),
    "kcd2" to listOf(j("This Won't End Well", "Quête principale 4 finie", "Déjà Vu"), j("A Bird in the Hand", "Quête principale 6 finie"), j("Vengeance", "Quête principale 12 finie, première région fermée", "Silence is Golden", "A Knight's Word", "Rock and Stone!"), j("The Dirty Seven", "Quête principale 15 finie"),
        j("Martyr", "Quête principale 24 finie, deuxième région fermée", "Tales of Kuttenberg", "Die Another Day", "The Hydra's Heads", "No Good Deed", "Been There, Done That"), j("The End", "Histoire finie", "True Cardinal", "Face to Face", "Lent")),
    "dav" to listOf("Part 1: The Minrathous Job", "Part 2: Ruin's Reach", "Part 3: Awakening", "Part 4: Tevinter Nights", "Part 5: Anvallenim", "Part 6: Old Blood, Older Oaths", "Part 7: Fire, Feather, and Fade", "Part 8: No Sacrifice Greater", "Part 9: Bonds and Blackened Wings", "Part 10: The Blood of Arlathan", "Part 11: As Shadows Fall", "Part 12: The Best Tales", "Part 13: The Last Gambit", "Part 14: The Dread Wolf Rises")
        .mapIndexed { i, t -> Jalon(t, if (i == 13) "Histoire finie" else "Chapitre ${i + 1} fini", when (i) { 5 -> listOf("The Soul of a City"); 10 -> listOf("Enhancements!", "Clear Minds and Open Hearts"); 13 -> listOf("The Ones That Last"); else -> emptyList() }, if (i == 10) "« L'éclipse » (« When Plans Align ») est le point de non-retour. Avant de la lancer : finis « Les regrets du loup implacable », les quêtes de tous tes compagnons et les factions, et garde une sauvegarde à la main." else null) },
    "swo" to listOf(j("Made it somehow", "« Crashed » finie"), j("Tip the scales", "Toshara finie"), j("One job at a time", "Kijimi finie"), j("Making friends", "« Partners » finie"), j("Rare friends", "« Jabba's Favour » finie, sur Tatooine"), j("Spiked", "« Viper » finie"), j("Best of the best", "« Legacy » finie, sur Akiva"), j("The Director", "« The Truth » finie"), j("Eye on the score", "« The Heist » finie"), j("Calling in some favors", "Histoire finie")),
    "horizon" to listOf(j("Reached the Daunt", "Quête principale 2 finie"), j("Secured Passage to the Embassy", "Quête principale 3 finie"), j("Attended the Embassy", "Quête principale 4 finie"), j("Established the Base", "Quête principale 7 finie"), j("Recovered AETHER", "Quête principale 9 finie"), j("Recovered Beta", "Quête principale 10 finie"), j("Recovered POSEIDON", "Quête principale 11 finie"), j("Recovered DEMETER", "Quête principale 12 finie"), j("Discovered Faro's Fate", "Quête principale 13 finie"), j("Flew on the Wings of the Ten", "Quête principale 16 finie"), j("Discovered Nemesis", "Histoire finie", "All Machine Types Scanned")),
    "got" to listOf(j("Gathering Storm", "Prologue fini"), j("Point of No Return", "Acte 1 : bien commencé"), j("Company of Wolves", "Acte 1 : « The Tale of Ryuzo » finie"), j("Stoking the Flame", "Acte 1 : « The Broken Blacksmith » finie"), j("Family Reunion", "Acte 1 fini"), j("Leader of the People", "Acte 2 : « The Ghost of Yarikawa » finie"), j("Birthright", "Acte 2 : « Ghosts from the Past » finie"), j("Dying Embers", "Acte 2 : « A Reckoning in Blood » finie"), j("The Ghost", "Acte 2 : « From the Darkness » finie"), j("The Exiled Alliance", "Acte 3 : « Wolves at the Gates » finie"), j("Sovereign End", "Acte 3 : « Eternal Blue Sky » finie"), j("Mono No Aware", "Histoire finie"))
)

/** Ce que l'appli conseille : [pos] rang du dernier jalon passé (−1 : début), [avant] ratables à finir et avant quel jalon, [tard] ceux dont le moment est peut-être passé. */
internal class Position(val pos: Int, val avant: List<Pair<Trophee, Jalon>>, val tard: List<Trophee>)
private fun cleNom(s: String) = CorrespondanceJeu.normaliser(s)
/** [main] : rang donné par le joueur, −1 sinon (fonction pure, testée). */
internal fun Trophees.position(jeu: String, l: List<Trophee>, main: Int): Position? {
    val js = JALONS[jeu] ?: return null; val par = l.associateBy { cleNom(it.nomEn.ifEmpty { it.nom }) }; val gagne = js.indices.filter { par[cleNom(js[it].trophee)]?.acquis == true }.maxOrNull() ?: -1
    val pos = if (main >= 0) main - 1 else gagne; val reste = js.withIndex().flatMap { (i, x) -> x.avant.mapNotNull { n -> par[cleNom(n)]?.takeIf { !it.acquis }?.let { Triple(it, x, i) } } }
    return Position(pos, reste.filter { it.third > pos }.map { it.first to it.second }, reste.filter { it.third <= pos && Rattraper.pour(jeu, it.first)?.type != 'A' }.map { it.first })   // 5.14 : ce qui se fait encore après la fin n'est pas trop tard
}
/** Le trophée à viser maintenant : un ratable dont l'échéance arrive, sinon le plus facile qui a des étapes, sinon le plus facile (fonction pure, testée). */
internal fun Trophees.aViser(jeu: String, l: List<Trophee>, p: Position?): Trophee? { val js = JALONS[jeu].orEmpty(); val suivant = p?.let { js.getOrNull(it.pos + 1) }
    p?.avant?.firstOrNull { it.second === suivant }?.let { return it.first }
    val r = plan(jeu, l, false).filter { t -> raison(jeu, t) !in "PLH" && p?.tard.orEmpty().none { it.id == t.id } }; return r.firstOrNull { chemin(jeu, it) != null && raison(jeu, it) != 'R' } ?: r.firstOrNull { raison(jeu, it) != 'R' } ?: r.firstOrNull() }

private fun MainActivity.poP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
/** 5.10 : position donnée par le joueur ([main], jalons passés), oubliée dès qu'un trophée d'histoire gagné depuis ([avant] → [gagne]) va plus loin (fonction pure, testée). */
internal fun positionTenue(main: Int, avant: Int, gagne: Int): Int = if (main >= 0 && gagne > avant && gagne + 1 > main) -1 else main
private fun MainActivity.posMain(jeu: String, l: List<Trophee>): Int { val m = poP().getInt("p_$jeu", -1); return if (m < 0) m else positionTenue(m, poP().getInt("pb_$jeu", 99), Trophees.position(jeu, l, -1)?.pos ?: -1) }
internal fun MainActivity.garderPosition(jeu: String, l: List<Trophee>, main: Int) { poP().edit().putInt("p_$jeu", main).putInt("pb_$jeu", Trophees.position(jeu, l, -1)?.pos ?: -1).apply() }
internal fun MainActivity.choisirPosition(g: JeuReglage) { val js = JALONS[g.id] ?: return; dialogue().setTitle("Tu as déjà passé…").setItems((listOf("Laisse l'appli deviner", "Rien : je commence") + js.map { it.nom }).toTypedArray()) { _, i -> garderPosition(g.id, tropheesDe(g.id), i - 1); rebuildKeepScroll() }.show() }
internal fun MainActivity.positionDe(jeu: String, l: List<Trophee>) = Trophees.position(jeu, l, posMain(jeu, l))
internal fun MainActivity.prochaineEtape(jeu: String, t: Trophee): String? { val e = Trophees.etapesPour(jeu, t).first; val f = etapesFaites(jeu, t); val i = e.indices.firstOrNull { it !in f } ?: return "Toutes les étapes sont cochées."; return if (e[i].startsWith("§")) "Étape ${i + 1} : elle raconte l'histoire, ouvre le trophée pour la lire." else "Étape ${i + 1} : ${texteEtape(e[i])}" }

/** 📍 Où j'en suis, et quoi faire. [court] : version de l'écran Jouer. */
internal fun MainActivity.cartePosition(g: JeuReglage, l: List<Trophee>, court: Boolean): View? {
    val js = JALONS[g.id]; val p = positionDe(g.id, l); val v = ArrayList<View>(); val main = posMain(g.id, l); val vise = Trophees.aViser(g.id, l, p)
    if (js == null && vise == null) return null
    v.add(title(if (court) "🏆 Que faire maintenant" else "📍 Où j'en suis").apply { tag = "fixe" })
    if (js != null && p != null) { v.add(texte("Environ : ${js.getOrNull(p.pos)?.nom ?: "le début du jeu"}", 16f, ACCENT, true)); if (!court) v.add(body((if (main >= 0) "C'est toi qui me l'as dit." else "D'après ton dernier trophée d'histoire.") + " Entre deux trophées, je ne vois pas où tu en es : corrige-moi si besoin.")) }
    if (vise != null) { v.add(label("À viser maintenant")); v.add(texte(if (vise.cache) "Trophée caché" else vise.nom, 17f, TEXT, true)); prochaineEtape(g.id, vise)?.let { v.add(texte(it, 15f, TEXT)) }; v.add(button("Voir les étapes") { Trophees.jeu = g.id; ouvrirTrophee(vise) }) }
    if (p != null) js?.getOrNull(p.pos + 1)?.alerte?.let { v.add(texte("🚧 $it", 15f, ACCENT, true)) }
    if (p != null && p.avant.isNotEmpty()) { val prochain = p.avant.first().second; val m = p.avant.filter { it.second === prochain }
        v.add(label("⚠️ À finir avant : ${prochain.nom.lowercase().replaceFirstChar { it.uppercase() }}")); for ((t, _) in if (court) m.take(3) else m) v.add(texte("▫️ ${t.nom}", 15f, TEXT).apply { setPadding(0, dp(7), 0, dp(7)); setOnClickListener { Trophees.jeu = g.id; ouvrirTrophee(t) } }); if (court && m.size > 3) v.add(body("Et ${m.size - 3} de plus.")) }
    if (!court && p != null && p.tard.isNotEmpty()) v.add(body("Peut-être trop tard dans cette partie : ${p.tard.joinToString(", ") { it.nom }}. Regarde « À rattraper », juste en dessous."))
    if (js != null) { if (!court) v.add(button("Je suis ailleurs dans l'histoire") { choisirPosition(g) }) }
    if (g.id in PhotoJeu.GUIDES) v.add(button("📷 Lire une photo du jeu") { choisirPhotoJeu() })   // 5.10
    if (court) v.add(button("Tous mes trophées") { Trophees.jeu = null; Trophees.ouvert = null; showTab(ONGLET_TROPHEES) })
    return card(*v.toTypedArray())
}
/** Liste lue sur le compte, ou celle des guides à cocher. */
internal fun MainActivity.tropheesDe(jeu: String): List<Trophee> = lus(jeu) ?: Trophees.depuisGuide(jeu, faitsMain(jeu))
