package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 6.5 : retrouver le vrai code d'une touche en plus (G5 ne marchait pas : la manette a 12 codes pour moins de touches, et une réponse au hasard suffisait à en désigner un mauvais).
 * La manette sait s'assigner toute seule : bouton de profil tenu, puis la touche et un bouton en même temps. L'appli compare ses tables avant et après : le code qui a changé est le bon. Puis elle remet l'ancienne action.
 * G2, G3 et G4 sont fixes en mode PlayStation (notice de SCUF) : l'appli ne les propose plus.
 */
internal object RetrouverTouche {
    val FIXES = setOf("VOLM", "MUTE", "VOLP")
    class Change(val profil: Int, val avant: EntreeBouton, val apres: EntreeBouton)
    /** Tout ce qui a changé entre deux lectures (fonction pure, testée). */
    fun changes(avant: List<List<EntreeBouton>>, apres: List<List<EntreeBouton>>): List<Change> = avant.indices.flatMap { p -> val m = apres.getOrNull(p).orEmpty().associateBy { it.entree }; avant[p].mapNotNull { a -> m[a.entree]?.takeIf { it.etat != a.etat || it.sortie != a.sortie }?.let { Change(p, a, it) } } }
    /** Le code de la touche : le seul, parmi les touches en plus, qui fait maintenant [cible] (fonction pure, testée). */
    fun code(l: List<Change>, cible: Int): Int? = l.filter { it.avant.entree >= 0x12 && it.apres.etat == 1 && it.apres.sortie == cible }.map { it.avant.entree }.distinct().singleOrNull()
    /** Un bouton qu'aucune touche en plus ne fait déjà, sinon rien ne changerait (fonction pure, testée). */
    fun cible(tables: List<List<EntreeBouton>>, choix: List<Int>): Int? = choix.firstOrNull { c -> tables.none { t -> t.any { it.entree >= 0x12 && it.sortie == c } } }
    /** Les réglages faits avec l'ancien code passent sur le nouveau, sauf s'il sert déjà (fonction pure, testée). */
    fun deplacer(l: List<RegleL2>, ancien: Int, nouveau: Int): List<RegleL2> = if (ancien == nouveau || l.any { it.palette == nouveau }) l else l.map { if (it.palette == ancien) RegleL2(nouveau, it.action) else it }
}
private fun MainActivity.tables650(): List<List<EntreeBouton>>? { val l = (0..2).map { entreesBoutons(Miroir.remapLu[it]) }; return if (l.any { it == null }) null else l.map { it!! } }

internal fun MainActivity.carteRetrouverTouche(): View? { val l = ScufLayout.SLOTS[scufSection].orEmpty().filter { it.std == null && it.id !in RetrouverTouche.FIXES }; if (l.isEmpty()) return null
    return card(title("🔧 Une touche ne marche pas ?").apply { tag = "fixe" }, body("L'appli a peut-être retenu le mauvais code. La manette peut lui montrer le bon, sans la PS5." + if (scufSection == 2) " Volume et muet ne se changent pas sur PS5." else "").apply { maxLines = 5 }, *l.map { s -> button("Retrouver : ${s.label}") { retrouverTouche(s.id) } }.toTypedArray()) }

private fun MainActivity.retrouverTouche(id: String) { val x = RetrouverTouche
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (PalettesJeu.enCours || ToucheL2.enPlace || getSharedPreferences("etat", Context.MODE_PRIVATE).contains("toucheL2Sale")) { toast("Lâche L2, R2 et le stick droit, attends 2 secondes et recommence"); return }
    val avant = tables650(); if (avant == null) { lireBoutonsDesProfils(); toast("Je lis les touches : réessaie dans 3 secondes"); return }
    val cible = x.cible(avant, listOf("Haut", "Droite", "Bas", "Gauche", "Croix", "Rond", "L1", "R1").mapNotNull { stdCode(it) }); if (cible == null) { toast("Impossible : toutes les actions sont déjà prises"); return }
    val nom = nomSlot(id); PalettesJeu.enCours = true; fun fini() { PalettesJeu.enCours = false }
    dialogue().setTitle("Retrouver : $nom").setMessage("Mets le jeu en pause, puis sur la manette :\n\n1. Garde le bouton de profil appuyé jusqu'à ce que la lumière clignote.\n2. Appuie en même temps sur $nom et sur ${outName(cible)}. La lumière devient blanche.\n3. Appuie une fois sur le bouton de profil pour enregistrer.\n4. Touche « C'est fait ».\n\nL'appli remet ensuite l'ancienne action.").setCancelable(false)
        .setPositiveButton("C'est fait") { _, _ -> toast("Je relis la manette…"); chercher650(id, avant, cible, 0) { fini() } }.setNegativeButton("Annuler") { _, _ -> fini(); lireBoutonsDesProfils() }.show() }

private fun MainActivity.chercher650(id: String, avant: List<List<EntreeBouton>>, cible: Int, essai: Int, fini: () -> Unit) { val x = RetrouverTouche; val nom = nomSlot(id)
    if (!scuf.ready) { fini(); toast("La manette s'est déconnectée : recommence"); return }
    for (p in 0..2) Miroir.remapLu.remove(p); lireBoutonsDesProfils()
    main.postDelayed({ val apres = tables650(); val l = if (apres == null) emptyList() else x.changes(avant, apres); val code = x.code(l, cible)
        if (code == null && essai < 2) { chercher650(id, avant, cible, essai + 1, fini); return@postDelayed }
        // Ce que la manette a changé revient comme avant
        for (c in l) if (c.avant.etat == 1) scuf.send(ScufProtocol.writeRemap(c.profil, c.avant.entree, c.avant.sortie!!)) else if (c.avant.etat == 0) scuf.send(ScufProtocol.writeRemapOff(c.profil, c.avant.entree))
        val ancien = physMap()[id]
        val texte = if (code == null) (if (l.isEmpty()) "Rien n'a changé dans la manette. Vérifie que la lumière clignotait bien, puis qu'elle est devenue blanche, et recommence." else "Plusieurs touches ont changé, je ne peux pas savoir laquelle c'est. Recommence en appuyant seulement sur $nom et ${outName(cible)}.")
            else if (code == ancien) "$nom était déjà la bonne touche pour l'appli. Le problème vient d'ailleurs : envoie le journal."
            else { inNames.remove(code); if (ancien != null) inNames.remove(ancien); saveNames(); garderTouche(id, code); ToucheL2.connues.clear(); if (ancien != null) { val e = getSharedPreferences("etat", Context.MODE_PRIVATE).edit(); for (j in JEUX_REGLAGE) for (g in 0..3) { val r = reglesDuJeu(g, j.id); val n = x.deplacer(r, ancien, code); if (n !== r) e.putString(cleRegles(g, j.id), ToucheL2.ecrireTout(n)) }; e.apply() }
                "Trouvé ✔ $nom est maintenant bien reliée." + (if (ancien != null) " L'appli se trompait de touche. Tes réglages de L2 et R2 sont passés sur la bonne." else "") + "\n\nPour lui donner une action de tous les jours, touche-la sur le dessin." }
        noterJournal("Boutons", "retrouver une touche", "$nom : ancien ${ancien?.let { "%02x".format(it) } ?: "inconnu"}, trouvé ${code?.let { "%02x".format(it) } ?: "rien"}, ${l.size} changement(s) : ${l.joinToString { "P${it.profil + 1} ${"%02x".format(it.avant.entree)}" }}", code != null)
        main.postDelayed({ fini(); lireBoutonsDesProfils(); rebuildKeepScroll() }, 1500L)
        dialogue().setTitle(nom).setMessage(texte).setPositiveButton("OK", null).show() }, 1500L) }
