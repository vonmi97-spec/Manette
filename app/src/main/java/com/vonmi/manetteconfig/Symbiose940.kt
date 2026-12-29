package com.vonmi.manetteconfig

import android.content.Context

/**
 * 9.4 : symbioses. Un seul choix règle les deux sticks, L2 et R2 pour la même façon de jouer, jeu par jeu. Rien n'est enregistré à part : une symbiose est reconnue
 * quand ses quatre morceaux sont en place ; changer un stick ou une gâchette à la main la rend « sur mesure ». 9.5 : départ et retour en font partie, et la course courte de L2 et R2 a sa propre courbe. Degrés estimés.
 */
internal object Symbiose {
    private fun d(q: Int, m: Int, t: Int, x: Int) = mapOf(25 to q, 50 to m, 75 to t, 98 to x)
    /** Gâchettes, en demi-degrés (1 = 2,5 % de course). Vive : au premier tiers. Souple : à la moitié. Fine : aux deux tiers passés. */
    val VIVE = d(3, 6, 10, 14); val SOUPLE = d(5, 10, 15, 20); val FINE = d(8, 15, 22, 28)
    /** F1 : des pédales, sans nuance par technique : le même pied partout. */
    val PEDALE = d(8, 16, 24, 31); val PEDALE_VIVE = d(6, 13, 20, 27); val PEDALE_PLUIE = d(11, 20, 28, 35)
    private val PEDALES = listOf(PEDALE, PEDALE_VIVE, PEDALE_PLUIE)
    class Accord(val id: String, val nom: String, val aide: String, val gauche: String, val droit: String, val l2: Map<Int, Int>, val r2: Map<Int, Int>) { fun gachette(side: Int) = if (side == 0) l2 else r2 }
    private val VIFS = setOf("tir", "premierpas", "vif", "rapides", "chevilles", "finisseur"); private val DOUX = setOf("passe", "placement", "doux", "rotations", "lointain")
    /** 9.5 : départ et retour de chaque élément (0 stick gauche, 1 stick droit, 2 L2, 3 R2), en demi-degrés ; 0 : celui du jeu. */
    fun depart(jeu: String, a: Accord, i: Int): Int = if (i < 2) (if (jeu == "f1") 0 else if ((if (i == 0) a.gauche else a.droit) in VIFS) 3 else 2) else if (a.gachette(i - 2) == VIVE) 0 else 1
    fun retour(a: Accord, i: Int): Int = if (i < 2) (if (i == 0) a.gauche else a.droit).let { if (it in VIFS) 35 else if (it in DOUX) 30 else 32 } else if (i == 2) 0 else when (a.r2) { VIVE -> 15; SOUPLE -> 13; else -> 12 }

    /**
     * 9.5 : course courte (interrupteur au dos). À fond, L2 n'envoie que 14 à 22 sur 255 et R2 8 à 14 (journaux du 22 au 25/12/2026) : tout doit tenir dans les 3 à 5 premiers %.
     * R2 est au maximum dès 3 %, L2 dès 5 % au plus tard : toujours atteints (fonction pure, testée).
     */
    fun courbeCourte(side: Int, m: Map<Int, Int>, objectif: String?): List<Pair<Int, Int>> {
        val debut = when {
            m == VIVE || m == PEDALE_VIVE || objectif == "reactif" || objectif == "fond" -> listOf(60, 100)
            m == SOUPLE -> if (side == 0) listOf(30, 60, 85, 100) else listOf(40, 75, 100)
            else -> if (side == 0) listOf(20, 45, 70, 85, 100) else listOf(25, 60, 100)
        }
        val n = debut.size; val reste = 10 - n
        return listOf(0 to 0) + debut.mapIndexed { k, y -> k + 1 to y } + (1..reste).map { k -> n + (100 - n) * k / reste to 100 }
    }
    private fun aventure(aide: String = "chaque geste prend le sien", gauche: String = "auto") = Accord("complet", "Aventure complète", aide, gauche, "auto", VIVE, SOUPLE)
    val JEUX: Map<String, List<Accord>> = mapOf(
        "fc24" to listOf(Accord("complet", "Match complet", "équilibré partout", "pouce", "gestes", SOUPLE, SOUPLE), Accord("attaque", "Attaque rapide", "sprint vif, frappe et feintes rapides", "tir", "rapides", VIVE, VIVE),
            Accord("passes", "Jeu de passes", "sprint dosé, viseur posé, rotations", "passe", "rotations", SOUPLE, FINE)),
        "nba2k26" to listOf(Accord("complet", "Match complet", "le stick droit suit chaque geste", "pouce", "auto", VIVE, SOUPLE), Accord("dribbleur", "Dribbleur", "premier pas et casse-chevilles", "premierpas", "chevilles", VIVE, SOUPLE),
            Accord("tireur", "Tireur extérieur", "petits pas, tir régulier", "placement", "lointain", SOUPLE, SOUPLE), Accord("finisseur", "Finisseur", "pénétration, dunks et layups", "premierpas", "finisseur", VIVE, VIVE)),
        "f1" to listOf(Accord("complet", "Course", "frein et accélérateur dosés", "auto", "auto", PEDALE, PEDALE), Accord("qualif", "Qualification", "direction et pédales plus vives", "vif", "vif", PEDALE_VIVE, PEDALE_VIVE),
            Accord("pluie", "Pluie", "tout en douceur", "doux", "doux", PEDALE_PLUIE, PEDALE_PLUIE)),
        "cp2077" to listOf(aventure(), Accord("tireur", "Tireur", "visée fine, L2 immédiate", "calme", "doux", VIVE, SOUPLE), Accord("melee", "Corps à corps", "tout réagit vite", "vif", "vif", VIVE, VIVE), Accord("discret", "Infiltration", "tout en douceur", "doux", "doux", SOUPLE, SOUPLE)),
        "swo" to listOf(aventure(), Accord("tireur", "Tireuse", "visée fine, L2 immédiate", "calme", "doux", VIVE, SOUPLE), Accord("vaisseau", "Combat spatial", "virages vifs, gaz dosés", "vif", "vif", SOUPLE, SOUPLE), Accord("discret", "Infiltration", "tout en douceur", "doux", "doux", SOUPLE, SOUPLE)),
        "horizon" to listOf(aventure(), Accord("arc", "Archère", "visée très fine, corde dosée", "calme", "doux", VIVE, SOUPLE), Accord("melee", "Mêlée", "tout réagit vite", "vif", "vif", VIVE, VIVE), Accord("discret", "Discrétion", "tout en douceur", "doux", "doux", SOUPLE, SOUPLE)),
        "got" to listOf(aventure(), Accord("sabre", "Sabre", "esquive et parade rapides", "vif", "vif", VIVE, VIVE), Accord("arc", "Archer", "visée très fine, corde dosée", "calme", "doux", VIVE, SOUPLE), Accord("discret", "Infiltration", "tout en douceur", "doux", "doux", SOUPLE, SOUPLE)),
        "w3" to listOf(aventure(), Accord("epee", "Épée", "esquive et parade rapides", "vif", "vif", VIVE, VIVE), Accord("arbalete", "Arbalète et indices", "regard fin", "calme", "doux", VIVE, SOUPLE), Accord("balade", "Exploration", "caméra et marche posées", "calme", "calme", SOUPLE, SOUPLE)),
        "dav" to listOf(aventure("ton pouce à gauche, le stick droit suit chaque geste", "pouce"), Accord("regulier", "Aventure régulière", "comme la première, sans à-coup avant le maximum : plus facile à doser", "pouce_reg", "auto_reg", VIVE, SOUPLE), Accord("melee", "Mêlée", "tout réagit vite", "vif", "vif", VIVE, VIVE), Accord("distance", "Combat à distance", "visée fine, tir chargé dosé", "calme", "doux", VIVE, SOUPLE), Accord("balade", "Exploration", "caméra et marche posées", "calme", "calme", SOUPLE, SOUPLE)),
        "kcd2" to listOf(aventure(), Accord("duel", "Duel", "direction d'attaque et parade rapides", "vif", "vif", VIVE, VIVE), Accord("arc", "Archer", "visée très fine", "calme", "doux", VIVE, SOUPLE), Accord("discret", "Discrétion", "tout en douceur", "doux", "doux", SOUPLE, SOUPLE)),
        "wolong" to listOf(aventure(), Accord("duel", "Duel", "déplacement et caméra rapides, sorts immédiats", "vif", "vif", VIVE, VIVE), Accord("sorts", "Sorcier", "déplacement posé, sorts immédiats", "calme", "vif", VIVE, VIVE), Accord("arc", "Tireur", "visée très fine", "calme", "doux", VIVE, SOUPLE), Accord("balade", "Exploration", "caméra et marche posées", "calme", "calme", SOUPLE, SOUPLE)),
        "banishers" to listOf(aventure(), Accord("duo", "Red et Antea", "tout réagit vite", "vif", "vif", VIVE, VIVE), Accord("fusil", "Fusil", "visée fine des points faibles", "calme", "doux", VIVE, SOUPLE), Accord("balade", "Enquête et exploration", "caméra et marche posées", "calme", "calme", SOUPLE, SOUPLE)))
    const val AUCUNE = "aucun"
    /** 10.1 : « Mon doigt » : la gâchette prend les degrés calculés dans le téléphone. */
    const val DOIGT = "doigt"
    private fun doigt(jeu: String?): Accord? { val a = MonPouce.doigts["${jeu}_0"]; val b = MonPouce.doigts["${jeu}_1"]; val c = de(jeu).firstOrNull(); return if (c == null || a == null && b == null) null else Accord(DOIGT, "Mon doigt", "calculé sur tes parties", c.gauche, c.droit, a ?: c.l2, b ?: c.r2) }
    /** 9.8 : ce réglage de gâchette ne sert qu'en course longue : il faut pouvoir doser. */
    fun dose(m: Map<Int, Int>): Boolean = m != VIVE && m != SOUPLE
    /** Conseil quand une gâchette à doser est sur course courte ; null : rien à dire (fonction pure, testée). [courte] : l'interrupteur a été vu sur court. */
    fun conseil(jeu: String, a: Accord?, side: Int, courte: Boolean): String? {
        if (a == null || !courte || !dose(a.gachette(side))) return null
        val quoi = if (jeu == "f1") (if (side == 0) "le frein" else "l'accélérateur") else if (jeu == "fc24" && side == 1) "le sprint" else "cette gâchette"
        return "« ${a.nom} » : mets ${if (side == 0) "L2" else "R2"} sur course longue (interrupteur au dos) pour doser $quoi, puis appuie à fond"
    }
    fun de(jeu: String?): List<Accord> = JEUX[jeu].orEmpty()
    fun trouver(jeu: String?, id: String?): Accord? = if (id == DOIGT) doigt(jeu) else de(jeu).firstOrNull { it.id == id }
    /** Départ et retour de l'élément [i]. */
    fun cleD(jeu: String, i: Int): String = "symbioseD_${jeu}_$i"
    fun cleG(jeu: String, side: Int): String = "symbioseG_${jeu}_$side"
    /** Nuance de la technique en place : plus loin si elle est précise, plus tôt si elle est vive (fonction pure, testée). */
    fun nuance(m: Map<Int, Int>, objectif: String?): Map<Int, Int> {
        val k = if (dose(m)) 1f else   // 9.9 : un réglage fait pour doser reste le même pour toutes les techniques
            when (objectif) { "precis" -> 1.25f; "reactif", "fond" -> 0.75f; else -> 1f }
        if (k == 1f) return m
        var avant = 0
        return m.mapValues { (_, v) -> maxOf(avant + 2, minOf(35, Math.round(v * k))).also { avant = it } }
    }
    fun enPourcent(m: Map<Int, Int>): Map<Int, Int> = m.mapValues { AnglesGachettes.pourcent(it.value) }
    /** La symbiose en place, d'après ses quatre morceaux ; null : sur mesure (fonction pure, testée). */
    fun reconnaitre(jeu: String?, gauche: String?, droit: String?, l2: Accord?, r2: Accord?, bords: List<Accord?>): Accord? = de(jeu).firstOrNull { val un = it === de(jeu)[0]   // 10.1 : la première garde son nom avec « Mon pouce » et « Mon doigt »
        (it.gauche == gauche || un && gauche == "pouce") && it.droit == droit && (l2?.l2 == it.l2 || un && l2?.id == DOIGT) && (r2?.r2 == it.r2 || un && r2?.id == DOIGT) && bords.withIndex().all { (i, b) -> b != null && depart(jeu ?: "", b, i) == depart(jeu ?: "", it, i) && retour(b, i) == retour(it, i) } }
}

/** Accord dont cette gâchette prend les degrés dans ce jeu ; null : les angles du joueur. */
internal fun MainActivity.accordG(jeu: String?, side: Int): Symbiose.Accord? = jeu?.let { j -> Symbiose.trouver(j, getSharedPreferences("etat", Context.MODE_PRIVATE).getString(Symbiose.cleG(j, side), "complet")) }
internal fun MainActivity.accordD(jeu: String?, i: Int): Symbiose.Accord? = jeu?.let { j -> Symbiose.trouver(j, getSharedPreferences("etat", Context.MODE_PRIVATE).getString(Symbiose.cleD(j, i), "complet")) }
internal fun MainActivity.poserAccordD(i: Int, id: String) { jeuADegres()?.let { getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString(Symbiose.cleD(it, i), id).apply() } }

/** Zone de départ voulue pour l'élément [i] (0 stick gauche, 1 stick droit, 2 L2, 3 R2), en % ; null : celle du jeu. En course courte, L2 et R2 répondent tout de suite. */
internal fun MainActivity.zoneVoulue(i: Int, jeu: String?): Int? = if (i >= 2) (if (accordG(jeu, i - 2) != null && !gachetteEstLongue(i - 2)) 0 else null)
    else AntiRebond.avec(zoneCentre(i, jeu) ?: (accordD(jeu, i)?.let { Symbiose.depart(jeu!!, it, i) } ?: angleStick(AnglesSticks.DEPART, i)).takeIf { it > 0 }?.let { CourseSticks.pourcent(it) }, AntiRebond.niveau(i, jeu), jeu)   // 12.7

/** Zone à écrire pour un jeu : la zone voulue si elle existe ; celle du jeu est retenue pour y revenir. */
internal fun MainActivity.zonePourJeu(jeu: String, i: Int, duJeu: Int): Int {
    val e = getSharedPreferences("etat", Context.MODE_PRIVATE).edit(); val v = zoneVoulue(i, jeu)
    if (v == null) { e.remove("departNormal_$i").apply(); return duJeu }
    e.putInt("departNormal_$i", duJeu).apply(); return v
}

/** Écrit les zones de départ qui ne sont pas les bonnes ; un élément rendu au jeu retrouve la sienne. */
internal fun MainActivity.ecrireZonesDepart() {
    if (!scuf.ready || jeuTousEnCours || bancActif) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val jeu = jeuADegres()
    for (i in 0..3) {
        val code = if (i < 2) 0x11 else 0x15; val s = i % 2; val cle = "departNormal_$i"
        if (cfg[cfgKey(code, scufProfile, s)] == null) continue
        val lu = zone16(code, s, 0); val v = zoneVoulue(i, jeu)
        if (v != null) { if (!p.contains(cle)) p.edit().putInt(cle, lu).apply(); if (lu != v) ecrireZone16(code, s, 0, v) }
        else if (p.contains(cle)) { val n = p.getInt(cle, lu); p.edit().remove(cle).apply(); if (lu != n) ecrireZone16(code, s, 0, n) }
    }
}

/** Course courte : la courbe de la symbiose pour la technique en place. */
internal fun MainActivity.courbeCourteDe(accord: Symbiose.Accord, side: Int, regle: String): List<Pair<Int, Int>> =
    Symbiose.courbeCourte(side, accord.gachette(side), regleGachetteDe(regle, side)?.let { r -> ACTIONS_GACHETTE.firstOrNull { it.id == r.action }?.objectif })

internal fun MainActivity.symbiose(): Symbiose.Accord? = jeuADegres()?.let { j -> Symbiose.reconnaitre(j, degresJeu(j, 0)?.id, degresJeu(j, 1)?.id, accordG(j, 0), accordG(j, 1), (0..3).map { accordD(j, it) }) }

internal fun MainActivity.poserAccordG(side: Int, id: String) { jeuADegres()?.let { getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString(Symbiose.cleG(it, side), id).apply() } }

internal fun MainActivity.degresGachette(accord: Symbiose.Accord, side: Int, regle: String): Map<Int, Int> =
    Symbiose.nuance(accord.gachette(side), regleGachetteDe(regle, side)?.let { r -> ACTIONS_GACHETTE.firstOrNull { it.id == r.action }?.objectif })

private fun MainActivity.toutEstAucun(j: String) = degresJeu(j, 0) == null && degresJeu(j, 1) == null && accordG(j, 0) == null && accordG(j, 1) == null && (0..3).all { accordD(j, it) == null }
internal fun MainActivity.titreSymbiose(): String = "Symbiose : " + (symbiose()?.nom?.lowercase() ?: if (jeuADegres()?.let { toutEstAucun(it) } == true) "aucune" else "sur mesure")
internal fun MainActivity.detailSymbiose(): String = symbiose()?.let { "${it.aide}. L2 : ${texteInterrupteur(0)}, R2 : ${texteInterrupteur(1)}" + if (interrupteurVu(0) && interrupteurVu(1)) "" else ". Appuie une fois à fond sur L2 et R2" } ?.plus(texteHauteursActives(false).let { if (it.isEmpty()) "" else "\nAdaptée à la hauteur : $it" }) ?: "Touche pour régler les sticks, L2 et R2 ensemble"

internal fun MainActivity.choisirSymbiose() {
    val j = jeuADegres() ?: return; val l = Symbiose.de(j); val actuelle = symbiose()
    dialogue().setTitle("Symbiose : sticks, L2 et R2 ensemble" + texteHauteursActives(true).let { if (it.isEmpty()) "" else "\nAdaptée : $it" })
        .setSingleChoiceItems((l.mapIndexed { i, it -> "${it.nom}\n${it.aide}" + (if (texteHauteursActives(true).isEmpty()) "" else degresSymbiose(j, it, i == 0).let { t -> if (t.isEmpty()) "" else "\n$t" }) } + "Aucune : tes propres angles").toTypedArray(), if (actuelle != null) l.indexOf(actuelle) else if (toutEstAucun(j)) l.size else -1) { d, i ->
            d.dismiss()
            if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
            val a = l.getOrNull(i)
            if (a != null) adapterSymbiose()   // 11.3
            val un = i == 0   // 10.1 : la première symbiose prend « Mon pouce » et « Mon doigt » quand ils existent
            poserDegres(0, if (un && DegresFoot.pouce(j) != null) "pouce" else a?.gauche ?: DegresFoot.AUCUN); poserDegres(1, a?.droit ?: DegresFoot.AUCUN)
            for (s in 0..1) poserAccordG(s, if (un && MonPouce.doigts["${j}_$s"] != null) Symbiose.DOIGT else a?.id ?: Symbiose.AUCUNE)
            for (k in 0..3) poserAccordD(k, a?.id ?: Symbiose.AUCUNE)
            suivreSymbiose(j)   // 24.6
            noterJournal("Symbiose", j, (a?.nom ?: "aucune") + texteHauteursActives(false).let { if (a == null || it.isEmpty()) "" else ", adaptée à la hauteur : $it" }, false)
            ecrireCourseGachettes(); ecrireZonesDepart(); toast(conseilsCourse(j).firstOrNull() ?: titreSymbiose()); rebuildKeepScroll()
        }.setNegativeButton("Fermer", null).show()
}

internal fun MainActivity.conseilsCourse(jeu: String): List<String> = (0..1).mapNotNull { Symbiose.conseil(jeu, accordG(jeu, it), it, interrupteurVu(it) && !gachetteEstLongue(it)) }
