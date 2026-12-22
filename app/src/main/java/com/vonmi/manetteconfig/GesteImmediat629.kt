package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.629 : FC 24, stick droit : la courbe vive des gestes au repos (inchangée), puis la « lâcher immédiat » dès que le stick est au bord depuis 0,1 s, gardée jusqu'au centre.
 * Avant : geste net après 0,3 s (en place pour 41 % des gestes tenus), rendu dès 80 % de course, donc le jeu revoyait le geste pendant le retour du pouce.
 * Simulé sur 41 gestes tenus (cinq parties, 22/12/2026) : lâcher vu en 19 ms au lieu de 59, début inchangé (30 ms), aucun geste coupé pendant le maintien.
 * Seuils plus près du bord essayés : 9 ms, mais un geste tenu coupé sur 41.
 */
internal object GesteImmediat {
    val JEUX = listOf("fc24")
    const val SEUIL = 0.90f
    const val DELAI_MS = 100L
    @Volatile private var actifs: Set<String> = JEUX.toSet()
    var depuis = 0L; var incline = 0L
    fun lire(pref: (String) -> Boolean) { actifs = JEUX.filter { pref("gesteImmediat_$it") }.toSet() }
    fun actif(jeu: String): Boolean = jeu in actifs
    fun regle(jeu: String): String = "$jeu:tq_gesteimmediat"
    fun poser(depuis: Long, maintenant: Long): Boolean = depuis != 0L && maintenant - depuis >= DELAI_MS
}
/** 30 % de sortie au plus sous 80 % de course, 100 % dès 88 %. */
internal fun lacherImmediat(x: Float): Float = if (x >= 0.88f) 1f else if (x <= 0.80f) { val u = x / 0.80f; 0.30f * u * u * u * u } else 0.30f + 0.70f * (x - 0.80f) / 0.08f

internal fun reglagesGesteImmediat(): List<ReglageStick> = GesteImmediat.JEUX.map { j ->
    ReglageStick(j, 1, GesteImmediat.regle(j).substringAfter(":"), "Technique — Geste immédiat (stick droit tenu à fond)", "reactif", ajuste = -placeObjectif("reactif"), regles = List(3) { GesteImmediat.regle(j) },
        formes = listOf(Curve.LACHER_IMMEDIAT), explicite = true, forme = formeCree("fc24", 1, "fc24postes", "reactif")) }

internal fun MainActivity.gesteImmediatVues(g: JeuReglage): List<View> = listOf(
    switchRow("⚡ Geste immédiat : le stick droit est vu lâché dès que le pouce quitte le bord", GesteImmediat.actif(g.id)) { c -> changerGesteImmediat(g, c) },
    body("Le début des gestes ne change pas. Pendant un geste tenu, garde le stick bien au bord. Éteint : le geste net d'avant.")
)

internal fun MainActivity.changerGesteImmediat(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    p.edit().putBoolean("gesteImmediat_${g.id}", on).apply()
    GesteImmediat.lire { p.getBoolean(it, true) }
    noterJournal("Stick droit", "geste immédiat", "${g.nom} : ${if (on) "allumé" else "coupé"}", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
