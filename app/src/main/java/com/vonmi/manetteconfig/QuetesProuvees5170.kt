package com.vonmi.manetteconfig

/*
 * 5.17 : les quêtes qui se cochent toutes seules. Deux preuves : un trophée gagné qui demande ces quêtes, et la suite d'une série déjà faite. Rien n'est deviné d'après le chapitre : une quête secondaire peut avoir été sautée.
 * Les liens trophée → quêtes viennent des étapes déjà relevées pour l'appli (PowerPyx et guides cités dans Etapes550 et Quetes5160).
 */
internal object QuetesProuvees {
    private val HANTISES = listOf("Hauntings: Deathly Curiosity", "Hauntings: Restless Dreams", "Hauntings: From Beyond", "Hauntings: Shadows of Fortune", "Hauntings: Feeling Scared?", "Hauntings: Deadly Playtime")
    private val PANAM = listOf("Riders on the Storm", "With a Little Help From My Friends", "Queen Of The Highway")
    private val JUDY = listOf("Both Sides, Now", "Ex-Factor", "Talkin' 'Bout A Revolution", "Pisces", "Pyramid Song")
    private val RIVER = listOf("I Fought The Law", "The Hunt", "Following the River")
    private val KERRY = listOf("Holdin' On", "Second Conflict", "A Like Supreme", "Rebel! Rebel!", "I Don't Wanna Hear It", "Off the Leash", "Boat Drinks")
    private val KEIRA = listOf("An Invitation from Keira Metz", "A Towerful of Mice", "A Favor for a Friend", "For the Advancement of Learning")
    private val ISHIKAWA = listOf("The Sensei and the Student", "The Past Never Passes", "The Way of the Bow", "Dreams of Conquest", "The Ghost and the Demon Sensei", "The Terror of Otsuna", "Friends in Passing", "Laid to Rest")
    private val MASAKO = listOf("The Headman", "The Husband", "The Traitor", "The Fool", "The Family Man", "The Thief", "The Conspirator", "The Sister Betrayed")
    /** Trophée (nom anglais) → quêtes qu'il prouve (nom anglais, ou « # section » entière). */
    val TROPHEES: Map<String, Map<String, List<String>>> = mapOf(
        "got" to mapOf("The Vengeful Warrior" to MASAKO, "The Unbending Archer" to ISHIKAWA, "The Warrior Monk" to listOf("# Récits de Norio"), "The Headstrong Thief" to listOf("# Récits de Yuna"), "Teller of Tales" to listOf("# Récits mythiques"), "Cooper Clan Cosplayer" to listOf("The Unbreakable Gosaku"),
            "Helping Sword Hand" to listOf("# Izuhara", "# Toyotama", "# Kamiagata", "# Récits de Masako", "# Récits de Sensei Ishikawa", "# Récits de Norio", "# Récits de Yuna", "# Récits de Kenji et de Yuriko")),
        "dav" to mapOf("The Unbound" to listOf("Restless Spirits", "Pinnacle of its Kind"), "The Talons of Vengeance" to listOf("A Slow Poison", "A Time to Kill"), "The Light in the Dark" to listOf("The Cabin in the Blight", "Something's Coming"), "The Supernatural and the Strange" to HANTISES, "A Most Esteemed Purveyor" to listOf("The Black Emporium"),
            "The Soul of a City" to listOf("The Soul of a City"), "Clear Minds and Open Hearts" to listOf("Regrets of the Dread Wolf"), "Bringing Down the Sky" to listOf("Slaying the Fangscorcher", "Kataranda the Stormrider"), "The Storm Quelled" to listOf("Regrets of the Dread Wolf", "The Heart of Corruption", "Restless Spirits", "Pinnacle of its Kind")),
        "cp2077" to mapOf("Life of the Road" to PANAM, "Judy vs Night City" to JUDY, "To Protect and Serve" to RIVER, "To Bad Decisions!" to KERRY, "Bushido and Chill" to listOf("Chippin' In", "Blistering Love")),
        "w3" to mapOf("Friends With Benefits" to KEIRA + "Magic Lamp", "Kingmaker" to listOf("Possession", "The Lord of Undvik", "King's Gambit", "Coronation"), "Assassin of Kings" to listOf("Redania's Most Wanted", "An Eye for an Eye", "A Deadly Plot", "Reason of State"), "Gwent Master" to listOf("High Stakes"), "Card Collector" to listOf("Collect 'Em All"),
            "Woodland Spirit" to listOf("In the Heart of the Woods"), "Fearless Vampire Slayer" to listOf("The Mystery of the Byways Murders"), "The Doppler Effect" to listOf("An Elusive Thief"), "Shrieker" to listOf("Shrieker"), "Ashes to Ashes" to listOf("Doors Slamming Shut"), "Fiend or Foe?" to listOf("Missing Son"), "Brawler" to listOf("Master of the Arena"),
            "Brawl Master" to listOf("Fists of Fury: Velen", "Fists of Fury: Novigrad", "Fists of Fury: Skellige"), "Fast and Furious" to listOf("Races: Crow's Perch", "Race: The Great Erasmus Vegelbud Memorial Derby", "The Heroes' Pursuits: Fayrlund", "The Heroes' Pursuits: Fyresdal", "The Heroes' Pursuits: Kaer Trolde", "The Heroes' Pursuits: For the Goddess' Glory"),
            "A Knight to Remember" to listOf("The Warble of a Smitten Knight"), "Embodiment of the Five Virtues" to listOf("There Can Be Only One"), "The Grapes of Wrath Stomped" to listOf("Wine Wars: Coronata", "Wine Wars: Vermentino")),
        "kcd2" to mapOf("Truce" to listOf("Battle of the Frogs and Mice"), "Henry the Matchmaker" to listOf("Hush, My Darling…"), "Tales of Kuttenberg" to listOf("Rosa's Book")))
    /** Séries : une quête faite prouve toutes celles d'avant. */
    val SUITES: Map<String, List<List<String>>> = mapOf(
        "got" to listOf(MASAKO, ISHIKAWA, listOf("The Last Warrior Monk", "Three Actions, Three Illusions", "Ghosts in the Fog", "The Birth of Suffering", "The Blood Sutra", "The Cause of Suffering", "The End of Suffering", "The Guardian of Tsushima", "This Threefold World"), listOf("The Tale of Yuna", "Silent Death", "The Black Wolf", "Message in Blood"), listOf("Servant of the People", "Nattou and the Sake Seller", "The Delicate Art of Negotiation"), listOf("The Proud Do Not Endure", "The Art of Seeing")),
        "dav" to listOf(HANTISES, listOf("Statuary, Fine Art, and Antaam pt.1", "Statuary, Fine Art, and Antaam pt.2"), listOf("A Shroud Over the Light", "Rituals for the Risen"), listOf("The Demon's Bargain", "Through the Shadows")),
        "cp2077" to listOf(PANAM, JUDY, RIVER, KERRY, listOf("Chippin' In", "Blistering Love"), listOf("The Beast In Me", "The Beast In Me Part 1: City Center", "The Beast In Me Part 2: Badlands", "The Beast In Me Part 3: Santo Domingo", "The Beast In Me Part 4: The Big Race"),
            listOf("Tune Up", "Epistrophy", "Epistrophy: Badlands", "Epistrophy: Coastview", "Epistrophy: The Glen", "Epistrophy: North Oak", "Epistrophy: Northside", "Epistrophy: Rancho Coronado", "Epistrophy: Wellsprings", "Don't Lose Your Mind").let { l -> listOf(l.first(), l.last()) }),
        "w3" to listOf(KEIRA, listOf("Possession", "King's Gambit", "Coronation"), listOf("The Lord of Undvik", "King's Gambit")),
        "kcd2" to listOf(listOf("Materia Prima", "Forbidden Fruit", "Opus Magnum"), listOf("Combat Training 1", "Combat Training 2"), listOf("Melee at the Mill", "More Melee at the Mill"), listOf("Teeth in the Bag", "More Teeth in a Bag")),
        "swo" to listOf(listOf("Shadows of Deceit", "High-Stakes Showdown")))
    private fun k(s: String) = CorrespondanceJeu.normaliser(s)
    /** Clés des quêtes prouvées et pas encore cochées (fonction pure, testée). */
    fun deduire(jeu: String, l: List<Quete>, faites: Set<String>, trophees: List<String>): Set<String> {
        val r = faites.toMutableSet(); val g = trophees.map { k(it) }.toSet(); val toutes = l.map { it.cle }.toSet()
        for ((t, qs) in TROPHEES[jeu].orEmpty()) if (k(t) in g) for (q in qs) if (q.startsWith("# ")) r.addAll(l.filter { it.section == q.substring(2) }.map { it.cle }) else r.add(k(q))
        do { val avant = r.size; for (s in SUITES[jeu].orEmpty()) { val i = s.indexOfLast { k(it) in r }; for (j in 0 until maxOf(i, 0)) r.add(k(s[j])) } } while (r.size > avant)
        return (r - faites).filter { it in toutes }.toSet()
    }
}
