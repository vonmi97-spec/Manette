package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.613 : flèche nette. À l'arc, on tient R2 puis on la lâche : c'est le même geste que le tir de NBA 2K26. Pour l'instant dans Horizon seulement.
 * Avant, R2 donnait 100 % dès 5 % de course : la flèche ne partait que doigt presque tout en haut. Avec L2 tenue, le seuil passe vers 26 % de course.
 * Calculé sur 170 appuis longs de R2 dans NBA 2K26 (aucun enregistrement d'Horizon) : lâcher vu 45 ms plus tôt (médiane 96 → environ 50 ms),
 * appui vu environ 45 ms plus tard ; R2 y était tenue vers 64 % de course, et 3 appuis sur 170 n'atteignaient pas 25 %.
 */
internal object FlecheNette {
    val JEUX = setOf("horizon")
    const val REGLAGE = "tq_flechenette"
    @Volatile private var allumes: Set<String> = JEUX
    fun lire(pref: (String) -> Boolean) { allumes = JEUX.filter(pref).toSet() }
    fun active(jeu: String): Boolean = jeu in allumes
    fun cle(jeu: String): String = "$jeu:$REGLAGE"
}

internal fun reglagesFlecheNette(): List<ReglageGachette> = FlecheNette.JEUX.map { j ->
    val soi = FlecheNette.cle(j)
    ReglageGachette(j, 1, FlecheNette.REGLAGE, "Technique — Flèche nette (arc, R2 avec L2 tenue)", "visee", null, ProfilGachette(100, listOf(Curve.FLECHE_NETTE)), true, soi, soi, soi)
}

internal fun MainActivity.flecheNetteVues(g: JeuReglage): List<View> = listOf(
    switchRow("🏹 Flèche nette : la flèche part dès que le doigt remonte", FlecheNette.active(g.id)) { c -> changerFlecheNette(g, c) },
    body("Avec L2 tenue seulement, et R2 en course longue sur la manette (en course courte, éteins-la : la flèche pourrait ne pas partir). Appuie franchement sur R2, garde-la enfoncée pour bander l'arc, puis lâche. R2 seule ne change pas.")
)

internal fun MainActivity.changerFlecheNette(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean("flecheNette_${g.id}", on).apply()
    FlecheNette.lire { p.getBoolean("flecheNette_$it", true) }
    noterJournal("Gâchettes", "flèche nette", "${g.nom} : ${if (on) "allumée" else "coupée"}", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
