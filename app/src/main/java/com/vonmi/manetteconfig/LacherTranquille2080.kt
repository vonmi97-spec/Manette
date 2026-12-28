package com.vonmi.manetteconfig

/**
 * 20.8 : une touche qui reste « appuyée » pour la PS5 (R3 et le Focus, 28/12/2026 : réparer n'y faisait rien, débrancher la débloquait, le son passait toujours).
 * Dans Horizon, L2 vise, R2 bande l'arc et la palette fait R3 tant que R2 est tenue. R2 se lâche pour tirer : la palette, encore sous le doigt, redevenait vide à cet instant, et la manette n'envoyait plus son relâchement.
 * Les touches gardent donc leur action [ATTENTE_MS] après le lâcher de la gâchette : le doigt a le temps de se lever. Un nouvel appui annule l'attente.
 * Dans ces jeux, les palettes ne passent plus par les profils prêts : revenir au profil joué changeait la touche d'un coup, sans attente possible.
 */
internal object LacherTranquille { const val ATTENTE_MS = 500L; val jetons = IntArray(2); var attentes = 0
    /** Jeux où la touche attend (fonction pure, testée). */
    fun agit(jeu: String?) = jeu != null && jeu.substringBefore(".") in ArretNet.AVENTURE }
internal fun MainActivity.toucheL2Lachee(g: Int) { val x = LacherTranquille; if (!x.agit(jeuAnticipation())) { lacherTouches(g); return }
    if (g !in ToucheL2.tenues && 2 !in ToucheL2.tenues) return; val j = ++x.jetons[g]; x.attentes++
    main.postDelayed({ if (j == x.jetons[g] && !gachetteTenue[g]) lacherTouches(g) }, x.ATTENTE_MS) }
