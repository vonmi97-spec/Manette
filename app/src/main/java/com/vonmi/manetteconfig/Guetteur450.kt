package com.vonmi.manetteconfig

import kotlin.math.abs

/*
 * 4.5 : le guetteur. F1 25 envoie la position de toutes les voitures : l'appli sait si l'une d'elles roule à côté, à gauche ou à droite, et le dit tout de suite,
 * dans l'oreille du bon côté avec un casque. Distances estimées d'après la taille d'une F1 (environ 5,5 m sur 2 m).
 */
internal class Guetteur {
    var gauche = false; private set
    var droite = false; private set
    private val vuDepuis = LongArray(2); private val perduDepuis = LongArray(2); private var annonce = 0; private var libreDepuis = 0L; var inverse = false
    private var actif = false

    /** Place des autres voitures : (devant +, derrière −) et (à droite +, à gauche −), en mètres. Rend une phrase à dire tout de suite, ou null (testée). */
    fun voir(autres: List<Pair<Float, Float>>, vitesse: Int, t: Long): String? {
        if (vitesse < 60) { oublier(); return null }
        for (c in 0..1) { val occupe = if (c == 0) gauche else droite
            val la = autres.any { (av, cote0) -> val cote = if (inverse) -cote0 else cote0; (if (c == 0) cote < 0 else cote > 0) && abs(av) < (if (occupe) 7.5f else 5.8f) && abs(cote) in 1f..(if (occupe) 6f else 4.8f) }
            if (la) { perduDepuis[c] = 0L; if (vuDepuis[c] == 0L) vuDepuis[c] = t; if (!occupe && t - vuDepuis[c] >= 80L) mettre(c, true) }
            else { vuDepuis[c] = 0L; if (perduDepuis[c] == 0L) perduDepuis[c] = t; if (occupe && t - perduDepuis[c] >= 250L) mettre(c, false) } }
        val etat = (if (gauche) 1 else 0) + (if (droite) 2 else 0)
        if (etat != 0) libreDepuis = 0L else if (libreDepuis == 0L) libreDepuis = t
        if (etat == annonce) return null
        if (etat == 0) { if (t - libreDepuis < 350L) return null; annonce = 0; return LIBRE }
        val avant = annonce; annonce = etat
        // De « des deux côtés » à un seul côté : on dit celui qui reste
        return when (etat) { 3 -> DEUX; 1 -> if (avant == 3) "Encore à gauche" else GAUCHE; else -> if (avant == 3) "Encore à droite" else DROITE }
    }
    private fun mettre(c: Int, v: Boolean) { if (c == 0) gauche = v else droite = v }
    fun oublier() { gauche = false; droite = false; annonce = 0; vuDepuis.fill(0L); perduDepuis.fill(0L); libreDepuis = 0L }

    companion object {
        const val GAUCHE = "À gauche"; const val DROITE = "À droite"; const val DEUX = "Des deux côtés"; const val LIBRE = "Libre"
        /** Oreille où parler : −1 gauche, 1 droite, 0 les deux. */
        fun oreille(p: String): Float = when { p.endsWith("gauche", ignoreCase = true) -> -1f; p.endsWith("droite", ignoreCase = true) -> 1f; else -> 0f }
        /** Place d'une voiture vue de la mienne (fonction pure, testée). */
        fun place(dx: Float, dz: Float, avantX: Float, avantZ: Float, droiteX: Float, droiteZ: Float): Pair<Float, Float> = dx * avantX + dz * avantZ to dx * droiteX + dz * droiteZ
    }
}
