package com.vonmi.manetteconfig

import android.content.Context

/**
 * 8.9 : préréglages en degrés de FC 24 : tirs et passes (stick gauche), gestes techniques (stick droit) ; les autres jeux gardent leurs angles.
 * La direction visée ne dépend pas de la courbe : elle règle seulement la force du mouvement pour une inclinaison. L'appli ne voit pas les boutons de tir et de passe :
 * le préréglage agit donc pendant tout le match. Valeurs estimées, à juger en jeu. En place avant (calcul sur « Courbe large ») : environ 4°, 11,5°, 19° et 20,5°.
 */
internal object DegresFoot {
    /** Sortie (%) → inclinaison en demi-degrés. */
    class Prereglage(val id: String, val nom: String, val aide: String, val demis: Map<Int, Int>)
    private val GAUCHE = listOf(
        Prereglage("deux", "Tirs et passes", "équilibré", mapOf(25 to 11, 50 to 22, 75 to 32, 98 to 40)),
        Prereglage("tir", "Tirs", "plus vif : visée vite marquée", mapOf(25 to 8, 50 to 18, 75 to 29, 98 to 38)),
        Prereglage("passe", "Passes", "plus doux : viseur de la passe précise", mapOf(25 to 14, 50 to 27, 75 to 37, 98 to 42)))
    /** 9.0 : stick droit. Un geste compte vite au maximum même si le pouce ne va pas jusqu'au bord. */
    private val DROIT = listOf(
        Prereglage("gestes", "Gestes techniques", "équilibré", mapOf(25 to 8, 50 to 18, 75 to 28, 98 to 36)),
        Prereglage("rapides", "Gestes rapides", "coups brefs : crochets, feintes", mapOf(25 to 6, 50 to 14, 75 to 23, 98 to 32)),
        Prereglage("rotations", "Rotations", "roulette, elastico, passement de jambes", mapOf(25 to 10, 50 to 22, 75 to 33, 98 to 41)))
    fun tous(side: Int): List<Prereglage> = if (side == 0) GAUCHE else DROIT
    const val AUCUN = "aucun"
    fun cle(side: Int): String = if (side == 0) "degresFoot" else "degresFootDroit"
    fun trouver(id: String?, side: Int): Prereglage? = tous(side).firstOrNull { it.id == id }
    fun degres(p: Prereglage): String = p.demis.values.joinToString(" · ") { CourseSticks.texteDegres(it) }
    fun concerne(regle: String?): Boolean = regle != null && regle.startsWith("fc24:")
    fun appliquer(courbe: List<Pair<Int, Int>>, p: Prereglage): List<Pair<Int, Int>> = AnglesSticks.deplacer(courbe, p.demis.mapValues { CourseSticks.pourcent(it.value) })
}

internal fun MainActivity.degresFoot(side: Int): DegresFoot.Prereglage? = DegresFoot.trouver(getSharedPreferences("etat", Context.MODE_PRIVATE).getString(DegresFoot.cle(side), DegresFoot.tous(side)[0].id), side)
/** Le préréglage qui agit en ce moment sur ce stick : seulement si FC 24 est le jeu en place. */
internal fun MainActivity.degresFootActif(side: Int): DegresFoot.Prereglage? = if (jeuAnticipation().substringBefore(".") == "fc24") degresFoot(side) else null
internal fun MainActivity.jeuEstFc24(): Boolean = jeuAnticipation().substringBefore(".") == "fc24"

internal fun MainActivity.poserDegresFoot(side: Int, id: String) {
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString(DegresFoot.cle(side), id).apply()
    noterJournal(if (side == 0) "Stick gauche" else "Stick droit", "préréglage FC 24", degresFoot(side)?.nom ?: "aucun", false)
}

internal fun MainActivity.choisirDegresFoot(side: Int) {
    val l = DegresFoot.tous(side); val ids = l.map { it.id } + DegresFoot.AUCUN
    dialogue().setTitle("${if (side == 0) "Stick gauche" else "Stick droit"}, FC 24 : quart, moitié, trois quarts, maximum")
        .setSingleChoiceItems((l.map { "${it.nom} (${it.aide})\n${DegresFoot.degres(it)}" } + "Aucun : tes propres angles").toTypedArray(), ids.indexOf(degresFoot(side)?.id ?: DegresFoot.AUCUN)) { d, i ->
            d.dismiss()
            if (jeuTousEnCours) toast("Patiente : un jeu est en train de se régler") else {
                poserDegresFoot(side, ids[i]); ecrireCourseGachettes()
                toast("${if (side == 0) "Stick gauche" else "Stick droit"} : ${degresFoot(side)?.nom ?: "tes propres angles"}"); rebuildKeepScroll()
            }
        }.setNegativeButton("Fermer", null).show()
}
