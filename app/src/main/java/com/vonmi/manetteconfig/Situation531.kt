package com.vonmi.manetteconfig

import android.app.AlertDialog
import android.content.Context

/*
 * 3.531 :
 * 1. Alignement des boutons : copie la table des boutons d'un profil vers les deux autres, seulement avec la commande d'assignation déjà connue
 *    (« ce bouton → cette sortie »). Si une copie demandait de désactiver un bouton ou touchait une touche de clavier, elle est refusée
 *    (format jamais confirmé) ; c'est alors à faire dans l'appli officielle.
 * 2. Changement de pack selon la situation : L2 tenue longtemps → la manette bascule sur le profil du Finisseur ; au relâchement, retour.
 *    Seulement si les boutons des deux profils sont identiques.
 * 3. Timing du tir : le haut de la courbe « à fond » du stick droit est décalé pour que le jeu voie le relâchement un peu plus tard (+) ou plus tôt (−).
 */

/* ---------------- Table des boutons ---------------- */
/** Entrée d'une table : sortie (1), désactivée (0) ou touche de clavier (2, non gérée). */
internal class EntreeBouton(val entree: Int, val etat: Int, val sortie: Int?)

/** Lit les entrées de la réponse 0x19 (fonction pure, testée). Null si le format n'est pas reconnu. */
internal fun entreesBoutons(p: ByteArray?): List<EntreeBouton>? {
    if (p == null || p.size < 9 || (p[0].toInt() and 0xFF) != ScufProtocol.READ_REMAP) return null
    val v = IntArray(p.size) { p[it].toInt() and 0xFF }
    var i = 9; val n = v[8]; val l = ArrayList<EntreeBouton>()
    repeat(n) {
        if (i + 1 >= v.size) return null
        when (v[i + 1]) {
            1 -> { if (i + 2 >= v.size) return null; l.add(EntreeBouton(v[i], 1, v[i + 2])); i += 3 }
            0 -> { l.add(EntreeBouton(v[i], 0, null)); i += 2 }
            2 -> { l.add(EntreeBouton(v[i], 2, null)); i += 6 }
            else -> return null
        }
    }
    return l
}

/** Écritures nécessaires pour donner à « cible » les boutons de « source » : paires (entrée, sortie), ou null si impossible sans la commande de désactivation (fonction pure, testée). */
internal fun copieBoutons(source: List<EntreeBouton>, cible: List<EntreeBouton>): List<Pair<Int, Int>>? {
    val c = cible.associateBy { it.entree }
    val l = ArrayList<Pair<Int, Int>>()
    for (e in source) {
        val t = c[e.entree]
        if (e.etat == 2 || t?.etat == 2) return null
        if (e.etat == 0) { if (t != null && t.etat != 0) return null; continue }
        if (t == null || t.etat != 1 || t.sortie != e.sortie) l.add(e.entree to e.sortie!!)
    }
    return l
}

internal fun MainActivity.alignerBoutons(source: Int) {
    val s = entreesBoutons(Miroir.remapLu[source])
    if (s == null) { toast("Boutons pas encore lus : reconnecte la manette et attends 15 s"); lireBoutonsDesProfils(); return }
    val cibles = (0..2).filter { it != source }
    val plan = cibles.associateWith { c -> entreesBoutons(Miroir.remapLu[c])?.let { copieBoutons(s, it) } }
    val texte = cibles.joinToString("\n") { c ->
        val w = plan[c]
        "Profil ${c + 1} : " + when { Miroir.remapLu[c] == null -> "pas lu"; w == null -> "impossible ici (il faudrait désactiver un bouton) : à faire dans l'appli officielle"; w.isEmpty() -> "déjà identique"; else -> "${w.size} boutons changés" }
    }
    AlertDialog.Builder(this).setTitle("Mêmes boutons que le profil ${source + 1}")
        .setMessage("$texte\n\nLes palettes et boutons des autres profils prendront ceux du profil ${source + 1}. L'appli ne peut pas revenir en arrière toute seule (il faudrait désactiver des boutons) : notez vos réglages actuels si vous voulez les remettre plus tard dans l'appli officielle.")
        .setPositiveButton("Aligner") { _, _ ->
            var n = 0
            for ((c, w) in plan) for ((e, o) in w ?: emptyList()) { scuf.send(ScufProtocol.writeRemap(c, e, o)); n++ }
            noterJournal("Boutons", "boutons alignés sur le profil ${source + 1}", "$n assignations écrites", n > 0)
            toast("$n assignations écrites : relecture…")
            main.postDelayed({ lireBoutonsDesProfils() }, 1500L)
        }.setNegativeButton("Annuler", null).show()
}

/* ---------------- Changement de pack selon la situation ---------------- */
internal object Situation { var actif = false; var source = -1; var cible = -1; var bascules = 0; var refus = "" }

internal fun MainActivity.situationAutorisee(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("situationPack", true)

/** Profil qui porte le pack donné de 2K26, s'il y en a un. */
private fun MainActivity.profilDuPack(pack: String): Int? {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" } ?: return null
    return (0..2).firstOrNull { pr -> jeuReglageActif(g, pr) && packRetenu(p.getString("packJeu_${pr}_${g.id}", null), packParDefaut(pr, g.id), PACKS_JEU.filter { it.jeu == g.id }.map { it.id }) == pack }
}

internal fun MainActivity.situationL2Longue(s: Int) {
    if (s != 0 || Situation.actif || !situationAutorisee() || !scuf.ready || Miroir.actif || bancActif || prechauffeEnCours) return
    val src = scufProfile; if (scufActive != src) return
    val cible = profilDuPack("nbafinisseur") ?: return
    if (cible == src) return
    if (!assignationsIdentiques(Miroir.remapLu[src], Miroir.remapLu[cible])) { Situation.refus = "boutons différents entre le profil ${src + 1} et le profil ${cible + 1}"; return }
    Situation.actif = true; Situation.source = src; Situation.cible = cible; Situation.bascules++
    Miroir.ackAttendus++
    scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, cible), enTete = true)
    main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L)
    noterJournal("Situation", "L2 tenue longtemps : pack Finisseur", "profil ${cible + 1}", true)
    main.postDelayed({ if (Situation.actif && !gachetteTenue[0]) situationFin("sécurité") }, 5000L)
}

internal fun MainActivity.situationFin(raison: String) {
    if (!Situation.actif) return
    Situation.actif = false
    fileAuto.retirerPrioritaires()   // 3.532 : coups notés pendant la bascule : périmés
    passeDroit = true
    Miroir.ackAttendus++
    scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, Situation.source), enTete = true)
    main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L)
    Miroir.retourA = System.currentTimeMillis()
    noterJournal("Situation", raison, "retour sur le profil ${Situation.source + 1}", true)
}

/** Réponse « profil actif » pendant une situation : la bascule de l'appli n'est pas un changement de profil. */
internal fun situationReponse(lu: Int): Boolean = (Situation.actif && lu == Situation.cible) || (!Situation.actif && Situation.cible == lu && System.currentTimeMillis() - Miroir.retourA < 1500L)

internal fun MainActivity.texteSituation(): String =
    "Changement de pack selon la situation : ${if (!situationAutorisee()) "coupé" else if (Situation.refus.isNotEmpty()) "en attente (${Situation.refus})" else "prêt"} · ${Situation.bascules} bascules"

/* ---------------- Timing du tir ---------------- */
internal fun MainActivity.decalageTir(): Int = if (modePrudent()) 0 else getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("decalageTir", 0).coerceIn(-3, 3)

/**
 * Haut de courbe décalé (fonction pure, testée). k > 0 : sortie à 100 % dès (100 − 5k) % d'entrée (le relâchement est vu plus tard) ;
 * k < 0 : les points du haut (sauf le dernier) restent au niveau du point d'avant (le relâchement est vu plus tôt). Jamais décroissante.
 */
internal fun hautDecale(pts: List<Pair<Int, Int>>, k: Int): List<Pair<Int, Int>> {
    if (k == 0) return pts
    val s = pts.sortedBy { it.first }; val seuil = 100 - 5 * kotlin.math.abs(k)
    // plus tôt : les points du haut (sauf le dernier) restent au niveau du point d'avant, la sortie ne monte qu'au dernier segment
    val palier = s.lastOrNull { it.first < seuil }?.second ?: 0
    var prec = 0
    return s.mapIndexed { i, (x, y) ->
        val yy = when { k > 0 && x >= seuil -> 100; k < 0 && x >= seuil && i < s.size - 1 -> minOf(y, palier); else -> y }
        val m = maxOf(yy, prec); prec = m; x to m
    }
}

/* ---------------- 3.532 : direction d'abord pendant le tir maintenu ---------------- */
internal val secteurCourant = intArrayOf(-1, -1)
internal fun MainActivity.directionDabord(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("tirDirectionDabord", true)
/** Règle de la direction tenue au stick droit pendant « à fond » (elle passe avant la règle « à fond ») ; null sinon. */
internal fun MainActivity.directionPendantFond(st: Int): String? {
    if (st != 1 || !directionDabord()) return null
    val d = secteurCourant[st].takeIf { it in 0..3 } ?: return null
    return getSharedPreferences("etat", Context.MODE_PRIVATE).getString("sDir_${scufProfile}_${d}_$st", null)
}
