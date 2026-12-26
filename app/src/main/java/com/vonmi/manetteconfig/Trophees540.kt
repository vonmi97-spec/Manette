package com.vonmi.manetteconfig

import android.content.Context
import android.view.View
import org.json.JSONArray
import org.json.JSONObject

/*
 * 5.4 : le chasseur de trophées. Avec le compte PlayStation déjà relié, l'appli lit la liste complète des trophées de chaque jeu, ceux gagnés et leur rareté (même accès non officiel que le jeu en cours,
 * adresses relevées dans les bibliothèques libres psn-api et PSNAWP). Lecture seule. Sans compte, elle montre les trophées à surveiller, à cocher à la main.
 * Ratables, techniques et durées : guides relus le 23/12/2026 (PowerPyx, KeenGamer, Platget, Nerdburglars, FIFAUTeam), notes écrites pour l'appli. Rien ici ne débloque un trophée.
 */
internal const val ONGLET_TROPHEES = 24

/** [type] : R ratable, T technique, L en ligne ou connexion obligatoire. [fiche] : fin de l'identifiant d'une fiche du livre. */
internal class AstuceTrophee(val type: Char, val note: String, val fiche: String? = null)
internal class GuideJeu(val heures: String?, val resume: String, val conseils: Map<String, AstuceTrophee>)
private fun r(n: String, note: String, fiche: String? = null) = n to AstuceTrophee('R', note, fiche)
private fun t(n: String, note: String, fiche: String? = null) = n to AstuceTrophee('T', note, fiche)
private fun l(vararg n: String) = n.map { it to AstuceTrophee('L', "Demande de jouer en ligne, ou au moins une connexion.") }.toTypedArray()

internal val GUIDES_TROPHEES: Map<String, GuideJeu> = mapOf(
    "got" to GuideJeu("40 à 60 h", "Rien n'est ratable, aucun trophée ne dépend de la difficulté : joue tranquillement.", mapOf(
        t("Flash of Steel", "Achète la parade parfaite, puis contre-attaque juste après. 20 fois."), t("Witness Protection", "Terrifie un ennemi, puis tire-lui une flèche dans le dos pendant qu'il fuit.", "1_tq_arc"),
        t("All in the Wrist", "5 ennemis dans un seul face-à-face : armure du clan Sakai au maximum et les deux compétences de série de face-à-face.", "1_tq_duel"), t("Open for Business", "Brise la garde 50 fois. Le plus simple : posture de l'Eau et Triangle.", "1_tq_eau"),
        t("There Can Be Only One", "Gagne tous les duels. Il vient avec le reste du jeu.", "1_tq_duel"), t("Have a Nice Fall", "Pousse un ennemi dans le vide avec la charge d'épaule ou le coup de pied du typhon."),
        t("Haunting Precision", "20 ennemis en posture du Fantôme, jusqu'à 3 à chaque fois.", "1_tq_fantome"), t("Quick Study", "Apprends les quatre postures : observe ou bats les chefs mongols.", "3_tq_posture"))),
    "w3" to GuideJeu("100 à 150 h", "Le plus piégeux de tes jeux : une vingtaine de trophées ratables. Garde plusieurs sauvegardes, et lance ta partie en « Marche de la mort » si tu ne veux la faire qu'une fois.", mapOf(
        r("Walked the Path", "Finis toute l'histoire en Marche de la mort, sans jamais baisser la difficulté."), r("Full Crew", "Recrute tous les alliés avant de partir pour l'Île des brumes."), r("Assassin of Kings", "Chaîne de quêtes de Novigrad : fais-la avant l'Île des brumes et sauvegarde avant chaque dialogue important."),
        r("Kingmaker", "Skellige : aide Cerys ou Hjalmar jusqu'au bout."), r("Friends With Benefits", "Finis les quêtes de Keira Metz avant l'Île des brumes."), r("Geralt: The Professional", "Ne rate aucun contrat de sorceleur."), r("Even Odds", "Deux contrats sans signe, potion, huile ni bombe : garde les plus faciles pour ça.", "2_tq_contre"),
        r("The Doppler Effect", "Quête du doppler voleur à Novigrad : attrape-le avant qu'il s'échappe."), r("Woodland Spirit", "Quête du léchi à Skellige : un des choix supprime le combat."), r("Fearless Vampire Slayer", "Enquête à fond et interroge les villageois jusqu'à trouver Sarasti."),
        r("Gwent Master", "Tournoi de gwynt du Passiflora : une défaite et c'est fini. Sauvegarde avant chaque partie."), r("Card Collector", "Gagne les cartes de gwynt des quêtes avant qu'elles se ferment."), r("Fist of the South Star", "Un combat à mains nues sans être touché : contre au bon moment.", "2_tq_contre"), r("Brawl Master", "Tous les combats à mains nues des trois régions, une seule chance chacun.", "2_tq_contre"),
        r("Fast and Furious", "Toutes les courses de chevaux : le grand derby de Vegelbud ne se refait pas.", "0_tq_ablette"), r("Let the Good Times Roll!", "Au mariage, fais toutes les activités avant de reparler à Gaunter O'Dimm."), r("Shopaholic", "Achète les trois objets de la vente aux enchères Borsodi."),
        r("Curator of Nightmares", "Extension Hearts of Stone : recrée tous les souvenirs d'Iris."), r("When It's Many Against One…", "Au combat des cauchemars, provoque les six en même temps."), r("David and Golyat", "Premier combat : un carreau d'arbalète dans la fente du casque.", "1_tq_arbalete"), r("A Knight to Remember", "Gagne toutes les épreuves du tournoi."),
        r("Embodiment of the Five Virtues", "Montre les cinq vertus avant la quête de l'épée."), r("The Grapes of Wrath Stomped", "Guerre des vins : règle les deux domaines avant de rendre une quête."), r("Last Action Hero", "Deux fins qui s'excluent : sauvegarde avant de parler à la petite fille aux allumettes."), r("Kling of the Clink", "Deux fins qui s'excluent : sauvegarde avant de parler à la petite fille aux allumettes."))),
    "cp2077" to GuideJeu("60 à 100 h", "Aucun trophée ne dépend de la difficulté. Finis à fond les histoires de Panam, Judy, River, Kerry et Rogue avant la dernière mission.", mapOf(
        r("The Devil", "Mission « Search and Destroy » : sauve Takemura, le jeu ne te le dit pas."), r("The Sun", "Finis les boulots de Rogue et deviens ami avec Johnny."), r("The Star", "Finis tous les boulots de Panam."), r("Temperance", "Finis les histoires de Panam ou de Rogue."), r("Breathtaking", "Tous les objets de Johnny. Son pantalon ne se trouve que dans le contrat « Psychofan »."),
        r("Bushido and Chill", "Deviens ami avec Johnny : ne rate pas les boulots de Rogue."), r("Life of the Road", "Finis tous les boulots de Panam."), r("Judy vs Night City", "Dans le penthouse, n'accepte pas le plan de Maiko."), r("To Protect and Serve", "Finis tous les boulots de River, et retrouve Randy."), r("To Bad Decisions!", "Finis tous les boulots de Kerry."), r("Stanislavski's Method", "Choisis souvent les réponses liées à ton passé dans les dialogues."),
        r("Master Crafter", "Il faut 18 points dans l'attribut demandé : prévois-les."), r("Ten out of Ten", "20 points dans un attribut : décide lequel dès le début."), r("V for Vendetta", "Il faut 16 points en Constitution : prévois-les."),
        t("Gun Fu", "3 ennemis au pistolet en 3,5 secondes, à moins de 5 mètres.", "1_tq_pistolet"), t("Gunslinger", "Tire au revolver sur une grenade en l'air.", "1_tq_pistolet"), t("Two Heads, One Bullet", "2 ennemis alignés, une seule balle de fusil de précision.", "1_tq_sniper"), t("Rough Landing", "En mode Berserk, atterris en frappant sur 2 ennemis."),
        t("Daemon In The Shell", "3 ennemis avec un seul piratage de grenade.", "1_tq_scan"), t("Christmas Tree Attack", "Une brèche avec au moins 3 programmes envoyés."), t("The Quick and the Dead", "Il te faut l'implant qui ralentit le temps quand tu esquives.", "0_tq_dash"))),
    "kcd2" to GuideJeu("environ 200 h", "Très long, avec beaucoup de ratables. Deux se jouent sur toute la partie : ne mange pas de viande et ne tue pas d'animaux (« Lent »), et fais presque toutes les quêtes.", mapOf(
        r("Lent", "Finis l'histoire sans manger de viande ni tuer d'animal. À surveiller dès le début."), r("Been There, Done That", "Fais environ 90 % des quêtes. Finis les quêtes secondaires avant d'avancer l'histoire."), r("Déjà Vu", "Au tout début, gagne l'entraînement à l'épée contre Capon."), r("Silence is Golden", "Quêtes 7 et 8 : tiens ta langue pendant l'interrogatoire et le rapport."),
        r("Die Another Day", "Quête 19, le festin : protège le frère de Godwin."), r("Tales of Kuttenberg", "Finis la quête du livre de Rosa avant la quête 17."), r("True Cardinal", "Quête 25 : sauvegarde avant le concile."), r("Rock and Stone!", "Quête 11 : fais tomber un rocher sur un ennemi depuis le rempart."), r("No Good Deed", "Quête 23 : gagne le duel et ouvre la porte."), r("The Hydra's Heads", "Quête 22 : élimine les trois commandants."), r("Face to Face", "Quête 30 : entre dans la taverne."),
        r("Master of Masters", "Bats le même adversaire dans ses trois duels.", "1_tq_direction"), r("Under a Brown Flag", "Accroche les sous-vêtements dans la quête secondaire."), r("Henry the Matchmaker", "Quête secondaire « Hush, My Darling » : ramène Black à Victoria."), r("Truce", "Arrête la dispute des grenouilles et des souris par le bailli."), r("A Knight's Word", "Paie Bozhena avant la récompense de la quête 7."),
        t("Fancy Fighting", "Tue un ennemi avec le dernier coup d'un combo.", "3_tq_combo"), t("Lights Out", "Assomme ou tue par derrière un garde qui te cherche.", "0_tq_furtif"), t("Without Protection", "Casse le bouclier d'un ennemi, plutôt à la hache."), t("Under Pressure", "Gagne trois combats en saignant, sans te bander."), t("Canny Shooter", "Gagne un concours de tir à l'arc.", "1_tq_arc"), t("Bohemian Sniper", "Tir à la tête à l'arbalète, de loin.", "1_tq_arbalete"),
        t("High Noon", "Tire au canon à main sur un ennemi qui en a un."), t("Weapon of Choice", "Tue avec chaque type d'arme."), t("Henry the Bruiser", "Bats le meilleur bagarreur du moulin."))),
    "dav" to GuideJeu("50 à 80 h", "Il faut presque tout finir. Fais toutes les quêtes de compagnons avant le point de non-retour.", mapOf(
        r("Clear Minds and Open Hearts", "À la fin de « Regrets of the Dread Wolf », choisis les réponses pacifiques : si tu te bats, c'est perdu."), r("Enhancements!", "Ramasse plus de 140 souvenirs avant le chapitre 11 : plusieurs lieux se ferment ensuite."), r("The Ones That Last", "La meilleure fin : finis à fond les quêtes de compagnons et de factions."), r("The Soul of a City", "Au chapitre 6, choisis de défendre le quartier des docks. Un guide dit qu'il ne compte pas pour le platine."))),
    "swo" to GuideJeu("30 à 40 h", "Le platine le plus court de tes jeux d'aventure. Rien n'est ratable et la difficulté ne compte pas.", mapOf(
        t("Shoot first", "6 ennemis d'un coup avec la montée d'adrénaline : améliore-la d'abord.", "1_tq_adrenaline"), t("Punching up", "Le plus technique du jeu : entraîne-toi au corps à corps."))),
    "horizon" to GuideJeu("40 à 50 h", "Aucun trophée ne dépend de la difficulté dans la liste de base.", mapOf(r("All Machine Types Scanned", "Scanne chaque nouvelle machine dès que tu la vois, même en pleine mission. Les Spectres de la dernière quête ne reviennent pas.", "1_tq_focus"))),
    "f1" to GuideJeu(null, "Surtout du temps en carrière. Quelques trophées demandent des courses en ligne.", mapOf(*l("Net Racer", "Online Ovation"))),
    "fc24" to GuideJeu(null, "Le platine demande Clubs, Volta et Ultimate Team : impossible seulement contre l'IA. Les trophées de gestes et de carrière se font hors ligne.", mapOf(
        *l("Top of the Pyramid", "First of Many", "Make the Grade", "Walk the Walk", "Record Breaker", "Campeones", "Defensive Masterclass", "End of the Line", "Graduation Day", "Seasoned Veteran", "Welcome to the Big Leagues!", "Level Up!", "One Moment Please!", "Squad Building Completionist", "The Alchemist", "Trust me, I'm a Manager", "We're Going Up", "We're in the Game!", "On the Way Up", "Teamwork Works", "Volta's Best", "Full Wardrobe", "Shop Till You Drop"),
        t("Bullseye", "Marque avec le tir de précision.", "tir_precision"), t("Power Shot", "Marque avec le tir puissant : L1 + R1 + Rond.", "tir_puissant"), t("PlayStyles+", "Marque avec le style de jeu + d'un joueur."), t("Dead-ball Specialist", "Marque sur coup franc."), t("Surgical Aim", "25 passes de précision."), t("Intuition and Execution", "Gagne aux tirs au but sans en rater un."), t("Bring it On", "Gagne un match hors ligne avec les réglages compétitifs."), t("An Ace Up Your Sleeve", "Carrière manager : marque en vue tactique."))),
    "wolong" to GuideJeu("40 h ou plus", "Rien n'est ratable et il n'y a pas de difficulté à choisir. Un seul trophée demande d'être connecté.", mapOf(
        t("Sharp Reflexes", "Pare 10 coups critiques, ceux qui brillent en rouge : Rond juste avant l'impact.", "1_tq_combat"), t("Vulnerable Moments", "50 coups fatals : vide la jauge d'esprit de l'ennemi, puis Triangle."),
        t("First Phase", "Fais agir les cinq éléments : utilise un sort de chacun.", "3_tq_sorts"), t("Wizardry Beginner", "Apprends ton premier sort.", "3_tq_sorts"), t("Wizardry Master", "Apprends les 70 sorts. Le plus long avec les missions.", "3_tq_sorts"),
        t("Unstoppable", "Monte ton moral à 20 dans une mission : lève tous les drapeaux."), t("Eye for an Eye", "Bats 10 envahisseurs contrôlés par le jeu. Joue hors ligne : ils sont rares en ligne."), t("Side by Side", "Finis 10 missions avec un allié."),
        t("Great Gatherings", "Appelle au moins une fois chacun des 17 alliés. Pas besoin de finir la mission."), t("Fantastic Form", "Équipe un ensemble complet à 4 étoiles : arme, arme à distance, accessoire et quatre pièces d'armure."), t("Hunting the Great Deer", "Finis toutes les missions principales et secondaires."), *l("Righteous Judgment"))),
    "banishers" to GuideJeu(null, "Les fins s'excluent : il faut plus d'une partie. Les trophées de combat se font au même endroit, dans un seul combat avec beaucoup d'ennemis.", mapOf(
        r("Death is a journey", "Fin où Antea revient : promets-le-lui deux fois et sacrifie assez de vivants dans les affaires."), r("Farewell my love", "Fin où tu aides Antea à partir. Elle s'exclut avec la précédente."), r("Second Death", "Bannis au moins un fantôme dans une affaire, puis bats son ombre dans le Vide."),
        t("Counterattack", "3 ennemis dans le même combat avec le coup qui suit une parade : L1 au bon moment, puis R1.", "1_tq_combat"), t("Right on Target", "5 ennemis au fusil dans le point faible, dans le même combat.", "1_tq_stabilisee"), t("Outburst", "3 ennemis avec une seule explosion d'Antea.", "3_tq_explosion"),
        t("Until a cure is found", "Immobilise 5 ennemis dans le même combat avec le piège d'Antea.", "2_tq_piege"), t("Teamwork", "Dans le même combat, 4 ennemis avec Red et 4 avec Antea."), t("Float like a Butterfly", "8 ennemis dans le même combat sans être touché."),
        t("Banishing Move", "Tue 50 ennemis avec le bannissement : Croix quand la jauge est pleine."), t("Soulmates", "Tue 50 ennemis pendant la fusion."), t("Round Figure", "Avoir 10 000 pièces : sauvegarde vers la fin, puis vends ton butin."))),
    "nba2k26" to GuideJeu(null, "Le platine demande de gagner en ligne avec chaque équipe : impossible seulement contre l'IA. Beaucoup d'autres se font hors ligne.", mapOf(
        *l("Well-Traveled", "Watch Me Work", "Big Timer"), t("Keep Your Distance", "10 paniers à trois points dans un seul match.")))
)

internal class Trophee(val id: Int, val grade: String, val nom: String, val detail: String, val nomEn: String, val detailEn: String, val cache: Boolean, val acquis: Boolean, val taux: Float, val base: Boolean, val fait: Int = 0, val but: Int = 0) {
    fun json(): JSONObject = JSONObject().put("i", id).put("g", grade).put("n", nom).put("d", detail).put("e", nomEn).put("f", detailEn).put("c", cache).put("a", acquis).put("t", taux.toDouble()).put("b", base).put("v", fait).put("w", but)
    companion object { fun lire(o: JSONObject) = Trophee(o.optInt("i"), o.optString("g"), o.optString("n"), o.optString("d"), o.optString("e"), o.optString("f"), o.optBoolean("c"), o.optBoolean("a"), o.optDouble("t", -1.0).toFloat(), o.optBoolean("b", true), o.optInt("v"), o.optInt("w")) }
}
internal class TitrePsn(val id: String, val service: String, val nom: String, val progres: Int)

internal object Trophees {
    private const val BASE = "https://m.np.playstation.com/api/trophy/v1"
    fun urlTitres(decalage: Int) = "$BASE/users/me/trophyTitles?limit=100&offset=$decalage"
    fun urlListe(t: TitrePsn) = "$BASE/npCommunicationIds/${t.id}/trophyGroups/all/trophies?npServiceName=${t.service}"
    fun urlGagnes(t: TitrePsn) = "$BASE/users/me/npCommunicationIds/${t.id}/trophyGroups/all/trophies?npServiceName=${t.service}"
    /** Titres de la page, et décalage de la suivante (0 : fini) (testée). */
    fun titres(json: String): Pair<List<TitrePsn>, Int>? { val o = try { JSONObject(json) } catch (_: Exception) { return null }; val a = o.optJSONArray("trophyTitles") ?: return null
        return (0 until a.length()).mapNotNull { i -> val t = a.optJSONObject(i) ?: return@mapNotNull null; val id = t.optString("npCommunicationId"); if (!Regex("[A-Za-z0-9_]+").matches(id)) null else TitrePsn(id, if (t.optString("npServiceName") == "trophy") "trophy" else "trophy2", t.optString("trophyTitleName"), t.optInt("progress")) } to o.optInt("nextOffset", 0) }
    /** La version du jeu la plus avancée sur le compte (PS4 ou PS5), la PS5 à égalité. */
    fun choisir(jeu: String, l: List<TitrePsn>): TitrePsn? = l.filter { CorrespondanceJeu.jeuPour(it.nom) == jeu }.maxWithOrNull(compareBy({ it.progres }, { if (it.service == "trophy2") 1 else 0 }))
    /** Réunit la liste en français, en anglais, et ce que le joueur a gagné (testée). */
    fun reunir(fr: String, en: String, gagnes: String): List<Trophee>? {
        fun par(s: String): Map<Int, JSONObject>? { val a = try { JSONObject(s).optJSONArray("trophies") } catch (_: Exception) { null } ?: return null; return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associateBy { it.optInt("trophyId", -1) } }
        val f = par(fr) ?: return null; val e = par(en).orEmpty(); val g = par(gagnes) ?: return null; if (f.isEmpty()) return null
        return f.toSortedMap().map { (i, o) -> val x = e[i]; val y = g[i]
            Trophee(i, o.optString("trophyType"), o.optString("trophyName"), o.optString("trophyDetail"), x?.optString("trophyName") ?: "", x?.optString("trophyDetail") ?: "", o.optBoolean("trophyHidden"), y?.optBoolean("earned") ?: false, y?.optString("trophyEarnedRate")?.toFloatOrNull() ?: -1f, o.optString("trophyGroupId", "default") == "default", y?.optString("progress")?.toIntOrNull() ?: 0, o.optString("trophyProgressTargetValue").toIntOrNull() ?: 0) }
    }
    private fun cle(s: String) = CorrespondanceJeu.normaliser(s)
    fun conseil(jeu: String, t: Trophee): AstuceTrophee? { return conseilsParNom[jeu]?.get(cle(t.nomEn.ifEmpty { t.nom })) }
    private val conseilsParNom: Map<String, Map<String, AstuceTrophee>> by lazy { GUIDES_TROPHEES.mapValues { (_, g) -> g.conseils.entries.associate { cle(it.key) to it.value } } }
    private val EN_LIGNE = Regex("\\bonline\\b|\\bmyteam\\b|ultimate team|\\bvolta\\b|\\bclubs\\b|with (a |\\d )?friends?\\b|\\bmultiplayer\\b", RegexOption.IGNORE_CASE)
    private val LONG = Regex("\\b(all|every|each)\\b|\\b\\d{2,}\\b|\\b\\d{1,3},\\d{3}\\b|collect", RegexOption.IGNORE_CASE)
    /** Pourquoi il est là : P platine, L en ligne, R ratable, T technique, H histoire cachée, D long, S simple (fonction pure, testée). */
    fun raison(jeu: String, t: Trophee): Char { if (t.grade == "platinum") return 'P'; conseil(jeu, t)?.let { return it.type }; chemin(jeu, t)?.let { return it.type }
        return if (EN_LIGNE.containsMatchIn(t.detailEn)) 'L' else if (t.cache) 'H' else if (LONG.containsMatchIn(t.detailEn)) 'D' else 'S' }
    fun dit(c: Char) = when (c) { 'P' -> "🏆 Tous les autres"; 'L' -> "🌐 En ligne"; 'R' -> "⚠️ Ratable"; 'T' -> "🎯 Technique"; 'H' -> "📖 Histoire"; 'D' -> "⏳ Long"; else -> "👍 Simple" }
    fun rarete(t: Float) = if (t < 0f) "" else (if (t < 5f) "Ultra rare" else if (t < 15f) "Très rare" else if (t < 50f) "Rare" else "Courant") + " (%.1f %%)".format(java.util.Locale.FRANCE, t)
    fun grade(g: String) = when (g) { "platinum" -> "🏆"; "gold" -> "🥇"; "silver" -> "🥈"; "bronze" -> "🥉"; else -> "▫️" }
    /** Ce qui reste, dans l'ordre : jeu de base, hors ligne, du plus courant au plus rare ([rares] : l'inverse) ; puis extensions, en ligne, et le platine (fonction pure, testée). */
    fun plan(jeu: String, l: List<Trophee>, rares: Boolean): List<Trophee> = l.filter { !it.acquis }.map { it to when (raison(jeu, it)) { 'P' -> 3; 'L' -> 2; else -> if (it.base) 0 else 1 } }.sortedWith(compareBy({ it.second }, { if (rares) it.first.taux else -it.first.taux }, { it.first.id })).map { it.first }
    fun depuisGuide(jeu: String, faits: Set<String>): List<Trophee> = GUIDES_TROPHEES.getValue(jeu).conseils.entries.mapIndexed { i, (n, c) -> Trophee(i, "", n, c.note, n, c.note, false, n in faits, -1f, ETAPES[jeu]?.entries?.firstOrNull { cle(it.key) == cle(n) }?.value?.ext != true) } +
        ETAPES[jeu].orEmpty().entries.filter { (n, _) -> GUIDES_TROPHEES.getValue(jeu).conseils.keys.none { cle(it) == cle(n) } }.mapIndexed { i, (n, c) -> Trophee(1000 + i, "", n, "", n, "", false, n in faits, -1f, !c.ext) }

    var jeu: String? = null; var rares = false; var ouvert: Int? = null; var defilement = 0; val montrees = HashSet<Int>(); @Volatile var enCours = false; var message = ""
}

private fun MainActivity.troP() = getSharedPreferences("trophees", Context.MODE_PRIVATE)
private val listesLues = HashMap<String, Pair<String, List<Trophee>>>()
/** Liste enregistrée d'un jeu, relue seulement quand elle a changé (5.8.1). */
internal fun MainActivity.lus(jeu: String): List<Trophee>? { val s = troP().getString("l_$jeu", null) ?: return null
    synchronized(listesLues) { listesLues[jeu]?.let { if (it.first === s || it.first == s) return it.second } }
    val l = try { val a = JSONArray(s); (0 until a.length()).map { Trophee.lire(a.getJSONObject(it)) } } catch (_: Exception) { return null }
    synchronized(listesLues) { listesLues[jeu] = s to l }; return l }
internal fun MainActivity.faitsMain(jeu: String) = troP().getStringSet("m_$jeu", null).orEmpty()
internal fun MainActivity.resumeTrophees(jeu: String): String { val l = lus(jeu) ?: return "Relie ton compte PlayStation : je lis tes trophées et je te dis lequel faire ensuite."
    val n = Trophees.plan(jeu, l, false).firstOrNull(); return "${l.count { it.acquis }} trophées sur ${l.size}." + if (n == null) " Tout est gagné, bravo !" else if (n.cache) "" else " Prochain : ${n.nom}." }

/** Lit les trophées de tous les jeux de l'appli (hors du fil de l'interface). */
internal fun MainActivity.lireTrophees() {
    val j = jetonsGardes(); if (j == null) { toast("Relie d'abord le compte PlayStation"); return }; val x = Trophees; if (x.enCours) return
    x.enCours = true; x.message = "Je lis tes trophées…"; rebuildKeepScroll()
    Thread { val bilan = ArrayList<String>(); var erreur: String? = null
        try {
            fun get(u: String, langue: String): String { val r = lireCompte(j) { PsnPresence.lire(u, it, langue) }; val p = r.reponse ?: throw IllegalStateException(r.erreur ?: "lecture impossible"); if (p.code !in 200..299) throw IllegalStateException("Sony a répondu ${p.code}"); return p.corps }
            val titres = ArrayList<TitrePsn>(); var d = 0; var tours = 0
            do { val (l, suite) = x.titres(get(x.urlTitres(d), "fr-FR")) ?: throw IllegalStateException("réponse illisible"); titres.addAll(l); d = suite; tours++ } while (d > 0 && tours < 20)
            bilan.add("${titres.size} jeux sur ton compte, ${JEUX_REGLAGE.count { x.choisir(it.id, titres) != null }} connus de l'appli.")
            for (g in JEUX_REGLAGE) { val t = x.choisir(g.id, titres) ?: continue
                Thread.sleep(400)
                val l = try { x.reunir(get(x.urlListe(t), "fr-FR"), get(x.urlListe(t), "en-US"), get(x.urlGagnes(t), "fr-FR")) } catch (e: IllegalStateException) { null }
                if (l == null) { bilan.add("${g.nom} : illisible"); continue }
                if (jetonsGardes() == null) throw IllegalStateException("le compte n'est plus relié")   // 5.12
                val avant = lus(g.id)?.filter { it.acquis }?.map { it.id }?.toSet(); val neufs = if (avant == null) emptyList() else l.filter { it.acquis && it.id !in avant }
                troP().edit().putString("l_${g.id}", JSONArray(l.map { it.json() }).toString()).putString("t_${g.id}", "${t.id}|${t.service}").apply(); main.post { cocherParTrophees(g.id, l) }; if (neufs.isNotEmpty()) bilan.add("${g.nom} : ${neufs.joinToString(", ") { it.nom }} 🎉") }
            if (jetonsGardes() != null) troP().edit().putLong("lu", System.currentTimeMillis()).apply()
        } catch (e: java.io.IOException) { erreur = "Pas de connexion à Sony. Réessaie plus tard." } catch (e: Throwable) { erreur = "Lecture impossible : ${e.message}" }
        x.enCours = false; x.message = erreur?.let { "❌ $it" } ?: ("✅ Lecture finie. " + bilan.joinToString("\n"))
        main.post { noterJournal("Trophées", "lecture", x.message.take(200), false); if (currentTab == ONGLET_TROPHEES) rebuildKeepScroll() } }.start()
}

private fun MainActivity.jeuTrophees(): JeuReglage = JEUX_REGLAGE.firstOrNull { it.id == Trophees.jeu } ?: JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) } ?: JEUX_REGLAGE.first { it.id == "got" }
private fun MainActivity.ligneTrophee(g: JeuReglage, t: Trophee): List<View> { val r = Trophees.raison(g.id, t); val secret = t.cache && !t.acquis
    val h = texte("${Trophees.grade(t.grade)}  ${if (secret) "Trophée caché" else t.nom}", 15f, TEXT, true).apply { setPadding(0, dp(10), 0, 0); setOnClickListener { ouvrirTrophee(t) } }
    val b = listOf(Trophees.dit(r), Trophees.rarete(t.taux), if (t.but > 1 && t.fait > 0) "${t.fait} sur ${t.but}" else "", if (t.base) "" else "Extension", texteEtapes(g.id, t)).filter { it.isNotEmpty() }.joinToString(" · ")
    return listOf(h, body(b + if (secret || t.detail.isEmpty()) "" else "\n" + t.detail).apply { setOnClickListener { ouvrirTrophee(t) } }) }

internal fun MainActivity.ouvrirTrophee(t: Trophee) { Trophees.defilement = (content.parent as? android.widget.ScrollView)?.scrollY ?: 0; Trophees.montrees.clear(); Trophees.ouvert = t.id; showTab(ONGLET_TROPHEES) }

/** 5.8 : les cartes repliées d'un geste avant la mise à jour se rouvrent une fois ; ensuite, le choix du joueur est gardé. */
private fun MainActivity.deplierUneFois() { if (troP().getBoolean("deplie580", false)) return; val e = getSharedPreferences("etat", Context.MODE_PRIVATE).edit(); for (n in listOf("▶️ Ensuite", "📋 La suite", "➕ Extensions", "⚠️ Ratables", "🌐 En ligne : à garder pour la fin", "🏆 Le platine", "✅ Gagnés")) e.remove("pli_$n"); val k = getSharedPreferences("etat", Context.MODE_PRIVATE).all.keys.filter { x -> x.startsWith("pli_") && listOf("La suite", "Extensions", "Ratables", "En ligne :", "Le platine", "Gagnés", "Où j'en suis").any { it in x } }; for (x in k) e.remove(x); e.apply(); troP().edit().putBoolean("deplie580", true).apply() }
internal fun MainActivity.buildTrophees() {
    val x = Trophees; val g = jeuTrophees(); val guide = GUIDES_TROPHEES.getValue(g.id); val lu = lus(g.id); val l = lu ?: x.depuisGuide(g.id, faitsMain(g.id)); val relie = jetonsGardes() != null
    x.ouvert?.let { i -> l.firstOrNull { it.id == i } }?.let { t -> buildUnTrophee(g, t, lu == null) { oui -> val f = faitsMain(g.id); troP().edit().putStringSet("m_${g.id}", if (oui) f + t.nomEn else f - t.nomEn).apply(); rebuildKeepScroll() }; return }   // 5.5
    deplierUneFois(); cartePhoto()?.let { content.addView(it) }   // 5.10
    val v = arrayListOf<View>(title("🏆 ${g.nom}"))
    if (lu != null) { val b = l.filter { it.base }; v.add(texte("${l.count { it.acquis }} sur ${l.size}", 26f, ACCENT, true)); if (b.size < l.size) v.add(body("Pour le platine, seul le jeu de base compte : ${b.count { it.acquis }} sur ${b.size}.")) }
    tempsPsn(g.id).let { if (it.isNotEmpty()) v.add(label(it)) }   // 5.11
    v.add(body(guide.resume + (guide.heures?.let { " Platine : $it en tout, d'après des guides." } ?: "")))
    if (!relie) { v.add(body("Compte PlayStation non relié : je ne montre que les trophées à surveiller, que tu coches toi-même. Relié, j'ai la liste complète, en français, avec la rareté.")); if (PsnPresence.etatLien.isNotEmpty()) v.add(texte(PsnPresence.etatLien, 15f, ACCENT, true)); v.addAll(vuesLiaison()) }
    else { if (SondeJeu.expire) { v.add(texte("L'accès au compte a expiré : relie-le de nouveau.", 15f, ACCENT, true)); v.addAll(vuesLiaison()) }
        if (lu == null && troP().contains("lu")) v.add(body("Ce jeu n'est pas dans ta liste PlayStation. Il y apparaît après ton premier lancement.")); v.add(button(if (x.enCours) "Lecture en cours…" else if (lu == null) "Lire mes trophées" else "Relire mes trophées") { lireTrophees() }) }
    if (x.message.isNotEmpty()) v.add(label(x.message)); if (g.id in Quetes.JEUX) v.add(button("📜 Quêtes secondaires — ${avanceQuetes(g.id)}") { ouvrirQuetes(g.id) })   // 5.16
    v.add(button("Un autre jeu") { dialogue().setTitle("Quel jeu ?").setItems(JEUX_REGLAGE.map { j -> "${j.emoji} ${j.nom}" + (lus(j.id)?.let { a -> " — ${a.count { it.acquis }} sur ${a.size}" } ?: "") }.toTypedArray()) { _, i -> x.jeu = JEUX_REGLAGE[i].id; showTab(ONGLET_TROPHEES) }.show() })
    content.addView(card(*v.toTypedArray()))
    carteMatch(g.id)?.let { content.addView(it) }   // 5.23
    cartePosition(g, l, false)?.let { content.addView(it) }   // 5.7
    carteARattraper(g, l)?.let { content.addView(it) }   // 5.14
    if (relie && g.id in Quetes.JEUX) content.addView(carteScan())   // 5.21
    if (relie && lu != null) content.addView(carteSuiviDirect(g.id))   // 5.15
    val reste = x.plan(g.id, l, x.rares); val vise = x.aViser(g.id, l, positionDe(g.id, l)); val trois = reste.filter { it.id != vise?.id }.take(3); val rates = reste.filter { x.raison(g.id, it) == 'R' }
    if (lu != null && reste.isNotEmpty()) content.addView(card(title("▶️ Ensuite").apply { tag = "fixe" }, *trois.flatMap { ligneTrophee(g, it) }.toTypedArray()))
    if (rates.isNotEmpty()) content.addView(card(title("⚠️ Ratables — ${rates.size}"), body("À prendre au bon moment. Garde une sauvegarde séparée avant chacun."), *rates.flatMap { ligneTrophee(g, it) }.toTypedArray()))
    val suite = reste.filter { it !in rates }.let { if (lu != null) it - trois.toSet() else it }
    if (lu != null) content.addView(chipRow(listOf("Du plus facile", "Du plus rare"), if (x.rares) 1 else 0, ACCENT2) { i -> x.rares = i == 1; rebuildKeepScroll() })
    for ((n, t) in listOf("📋 La suite" to suite.filter { x.raison(g.id, it) !in "LP" && it.base }, "➕ Extensions" to suite.filter { x.raison(g.id, it) !in "LP" && !it.base }, "🌐 En ligne : à garder pour la fin" to suite.filter { x.raison(g.id, it) == 'L' }, "🏆 Le platine" to suite.filter { x.raison(g.id, it) == 'P' }))
        if (t.isNotEmpty()) content.addView(card(title("$n — ${t.size}"), *t.flatMap { ligneTrophee(g, it) }.toTypedArray()))
    val faits = l.filter { it.acquis }.sortedBy { if (it.taux < 0f) 101f else it.taux }
    if (faits.isNotEmpty()) content.addView(card(title("✅ Gagnés — ${faits.size}"), body("Les plus rares d'abord."), *faits.flatMap { ligneTrophee(g, it) }.toTypedArray()))
}
