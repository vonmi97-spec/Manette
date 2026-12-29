package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 24.6 : trois réglages en une touche (son idée), dans Jouer et dans la notification. Un appui pose d'un coup les vitesses, les demi-courses, le déclic, le déclic du lâcher et l'accélération du jeu en cours.
 * Dosage : gâchettes longues, sticks en course entière. Nerveux : tout en demi-course. Éclair : gâchettes courtes, sticks en demi-course.
 * Chaque valeur vient de ses gestes : la plus rapide dont les gestes effleurés restent vers 10 sur 100 ou moins. L'accélération reste éteinte : la vitesse fait déjà ce travail, et les deux ensemble donnent du tout ou rien.
 * Horizon est mesuré ; les autres jeux d'aventure prennent ses valeurs. F1 : jamais de demi-course au volant. Visée, slow motion, tir de 2K26, fermeté et anti-rebond gardent ses choix.
 */
internal object TroisReglages { const val PREMIER = 100; const val AVANT = "avantTrois_"
    val NOMS = listOf("Dosage", "Nerveux", "Éclair"); val EMOJIS = listOf("🎯", "🔥", "⚡")
    val AIDES = listOf("Gâchettes longues, sticks entiers : tu doses tout", "Demi-gâchettes et demi-sticks : la force arrive à mi-course", "Gâchettes courtes et demi-sticks : le plus court partout")
    /** [vitesses] affichées : stick gauche, L2, R2, stick droit ; [demis] : L2, R2, stick gauche, stick droit ; déclics de 0 à 4. */
    class Valeurs(val vitesses: List<Int>, val demis: List<Boolean>, val declic: Int, val lacher: Int)
    private val AUCUN = List(4) { false }; private val TOUT = List(4) { true }; private val STICKS = listOf(false, false, true, true)
    /** Les valeurs d'un réglage dans un jeu (fonction pure, testée). */
    fun valeurs(jeu: String, type: Int): Valeurs {
        if (jeu == "f1") return Valeurs(listOf(7, 7, 7, 7), if (type == 1) listOf(true, true, false, false) else AUCUN, 0, 0)
        val camera = when (jeu) { "fc24", "nba2k26" -> 4; "kcd2" -> 5; else -> 6 }
        if (type == 0) return Valeurs(if (jeu == "fc24" || jeu == "nba2k26") listOf(5, 4, 4, camera) else listOf(5, 3, 3, camera), AUCUN, 3, 3)
        val gauche = if (jeu == "fc24") 5 else 4
        if (type == 2) return Valeurs(listOf(gauche, 7, 7, camera), STICKS, 3, 3)
        return Valeurs(when (jeu) { "fc24" -> listOf(gauche, 4, 4, camera); "nba2k26" -> listOf(gauche, 3, 3, camera); else -> listOf(gauche, 3, 2, camera) }, TOUT, 3, 3) }
    /** Tout ce qui s'écrit dans les réglages (fonction pure, testée). */
    fun ecritures(jeu: String, type: Int): Map<String, MonReglage.Valeur> { val v = valeurs(jeu, type); val m = LinkedHashMap<String, MonReglage.Valeur>()
        for (i in 0..3) m[Vitesses.cle(jeu, i)] = MonReglage.Valeur(v.vitesses[i] + Vitesses.MIN - 1, null)
        for (s in 0..3) m[DemiCourse.cle(jeu, s)] = MonReglage.Valeur(null, v.demis[s]); for (i in 0..3) m[Acceleration.cle(jeu, i)] = MonReglage.Valeur(Acceleration.AVANT, null)
        m[Declic.cle(jeu)] = MonReglage.Valeur(v.declic, null); m[DeclicLacher.cle(jeu)] = MonReglage.Valeur(v.lacher, null); return m }
    /** Le réglage en place dans ce jeu, ou null si une valeur a été changée à la main. */
    fun enPlace(jeu: String): Int? = (0..2).firstOrNull { t -> val v = valeurs(jeu, t); (0..3).all { Vitesses.numero(Vitesses.de(jeu, it)) == v.vitesses[it] && DemiCourse.agit(jeu, it) == v.demis[it] && Acceleration.de(jeu, it) == Acceleration.AVANT } && Declic.de(jeu) == v.declic && DeclicLacher.de(jeu) == v.lacher }
    /** L'interrupteur au dos à changer, ou null si tout va bien (fonction pure, testée). */
    fun interrupteur(type: Int, l2Longue: Boolean, r2Longue: Boolean): String? { val voulu = type != 2; val l = listOf("L2" to l2Longue, "R2" to r2Longue).filter { it.second != voulu }.map { it.first }
        return if (l.isEmpty()) null else "Mets ${l.joinToString(" et ")} sur ${if (voulu) "longue" else "courte"} au dos de la manette" } }
private fun MainActivity.trP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.conseilTrois(t: Int): String? = TroisReglages.interrupteur(t, gachetteEstLongue(0), gachetteEstLongue(1))
/** Ce que dit la notification. */
internal fun MainActivity.texteTrois(jeu: String): Pair<String, String> { val x = TroisReglages; val t = x.enPlace(jeu); return (if (t == null) "Mes réglages" else "${x.EMOJIS[t]} ${x.NOMS[t]}") to (if (t == null) "Choisis un réglage" else conseilTrois(t) ?: "En place") }
/** Un appui, depuis l'appli ou la notification : attend que L2 et R2 soient lâchées, puis pose tout. */
internal fun MainActivity.poserTrois(type: Int, essai: Int = 0, jeton: Int = ++BoutonsRapides.jeton) { val x = TroisReglages; if (type !in 0..2 || jeton != BoutonsRapides.jeton) return; val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) } ?: return
    if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { if (essai == 0) majBoutonsRapides("Lâche L2 et R2 : le réglage part"); if (essai < 900) main.postDelayed({ poserTrois(type, essai + 1, jeton) }, 200L) else majBoutonsRapides("Pas encore posé : touche encore le bouton"); return }
    val m = x.ecritures(g.id, type); val tout = trP().all; val e = trP().edit()
    if (x.enPlace(g.id) == null) e.putString(x.AVANT + g.id, MonReglage.ecrire(m.keys.associateWith { tout[it] }))   // ses réglages à lui, jamais un des trois
    for ((k, v) in m) if (v.nombre != null) e.putInt(k, v.nombre) else e.putBoolean(k, v.oui == true)
    e.apply(); finTrois(); noterJournal("Réglage", "réglage en une touche", "${g.nom} : ${x.NOMS[type]}", false)
    val c = conseilTrois(type); toast("${x.EMOJIS[type]} ${x.NOMS[type]}" + (if (c != null) ". $c" else "")); majBoutonsRapides(); rebuildKeepScroll() }
private fun MainActivity.finTrois() { LacherNet.enPlace = false; LacherL2.enPlace = false; relireReglages() }
private fun MainActivity.reprendreMiens(jeu: String) { val x = TroisReglages; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }; val s = trP().getString(x.AVANT + jeu, null) ?: return; val e = trP().edit()
    for ((k, v) in MonReglage.lire(s)) when (v) { is Int -> e.putInt(k, v); is Boolean -> e.putBoolean(k, v); else -> e.remove(k) }
    e.apply(); ++BoutonsRapides.jeton; finTrois(); noterJournal("Réglage", "réglage en une touche", "ses réglages à lui, remis", false); toast("↩ Tes réglages à toi sont remis"); majBoutonsRapides(); rebuildKeepScroll() }
/** En haut de Jouer. */
internal fun MainActivity.carteTroisReglages(g: JeuReglage): View { val x = TroisReglages; val t = x.enPlace(g.id); val garde = trP().contains(x.AVANT + g.id)
    val v = arrayListOf<View>(title("Réglage en une touche"), chipRow(List(3) { "${x.EMOJIS[it]} ${x.NOMS[it]}" }, t ?: -1, ACCENT2) { poserTrois(it) }, body(if (t == null) "En place : tes réglages à toi. Les trois boutons sont aussi dans la notification du téléphone" else if (g.id == "f1" && t == 2) "Les pédales courtes ne se dosent presque plus : garde plutôt Dosage en F1" else x.AIDES[t]))
    if (t != null) conseilTrois(t)?.let { v.add(body("⚠ $it")) }; if (t != null && garde) v.add(button("↩ Remettre mes réglages à moi") { reprendreMiens(g.id) }); return card(*v.toTypedArray()) }
