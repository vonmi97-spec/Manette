package com.vonmi.manetteconfig

import android.view.View

/*
 * 3.576 : boutons des 3 profils et cache.
 * - Boutons redevenus identiques : le refus gardé en mémoire est effacé et le cache se construit tout seul, sans rallumer la manette.
 * - Bouton changé sur un seul profil alors qu'un cache est prêt : ce cache est retiré, sinon la touche changerait d'action pendant un tir.
 */
internal enum class EffetBoutons { RIEN, RELANCER, RETIRER }

/** Que faire après une lecture des boutons (fonction pure, testée). « autres » : null si pas lu, sinon identique ou non au profil joué. */
internal fun effetBoutons(autres: List<Boolean?>, cachesDifferents: Boolean, refuse: Boolean): EffetBoutons = when {
    cachesDifferents -> EffetBoutons.RETIRER
    refuse && autres.all { it == true } -> EffetBoutons.RELANCER
    else -> EffetBoutons.RIEN
}

private fun identiqueA(src: Int, p: Int): Boolean? {
    val a = Miroir.remapLu[src] ?: return null; val b = Miroir.remapLu[p] ?: return null
    return assignationsIdentiques(a, b)
}

internal fun MainActivity.boutonsRelus() {
    if (PalettesJeu.enCours) return; suivrePalettes(300L)   // 5.47
    if (!scuf.ready || bancActif || miroirActif() || ToucheL2.enPlace || ToucheL2.luPendant) return   // 5.32
    verifierRepos()   // 10.6
    controlerTouches()   // 15.2
    alignerProfils()   // 20.3
    val src = scufProfile
    val differents = listOf(MiroirFond, MiroirOracle, MiroirL2, MiroirR2).filter { m -> m.pret && m.source == src && m.slot?.let { identiqueA(src, it) } == false }
    when (effetBoutons((0..2).filter { it != src }.map { identiqueA(src, it) }, differents.isNotEmpty(), fondImpossiblePour != null || oracleImpossiblePour != null)) {
        EffetBoutons.RETIRER -> for (m in differents) {
            restaurerUn(m, "boutons changés : ils ne sont plus les mêmes que sur le profil ${src + 1}")
            m.etat = "retiré : boutons différents de ceux du profil ${src + 1} ; copie-les sur les autres profils"
            // refus noté : la copie des boutons l'effacera et relancera le cache
            val cle = "$src:${jeuAnticipation()}"; if (m === MiroirFond || m === MiroirL2) fondImpossiblePour = cle else oracleImpossiblePour = cle
        }
        EffetBoutons.RELANCER -> {
            fondImpossiblePour = null; oracleImpossiblePour = null
            noterJournal("Miroir", "boutons identiques sur les 3 profils", "le cache se prépare", false)
            planifierMiroir(2000L)
        }
        EffetBoutons.RIEN -> {}
    }
}

/** Écran Boutons : état des 3 profils et copie. */
internal fun MainActivity.memesBoutonsCard(): View {
    val src = scufProfile
    val autres = (0..2).filter { it != src }
    val etat = autres.joinToString("\n") { p -> "Profil ${p + 1} : " + when (identiqueA(src, p)) { null -> "pas encore lu"; true -> "✔ mêmes boutons que le profil ${src + 1}"; false -> "⚠ boutons différents du profil ${src + 1}" } }
    val v = arrayListOf<View>(title("🔁 Mêmes boutons sur les 3 profils"),
        body("Nécessaire au cache des tirs. Après avoir changé une touche ou une palette, copie-la sur les autres profils.\n\n$etat"))
    for (p in listOf(src) + autres) v.add(button("Copier les boutons du profil ${p + 1} sur les autres") { alignerBoutons(p) })
    return card(*v.toTypedArray())
}
