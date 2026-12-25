package com.vonmi.manetteconfig

import android.content.Context

/**
 * 8.9 : degrés du stick gauche pour les tirs et les passes, dans FC 24 seulement ; les autres jeux gardent leurs angles.
 * La direction visée ne dépend pas de la courbe : elle règle seulement la force du mouvement pour une inclinaison. L'appli ne voit pas les boutons de tir et de passe :
 * le préréglage agit donc pendant tout le match. Valeurs estimées, à juger en jeu. En place avant (calcul sur « Courbe large ») : environ 4°, 11,5°, 19° et 20,5°.
 */
internal object DegresFoot {
    /** Sortie (%) → inclinaison en demi-degrés. */
    class Prereglage(val id: String, val nom: String, val aide: String, val demis: Map<Int, Int>)
    val TOUS = listOf(
        Prereglage("deux", "Tirs et passes", "équilibré", mapOf(25 to 11, 50 to 22, 75 to 32, 98 to 40)),
        Prereglage("tir", "Tirs", "plus vif : visée vite marquée", mapOf(25 to 8, 50 to 18, 75 to 29, 98 to 38)),
        Prereglage("passe", "Passes", "plus doux : viseur de la passe précise", mapOf(25 to 14, 50 to 27, 75 to 37, 98 to 42)))
    const val CLE = "degresFoot"; const val AUCUN = "aucun"
    fun trouver(id: String?): Prereglage? = TOUS.firstOrNull { it.id == id }
    fun degres(p: Prereglage): String = p.demis.values.joinToString(" · ") { CourseSticks.texteDegres(it) }
    fun concerne(regle: String?, side: Int): Boolean = side == 0 && regle != null && regle.startsWith("fc24:")
    fun appliquer(courbe: List<Pair<Int, Int>>, p: Prereglage): List<Pair<Int, Int>> = AnglesSticks.deplacer(courbe, p.demis.mapValues { CourseSticks.pourcent(it.value) })
}

internal fun MainActivity.degresFoot(): DegresFoot.Prereglage? = DegresFoot.trouver(getSharedPreferences("etat", Context.MODE_PRIVATE).getString(DegresFoot.CLE, DegresFoot.TOUS[0].id))
internal fun MainActivity.titreDegresFoot(): String = "Tirs et passes en degrés : " + (degresFoot()?.nom?.lowercase() ?: "aucun")
internal fun MainActivity.detailDegresFoot(): String = degresFoot()?.let { "Stick gauche, FC 24 seulement : ${DegresFoot.degres(it)}" } ?: "Le stick gauche garde ses propres angles"

internal fun MainActivity.choisirDegresFoot() {
    val l = DegresFoot.TOUS; val ids = l.map { it.id } + DegresFoot.AUCUN
    dialogue().setTitle("FC 24 : quart, moitié, trois quarts, maximum")
        .setSingleChoiceItems((l.map { "${it.nom} (${it.aide})\n${DegresFoot.degres(it)}" } + "Aucun : les angles du stick gauche").toTypedArray(), ids.indexOf(degresFoot()?.id ?: DegresFoot.AUCUN)) { d, i ->
            d.dismiss()
            if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
            getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString(DegresFoot.CLE, ids[i]).apply()
            noterJournal("Stick gauche", "degrés FC 24", degresFoot()?.nom ?: "aucun", false)
            ecrireCourseGachettes(); toast(titreDegresFoot()); rebuildKeepScroll()
        }.setNegativeButton("Fermer", null).show()
}
