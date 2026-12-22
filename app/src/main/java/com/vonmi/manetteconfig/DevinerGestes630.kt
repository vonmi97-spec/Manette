package com.vonmi.manetteconfig

/*
 * 3.630, 3.631 : la partie de l'IA qui devinait les gestes (tir reconnu tôt, coup rapide annoncé par l'IA, pari sur les écritures) est retirée de tous les jeux, à la demande du joueur :
 * les courbes en place dès le repos ont pris sa suite. Plus de réglage dans les menus, plus de ligne dans le journal.
 * Restent : l'évolution du pack, l'IA figée, l'enregistrement, le coup anticipé d'après la vitesse (il se coupe seul quand il se trompe trop).
 * Le code et ce qu'elle avait appris restent dans l'appli, sans effet, pour pouvoir revenir en arrière.
 */
internal const val DEVINER_GESTES = false
internal fun devinerActif(): Boolean = DEVINER_GESTES
