package com.vonmi.manetteconfig

/*
 * 5.9 : étapes devinées. Pour un trophée sans étapes écrites, l'appli les déduit de sa description officielle (en anglais, plus régulière) et de la progression donnée par Sony.
 * C'est une aide générale, affichée comme telle ; le nombre et l'ordre des étapes ne changent pas pour un même trophée, pour que les coches restent justes.
 */
internal object Devine {
    private fun m(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    /** Genre du trophée, le premier qui correspond (fonction pure, testée). */
    private val GENRES: List<Pair<String, Regex>> = listOf(
        "difficulte" to m("\\b(difficulty|hardcore|ultra hard|new game ?(\\+|plus))"),
        "parcours" to m("\\b(level|rank|reach .*(level|rating|ovr|reputation|skill)|max(imum)?( out)? )\\b"),
        "ramasser" to m("\\b(collect|gather|find|found|locate|discover|obtain|acquire|loot|scan|unlock .*(locations|fast travel)|all .*(collectibles|treasures|cards))"),
        "fabriquer" to m("\\b(craft|upgrade|brew|forge|enhance|fully|purchase|buy|bought|spend|sell)"),
        "tuer" to m("\\b(kill|defeat|eliminate|slay|incapacitate|neutrali|knock|headshot|stealth|parry|stagger|takedown|destroy|shoot|tear)"),
        "course" to m("\\b(lap|pole|podium|race|grand prix|overtake|pit stop|qualifying|championship|season|driver|constructor)"),
        "match" to m("\\b(score|goal|points?|three-point|rebound|assist|win a|win the|match|game with|penalt|dunk|block|career)"),
        "relation" to m("\\b(romance|companion|friend|relationship|bond|gift|love)"),
        "quetes" to m("\\b(quest|mission|contract|gig|job|side|task|errand|tale|story|chapter|complete)"),
        "tenue" to m("\\b(equip|wear|customi[sz]e|outfit|decal|photo|dye|paint)")
    )
    fun genre(t: Trophee): String = GENRES.firstOrNull { it.second.containsMatchIn(t.detailEn.ifEmpty { t.nomEn }) }?.first ?: "autre"
    /** Combien il en faut : le compteur de Sony, sinon le plus grand nombre de la description. */
    fun combien(t: Trophee): Int = if (t.but > 1) t.but else Regex("\\d[\\d,]*").findAll(t.detailEn).mapNotNull { it.value.replace(",", "").toIntOrNull() }.filter { it in 2..100_000 }.maxOrNull() ?: 0
    fun etapes(t: Trophee): List<String> {
        val n = combien(t); val compte = if (n > 1) (if (t.fait in 1 until n) "Il t'en faut $n : tu en as déjà ${t.fait}, il en reste ${n - t.fait}." else "Il en faut $n en tout.") else null
        return when (genre(t)) {
            "difficulte" -> listOf("Vérifie la difficulté demandée avant de commencer la partie.", "Ne la change plus ensuite, même un moment.", "Garde plusieurs sauvegardes et va au bout.")
            "parcours" -> listOf("Regarde ton niveau actuel dans le menu du personnage ou de la carrière.", "Fais surtout ce qui est à ton niveau : c'est ce qui rapporte le plus.", compte ?: "Continue jusqu'au palier demandé.")
            "ramasser" -> listOf("Ouvre la carte et n'affiche que ce qu'il faut chercher.", "Finis une région avant de passer à la suivante, en commençant par celle où tu es.", compte ?: "Va jusqu'au dernier : le menu du jeu montre souvent ce qui manque.")
            "fabriquer" -> listOf("Ouvre le menu de fabrication ou le marchand et regarde ce qui manque.", "Garde ces matériaux ou cet argent, ne les dépense pas ailleurs.", compte ?: "Fabrique ou améliore ce qui est demandé.")
            "tuer" -> listOf("Relis bien la condition : l'arme, la façon de faire, le nombre.", "Trouve un groupe d'ennemis faibles que tu connais, et sauvegarde juste avant.", "Prépare la bonne arme ou la bonne compétence.", compte ?: "Essaie, et recharge si ça rate.")
            "course" -> listOf("Choisis un circuit que tu connais bien.", "Règle la durée de la course ou de la saison au plus court que le trophée permet.", compte ?: "Va au bout sans abandonner la séance.")
            "match" -> listOf("Choisis un mode hors ligne, contre l'IA.", "Prends une équipe et des joueurs forts pour ce qui est demandé.", "Joue seulement pour ça pendant un match, sans regarder le score.", compte ?: "Recommence jusqu'à ce que ça sorte.")
            "relation" -> listOf("Parle à ce personnage après chaque quête importante.", "Fais ses quêtes personnelles dès qu'elles arrivent.", "Sauvegarde avant les grands choix de dialogue.")
            "quetes" -> listOf("Ouvre le journal et regarde les quêtes de cette série.", "Fais-les avant d'avancer l'histoire : certaines peuvent se fermer.", compte ?: "Va jusqu'à la dernière.")
            "tenue" -> listOf("Ouvre le menu d'équipement, de personnalisation ou le mode photo.", "Mets ou change ce qui est demandé.", "Valide, puis reviens au jeu : il tombe souvent tout de suite.")
            else -> listOf("Relis la description, juste au-dessus : elle dit ce qu'il faut faire.", compte ?: "Essaie dans un endroit calme, avec une sauvegarde juste avant.")
        }
    }
    /** Ce que la position dans l'histoire change pour ce trophée, ou null (fonction pure, testée). */
    fun selonPosition(jeu: String, t: Trophee, p: Position?): String? {
        if (t.acquis || p == null) return null; val js = JALONS[jeu] ?: return null; val fini = p.pos >= js.size - 1; val suivant = js.getOrNull(p.pos + 1)
        val mien = js.indexOfFirst { CorrespondanceJeu.normaliser(it.trophee) == CorrespondanceJeu.normaliser(t.nomEn) }
        if (mien >= 0) return if (mien == p.pos + 1) "C'est le prochain trophée d'histoire : continue simplement l'histoire." else if (mien > p.pos) "Il vient avec l'histoire, encore ${mien - p.pos} trophées d'histoire avant." else null
        p.avant.firstOrNull { it.first.id == t.id }?.let { (_, x) -> return if (x === suivant) "⚠️ C'est maintenant : après, ce sera sans doute trop tard." else "À faire avant ce moment : ${x.nom}." }
        if (p.tard.any { it.id == t.id }) return "Peut-être trop tard dans cette partie. Reprends une sauvegarde plus ancienne."
        return when (Trophees.raison(jeu, t)) { 'H' -> if (fini) "L'histoire est finie : c'est sans doute une quête secondaire ou un secret." else "Caché : il vient souvent en avançant l'histoire."
            'L', 'P' -> null
            'D' -> if (fini) "L'histoire est finie : c'est le bon moment pour celui-là." else "Avance dessus au passage, et finis-le après l'histoire."
            else -> if (fini) "L'histoire est finie : tu peux le faire quand tu veux." else "Faisable en route, dès que tu en as l'occasion." }
    }
}
/** Étapes écrites pour l'appli, sinon devinées. */
internal fun Trophees.etapesPour(jeu: String, t: Trophee): Pair<List<String>, Boolean> { chemin(jeu, t)?.let { return it.etapes to false }; val note = conseil(jeu, t)?.note
    return (if (note != null) listOf(note) + Devine.etapes(t).takeLast(1) else when (raison(jeu, t)) { 'L' -> listOf("Demande de jouer en ligne, ou au moins une connexion."); 'P' -> listOf("Gagne tous les autres trophées du jeu de base."); 'H' -> listOf("Continue l'histoire et les quêtes importantes."); else -> Devine.etapes(t) }) to true }
