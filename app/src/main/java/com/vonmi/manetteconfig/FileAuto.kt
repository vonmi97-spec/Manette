package com.vonmi.manetteconfig

/** Un changement automatique demandé : une action pour un stick ou une gâchette, avec la raison affichée dans l'historique. */
internal class DemandeAuto(val stick: Boolean, val side: Int, val id: String, val raison: String, val a: Long = System.currentTimeMillis()) {
    fun memeCible(o: DemandeAuto) = stick == o.stick && side == o.side
    val cible: String get() = (if (stick) "s" else "g") + side
}

/*
 * 3.530 : une demande prioritaire (coup, armement, à fond…) peut passer devant une demande ordinaire plus ancienne pour la même cible.
 * Une fois la prioritaire écrite, l'ancienne est périmée (calculée avant) : elle est abandonnée au lieu d'écraser le réglage plus récent.
 */
internal val dernierePrioritaire = HashMap<String, Long>()
/** Fonction pure, testée. */
internal fun demandePerimee(prioritaire: Boolean, demandeA: Long, dernierePrio: Long?): Boolean = !prioritaire && dernierePrio != null && demandeA < dernierePrio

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
        if (derniere != null && derniere.id == d.id) {
            // 3.564 : une demande prioritaire (à fond, coup…) identique à une demande ordinaire en attente n'est plus ignorée : elle passe devant
            if (!estPrioritaire(d.raison) || estPrioritaire(derniere.raison)) return
            file.remove(derniere)
        }
        // 3.501 : les gestes en cours (coup anticipé, armement, rotation anticipée, coup prévu) passent devant les autres changements
        if (estPrioritaire(d.raison)) file.add(0, d) else file.add(d)
        while (file.size > max) {
            var retire = -1
            for (k in file.indices) {
                if ((k + 1 until file.size).any { j -> file[j].memeCible(file[k]) }) { retire = k; break }
            }
            if (retire < 0) break
            file.removeAt(retire)
        }
    }

    /** 3.514 : une demande plus récente vise la même cible (la plus ancienne n'a plus à être écrite). */
    fun aPlusRecent(d: DemandeAuto): Boolean = file.any { it.memeCible(d) }

    /** La première demande en attente, sans la sortir. */
    fun premiere(): DemandeAuto? = file.firstOrNull()

    /** La plus ancienne demande en attente, qui sort de la file. */
    fun prendre(): DemandeAuto? = if (file.isEmpty()) null else file.removeAt(0)
    /** 3.552 : remet une demande en tête de file (elle attend la fin du tir), sauf si une plus récente vise déjà la même cible. */
    fun remettreDevant(d: DemandeAuto) { if (file.none { it.memeCible(d) }) file.add(0, d) }
    /** 3.534 : vide la file (bascule de pack : les demandes visaient l'autre pack). */
    fun vider() { file.clear() }
}


/** Changements qui passent devant la file (fonction pure, testée). */
internal fun estPrioritaire(raison: String): Boolean =
    raison.startsWith("feinte de tir") || raison.startsWith("coup rapide") || raison.startsWith("armement") || raison.startsWith("rotation anticipée") || raison.startsWith("coup prévu") ||
        raison.startsWith("coup anticipé corrigé en vol") || raison.startsWith("rythme") || raison.startsWith("double coup") ||
        raison.startsWith("stick droit à fond") || raison.startsWith("stick droit plus à fond") || raison.startsWith(Centrifuge.RAISON)   // 3.529 : le tir maintenu passe devant
