package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 4.8 : la courbe d'or (stick gauche, NBA 2K26 et FC 24). Elle transforme un départ moyen du joueur en ses meilleurs départs : le profil des 10 % les plus rapides,
 * calculé sur ses parties du 22/12/2026 (541 départs dans NBA, 57 dans FC 24).
 *   départs rapides : la courbe large reste en place pour doser ; si le pouce passe de 10 à 40 % de course en 0,1 s ou moins, la courbe d'or arrive pendant la poussée.
 *     Simulé : pleine vitesse en 124 ms au lieu de 216 (NBA), 162 au lieu de 230 (FC 24) ; environ 2 dosages par minute pris pour un départ dans NBA.
 *   tout le temps : la courbe d'or remplace la courbe large ; pleine vitesse en 112 ms, mais il ne reste que 40 % de course pour doser (56 % dans FC 24).
 */
internal object DepartOr {
    val JEUX = listOf("nba2k26", "fc24")
    const val ETEINT = 0; const val RAPIDE = 1; const val TOUJOURS = 2
    const val DEBUT = 0.10f; const val PASSE = 0.40f; const val PASSE_MS = 100L; const val RENDU = 0.75f; const val RENDU_MS = 250L
    @Volatile private var modes: Map<String, Int> = JEUX.associateWith { RAPIDE }
    fun lire(pref: (String) -> Int) { modes = JEUX.associateWith { pref("departOr_$it").coerceIn(0, 2) } }
    /** Seulement avec la double courbe élargie : c'est elle qui sert à doser. */
    fun mode(jeu: String): Int = if (DoubleLarge.large(jeu)) modes[jeu] ?: ETEINT else ETEINT
    fun cle(jeu: String) = "$jeu:tq_or"
    fun courbe(jeu: String): Curve = if (jeu == "fc24") Curve.DEPART_OR_FC24 else Curve.DEPART_OR_NBA

    private var avantA = 0f; private var avantT = 0L; private var debutA = 0L; private var lent = 0L; var lances = 0; var demande = 0L
    fun oublier() { avantA = 0f; avantT = 0L; debutA = 0L; lent = 0L }

    /** Une position du stick gauche. 1 : départ rapide, mettre l'or ; −1 : rendre la courbe large ; 0 : rien. [enPlace] : l'or est posé (testée). */
    fun voir(a: Float, t: Long, enPlace: Boolean): Int {
        val pa = avantA; val pt = avantT; avantA = a; avantT = t
        if (a < DEBUT) { debutA = 0L; lent = 0L; return if (enPlace) -1 else 0 }
        if (pa < DEBUT) { val d = t - pt; debutA = if (d in 1..60 && a > pa) t - (d * (a - DEBUT) / (a - pa)).toLong() else t }
        if (enPlace) { if (a < RENDU) { if (lent == 0L) lent = t } else lent = 0L; return if (lent != 0L && t - lent >= RENDU_MS) -1 else 0 }
        lent = 0L
        if (a < PASSE || debutA == 0L) return 0
        val vite = t - debutA <= PASSE_MS; debutA = 0L   // jugé une seule fois par poussée
        return if (vite) 1 else 0
    }
}
internal val COURBE_OR_NBA = CourbeParPoints(0f to 0f, 0.05f to 0.033f, 0.1f to 0.106f, 0.15f to 0.251f, 0.2f to 0.309f, 0.3f to 0.394f, 0.4f to 0.476f, 0.5f to 0.593f, 0.6f to 0.834f, 0.7f to 0.993f, 1f to 1f)
internal val COURBE_OR_FC24 = CourbeParPoints(0f to 0f, 0.05f to 0.033f, 0.1f to 0.106f, 0.15f to 0.25f, 0.2f to 0.285f, 0.3f to 0.343f, 0.4f to 0.409f, 0.5f to 0.515f, 0.6f to 0.593f, 0.7f to 0.861f, 0.8f to 0.995f, 1f to 1f)

internal fun reglagesDepartOr(): List<ReglageStick> = DepartOr.JEUX.map { j ->
    val base = reglagesDoubleLarge().first { "$j:${it.id}" == DoubleLarge.base(j) && it.jeu == j }
    ReglageStick(j, 0, "tq_or", "Technique — Courbe d'or (départ rapide)", base.base, ajuste = base.ajuste, regles = List(3) { DepartOr.cle(j) }, formes = listOf(DepartOr.courbe(j)), explicite = true, forme = base.forme)
}

/** À chaque position reçue, après le suivi des sticks. */
internal fun MainActivity.suiviDepartOr(a: Float) {
    val jeu = jeuAnticipation().substringBefore(".")
    if (DepartOr.mode(jeu) != DepartOr.RAPIDE || modePrudent() || !scuf.ready || jeuTousEnCours || bancActif) { DepartOr.oublier(); return }
    val t = System.currentTimeMillis(); val pose = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_0", null)
    val s = DepartOr.voir(a, t, pose == DepartOr.cle(jeu))
    if (s == 0 || stickAFond[0]) return
    if (s == 1) { if (pose != DoubleLarge.base(jeu) || regleEncoreTenue(0) != null) return; DepartOr.lances++; DepartOr.demande = t; demanderStick(0, DepartOr.cle(jeu), "départ rapide") }
    else if (t - DepartOr.demande >= 200L) { DepartOr.demande = t; demanderStick(0, TripleCourbe.base(jeu), "départ fini : courbe large") }
}

internal fun MainActivity.departOrVues(g: JeuReglage): List<View> {
    val m = DepartOr.mode(g.id)
    return listOf(label("✨ Courbe d'or : tes meilleurs départs"), chipRow(listOf("Éteinte", "Départs rapides", "Tout le temps"), m, ACCENT2) { i -> changerDepartOr(g, i) },
        body(when (m) { DepartOr.RAPIDE -> "Tu pousses doucement : tu doses comme avant. Tu pousses d'un coup : la courbe d'or te lance."
            DepartOr.TOUJOURS -> "Départs les plus vifs, mais marcher et doser devient plus difficile."
            else -> "Seulement la courbe large et l'arrêt net." }))
}

internal fun MainActivity.changerDepartOr(g: JeuReglage, mode: Int) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return }
    val actif = jeuReglageActif(g, scufProfile)
    if (actif && !scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); p.edit().putInt("departOr_${g.id}", mode).apply()
    DepartOr.lire { p.getInt(it, DepartOr.RAPIDE) }; oublierTramesPretes()
    noterJournal("Stick gauche", "courbe d'or", "${g.nom} : ${listOf("éteinte", "départs rapides", "tout le temps")[mode]}", false)
    if (actif) jeuReglageAvecPack(g, packChoisi(g))
    rebuildKeepScroll()
}
