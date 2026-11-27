package com.vonmi.manetteconfig

/**
 * Détection guidée : les palettes sont demandées une par une.
 * Après chaque prise en compte, tout doit être relâché avant la suivante
 * (une gâchette peut envoyer à la fois une touche et un axe).
 */
class PaddleDetector(private val keys: List<String>) {
    private var index = 0
    private var waitingRelease = false

    /** Palette attendue, ou null quand la détection est terminée. */
    val current: String? get() = keys.getOrNull(index)

    /** Une touche est enfoncée : renvoie la palette à laquelle l'attribuer, ou null s'il faut l'ignorer. */
    fun accept(): String? {
        if (waitingRelease) return null
        val key = current ?: return null
        waitingRelease = true
        index++
        return key
    }

    fun skip() { if (current != null) index++ }

    fun released() { waitingRelease = false }
}
