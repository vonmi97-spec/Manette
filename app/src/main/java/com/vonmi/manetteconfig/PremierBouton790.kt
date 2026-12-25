package com.vonmi.manetteconfig

/** 7.9 : le premier bouton d'une gâchette vaut pour toutes ses palettes. */
internal object PremierBouton {
    /** Les réglages déjà là qui changeraient aussi si la gâchette passait de [tenu] à [nouveau] (0 : aucun premier bouton) ; [choisies] : les touches qu'on est en train de régler (fonction pure, testée). */
    fun touchees(regles: List<RegleL2>, tenu: Int, nouveau: Int, choisies: List<Int>): List<RegleL2> = if (tenu == nouveau) emptyList() else regles.filter { it.palette !in choisies }
    /** Une autre gâchette (0 : L2, 1 : R2) où mettre ce premier bouton sans rien changer d'autre : elle l'a déjà et la touche y est libre, ou elle est vide ; null : aucune (fonction pure, testée). */
    fun ailleurs(g: Int, nouveau: Int, tenus: Map<Int, Int>, nombre: Map<Int, Int>, choisies: List<Int>, prisesL2: Set<Int>, prisesR2: Set<Int>): Int? = listOf(0, 1).filter { it != g }.firstOrNull { k -> val n = nombre[k] ?: 0; val t = tenus[k] ?: 0; val prises = if (k == 0) prisesL2 else prisesR2
        (t == nouveau && choisies.none { it in prises } && n + choisies.size <= ToucheL2.MAX) || (t == 0 && n == 0) }
}
