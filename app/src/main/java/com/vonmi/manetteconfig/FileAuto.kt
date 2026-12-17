package com.vonmi.manetteconfig

/** Un changement automatique demandé : une action pour un stick ou une gâchette, avec la raison affichée dans l'historique. */
internal class DemandeAuto(val stick: Boolean, val side: Int, val id: String, val raison: String) {
    fun memeCible(o: DemandeAuto) = stick == o.stick && side == o.side
}

/**
 * File d'attente des changements automatiques : rien n'est écrasé, les changements partent dans l'ordre où ils sont demandés.
 * Deux exceptions pour que la manette ne prenne pas de retard : une demande identique à la dernière en attente pour la même cible est ignorée,
 * et au-delà de [max] demandes en attente, les plus anciennes qui ont une demande plus récente pour la même cible sont retirées.
 * La dernière demande de chaque cible reste toujours dans la file.
 */
internal class FileDemandesAuto(private val max: Int = 8) {
    private val file = ArrayList<DemandeAuto>()

    val taille: Int get() = file.size

    fun estVide(): Boolean = file.isEmpty()

    fun ajouter(d: DemandeAuto) {
        val derniere = file.lastOrNull { it.memeCible(d) }
        if (derniere != null && derniere.id == d.id) return
        file.add(d)
        while (file.size > max) {
            var retire = -1
            for (k in file.indices) {
                if ((k + 1 until file.size).any { j -> file[j].memeCible(file[k]) }) { retire = k; break }
            }
            if (retire < 0) break
            file.removeAt(retire)
        }
    }

    /** La plus ancienne demande en attente, qui sort de la file. */
    fun prendre(): DemandeAuto? = if (file.isEmpty()) null else file.removeAt(0)
}
