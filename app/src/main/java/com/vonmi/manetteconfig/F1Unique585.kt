package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.585 : F1, un seul pack « Tout en un » (Attaque, Sec, Pluie et Sans aides réunis). L'appli ne voit ni la météo ni les aides du jeu :
 * « Piste mouillée » et « Sans ABS ni antipatinage » sont donc deux interrupteurs du pack, et non plus deux packs.
 */
internal object EtatF1 {
    /** Piste mouillée : les techniques de pluie remplacent celles du sec. Copie de la préférence « f1Pluie », lue au démarrage. */
    @Volatile var pluie = false
}

/** Nom sous lequel les techniques d'un pack sont cherchées : « pluie » pour F1 sur piste mouillée, sinon le pack lui-même. */
internal fun variantePack(jeuId: String, pack: String?, pluie: Boolean = EtatF1.pluie): String? = if (jeuId == "f1" && pack != null && pluie) "pluie" else pack

internal fun MainActivity.sansAidesF1(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("f1SansAides", false)

/** Au démarrage, avant que les anciens choix de pack soient oubliés : l'ancien pack « Sans aides » choisi allume son interrupteur. */
internal fun MainActivity.lireEtatF1() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (!p.contains("f1SansAides")) p.edit().putBoolean("f1SansAides", (0..2).any { p.getString("packJeu_${it}_f1", null) == "sansassist" }).apply()
    EtatF1.pluie = p.getBoolean("f1Pluie", false)
    ArretNet.lire { p.getBoolean(it, true) }   // 3.615
    TripleCourbe.lire { p.getBoolean(it, true) }   // 3.619
    GesteImmediat.lire { p.getBoolean(it, true) }   // 3.629
    DoubleLarge.lire { p.getBoolean(it, true) }   // 3.628
    DoubleLarge.perso = DoubleLarge.JEUX.mapNotNull { j -> DoubleLarge.lirePerso(p.getString("doublePerso_$j", null))?.let { j to it } }.toMap()   // 4.3
    DepartOr.lire { p.getInt(it, DepartOr.RAPIDE) }   // 4.8
    lireMonPouce()   // 10.1
    lireHauteurs()   // 10.9
    lireFermete(); lireFermeteG(); lireRebondG(); lireLatitude(); lireLongitude(); lireAltitude()   // 12.1, 12.4
    PackSimple.lire { p.getBoolean(it, true) }   // 3.626
    TripleCamera.lire { p.getBoolean(it, true) }   // 3.623
    PedalesF1.actif = p.getBoolean(PedalesF1.PREF, true)   // 3.624
    VolantF1.actif = p.getBoolean(VolantF1.PREF, true)   // 3.620
    FlecheNette.lire { p.getBoolean("flecheNette_$it", true) }   // 3.613
}

internal fun MainActivity.changerPluieF1(g: JeuReglage, pluie: Boolean) {
    if (EtatF1.pluie == pluie) return
    EtatF1.pluie = pluie
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("f1Pluie", pluie).apply()
    noterJournal("F1", if (pluie) "piste mouillée" else "piste sèche", "techniques réécrites", true)
    toast(if (pluie) "F1 : piste mouillée" else "F1 : piste sèche")
    if (jeuReglageActif(g, scufProfile)) jeuReglageAvecPack(g, packChoisi(g))
}

internal fun MainActivity.reglagesF1Vues(g: JeuReglage): List<View> {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val aides = sansAidesF1()
    return listOf<View>(
        switchRow("🌧️ Piste mouillée", EtatF1.pluie) { c -> changerPluieF1(g, c); rebuildKeepScroll() },
        body("Direction, frein et accélérateur prennent les techniques de pluie, plus douces. Avancé, Labo, « Le jeu vous parle » le fait seul d'après tes pneus."),
        switchRow("Pluie ou sec au stick droit (gauche = pluie, droite = sec)", prefs.getBoolean("raccourciF1", false)) { c ->
            prefs.edit().putBoolean("raccourciF1", c).apply(); setStreams(modeFor(currentTab))
        },
        body("Tiens le stick droit à gauche ou à droite 0,6 s, puis ramène-le au centre. Le haut et le bas (rapports) ne changent rien."),
        switchRow("Sans ABS ni antipatinage", aides) { c -> prefs.edit().putBoolean("f1SansAides", c).apply(); appliquerFreinF1(g); rebuildKeepScroll() },
        body("À allumer si ces aides sont coupées dans le jeu : le frein garde un plafond pour ne pas bloquer les roues.")
    ) + (if (aides) plafondFreinVues(g) else emptyList())
}
