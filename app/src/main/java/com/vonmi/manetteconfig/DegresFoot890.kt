package com.vonmi.manetteconfig

import android.content.Context

/**
 * 8.9 : préréglages en degrés, par jeu et par stick (FC 24 d'abord, 2K26 en 9.1, les huit autres en 9.2).
 * La direction visée ne dépend pas de la courbe : elle règle seulement la force du mouvement pour une inclinaison. L'appli ne voit pas les boutons de tir et de passe :
 * un préréglage choisi agit donc tout le temps. Valeurs estimées, à juger en jeu. En place avant (calcul sur « Courbe large ») : environ 4°, 11,5°, 19° et 20,5°.
 */
internal object DegresFoot {
    /** Sortie (%) → inclinaison en demi-degrés. */
    class Prereglage(val id: String, val nom: String, val aide: String, val demis: Map<Int, Int>)   // demis vide : automatique, d'après la technique en place
    private val GAUCHE = listOf(
        Prereglage("deux", "Tirs et passes", "équilibré", mapOf(25 to 11, 50 to 22, 75 to 32, 98 to 40)),
        Prereglage("tir", "Tirs", "plus vif : visée vite marquée", mapOf(25 to 8, 50 to 18, 75 to 29, 98 to 38)),
        Prereglage("passe", "Passes", "plus doux : viseur de la passe précise", mapOf(25 to 14, 50 to 27, 75 to 37, 98 to 42)))
    /** 9.0 : stick droit. Un geste compte vite au maximum même si le pouce ne va pas jusqu'au bord. */
    private val DROIT = listOf(
        Prereglage("gestes", "Gestes techniques", "équilibré", mapOf(25 to 8, 50 to 18, 75 to 28, 98 to 36)),
        Prereglage("rapides", "Gestes rapides", "coups brefs : crochets, feintes", mapOf(25 to 6, 50 to 14, 75 to 23, 98 to 32)),
        Prereglage("rotations", "Rotations", "roulette, elastico, passement de jambes", mapOf(25 to 10, 50 to 22, 75 to 33, 98 to 41)))
    /** 9.1 : NBA 2K26. Stick gauche : le déplacement. */
    private val NBA_GAUCHE = listOf(
        Prereglage("attaque", "Attaque", "équilibré : course et placement", mapOf(25 to 11, 50 to 22, 75 to 32, 98 to 40)),
        Prereglage("premierpas", "Premier pas", "plus vif : passer son défenseur", mapOf(25 to 8, 50 to 18, 75 to 28, 98 to 37)),
        Prereglage("placement", "Défense et placement", "plus doux : petits pas", mapOf(25 to 14, 50 to 26, 75 to 36, 98 to 42)))
    val LOINTAIN = Prereglage("lointain", "Tir lointain", "régulier : même geste à chaque tir", mapOf(25 to 11, 50 to 22, 75 to 33, 98 to 41))
    val MI = Prereglage("mi", "Tir mi-distance", "un peu plus vif", mapOf(25 to 9, 50 to 20, 75 to 30, 98 to 38))
    val FINISSEUR = Prereglage("finisseur", "Finisseur au panier", "vif : dunks et layups", mapOf(25 to 8, 50 to 17, 75 to 26, 98 to 34))
    val CHEVILLES = Prereglage("chevilles", "Casseur de chevilles", "très vif : dribbles et feintes", mapOf(25 to 6, 50 to 14, 75 to 23, 98 to 32))
    private val NBA_DROIT = listOf(Prereglage("auto", "Automatique", "chaque geste prend le sien", emptyMap()), LOINTAIN, MI, FINISSEUR, CHEVILLES)
    /** 9.2 : les huit autres jeux. Une sorte de geste par classe de technique : précis, équilibré, vif ; « Automatique » suit la technique en place. */
    class Trio(val precis: Prereglage, val equilibre: Prereglage, val reactif: Prereglage?)
    private fun d(q: Int, m: Int, t: Int, x: Int) = mapOf(25 to q, 50 to m, 75 to t, 98 to x)
    private fun marche(doux: String, calme: String = "Exploration", vif: String = "Esquive et combat") = Trio(
        Prereglage("doux", doux, "plus doux : avancer lentement", d(15, 27, 37, 42)), Prereglage("calme", calme, "équilibré", d(11, 22, 32, 40)), Prereglage("vif", vif, "plus vif : réagir vite", d(8, 18, 28, 36)))
    /** [arc] : visée encore plus fine que pour un fusil. */
    private fun regard(visee: String, vif: String, arc: Boolean) = Trio(
        Prereglage("doux", visee, "très fin au centre", if (arc) d(18, 31, 39, 43) else d(17, 30, 38, 43)), Prereglage("calme", "Caméra", "équilibré", d(12, 24, 34, 41)), Prereglage("vif", vif, "plus vif : suivre et se retourner", d(10, 19, 28, 36)))
    private val AUTRES: Map<String, Pair<Trio, Trio>> = mapOf(
        "f1" to (Trio(Prereglage("doux", "Virages", "doux : trajectoire fine", d(14, 26, 36, 43)), Prereglage("calme", "Ligne droite", "presque droit", d(12, 23, 34, 42)), Prereglage("vif", "Chicane et dépassement", "plus vif", d(10, 20, 31, 40)))
            to Trio(Prereglage("doux", "Caméra lente", "plus doux", d(15, 27, 37, 42)), Prereglage("calme", "Caméra", "équilibré", d(12, 24, 34, 41)), Prereglage("vif", "Rapports", "vif : le rapport passe tout de suite", d(7, 16, 26, 34)))),
        "cp2077" to (marche("Discrétion et moto", "Exploration et voiture") to regard("Visée", "Corps à corps", false)),
        "swo" to (marche("Discrétion et escalade", "Exploration et speeder") to regard("Visée au blaster", "Combat spatial", false)),
        "horizon" to (marche("Discrétion et escalade", "Exploration et monture") to regard("Visée à l'arc", "Mêlée", true)),
        "got" to (marche("Infiltration et grappin", "Exploration et cheval") to regard("Arc et duel", "Combat au sabre", true)),
        "w3" to (marche("Saut et escalade", "Exploration et Ablette") to regard("Arbalète et indices", "Combat", false)),
        "dav" to (marche("Saut et passages étroits") to regard("Visée à distance", "Combat", true)),
        "kcd2" to (marche("Discrétion et crochetage", "Exploration et cheval") to regard("Arc et arbalète", "Direction d'attaque", true)),
        "wolong" to (marche("Approche discrète et visée") to regard("Visée à distance", "Combat et cible", true)),
        "banishers" to (marche("Escalade et visée") to regard("Fusil et indices", "Combat", false)))
    val JEUX = listOf("fc24", "nba2k26") + AUTRES.keys
    /**
     * 10.0 : « Mon pouce », stick gauche, calculé sur ses enregistrements (22 au 25/12/2026), jeu par jeu : FC 24 190 min, Dragon Age 223, NBA 2K26 environ 75.
     * Le maximum est la course au-dessus de laquelle il reste 95 % du temps quand il pousse à fond (87, 82, 84 %) ; la force monte moins vite entre ses quartiles de dosage
     * (58 à 72, 61 à 72, 49 à 69 %).
     */
    val POUCE: Map<String, Prereglage> = mapOf("fc24" to d(11, 23, 37, 40), "nba2k26" to d(14, 21, 34, 38), "dav" to d(12, 21, 35, 39)).mapValues { Prereglage("pouce", "Mon pouce", "calculé sur tes parties", it.value) }
    fun tous(jeu: String, side: Int): List<Prereglage> = listOfNotNull(if (side == 0) pouce(jeu) else null) + listes(jeu, side) + reguliers(jeu, side)
    /**
     * 13.7 : « régulier ». Hauteur et fermeté s'additionnent et laissaient un à-coup juste avant le maximum. Le point des trois quarts se place au milieu entre la moitié et le maximum ; départ, moitié et maximum ne bougent pas.
     * Calculé sur ses parties de Dragon Age (190 min) avec ses réglages, chaque moitié à part : 9 à 13 % de variation en moins là où il dose. Dans FC 24 et NBA 2K26, 0 à 5 % avec ses préréglages : pas ajouté.
     */
    const val REG = "_reg"
    fun regulier(id: String) = id.endsWith(REG)
    fun lisser(d: Map<Int, Int>): Map<Int, Int> { if (d.size != 4) return d; val m = d.getValue(50); val x = d.getValue(98); return d + (75 to maxOf(m + 3, minOf(x - 3, (m + x + 1) / 2))) }
    fun estPouce(id: String?) = id == "pouce" || id == "pouce$REG"
    private fun reguliers(jeu: String, side: Int): List<Prereglage> = if (jeu != "dav") emptyList() else if (side == 1) listOf(Prereglage("auto$REG", "Automatique régulier", "chaque geste prend le sien, sans à-coup avant le maximum", emptyMap()))
        else listOfNotNull(pouce(jeu)?.let { Prereglage("pouce$REG", "Mon pouce régulier", "sans à-coup avant le maximum", it.demis) })
    /** 10.1 : les degrés calculés dans le téléphone et acceptés passent avant ceux de la 10.0. */
    fun pouce(jeu: String): Prereglage? = MonPouce.sticks[jeu]?.let { Prereglage("pouce", "Mon pouce", "calculé sur tes parties", it) } ?: POUCE[jeu]
    private fun listes(jeu: String, side: Int): List<Prereglage> = when (jeu) {
        "fc24" -> if (side == 0) GAUCHE else DROIT
        "nba2k26" -> if (side == 0) NBA_GAUCHE else NBA_DROIT
        else -> AUTRES[jeu]?.let { if (side == 0) it.first else it.second }?.let { listOfNotNull(Prereglage("auto", "Automatique", "chaque geste prend le sien", emptyMap()), it.precis, it.equilibre, it.reactif) }.orEmpty()
    }
    /** Automatique dans ces huit jeux : d'après la classe de la technique. Null : la visée stabilisée garde sa courbe, déjà plus fine (fonction pure, testée). */
    fun pourClasse(jeu: String, side: Int, regle: String, classe: String?): Prereglage? {
        if ("stabilisee" in regle) return null
        val t = AUTRES[jeu]?.let { if (side == 0) it.first else it.second } ?: return null
        return when (classe) { "precis" -> t.precis; "reactif" -> t.reactif ?: t.equilibre; else -> t.equilibre }
    }

    private val AU_LOIN = setOf("tir_logo", "tir_apresspasse", "tir_coindecoupe", "tir_arcenciel", "tir_arcencielplus", "tir_lob", "tir_ultraprecis", "tir_rythme", "tir_timing", "tir_signature", "tir_lancerfranc", "tir_hopshot")
    private val AU_PANIER = listOf("tir_layup", "tir_dunk", "tir_eurostep", "tir_hopstep", "tir_flotteur", "tir_doublepas", "tir_berceau", "tir_spin", "tir_reverse", "tir_mainfaible", "tir_alleyoop", "tir_claquette", "tir_crochet", "tir_scoop", "tir_stepthrough", "tir_brasroule", "tir_feintebras", "tir_pardessous")
    private val FEINTES = listOf("tir_pumpfake", "tir_jabstep", "tir_hesitation", "tir_feintepasse", "tir_doublefeinte", "tir_feinteposte", "tir_prep", "tir_petitspas")
    /** Automatique : le préréglage du stick droit d'après la technique en place dans 2K26 (fonction pure, testée). L'appli ne connaît pas la distance au panier : seulement la technique. */
    fun pourTechnique(regle: String): Prereglage {
        val t = regle.substringAfter(":").substringBefore("__")
        return when {
            t.startsWith("nba_") || FEINTES.any { t.startsWith(it) } -> CHEVILLES
            t in AU_LOIN -> LOINTAIN
            t != "tir_spinfade" && AU_PANIER.any { t.startsWith(it) } -> FINISSEUR
            else -> MI
        }
    }
    const val AUCUN = "aucun"
    fun cle(jeu: String, side: Int): String = if (jeu == "nba2k26") "degresNba_$side" else if (jeu != "fc24") "degres_${jeu}_$side" else if (side == 0) "degresFoot" else "degresFootDroit"
    fun trouver(id: String?, jeu: String, side: Int): Prereglage? = tous(jeu, side).firstOrNull { it.id == id }
    fun degres(p: Prereglage): String = if (p.demis.isEmpty()) p.aide else p.demis.values.joinToString(" · ") { CourseSticks.texteDegres(it) }
    /** 9.9 : la courbe d'or (départ rapide) et les quarts de cercle gardent leur courbe : le préréglage les effaçait depuis la 8.9 (fonction pure, testée). */
    fun gardeSaCourbe(regle: String?): Boolean = regle != null && jeuDe(regle) != null && regle.substringAfter(":").substringBefore("__").let { it == "tq_or" || it.startsWith("tq_quart") }
    /** Jeu à préréglages de cette règle, ou null. */
    fun jeuDe(regle: String?): String? = regle?.takeIf { ":" in it }?.substringBefore(":")?.takeIf { it in JEUX }
    fun appliquer(p: Prereglage, baisse: Int = 0, altitude: Int = Altitude.NORMALE): List<Pair<Int, Int>> = AnglesSticks.parAngles(MonPouce.avancer(p.demis, baisse).mapValues { CourseSticks.pourcent(it.value) }, altitude)
}

/** 11.0 : adapté à la hauteur du stick monté. */
internal fun MainActivity.degresJeu(jeu: String, side: Int): DegresFoot.Prereglage? = degresBrut(jeu, side)?.let { HauteurSticks.regler(it, jeu, side) }
internal fun MainActivity.degresBrut(jeu: String, side: Int): DegresFoot.Prereglage? = DegresFoot.trouver(getSharedPreferences("etat", Context.MODE_PRIVATE).getString(DegresFoot.cle(jeu, side), DegresFoot.tous(jeu, side)[0].id), jeu, side)
/** Le jeu en place s'il a des préréglages en degrés, sinon null. */
internal fun MainActivity.jeuADegres(): String? = jeuAnticipation().substringBefore(".").takeIf { it in DegresFoot.JEUX }
/** Le préréglage qui agit en ce moment sur ce stick. */
internal fun MainActivity.degresActif(side: Int): DegresFoot.Prereglage? = jeuADegres()?.let { degresJeu(it, side) }

private fun nomJeuDegres(jeu: String) = when (jeu) { "nba2k26" -> "2K26"; "fc24" -> "FC 24"; else -> JEUX_REGLAGE.firstOrNull { it.id == jeu }?.nom ?: jeu }
internal fun MainActivity.titreDegres(side: Int): String = jeuADegres()?.let { "${JEUX_REGLAGE.firstOrNull { g -> g.id == it }?.emoji ?: "🎮"} Préréglage : ${degresJeu(it, side)?.nom ?: "aucun"}" } ?: ""

internal fun MainActivity.poserDegres(side: Int, id: String) {
    val jeu = jeuADegres() ?: return
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString(DegresFoot.cle(jeu, side), id).apply()
    noterJournal(if (side == 0) "Stick gauche" else "Stick droit", "préréglage ${nomJeuDegres(jeu)}", degresJeu(jeu, side)?.nom ?: "aucun", false)
}

internal fun MainActivity.choisirDegres(side: Int) {
    val jeu = jeuADegres() ?: return
    val l = DegresFoot.tous(jeu, side).map { HauteurSticks.regler(it, jeu, side) }; val ids = l.map { it.id } + DegresFoot.AUCUN; val stick = if (side == 0) "Stick gauche" else "Stick droit"
    dialogue().setTitle("$stick, ${nomJeuDegres(jeu)} : quart, moitié, 3/4, maximum")
        .setSingleChoiceItems((l.map { if (it.demis.isEmpty()) "${it.nom}\n${it.aide}" else "${it.nom} (${it.aide})\n${DegresFoot.degres(it)}" } + "Aucun : tes propres angles").toTypedArray(), ids.indexOf(degresJeu(jeu, side)?.id ?: DegresFoot.AUCUN)) { d, i ->
            d.dismiss()
            if (jeuTousEnCours) toast("Patiente : un jeu est en train de se régler") else {
                poserDegres(side, ids[i]); ecrireCourseGachettes()
                toast("$stick : ${degresJeu(jeu, side)?.nom ?: "tes propres angles"}"); rebuildKeepScroll()
            }
        }.setNegativeButton("Fermer", null).show()
}

/** Le préréglage à écrire pour la technique en place ; null : la courbe reste telle quelle. */
internal fun MainActivity.degresPourRegle(jeu: String, side: Int, regle: String): DegresFoot.Prereglage? {
    val p = degresJeu(jeu, side) ?: return null
    if (side == 0 && VolantAPart.est(regle)) return degresVolantAPart(jeu, VolantAPart.niveau)   // 15.9
    if (regle == TirAPart.REGLE) degresTirAPart(TirAPart.niveau)?.let { return it }   // 15.7
    Visee.pour(side, jeu, regle)?.let { n -> return degresBrutPourRegle(jeu, side, regle)?.let { HauteurSticks.regler(it, jeu, side, DegresFoot.regulier(p.id), n) } }   // 15.4
    return if (p.demis.isNotEmpty()) p else (if (jeu == "nba2k26") DegresFoot.pourTechnique(regle) else DegresFoot.pourClasse(jeu, side, regle, regleStickDe(regle, side)?.action))?.let { HauteurSticks.regler(it, jeu, side, DegresFoot.regulier(p.id)) }
}
/** Automatique, en clair : les préréglages entre lesquels l'appli choisit. */
internal fun MainActivity.resumeAuto(side: Int): String = jeuADegres()?.let { DegresFoot.tous(it, side).filter { p -> p.demis.isNotEmpty() }.joinToString(", ") { p -> p.nom.lowercase() } + ", selon le geste" } ?: ""
