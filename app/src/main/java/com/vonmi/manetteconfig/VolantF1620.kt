package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.620 : F1, le volant en trois zones dans UNE courbe : ligne droite fine au centre, virage progressif, épingle ample au bord.
 * Avant, la courbe changeait selon les gâchettes : lâcher R2 à mi-course du stick faisait passer la direction de 19 à 75 % sans bouger le pouce
 * (courbe de chicane), et la courbe de base passait de 30 à 74 % entre 60 et 70 % de course. Calculé sur les courbes, pas mesuré en jeu.
 * Une seule courbe : rien n'est écrit pendant un virage, donc rien ne peut faire bouger la voiture. Sur piste mouillée, la courbe de pluie reste.
 */
internal object VolantF1 {
    @Volatile var actif = true
    const val PREF = "tripleCourbe_f1"
    const val TECHNIQUE = "tq_volant"
    const val REGLAGE = "tq_volant__complet"
    const val TECHNIQUE_PLUIE = "tq_volantpluie"   // 3.625
    const val REGLAGE_PLUIE = "tq_volantpluie__complet"
    /** Technique de base du volant, ou null si elle ne remplace rien (fonction pure, testée). */
    fun technique(jeu: String, element: Int, pluie: Boolean): String? = if (jeu == "f1" && element == 0 && actif) (if (pluie) TECHNIQUE_PLUIE else TECHNIQUE) else null
}

/** Trois zones raccordées sans saut ni cassure (Hermite) : 9 % de braquage au quart de la course, 58 % aux trois quarts, 100 % au bord. */
internal fun volantTroisZones(x: Float): Float {
    fun zone(a: Float, b: Float, ya: Float, yb: Float, pa: Float, pb: Float): Float {
        val d = b - a; val t = (x - a) / d
        return ya * (1f + 2f * t) * (1f - t) * (1f - t) + yb * t * t * (3f - 2f * t) + d * (pa * t * (1f - t) * (1f - t) + pb * t * t * (t - 1f))
    }
    return when {
        x <= 0f -> 0f
        x >= 1f -> 1f
        x <= 0.25f -> zone(0f, 0.25f, 0f, 0.09f, 0.35f, 0.5f)
        x <= 0.75f -> zone(0.25f, 0.75f, 0.09f, 0.58f, 0.5f, 1.45f)
        else -> zone(0.75f, 1f, 0.58f, 1f, 1.45f, 1.75f)
    }
}

internal fun reglagesVolantF1(): List<ReglageStick> = listOf(ReglageStick("f1", 0, VolantF1.REGLAGE, "Technique — Volant en trois zones : ligne droite, virage, épingle", "precis",
    ajuste = -placeObjectif("precis"), formes = listOf(Curve.VOLANT), explicite = true, forme = formeCree("f1", 0, "complet", "precis")),
    ReglageStick("f1", 0, VolantF1.REGLAGE_PLUIE, "Technique — Volant sous la pluie : doux, dès le début", "precis",
        ajuste = -placeObjectif("precis"), formes = listOf(Curve.VOLANT_PLUIE), explicite = true, forme = formeCree("f1", 0, "complet", "precis")))

internal fun MainActivity.volantF1Vues(g: JeuReglage): List<View> = listOf(
    switchRow("3️⃣ Volant en trois zones : ligne droite, virage, épingle", VolantF1.actif) { c -> changerVolantF1(g, c) },
    body("Une seule courbe, sans saut : fine au centre, progressive au milieu, ample au bord. Rien ne change pendant un virage. Éteint : une courbe par situation, comme avant. Sur piste mouillée, la même idée en plus doux.")
)

internal fun MainActivity.changerVolantF1(g: JeuReglage, on: Boolean) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean(VolantF1.PREF, on).apply()
    VolantF1.actif = on
    noterJournal("F1", "volant en trois zones", if (on) "allumé" else "coupé : une courbe par situation", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
