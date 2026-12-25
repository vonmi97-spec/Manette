package com.vonmi.manetteconfig

import android.content.Context

/**
 * 9.4 : symbioses. Un seul choix règle les deux sticks, L2 et R2 pour la même façon de jouer, jeu par jeu. Rien n'est enregistré à part : une symbiose est reconnue
 * quand ses quatre morceaux sont en place ; changer un stick ou une gâchette à la main la rend « sur mesure ». Départ et retour restent ceux du joueur. Degrés estimés.
 */
internal object Symbiose {
    private fun d(q: Int, m: Int, t: Int, x: Int) = mapOf(25 to q, 50 to m, 75 to t, 98 to x)
    /** Gâchettes, en demi-degrés (1 = 2,5 % de course). Vive : au premier tiers. Souple : à la moitié. Fine : aux deux tiers passés. */
    val VIVE = d(3, 6, 10, 14); val SOUPLE = d(5, 10, 15, 20); val FINE = d(8, 15, 22, 28)
    /** F1 : des pédales, sans nuance par technique : le même pied partout. */
    val PEDALE = d(8, 16, 24, 31); val PEDALE_VIVE = d(6, 13, 20, 27); val PEDALE_PLUIE = d(11, 20, 28, 35)
    private val PEDALES = listOf(PEDALE, PEDALE_VIVE, PEDALE_PLUIE)
    class Accord(val id: String, val nom: String, val aide: String, val gauche: String, val droit: String, val l2: Map<Int, Int>, val r2: Map<Int, Int>) { fun gachette(side: Int) = if (side == 0) l2 else r2 }
    private fun aventure(aide: String = "chaque geste prend le sien") = Accord("complet", "Aventure complète", aide, "auto", "auto", VIVE, SOUPLE)
    val JEUX: Map<String, List<Accord>> = mapOf(
        "fc24" to listOf(Accord("complet", "Match complet", "équilibré partout", "deux", "gestes", SOUPLE, SOUPLE), Accord("attaque", "Attaque rapide", "sprint vif, frappe et feintes rapides", "tir", "rapides", VIVE, VIVE),
            Accord("passes", "Jeu de passes", "sprint dosé, viseur posé, rotations", "passe", "rotations", SOUPLE, FINE)),
        "nba2k26" to listOf(Accord("complet", "Match complet", "le stick droit suit chaque geste", "attaque", "auto", VIVE, SOUPLE), Accord("dribbleur", "Dribbleur", "premier pas et casse-chevilles", "premierpas", "chevilles", VIVE, SOUPLE),
            Accord("tireur", "Tireur extérieur", "petits pas, tir régulier", "placement", "lointain", SOUPLE, SOUPLE), Accord("finisseur", "Finisseur", "pénétration, dunks et layups", "premierpas", "finisseur", VIVE, VIVE)),
        "f1" to listOf(Accord("complet", "Course", "frein et accélérateur dosés", "auto", "auto", PEDALE, PEDALE), Accord("qualif", "Qualification", "direction et pédales plus vives", "vif", "vif", PEDALE_VIVE, PEDALE_VIVE),
            Accord("pluie", "Pluie", "tout en douceur", "doux", "doux", PEDALE_PLUIE, PEDALE_PLUIE)),
        "cp2077" to listOf(aventure(), Accord("tireur", "Tireur", "visée fine, L2 immédiate", "calme", "doux", VIVE, SOUPLE), Accord("melee", "Corps à corps", "tout réagit vite", "vif", "vif", VIVE, VIVE), Accord("discret", "Infiltration", "tout en douceur", "doux", "doux", SOUPLE, SOUPLE)),
        "swo" to listOf(aventure(), Accord("tireur", "Tireuse", "visée fine, L2 immédiate", "calme", "doux", VIVE, SOUPLE), Accord("vaisseau", "Combat spatial", "virages vifs, gaz dosés", "vif", "vif", SOUPLE, SOUPLE), Accord("discret", "Infiltration", "tout en douceur", "doux", "doux", SOUPLE, SOUPLE)),
        "horizon" to listOf(aventure(), Accord("arc", "Archère", "visée très fine, corde dosée", "calme", "doux", VIVE, SOUPLE), Accord("melee", "Mêlée", "tout réagit vite", "vif", "vif", VIVE, VIVE), Accord("discret", "Discrétion", "tout en douceur", "doux", "doux", SOUPLE, SOUPLE)),
        "got" to listOf(aventure(), Accord("sabre", "Sabre", "esquive et parade rapides", "vif", "vif", VIVE, VIVE), Accord("arc", "Archer", "visée très fine, corde dosée", "calme", "doux", VIVE, SOUPLE), Accord("discret", "Infiltration", "tout en douceur", "doux", "doux", SOUPLE, SOUPLE)),
        "w3" to listOf(aventure(), Accord("epee", "Épée", "esquive et parade rapides", "vif", "vif", VIVE, VIVE), Accord("arbalete", "Arbalète et indices", "regard fin", "calme", "doux", VIVE, SOUPLE), Accord("balade", "Exploration", "caméra et marche posées", "calme", "calme", SOUPLE, SOUPLE)),
        "dav" to listOf(aventure(), Accord("melee", "Mêlée", "tout réagit vite", "vif", "vif", VIVE, VIVE), Accord("distance", "Combat à distance", "visée fine, tir chargé dosé", "calme", "doux", VIVE, SOUPLE), Accord("balade", "Exploration", "caméra et marche posées", "calme", "calme", SOUPLE, SOUPLE)),
        "kcd2" to listOf(aventure(), Accord("duel", "Duel", "direction d'attaque et parade rapides", "vif", "vif", VIVE, VIVE), Accord("arc", "Archer", "visée très fine", "calme", "doux", VIVE, SOUPLE), Accord("discret", "Discrétion", "tout en douceur", "doux", "doux", SOUPLE, SOUPLE)))
    const val AUCUNE = "aucun"
    fun de(jeu: String?): List<Accord> = JEUX[jeu].orEmpty()
    fun trouver(jeu: String?, id: String?): Accord? = de(jeu).firstOrNull { it.id == id }
    fun cleG(jeu: String, side: Int): String = "symbioseG_${jeu}_$side"
    /** Nuance de la technique en place : plus loin si elle est précise, plus tôt si elle est vive (fonction pure, testée). */
    fun nuance(m: Map<Int, Int>, objectif: String?): Map<Int, Int> {
        val k = if (m in PEDALES) 1f else when (objectif) { "precis" -> 1.25f; "reactif", "fond" -> 0.75f; else -> 1f }
        if (k == 1f) return m
        var avant = 0
        return m.mapValues { (_, v) -> maxOf(avant + 2, minOf(35, Math.round(v * k))).also { avant = it } }
    }
    fun enPourcent(m: Map<Int, Int>): Map<Int, Int> = m.mapValues { AnglesGachettes.pourcent(it.value) }
    /** La symbiose en place, d'après ses quatre morceaux ; null : sur mesure (fonction pure, testée). */
    fun reconnaitre(jeu: String?, gauche: String?, droit: String?, l2: Accord?, r2: Accord?): Accord? = de(jeu).firstOrNull { it.gauche == gauche && it.droit == droit && l2?.l2 == it.l2 && r2?.r2 == it.r2 }
}

/** Accord dont cette gâchette prend les degrés dans ce jeu ; null : les angles du joueur. */
internal fun MainActivity.accordG(jeu: String?, side: Int): Symbiose.Accord? = jeu?.let { j -> Symbiose.trouver(j, getSharedPreferences("etat", Context.MODE_PRIVATE).getString(Symbiose.cleG(j, side), "complet")) }
internal fun MainActivity.symbiose(): Symbiose.Accord? = jeuADegres()?.let { j -> Symbiose.reconnaitre(j, degresJeu(j, 0)?.id, degresJeu(j, 1)?.id, accordG(j, 0), accordG(j, 1)) }

internal fun MainActivity.poserAccordG(side: Int, id: String) { jeuADegres()?.let { getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString(Symbiose.cleG(it, side), id).apply() } }

internal fun MainActivity.degresGachette(accord: Symbiose.Accord, side: Int, regle: String): Map<Int, Int> =
    Symbiose.nuance(accord.gachette(side), regleGachetteDe(regle, side)?.let { r -> ACTIONS_GACHETTE.firstOrNull { it.id == r.action }?.objectif })

private fun MainActivity.toutEstAucun(j: String) = degresJeu(j, 0) == null && degresJeu(j, 1) == null && accordG(j, 0) == null && accordG(j, 1) == null
internal fun MainActivity.titreSymbiose(): String = "Symbiose : " + (symbiose()?.nom?.lowercase() ?: if (jeuADegres()?.let { toutEstAucun(it) } == true) "aucune" else "sur mesure")
internal fun MainActivity.detailSymbiose(): String = symbiose()?.let { "Sticks, L2 et R2 ensemble : ${it.aide}" } ?: "Touche pour régler les sticks, L2 et R2 ensemble"

internal fun MainActivity.choisirSymbiose() {
    val j = jeuADegres() ?: return; val l = Symbiose.de(j); val actuelle = symbiose()
    dialogue().setTitle("Symbiose : sticks, L2 et R2 ensemble")
        .setSingleChoiceItems((l.map { "${it.nom}\n${it.aide}" } + "Aucune : tes propres angles").toTypedArray(), if (actuelle != null) l.indexOf(actuelle) else if (toutEstAucun(j)) l.size else -1) { d, i ->
            d.dismiss()
            if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
            val a = l.getOrNull(i)
            poserDegres(0, a?.gauche ?: DegresFoot.AUCUN); poserDegres(1, a?.droit ?: DegresFoot.AUCUN)
            for (s in 0..1) poserAccordG(s, a?.id ?: Symbiose.AUCUNE)
            noterJournal("Symbiose", j, a?.nom ?: "aucune", false)
            ecrireCourseGachettes(); toast(titreSymbiose()); rebuildKeepScroll()
        }.setNegativeButton("Fermer", null).show()
}
