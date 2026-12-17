package com.vonmi.manetteconfig

/**
 * Éclairage d'un profil de la manette, au format exact de l'appli officielle (journal Bluetooth du 18/12/2026, 20 trames relevées).
 *
 * Trame d'écriture (code 0x10) : 0, profil, 0, effet, réglages de l'effet, puis (sauf « aucun ») la fin de trame 0x0B suivie des nombres 0 à 10.
 * Réglages relevés pour chaque effet :
 *  - statique : couleur rouge, vert, bleu (3 octets)
 *  - spectre aquarelle et arc-en-ciel : vitesse
 *  - impulsion de couleur : vitesse, 0
 *  - changement de couleur : vitesse, 0 (couleurs automatiques) ou vitesse, 2 puis deux couleurs de 3 octets
 *  - vague arc-en-ciel et horizon : vitesse, sens
 * La vitesse vaut 0 (lente), 1 (moyenne) ou 2 (rapide) ; le sens vaut 0 ou 1.
 */
data class Eclairage(
    val effet: Int,
    val vitesse: Int = 1,
    val direction: Int = 1,
    /** Couleurs en 0xRRGGBB : une pour « statique », deux (ou aucune = automatiques) pour « changement de couleur ». */
    val couleurs: List<Int> = emptyList(),
) {
    /** Les arguments qui suivent le code d'écriture : profil, 0, effet, réglages, fin de trame. */
    fun octets(profil: Int): IntArray {
        val r = mutableListOf(profil, 0, effet)
        when (effet) {
            Eclairages.STATIQUE -> r.addAll(rgb(couleurs.firstOrNull() ?: Eclairages.ROUGE))
            Eclairages.SPECTRE, Eclairages.ARC_EN_CIEL -> r.add(vitesse)
            Eclairages.IMPULSION -> { r.add(vitesse); r.add(0) }
            Eclairages.CHANGEMENT -> {
                r.add(vitesse)
                if (couleurs.size >= 2) {
                    r.add(2); r.addAll(rgb(couleurs[0])); r.addAll(rgb(couleurs[1]))
                } else {
                    r.add(0)
                }
            }
            Eclairages.VAGUE, Eclairages.HORIZON -> { r.add(vitesse); r.add(direction) }
        }
        if (effet != Eclairages.AUCUN) {
            r.add(0x0B)
            for (i in 0..10) r.add(i)
        }
        return r.toIntArray()
    }

    private fun rgb(c: Int): List<Int> = listOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
}

object Eclairages {
    const val AUCUN = 0
    const val STATIQUE = 1
    const val SPECTRE = 2
    const val IMPULSION = 3
    const val CHANGEMENT = 4
    const val ARC_EN_CIEL = 5
    const val VAGUE = 6
    const val HORIZON = 7

    const val ROUGE = 0xFF0000
    const val BLEU = 0x0000FF

    /** Fin de trame constante de toutes les écritures sauf « aucun » : 0x0B puis les nombres 0 à 10. */
    val QUEUE: IntArray = IntArray(12) { if (it == 0) 0x0B else it - 1 }

    /** L'ordre de l'appli officielle. */
    val ORDRE = listOf(HORIZON, SPECTRE, IMPULSION, CHANGEMENT, ARC_EN_CIEL, VAGUE, STATIQUE, AUCUN)

    val VITESSES = listOf("Lente", "Moyenne", "Rapide")

    fun nom(effet: Int): String = when (effet) {
        HORIZON -> "Horizon"
        SPECTRE -> "Spectre aquarelle"
        IMPULSION -> "Impulsion de couleur"
        CHANGEMENT -> "Changement de couleur"
        ARC_EN_CIEL -> "Arc-en-ciel"
        VAGUE -> "Vague arc-en-ciel"
        STATIQUE -> "Statique"
        else -> "Aucun"
    }

    /** Réglages que l'appli officielle envoie au premier choix d'un effet : vitesse moyenne, sens 1, rouge pour le statique. */
    fun parDefaut(effet: Int): Eclairage =
        if (effet == STATIQUE) Eclairage(effet, couleurs = listOf(ROUGE)) else Eclairage(effet)

    fun ecriture(profil: Int, e: Eclairage): ByteArray = ScufProtocol.read(ScufProtocol.WRITE_LIGHTING, *e.octets(profil))

    /** Lecture de l'éclairage d'un profil, comme l'appli officielle : profil, 1, 0. */
    fun lecture(profil: Int): ByteArray = ScufProtocol.read(ScufProtocol.READ_LIGHTING, profil, 1, 0)

    fun identiques(a: Eclairage, b: Eclairage, profil: Int): Boolean = a.octets(profil).contentEquals(b.octets(profil))

    /**
     * Décode la réponse à la lecture : 0x0F, 0, état 0, puis 1, 0, l'effet, ses réglages et la fin de trame.
     * Seule la réponse « Horizon, moyenne, sens 1 » a été relevée ; les autres suivent le format de l'écriture. Null si le format n'est pas reconnu.
     */
    fun depuisLecture(p: ByteArray): Eclairage? {
        val v = IntArray(p.size) { p[it].toInt() and 0xFF }
        if (v.size < 6 || v[0] != ScufProtocol.READ_LIGHTING || v[2] != 0 || v[3] != 1 || v[4] != 0) return null
        val effet = v[5]
        if (effet == AUCUN) return if (v.size == 6 || v.copyOfRange(6, v.size).contentEquals(QUEUE)) Eclairage(AUCUN) else null
        if (effet !in STATIQUE..HORIZON || v.size < 6 + QUEUE.size) return null
        if (!v.copyOfRange(v.size - QUEUE.size, v.size).contentEquals(QUEUE)) return null
        val r = v.copyOfRange(6, v.size - QUEUE.size)
        return when (effet) {
            STATIQUE -> if (r.size == 3) Eclairage(effet, couleurs = listOf((r[0] shl 16) or (r[1] shl 8) or r[2])) else null
            SPECTRE, ARC_EN_CIEL -> if (r.size == 1 && r[0] <= 2) Eclairage(effet, vitesse = r[0]) else null
            IMPULSION -> if (r.size == 2 && r[0] <= 2 && r[1] == 0) Eclairage(effet, vitesse = r[0]) else null
            CHANGEMENT -> when {
                r.size == 2 && r[0] <= 2 && r[1] == 0 -> Eclairage(effet, vitesse = r[0])
                r.size == 8 && r[0] <= 2 && r[1] == 2 -> Eclairage(
                    effet, vitesse = r[0],
                    couleurs = listOf((r[2] shl 16) or (r[3] shl 8) or r[4], (r[5] shl 16) or (r[6] shl 8) or r[7])
                )
                else -> null
            }
            else -> if (r.size == 2 && r[0] <= 2 && r[1] <= 1) Eclairage(effet, vitesse = r[0], direction = r[1]) else null
        }
    }
}
