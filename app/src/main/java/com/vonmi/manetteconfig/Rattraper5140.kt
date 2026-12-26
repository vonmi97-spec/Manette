package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 5.14 : « Raté ? » : la façon la plus courte de rattraper chaque trophée ratable. Un trophée raté ne l'est que dans la partie en cours, et un trophée gagné reste, même si on recharge ou recommence.
 * Relu le 23/12/2026 : PowerPyx (Cyberpunk 2077, Kingdom Come 2, Dragon Age), Push Square, gamepressure (Dragon Age sans nouvelle partie +), ConsolePulse et GamesRadar (The Witcher 3). Aucune astuce ici ne débloque un trophée à la place du joueur.
 */
/** [type] : A encore faisable dans cette partie, S sauvegarde à recharger, N nouvelle partie. */
internal class Rattrapage(val type: Char, val texte: String)
private fun a(t: String) = Rattrapage('A', t)
private fun s(t: String) = Rattrapage('S', t)
private fun n(t: String) = Rattrapage('N', t)

internal object Rattraper {
    private const val W3_NG = " Sinon, une nouvelle partie + garde ton niveau et ton équipement : la difficulté la plus basse suffit pour celui-là."
    private const val W3_EXT = "Recharge une sauvegarde d'avant cette quête. Sinon, depuis le menu principal, tu peux lancer l'extension toute seule avec un personnage déjà prêt : pas besoin de refaire le jeu."
    private const val CP_FIN = "Encore faisable. Après le générique, le jeu te propose de revenir juste avant la dernière mission : finis ce qui manque, puis refais seulement la fin."
    private const val CP_POINTS = "Encore faisable. Sauvegarde, dépense tes points pour l'obtenir, puis recharge : le trophée reste et tu récupères tes points."
    private const val KCD_ANNEXE = "Encore faisable si la quête n'a pas échoué : après la fin, on peut toujours explorer les deux régions et finir des quêtes secondaires, mais pas toutes. Si elle a échoué, recharge une sauvegarde d'avant."
    /** Réponse par défaut d'un jeu, pour ses trophées ratables. */
    val DEFAUT: Map<String, Rattrapage> = mapOf(
        "w3" to s("Recharge une sauvegarde d'avant cette quête, gagne le trophée, puis reviens à ta partie.$W3_NG"),
        "cp2077" to a(CP_FIN), "kcd2" to s("Recharge une sauvegarde d'avant cette quête principale. Elle ne revient pas après la fin : sans sauvegarde, il faut une nouvelle partie."),
        "dav" to s("Recharge une sauvegarde d'avant « L'éclipse ». Même après la fin, le menu principal permet de charger une sauvegarde d'avant ce moment. Il n'y a pas de nouvelle partie +."),
        "horizon" to a("Les machines ordinaires reviennent toujours : scanne-les quand tu veux."),
        "banishers" to s("Recharge une sauvegarde d'avant ce choix, si tu en as une. Sinon, il faut une nouvelle partie : les choix ne se refont pas."))
    val PAR_TROPHEE: Map<String, Map<String, Rattrapage>> = mapOf(
        "w3" to mapOf("Walked the Path" to n("Il faut refaire toute l'histoire en Marche de la mort, sans jamais baisser. D'après un guide, la nouvelle partie + convient aussi : tu gardes ton niveau."),
            "Even Odds" to a("Encore faisable tant qu'il te reste deux contrats. Sinon, recharge une sauvegarde d'avant un contrat facile."), "Fist of the South Star" to a("Encore faisable tant qu'il te reste un combat à mains nues. Sauvegarde juste avant et recommence."),
            "Card Collector" to s("Recharge une sauvegarde d'avant la quête qui donnait la carte. Attention : les cartes ne passent pas en nouvelle partie +, il faudrait toutes les reprendre."),
            "Gwent Master" to s("Recharge une sauvegarde d'avant le tournoi. En nouvelle partie +, tes cartes ne te suivent pas : il faut refaire un paquet."),
            "Brawl Master" to s("Recharge une sauvegarde d'avant le combat perdu.$W3_NG"), "Geralt: The Professional" to s("Recharge une sauvegarde d'avant le contrat raté. Un seul échec bloque toute la partie.$W3_NG"),
            "Let the Good Times Roll!" to s(W3_EXT), "Shopaholic" to s(W3_EXT), "Curator of Nightmares" to s(W3_EXT), "When It's Many Against One…" to s(W3_EXT), "David and Golyat" to s(W3_EXT), "A Knight to Remember" to s(W3_EXT), "Embodiment of the Five Virtues" to s(W3_EXT), "The Grapes of Wrath Stomped" to s(W3_EXT),
            "Last Action Hero" to s("Les deux fins s'excluent : il faut de toute façon recharger une fois. $W3_EXT"), "Kling of the Clink" to s("Les deux fins s'excluent : il faut de toute façon recharger une fois. $W3_EXT")),
        "cp2077" to mapOf("The Devil" to s("Recharge une sauvegarde d'avant la mission « Search and Destroy ». Le retour après le générique ne suffit pas : cette mission est déjà passée. Sans sauvegarde, il faut une nouvelle partie."),
            "Breathtaking" to s("Regarde d'abord quel objet manque. Son pantalon est dans le contrat « Psychofan », où on ne revient pas : recharge une sauvegarde d'avant, sinon nouvelle partie."),
            "Judy vs Night City" to s("Recharge une sauvegarde d'avant le penthouse : ce choix ne se refait pas dans la même partie."),
            "To Protect and Serve" to a("$CP_FIN Si Randy n'a pas été retrouvé, recharge une sauvegarde d'avant."), "Stanislavski's Method" to a("Fais les quêtes qui te restent : beaucoup ont encore des réponses liées à ton passé. S'il n'en reste plus, nouvelle partie."),
            "Master Crafter" to a(CP_POINTS), "Ten out of Ten" to a(CP_POINTS), "V for Vendetta" to a(CP_POINTS)),
        "kcd2" to mapOf("Lent" to n("Un seul repas de viande ou un seul animal tué suffit à le perdre : recharge une sauvegarde d'avant si tu en as une, sinon il faut toute une nouvelle partie."),
            "Been There, Done That" to a(KCD_ANNEXE), "Master of Masters" to a(KCD_ANNEXE), "Under a Brown Flag" to a(KCD_ANNEXE), "Henry the Matchmaker" to a(KCD_ANNEXE), "Truce" to a(KCD_ANNEXE)),
        "dav" to mapOf("Clear Minds and Open Hearts" to s("Recharge une sauvegarde d'avant la dernière discussion. Regarde aussi les sauvegardes temporaires : le jeu en fait une avant beaucoup de décisions."),
            "The Soul of a City" to n("Le choix du chapitre 6 ne se refait qu'avec une sauvegarde d'avant, ou une nouvelle partie jusqu'au chapitre 11. D'après un guide, il ne compte pas pour le platine : garde-le pour la fin.")),
        "horizon" to mapOf("All Machine Types Scanned" to a("Les machines ordinaires reviennent toujours. S'il te manque un Spectre de la dernière quête, recharge une sauvegarde d'avant elle, sinon fais une nouvelle partie +.")))
    private fun cle(x: String) = CorrespondanceJeu.normaliser(x)
    private val parNom by lazy { PAR_TROPHEE.mapValues { (_, m) -> m.entries.associate { cle(it.key) to it.value } } }
    /** Comment rattraper ce trophée, ou null s'il ne se rate pas (fonction pure, testée). */
    fun pour(jeu: String, t: Trophee): Rattrapage? { if (t.acquis) return null; parNom[jeu]?.get(cle(t.nomEn.ifEmpty { t.nom }))?.let { return it }; return if (Trophees.raison(jeu, t) == 'R') DEFAUT[jeu] else null }
    fun dit(c: Char) = when (c) { 'A' -> "✅ Rien n'est perdu"; 'S' -> "💾 Avec une sauvegarde"; else -> "🔁 Nouvelle partie" }
    /** À rattraper, du plus court au plus long : ceux dont le moment est passé et ceux que le joueur a marqués (fonction pure, testée). */
    fun liste(jeu: String, l: List<Trophee>, p: Position?, marques: Set<String>): List<Pair<Trophee, Rattrapage>> = l.filter { t -> !t.acquis && (p?.tard.orEmpty().any { it.id == t.id } || cle(t.nomEn.ifEmpty { t.nom }) in marques) }.mapNotNull { t -> (pour(jeu, t) ?: DEFAUT[jeu])?.let { t to it } }.sortedWith(compareBy({ "ASN".indexOf(it.second.type) }, { if (it.first.base) 0 else 1 }))
    fun cleMarque(t: Trophee) = cle(t.nomEn.ifEmpty { t.nom })
}
private fun MainActivity.raP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
internal fun MainActivity.marquesRates(jeu: String): Set<String> = raP().getStringSet("rate_$jeu", null).orEmpty()

/** Dans la fiche d'un trophée ratable. */
internal fun MainActivity.carteRate(g: JeuReglage, t: Trophee): View? { val r = Rattraper.pour(g.id, t) ?: return null; val k = Rattraper.cleMarque(t); val m = marquesRates(g.id); val marque = k in m
    return card(title("♻️ Raté ?").apply { tag = "fixe" }, texte(Rattraper.dit(r.type), 17f, ACCENT, true), texte(r.texte, 16f, TEXT), body("Le trophée reste gagné, même si tu reviens ensuite à ta partie d'avant."),
        button(if (marque) "Je ne l'ai pas raté" else "Je l'ai raté : à rattraper") { raP().edit().putStringSet("rate_${g.id}", if (marque) m - k else m + k).apply(); toast(if (marque) "Enlevé de la liste" else "Ajouté à la liste « À rattraper »"); rebuildKeepScroll() }) }
/** Dans l'écran des trophées. */
internal fun MainActivity.carteARattraper(g: JeuReglage, l: List<Trophee>): View? { val x = Rattraper.liste(g.id, l, positionDe(g.id, l), marquesRates(g.id)); if (x.isEmpty()) return null
    val v = arrayListOf<View>(title("♻️ À rattraper — ${x.size}").apply { tag = "fixe" }, body("Aucun n'est perdu pour ton compte. Du plus court au plus long."))
    for ((t, r) in x) { v.add(texte("${Rattraper.dit(r.type).substringBefore(" ")}  ${t.nom}", 16f, TEXT, true).apply { setPadding(0, dp(11), 0, 0); setOnClickListener { ouvrirTrophee(t) } }); v.add(body(Rattraper.dit(r.type).substringAfter(" ") + ". Touche pour voir comment.").apply { setOnClickListener { ouvrirTrophee(t) } }) }
    val longs = x.filter { it.second.type == 'N' && it.first.base }.size; if (longs > 1) v.add(body("Les $longs « nouvelle partie » se font ensemble, dans une seule nouvelle partie.")); return card(*v.toTypedArray()) }
