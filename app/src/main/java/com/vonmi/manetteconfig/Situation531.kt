package com.vonmi.manetteconfig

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

/** Ce qu'il faut écrire sur un profil : actions à poser (entrée, sortie) et touches à éteindre. */
internal class PlanCopie(val poser: List<Pair<Int, Int>>, val eteindre: List<Int>) { val nombre: Int get() = poser.size + eteindre.size }
/** Écritures nécessaires pour donner à « cible » les boutons de « source » ; null si une touche de clavier est en jeu (fonction pure, testée). 5.36 : une touche éteinte se copie aussi, avec la même commande que « Ne rien mettre » sur le dessin, puis la table est relue. */
internal fun copieBoutons(source: List<EntreeBouton>, cible: List<EntreeBouton>): PlanCopie? {
    val c = cible.associateBy { it.entree }; val l = ArrayList<Pair<Int, Int>>(); val off = ArrayList<Int>()
    for (e in source) { val t = c[e.entree]
        if (e.etat == 2 || t?.etat == 2) return null
        if (e.etat == 0) { if (t != null && t.etat != 0) off.add(e.entree) } else if (t == null || t.etat != 1 || t.sortie != e.sortie) l.add(e.entree to e.sortie!!) }
    return PlanCopie(l, off)
}

internal fun MainActivity.alignerBoutons(source: Int) {
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); if (ToucheL2.enPlace || p.contains("toucheL2Sale") || p.contains("identTouches")) { toast("Lâche L2, attends 3 secondes et recommence"); return }
    val s = entreesBoutons(Miroir.remapLu[source]); val cibles = (0..2).filter { it != source }
    if (s == null || cibles.any { entreesBoutons(Miroir.remapLu[it]) == null }) { toast(texteLecture()); lireBoutonsDesProfils(); return }
    val plan = cibles.associateWith { c -> copieBoutons(s, entreesBoutons(Miroir.remapLu[c])!!) }
    fun nom(code: Int) = physMap().entries.firstOrNull { it.value == code }?.let { nomSlot(it.key) } ?: inName(code).removePrefix("Bouton ")
    val texte = cibles.joinToString("\n") { c -> val w = plan[c]; "Profil ${c + 1} : " + when { w == null -> "une touche de clavier bloque la copie, retire-la dans l'appli SCUF"; w.nombre == 0 -> "déjà identique"; else -> "${w.nombre} touche${if (w.nombre > 1) "s" else ""} à changer" + if (w.eteindre.isEmpty()) "" else ", dont ${w.eteindre.joinToString(", ") { nom(it) }} à désactiver" } }
    if (plan.values.all { it == null || it.nombre == 0 }) { dialogue().setTitle("Rien à copier").setMessage(texte).setPositiveButton("OK", null).show(); return }
    dialogue().setTitle("Copier les touches du profil ${source + 1}").setMessage("$texte\n\nLes touches des autres profils seront remplacées.")
        .setPositiveButton("Copier") { _, _ ->
            for ((c, w) in plan) { for ((e, o) in w?.poser.orEmpty()) scuf.send(ScufProtocol.writeRemap(c, e, o)); for (e in w?.eteindre.orEmpty()) scuf.send(ScufProtocol.writeRemapOff(c, e)) }
            if (source != scufProfile) oublierVoulues(); toast("Copie en cours…"); for (c in cibles) Miroir.remapLu.remove(c); main.postDelayed({ lireBoutonsDesProfils() }, 1500L); main.postDelayed({ verifierCopie(source) }, 4000L)
        }.setNegativeButton("Annuler", null).show()
}
/** Relecture : ce qui est vraiment dans la manette. */
private fun MainActivity.verifierCopie(source: Int) {
    val s = entreesBoutons(Miroir.remapLu[source]); val rates = (0..2).filter { it != source }.filter { c -> val t = entreesBoutons(Miroir.remapLu[c]); s == null || t == null || copieBoutons(s, t)?.nombre != 0 }
    noterJournal("Boutons", "touches du profil ${source + 1} copiées", if (rates.isEmpty()) "vérifié : les 3 profils sont identiques" else "pas confirmé sur : ${rates.joinToString(", ") { "profil ${it + 1}" }}\n${texteBoutonsBruts()}", rates.isEmpty())
    if (rates.isEmpty()) toast("Les 3 profils ont les mêmes touches ✔") else dialogue().setTitle("Copie incomplète").setMessage("${rates.joinToString(", ") { "Profil ${it + 1}" }} : la manette n'a pas tout pris. Réessaie ; si ça recommence, envoie-moi le journal.").setPositiveButton("OK", null).show()
    rebuildKeepScroll()
}

/* 3.563 : « le pack qui suit votre jeu » est retiré (coupé par vous, aucune bascule dans vos journaux). */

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
    if (st == 1 && tirAPartEnCours()) return TirAPart.REGLE   // 15.7
    if (st != 1 || !directionDabord()) return null
    if (ArretNet.regle(jeuAnticipation().substringBefore("."), 1) != null) return null   // 3.617 : à fond, la double courbe vaut pour toutes les directions
    val d = secteurCourant[st].takeIf { it in 0..3 } ?: return null
    return regleDirectionTir(getSharedPreferences("etat", Context.MODE_PRIVATE), scufProfile, d, st)
}
