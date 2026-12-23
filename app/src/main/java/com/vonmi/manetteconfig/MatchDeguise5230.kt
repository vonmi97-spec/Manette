package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.23 : le match déguisé. Quand une partie commence, une seule consigne, prise dans les trophées qui manquent : quel mode lancer ou quoi tenter pendant ce match. Elle reste la même jusqu'à ce que le trophée tombe.
 * Conditions des trophées relevées le 23/12/2026 : hoopsgamers.com (NBA 2K26), sirusgaming.com (FC 24), racinggames.gg et la boutique Epic (F1 25) ; les autres consignes reprennent le texte de Sony. Jamais de trophée en ligne.
 * Coffres de Dragon Age (assets/coffres/dav.txt : lieu|besoin|comment|numéro sur la page de cartes) : résumés d'après gamerguides.com (Docks, Trévise, Arlathann) et deltiasgaming.com (les autres régions). Les noms de lieux restent en anglais quand le nom français n'est pas connu.
 */
internal class Coffre(val region: String, val lieu: String, val besoin: String, val comment: String, val numero: String = "") { val cle: String get() = CorrespondanceJeu.normaliser("$region $lieu") }
internal class Consigne(val trophee: Trophee, val texte: String)

internal object MatchDeguise {
    private val PRETES: Map<String, List<Pair<String, String>>> = mapOf(
        "nba2k26" to listOf("Winning" to "Gagne ce match, dans n'importe quel mode.", "Keep Your Distance" to "Prends une équipe de tireurs et rentre 10 paniers à trois points dans ce match.",
            "Spreading The Love" to "Tes 5 titulaires doivent finir à 10 points ou plus. Fais tourner le ballon, laisse-les sur le terrain et choisis des quart-temps longs.", "It's All About the W" to "Ce soir, lance un match WNBA dans le mode The W, et gagne-le.",
            "Combine Ready" to "Avant ton match, fais le tutoriel débutant dans Learn 2K.", "League Certified" to "Avant ton match, fais le tutoriel intermédiaire dans Learn 2K.", "All-Star Potential" to "Avant ton match, fais le tutoriel avancé dans Learn 2K.", "Arcade Master" to "Avant ton match, finis un mini-jeu de Learn 2K. Il les faut tous.",
            "A Successful Beginning" to "Joue un match de l'histoire « Out of Bounds » de MyCAREER et décroche 3 étoiles.", "Young and Hungry" to "Dans « Out of Bounds », sois l'homme du match au championnat des clubs.", "Championship Material" to "Dans « Out of Bounds », gagne le championnat EBA.", "Proving Myself" to "Dans MyCAREER, réussis les essais et fais-toi drafter.", "Prelude Perfection" to "Rejoue un match de « Out of Bounds » où il te manque des étoiles : il en faut 27."),
        "fc24" to listOf("Bullseye" to "Marque un but avec le tir de précision.", "Power Shot" to "Marque un but avec le tir puissant : L1 + R1 + Rond.", "Dead-ball Specialist" to "Marque sur coup franc : va chercher les fautes à l'entrée de la surface.", "Surgical Aim" to "Fais un maximum de passes de précision : il en faut 25.", "PlayStyle+" to "Marque avec le style de jeu + d'un joueur. Prends une équipe de stars.", "PlayStyles+" to "Marque avec le style de jeu + d'un joueur. Prends une équipe de stars.",
            "Bring It On" to "Joue ce match hors ligne avec les réglages compétitifs, et gagne-le.", "Football is Everything" to "Joue ce match avec deux sélections féminines.", "Intuition and Execution" to "Va aux tirs au but et gagne sans en rater un.", "An Ace Up Your Sleeve" to "En carrière manager, regarde le match en vue tactique, reprends la main et marque.",
            "Do Your Homework" to "En carrière manager, avant le match : lis le rapport, fais un entraînement et va en conférence de presse.", "Precious Advice" to "En carrière joueur, suis le conseil de ton agent sur l'équipe à choisir. Deux fois dans la même carrière.", "Fashion Icon" to "En carrière joueur, mets un masque et un tatouage à ton joueur avant le match.",
            "Winning in Style" to "Avance vers la finale de la Ligue des champions féminine.", "European Legend" to "Avance vers la finale de la Ligue des champions."),
        "f1" to listOf("First of Many" to "En carrière pilote, cherche ta première distinction pendant cette course.", "Following Orders" to "En carrière pilote, réussis les objectifs qui s'affichent pendant la course. Il en faut 25.", "First Steps" to "En mode My Team, cherche ta première distinction.", "Friends for Life" to "En carrière pilote, avant la course, soigne ta relation avec un spécialiste : il faut le niveau 3.", "Circuit King" to "Cours la prochaine manche de ta carrière pilote : il faut finir une saison entière.", "Frequent Flyer" to "Finis simplement cette course : il en faut 50."))
    private val AILLEURS = Regex("street kings|co-?op\\b", RegexOption.IGNORE_CASE)
    private fun k(s: String) = CorrespondanceJeu.normaliser(s)
    fun sport(jeu: String) = jeu in PRETES
    /** Les consignes possibles, la première est la bonne ; [passes] : trophées mis de côté (fonction pure, testée). */
    fun toutes(jeu: String, l: List<Trophee>, p: Position?, passes: Set<Int>): List<Consigne> {
        val r = ArrayList<Consigne>()
        if (sport(jeu)) { val par = l.filter { !it.acquis }.associateBy { k(it.nomEn.ifEmpty { it.nom }) }; for ((n, t) in PRETES.getValue(jeu)) par[k(n)]?.let { r.add(Consigne(it, t)) }
            val deja = r.map { it.trophee.id }.toSet(); for (t in Trophees.plan(jeu, l, false)) if (t.id !in deja && !t.cache && t.detail.isNotEmpty() && Trophees.raison(jeu, t) in "STD" && !AILLEURS.containsMatchIn(t.detailEn)) r.add(Consigne(t, t.detail)) }
        else for (t in Soiree.proches(jeu, l, p)) r.add(Consigne(t, ""))
        return r.filter { it.trophee.id !in passes }.ifEmpty { r }.distinctBy { it.trophee.id } }
}

internal object Coffres {
    /** Lit une liste (fonction pure, testée). */
    fun lire(texte: String): List<Coffre> { var r = ""; return texte.lineSequence().mapNotNull { l -> if (l.startsWith("# ")) { r = l.substring(2).trim(); null } else { val p = l.split("|"); if (p.size !in 3..4) null else Coffre(r, p[0].trim(), p[1].trim(), p[2].trim(), p.getOrElse(3) { "" }.trim()) } }.toList() }
    private var liste: List<Coffre>? = null
    fun de(c: Context, jeu: String): List<Coffre> = if (jeu != "dav") emptyList() else liste ?: (try { lire(c.assets.open("coffres/dav.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }) } catch (_: Throwable) { emptyList() }).also { liste = it }
    /** Où mène ce trophée : autant prendre les coffres du même coin. */
    val REGIONS = mapOf("Clear Minds and Open Hearts" to "Croisée des chemins", "The Storm Quelled" to "Croisée des chemins", "The Soul of a City" to "Les Docks", "The Talons of Vengeance" to "Trévise", "The Light in the Dark" to "Terres marécageuses d'Hossberg", "The Supernatural and the Strange" to "Chambres de la Nécropole", "The Unbound" to "Chambres de la Nécropole", "Bringing Down the Sky" to "Côte du Riveïn")
    /** Trois coffres d'une même région, différents à chaque partie ([tour]) (fonction pure, testée). */
    fun duSoir(l: List<Coffre>, pris: Set<String>, region: String?, tour: Int): List<Coffre> { val reste = l.filter { it.cle !in pris }; if (reste.isEmpty()) return emptyList(); val r = reste.filter { it.region == region }.ifEmpty { val x = reste.map { it.region }.distinct(); reste.filter { it.region == x[Math.floorMod(tour, x.size)] } }
        val d = Math.floorMod(tour * 3, r.size); return (0 until minOf(3, r.size)).map { r[(d + it) % r.size] } }
    /** 5.24 : cartes et photos de chaque coffre, sur des sites de guides. L'appli ne les lit pas et ne les copie pas : elle ouvre la page dans le navigateur, quand le joueur touche le bouton. */
    val CARTES = mapOf("Croisée des chemins" to "https://gamesolce.fr/tous-les-coffres-et-autels-croisee-des-chemins-dragon-age-the-veilguard/", "Côte du Riveïn" to "https://gamesolce.fr/tous-les-coffres-et-autels-cote-du-rivein-dragon-age-the-veilguard/",
        "Terres marécageuses d'Hossberg" to "https://gamesolce.fr/tous-les-coffres-et-autels-terres-marecageuses-dhossberg-dragon-age-the-veilguard/", "Chambres de la Nécropole" to "https://gamesolce.fr/tous-les-coffres-et-autels-chambres-de-la-necropole-dragon-age-the-veilguard/",
        "Les Docks" to "https://www.gamerguides.com/dragon-age-the-veilguard/guide/dock-town/exploration/all-chests-and-puzzles-in-dock-town", "Trévise" to "https://www.gamerguides.com/dragon-age-the-veilguard/guide/treviso/exploration/all-chests-and-statues-in-treviso", "Forêt d'Arlathann" to "https://www.gamerguides.com/dragon-age-the-veilguard/guide/arlathan-forest/exploration/all-chests-and-puzzles-in-arlathan-forest")
    fun ligne(c: Coffre) = "🧰 ${c.lieu}" + (if (c.besoin.isEmpty()) "" else " (${c.besoin})") + " : ${c.comment}" + (if (c.numero.isEmpty()) "" else " 🗺️ Coffre ${c.numero} sur la carte.")
}

internal fun lienCarte(u: String): android.content.Intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u))
internal fun MainActivity.ouvrirCarte(region: String) { val u = Coffres.CARTES[region] ?: return; try { startActivity(lienCarte(u)) } catch (_: Throwable) { toast("Aucun navigateur ne s'ouvre") } }
private fun MainActivity.mdP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
internal fun MainActivity.matchActif() = mdP().getBoolean("mdActif", true)
private fun MainActivity.passes(jeu: String): Set<Int> = mdP().getStringSet("mdPasse_$jeu", null).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
private fun MainActivity.pris(): Set<String> = mdP().getStringSet("mdCoffres", null).orEmpty()
private fun MainActivity.consigne(jeu: String, l: List<Trophee>): Consigne? { val c = MatchDeguise.toutes(jeu, l, positionDe(jeu, l), passes(jeu)).firstOrNull() ?: return null; return if (MatchDeguise.sport(jeu)) c else Consigne(c.trophee, prochaineEtape(jeu, c.trophee) ?: if (c.trophee.cache) "Avance dans l'histoire." else c.trophee.detail) }
private fun MainActivity.coffresDuSoir(jeu: String, t: Trophee?): List<Coffre> = Coffres.duSoir(Coffres.de(this, jeu), pris(), t?.let { Coffres.REGIONS[it.nomEn] }, mdP().getInt("mdTour", 0))
private fun quand(jeu: String) = if (jeu == "f1") "Pour cette course" else if (MatchDeguise.sport(jeu)) "Pour ce match" else "Pour ce soir"

/** Au début d'une partie ; null : rien à proposer, l'ancienne alerte sert. */
internal fun MainActivity.alerteMatch(jeu: String, l: List<Trophee>, nouvelle: Boolean): AlerteTrophee? { if (!matchActif()) return null; if (nouvelle) mdP().edit().putInt("mdTour", mdP().getInt("mdTour", 0) + 1).apply()
    alerteTournee(jeu, nouvelle)?.let { return it }   // 5.26
    val c = consigne(jeu, l) ?: return null; val co = coffresDuSoir(jeu, c.trophee); val alerte = positionDe(jeu, l)?.let { JALONS[jeu]?.getOrNull(it.pos + 1)?.alerte }
    return AlerteTrophee('M', "🎭 ${quand(jeu)}", listOfNotNull("${c.texte}\n🏆 ${SuiviDirect.nom(c.trophee).replaceFirstChar { it.uppercase() }}" + if (c.trophee.but > 1) " (${c.trophee.fait} sur ${c.trophee.but})" else "", if (co.isEmpty()) null else "${co[0].region} :\n" + co.joinToString("\n") { Coffres.ligne(it) }, alerte?.let { "🚧 $it" }).joinToString("\n\n"), c.trophee.id, listOfNotNull(co.firstOrNull()?.let { Coffres.CARTES[it.region] }?.let { "🗺️ La carte des coffres" to it })) }
/** Un trophée vient de tomber : la consigne suivante, si c'était celui-là. */
internal fun MainActivity.suiteMatch(jeu: String, avant: List<Trophee>, apres: List<Trophee>) { val c = consigne(jeu, avant) ?: return; if (apres.none { it.id == c.trophee.id && it.acquis }) return; alerteMatch(jeu, apres, false)?.let { a -> main.postDelayed({ notifierTrophee(jeu, a) }, 12_000L) } }

/** 5.28 : pour la carte « Ce soir ». */
internal fun MainActivity.resumeMatch(jeu: String): ResumeSoir? { if (!matchActif()) return null; val c = consigne(jeu, lus(jeu) ?: return null) ?: return null; return ResumeSoir("🎭 ${quand(jeu)}", listOf(c.texte, "🏆 ${SuiviDirect.nom(c.trophee).replaceFirstChar { it.uppercase() }}")) }
/** La consigne, sur l'écran Jouer et celui des trophées ; null sans liste lue ou s'il ne reste rien. */
internal fun MainActivity.carteMatch(jeu: String): View? { val l = lus(jeu) ?: return null; val v = arrayListOf<View>(title("🎭 Le match déguisé").apply { tag = "fixe" })
    if (matchActif()) { val c = consigne(jeu, l) ?: return null; v.add(label(quand(jeu))); v.add(texte(c.texte, 17f, TEXT, true)); v.add(texte("🏆 ${SuiviDirect.nom(c.trophee).replaceFirstChar { it.uppercase() }}" + if (c.trophee.but > 1) " — ${c.trophee.fait} sur ${c.trophee.but}" else "", 15f, ACCENT).apply { setPadding(0, dp(6), 0, dp(6)); setOnClickListener { Trophees.jeu = jeu; ouvrirTrophee(c.trophee) } })
        v.add(button("Une autre consigne") { val p = passes(jeu) + c.trophee.id; val tout = MatchDeguise.toutes(jeu, l, positionDe(jeu, l), emptySet()).all { it.trophee.id in p }; mdP().edit().putStringSet("mdPasse_$jeu", if (tout) emptySet() else p.map { it.toString() }.toSet()).apply(); rebuildKeepScroll() })
        val co = if (tourneeActive(jeu)) emptyList() else coffresDuSoir(jeu, c.trophee); if (co.isNotEmpty()) { v.add(label("Coffres au passage — ${co[0].region}")); for (x in co) v.add(texte(Coffres.ligne(x), 15f, TEXT).apply { setPadding(0, dp(7), 0, dp(7)) }); v.add(button("🗺️ Voir la carte et les images") { ouvrirCarte(co[0].region) }); v.add(button("Trois autres coffres") { mdP().edit().putInt("mdTour", mdP().getInt("mdTour", 0) + 1).apply(); rebuildKeepScroll() }) }
        if (Coffres.de(this, jeu).isNotEmpty()) v.add(button("🧰 Tous les coffres, par région") { choisirRegion(jeu) }) }
    v.add(switchRow("Une consigne quand je commence à jouer", matchActif()) { c -> mdP().edit().putBoolean("mdActif", c).apply(); rebuildKeepScroll() }); return card(*v.toTypedArray()) }
private fun MainActivity.choisirRegion(jeu: String) { val l = Coffres.de(this, jeu); val r = l.map { it.region }.distinct(); val p = pris(); dialogue().setTitle("Quelle région ?").setItems(r.map { x -> "$x — ${l.count { it.region == x && it.cle !in p }}" }.toTypedArray()) { _, i -> montrerRegion(l.filter { it.region == r[i] }) }.show() }
/** Cocher est facultatif : un coffre coché n'est plus proposé. */
private fun MainActivity.montrerRegion(l: List<Coffre>) { val p = pris(); dialogue().setTitle(l[0].region).setMultiChoiceItems(l.map { Coffres.ligne(it).removePrefix("🧰 ") }.toTypedArray(), BooleanArray(l.size) { l[it].cle in p }) { _, i, oui -> mdP().edit().putStringSet("mdCoffres", if (oui) pris() + l[i].cle else pris() - l[i].cle).apply() }.setNeutralButton("🗺️ La carte") { _, _ -> ouvrirCarte(l[0].region) }.setPositiveButton("Fermer") { _, _ -> rebuildKeepScroll() }.show() }
