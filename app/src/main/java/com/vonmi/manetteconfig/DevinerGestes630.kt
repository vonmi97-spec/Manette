package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 3.630 : la partie de l'IA qui devine les gestes (tir reconnu tôt, coup rapide annoncé) est éteinte par défaut, sauf dans NBA 2K26.
 * Journaux du 22/12/2026 : FC 24, 0 tir reconnu tôt et 0 coup rapide juste sur 12 ; NBA 2K26, 19 tirs reconnus tôt pour 2 erreurs (239 ms d'avance), coups rapides justes à 70 % contre 41 % sans elle.
 * Gardés partout : l'évolution du pack, l'IA figée, l'enregistrement. Ce qu'elle a appris n'est pas effacé.
 */
internal fun devinerParDefaut(jeu: String): Boolean = jeu == "nba2k26"

internal fun MainActivity.devinerActif(): Boolean = jeuAnticipation().substringBefore(".").let { getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("deviner_$it", devinerParDefaut(it)) }

internal fun MainActivity.devinerVues(): List<View> {
    val g = JEUX_REGLAGE.firstOrNull { it.id == jeuAnticipation().substringBefore(".") } ?: return listOf(body("Active un jeu pour choisir si l'IA devine tes gestes."))
    val on = devinerActif()
    return listOf(
        switchRow("Deviner mes gestes dans ${g.nom}", on) { c ->
            getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("deviner_${g.id}", c).apply()
            noterJournal("IA", "deviner les gestes", "${g.nom} : ${if (c) "allumé" else "éteint"}", false); rebuildKeepScroll()
        },
        body(if (devinerParDefaut(g.id)) "Dans ce jeu, elle reconnaît une partie des tirs en avance et trie les coups rapides." else "Éteint par défaut : dans ce jeu, les courbes font déjà le travail. L'enregistrement, l'évolution du pack et l'IA figée continuent.")
    )
}
