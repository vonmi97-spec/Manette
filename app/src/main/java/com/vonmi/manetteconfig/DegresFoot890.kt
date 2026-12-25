package com.vonmi.manetteconfig

import android.content.Context

/**
 * 8.9 : préréglages en degrés de FC 24 : tirs et passes (stick gauche), gestes techniques (stick droit) ; les autres jeux gardent leurs angles.
 * La direction visée ne dépend pas de la courbe : elle règle seulement la force du mouvement pour une inclinaison. L'appli ne voit pas les boutons de tir et de passe :
 * le préréglage agit donc pendant tout le match. Valeurs estimées, à juger en jeu. En place avant (calcul sur « Courbe large ») : environ 4°, 11,5°, 19° et 20,5°.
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
    val JEUX = listOf("fc24", "nba2k26")
    fun tous(jeu: String, side: Int): List<Prereglage> = if (jeu == "nba2k26") (if (side == 0) NBA_GAUCHE else NBA_DROIT) else if (side == 0) GAUCHE else DROIT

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
    fun cle(jeu: String, side: Int): String = if (jeu == "nba2k26") "degresNba_$side" else if (side == 0) "degresFoot" else "degresFootDroit"
    fun trouver(id: String?, jeu: String, side: Int): Prereglage? = tous(jeu, side).firstOrNull { it.id == id }
    fun degres(p: Prereglage): String = if (p.demis.isEmpty()) p.aide else p.demis.values.joinToString(" · ") { CourseSticks.texteDegres(it) }
    /** Jeu à préréglages de cette règle, ou null. */
    fun jeuDe(regle: String?): String? = regle?.takeIf { ":" in it }?.substringBefore(":")?.takeIf { it in JEUX }
    fun appliquer(courbe: List<Pair<Int, Int>>, p: Prereglage): List<Pair<Int, Int>> = AnglesSticks.deplacer(courbe, p.demis.mapValues { CourseSticks.pourcent(it.value) })
}

internal fun MainActivity.degresJeu(jeu: String, side: Int): DegresFoot.Prereglage? = DegresFoot.trouver(getSharedPreferences("etat", Context.MODE_PRIVATE).getString(DegresFoot.cle(jeu, side), DegresFoot.tous(jeu, side)[0].id), jeu, side)
/** Le jeu en place s'il a des préréglages en degrés, sinon null. */
internal fun MainActivity.jeuADegres(): String? = jeuAnticipation().substringBefore(".").takeIf { it in DegresFoot.JEUX }
/** Le préréglage qui agit en ce moment sur ce stick. */
internal fun MainActivity.degresActif(side: Int): DegresFoot.Prereglage? = jeuADegres()?.let { degresJeu(it, side) }

private fun nomJeuDegres(jeu: String) = if (jeu == "nba2k26") "2K26" else "FC 24"
internal fun MainActivity.titreDegres(side: Int): String = jeuADegres()?.let { (if (it == "nba2k26") "🏀" else "⚽") + " Préréglage ${nomJeuDegres(it)} : ${degresJeu(it, side)?.nom ?: "aucun"}" } ?: ""

internal fun MainActivity.poserDegres(side: Int, id: String) {
    val jeu = jeuADegres() ?: return
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString(DegresFoot.cle(jeu, side), id).apply()
    noterJournal(if (side == 0) "Stick gauche" else "Stick droit", "préréglage ${nomJeuDegres(jeu)}", degresJeu(jeu, side)?.nom ?: "aucun", false)
}

internal fun MainActivity.choisirDegres(side: Int) {
    val jeu = jeuADegres() ?: return
    val l = DegresFoot.tous(jeu, side); val ids = l.map { it.id } + DegresFoot.AUCUN; val stick = if (side == 0) "Stick gauche" else "Stick droit"
    dialogue().setTitle("$stick, ${nomJeuDegres(jeu)} : quart, moitié, trois quarts, maximum")
        .setSingleChoiceItems((l.map { if (it.demis.isEmpty()) "${it.nom}\n${it.aide}" else "${it.nom} (${it.aide})\n${DegresFoot.degres(it)}" } + "Aucun : tes propres angles").toTypedArray(), ids.indexOf(degresJeu(jeu, side)?.id ?: DegresFoot.AUCUN)) { d, i ->
            d.dismiss()
            if (jeuTousEnCours) toast("Patiente : un jeu est en train de se régler") else {
                poserDegres(side, ids[i]); ecrireCourseGachettes()
                toast("$stick : ${degresJeu(jeu, side)?.nom ?: "tes propres angles"}"); rebuildKeepScroll()
            }
        }.setNegativeButton("Fermer", null).show()
}
