package com.vonmi.manetteconfig

import java.util.Locale

/**
 * Une couleur par famille de sections, pour s'y repérer d'un coup d'œil : le titre de la carte et sa barre sur le côté prennent la couleur de leur famille.
 * Chaque couleur reste lisible sur le fond des cartes (contraste d'au moins 4,5, voir CouleursSectionsTest).
 */
internal object CouleursSections {
    /** Sticks : courbes, zones mortes, sensibilité, lissage. */
    const val STICKS = 0xFF5AA9FF.toInt()
    /** Gâchettes : course et actions. */
    const val GACHETTES = 0xFFFF8A1F.toInt()
    /** Jeux : préréglages, packs, options des jeux. */
    const val JEUX = 0xFF4CD08B.toInt()
    /** Compte PlayStation et détection du jeu. */
    const val PLAYSTATION = 0xFFB38CFF.toInt()
    /** Boutons : assignation des touches et noms. */
    const val BOUTONS = 0xFFFFD25A.toInt()
    /** Éclairage de la manette. */
    const val ECLAIRAGE = 0xFFFF6FA8.toInt()
    /** Profil : sauvegarde, modes actifs, notification. */
    const val PROFIL = 0xFF3FD0D0.toInt()
    /** Changements automatiques (« Quand je… passe à »). */
    const val AUTOMATIQUE = 0xFFB8E04A.toInt()
    /** Sécurité, erreurs et réparations. */
    const val ALERTE = 0xFFFF6B6B.toInt()
    /** Technique : diagnostic, journal, connexion, affichage, à propos. */
    const val TECHNIQUE = 0xFF9AA7B8.toInt()

    /** Couleur de la famille d'une section d'après son titre (l'ordre des tests compte : le premier mot-clé trouvé décide). */
    fun pour(titre: String): Int {
        val t = titre.lowercase(Locale.ROOT)
        return when {
            "sécurité" in t || "erreur" in t || "réparer" in t -> ALERTE
            "playstation" in t || "détection" in t -> PLAYSTATION
            "éclairage" in t -> ECLAIRAGE
            "automatique" in t || "règle" in t -> AUTOMATIQUE
            "assignation" in t || "touche" in t || "bouton" in t || "noms" in t -> BOUTONS
            "jeu" in t || "pack" in t || "neutraliser" in t -> JEUX
            "gâchette" in t || "course" in t -> GACHETTES
            "stick" in t || "zones" in t || "sensibilité" in t || "lissage" in t || "courbe" in t -> STICKS
            "profil" in t || "sauvegarde" in t || "notification" in t || "modes actifs" in t -> PROFIL
            else -> TECHNIQUE
        }
    }
}
