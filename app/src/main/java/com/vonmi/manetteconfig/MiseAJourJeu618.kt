package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.618 : après une mise à jour qui change les règles des jeux, le jeu actif est refait tout seul (avant, il gardait ses anciennes règles jusqu'à une réactivation à la main :
 * l'arrêt net de FC 24 n'a pas servi le 22/12). Attend une manette posée. Les choix du jeu (options) sont gardés.
 * À augmenter à chaque version qui change ce que les packs écrivent.
 */
internal const val REGLES_JEUX_VERSION = 629

/** Gâchettes en course courte : temps à 0 avant de croire qu'elles sont lâchées. */
/** 3.619 : 250 ms (100 avant) : 50 rebonds sur 129 passaient encore ; en course longue, un vrai réappui revient presque toujours après 250 ms. */
internal const val ANTI_REBOND_MS = 250L
internal const val COURSE_COURTE_MAX = 40
internal val lacheeDepuis = LongArray(2)
internal var rebondsEvites = 0

/** Lâcher confirmé : tout de suite en course longue, après ANTI_REBOND_MS en course courte (fonction pure, testée). */
internal fun lacherConfirme(courte: Boolean, depuis: Long, maintenant: Long, delai: Long = ANTI_REBOND_MS): Boolean = !courte || (depuis != 0L && maintenant - depuis >= delai)
/**
 * 5.57 : R2 en course très courte, tenue légèrement : la manette ne donne que 3 à 9 sur 255 et retombe souvent à 0 sous le doigt. Mesuré dans FC 24 (24/12, 07:00) : 7 lâchers sur 50 étaient faux, 2 avec 500 ms.
 * Seulement quand cette gâchette change des touches : ailleurs, rien n'est retardé.
 */
internal const val ANTI_REBOND_TOUCHES_MS = 500L
internal fun delaiLacher(changeDesTouches: Boolean) = if (changeDesTouches) ANTI_REBOND_TOUCHES_MS else ANTI_REBOND_MS

internal fun MainActivity.marquerReglesAJour(jeu: String) = getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("reglesVersion_$jeu", REGLES_JEUX_VERSION).apply()

/** Au démarrage : le jeu actif a-t-il des règles d'avant ? Il est refait quand la manette est posée depuis 6 s ; sinon ce sera au prochain démarrage. */
internal fun MainActivity.mettreJeuAJour(essai: Int = 0, calmes: Int = 0) {
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) } ?: return
    if (getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("reglesVersion_${g.id}", 0) == REGLES_JEUX_VERSION) return
    if (essai >= 600) return
    val calme = !jeuTousEnCours && layersReady(avertir = false) && stickAmplitude.all { it < 0.2f } && gachetteTenue.none { it }
    if (!calme || calmes < 3) { main.postDelayed({ mettreJeuAJour(essai + 1, if (calme) calmes + 1 else 0) }, 2000L); return }
    noterJournal("Pack", "mise à jour des règles", "${g.nom} : refait avec les règles de cette version", false)
    toast("${g.nom} : mise à jour des règles…")
    jeuSurTousProfils(g, true)
}
