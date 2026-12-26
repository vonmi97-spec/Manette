package com.vonmi.manetteconfig

// Ce que montre le widget d'accueil. Sans aucune dépendance à Android, pour pouvoir être testé.
// L'appli calcule l'état et l'enregistre ; le widget le relit, même quand l'appli est fermée.

/** Nombre de boutons de jeux dans res/layout/widget_manette.xml (w_jeu0 à w_jeu11). */
internal const val WIDGET_BOUTONS = 12

internal data class EtatWidget(
    /** La manette est connectée à l'appli et ses réglages sont lisibles. */
    val connecte: Boolean,
    /** Profil actif de la manette, de 0 à 2 ; null tant que la manette ne l'a pas donné. */
    val profil: Int?,
    /** Batterie de la manette, de 0 à 100 ; null si inconnue. */
    val batterie: Int?,
    /** Identifiants des jeux réglés par l'appli sur le profil actif. */
    val jeux: List<String>,
    /** Heure de ce dernier changement d'état (millisecondes). */
    val majMs: Long,
) {
    /** Même état sans l'heure : sert à ne mettre le widget à jour que si quelque chose a vraiment changé. */
    fun sansHeure(): EtatWidget = copy(majMs = 0L)

    fun enChaine(): String = listOf(
        if (connecte) "1" else "0",
        profil?.toString() ?: "",
        batterie?.toString() ?: "",
        jeux.joinToString(","),
        majMs.toString(),
    ).joinToString("|")

    /** Titre du widget. */
    fun titre(): String = when {
        !connecte -> "Manette hors ligne"
        profil == null -> "Manette connectée"
        else -> "Profil ${profil + 1} actif"
    }

    /** Batterie, seulement quand la manette est connectée (hors ligne, la valeur serait périmée). */
    fun texteBatterie(): String? = if (connecte && batterie != null) "⚡ $batterie %" else null

    /** Deuxième ligne : jeux réglés sur le profil actif, ou ce qu'on sait de la dernière connexion. [heure] : l'heure de la déconnexion, déjà écrite. */
    fun ligne(heure: String?): String {
        if (!connecte) {
            val depuis = if (heure.isNullOrEmpty()) "" else " · depuis $heure"
            return if (profil == null) "Touche un jeu : l'appli attend la manette" else "Dernier profil : ${profil + 1}$depuis"
        }
        if (profil == null) return "Lecture du profil…"
        val actifs = JEUX_REGLAGE.filter { it.id in jeux }
        return when (actifs.size) {
            0 -> "Aucun jeu réglé sur ce profil"
            1 -> "${actifs[0].emoji} ${actifs[0].nom}"
            else -> actifs.joinToString(" ") { it.emoji } + " · ${actifs.size} jeux"
        }
    }

    companion object {
        val HORS_LIGNE = EtatWidget(false, null, null, emptyList(), 0L)

        /** Relit un état enregistré ; tout ce qui n'est pas exactement au bon format est refusé (null). */
        fun depuisChaine(s: String?): EtatWidget? {
            if (s == null) return null
            val p = s.split("|")
            if (p.size != 5) return null
            val connecte = when (p[0]) { "1" -> true; "0" -> false; else -> return null }
            val profil: Int? = if (p[1].isEmpty()) null else p[1].toIntOrNull()
            if (p[1].isNotEmpty() && (profil == null || profil !in 0..2)) return null
            val batterie: Int? = if (p[2].isEmpty()) null else p[2].toIntOrNull()
            if (p[2].isNotEmpty() && (batterie == null || batterie !in 0..100)) return null
            val jeux = p[3].split(",").filter { it.isNotEmpty() }
            val ms = p[4].toLongOrNull() ?: return null
            return EtatWidget(connecte, profil, batterie, jeux, ms)
        }
    }
}
