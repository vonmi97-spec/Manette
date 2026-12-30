package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/**
 * 24.6 : trois réglages en une touche (son idée), dans Jouer et dans la notification. Un appui pose d'un coup les vitesses, les demi-courses, le déclic, le déclic du lâcher et l'accélération du jeu en cours.
 * Dosage : gâchettes longues, sticks en course entière. Nerveux : tout en demi-course. Éclair : gâchettes courtes, sticks en demi-course.
 * Chaque valeur vient de ses gestes : la plus rapide dont les gestes effleurés restent vers 10 sur 100 ou moins. L'accélération reste éteinte : la vitesse fait déjà ce travail, et les deux ensemble donnent du tout ou rien.
 * Horizon est mesuré ; les autres jeux d'aventure prennent ses valeurs. F1 : jamais de demi-course au volant. Visée, slow motion, tir de 2K26, fermeté et anti-rebond gardent ses choix.
 * Les symbioses de chaque jeu (« refaire tous les préréglages avec tout ce qu'on a ») les suivent : un cran plus vif pour les vives (Dribbleur, Sabre, Duel...), un cran plus lent pour les fines (Archère, Tireur, Infiltration...).
 * 24.9 : « il faut que tout soit automatique ». Un appui règle tous les jeux, chacun avec ses valeurs : aussi la visée, le déclic de visée, la dureté du gyroscope, l'altitude et la longitude durcies. La F1 ne change que depuis la F1.
 * L'interrupteur au dos choisit aussi : L2 et R2 passées sur courte posent Éclair, revenues sur longue elles remettent le réglage d'avant. À la première ouverture, tout est posé : Nerveux, et Dosage en F1 ; ses réglages d'avant sont gardés.
 * Le déclic de visée reste éteint : dans Horizon, 27 à 32 cibles sur 100 posées d'un geste avec lui, 33 sans.
 */
internal object TroisReglages {
    /** 27.2 : les trois réglages, version anneau (sa demande : « avec l'anneau je joue beaucoup mieux »). Mesuré sur ses parties du 30/12 :
     *  à gauche, le stick tenu passe sous 45 % de course 4 à 10 % du temps, contre 1 à 3 sans l'anneau ; à droite, ses gestes de visée vont à 50 % au lieu de 66, sa caméra à 80 au lieu de 99.
     *  Donc un cran plus vif sur les deux sticks et la visée. Les gâchettes n'ont pas d'anneau : pareil. 2K26 reçoit aussi son palier de force. La F1 : son volant suit tout seul. Les retouches de chaque version sont gardées à part. */
    const val ANNEAU = "troisAnneau"; const val POSE_ANNEAU = "poseTroisAnneau_"; val PALIERS = listOf(4, 6, 8)
    const val PREPARE = "trois2490"; const val AVANT_COURTE = "troisAvantCourte"
    private val VIVES = setOf("attaque", "dribbleur", "finisseur", "melee", "sabre", "epee", "duel", "duo", "vaisseau", "qualif"); private val FINES = setOf("passes", "tireur", "arc", "discret", "balade", "distance", "arbalete", "fusil", "pluie")
    /** Un cran plus vif (-1), pareil (0) ou plus lent (1), d'après la symbiose du jeu (fonction pure, testée). */
    fun nuance(symbiose: String?): Int = if (symbiose in VIVES) -1 else if (symbiose in FINES) 1 else 0
    /** Dans tous les jeux d'un coup, la F1 garde Dosage : ses pédales se dosent. */
    fun pourTous(jeu: String, type: Int): Int = if (jeu == "f1") 0 else type
    const val PREMIER = 100; const val AVANT = "avantTrois_"
    val NOMS = listOf("Dosage", "Nerveux", "Éclair"); val EMOJIS = listOf("🎯", "🔥", "⚡")
    val AIDES = listOf("Gâchettes longues, sticks entiers : tu doses tout", "Demi-gâchettes et demi-sticks : la force arrive à mi-course", "Gâchettes courtes et demi-sticks : le plus court partout")
    /** [vitesses] affichées : stick gauche, L2, R2, stick droit ; [demis] : L2, R2, stick gauche, stick droit ; déclics de 0 à 4. */
    class Valeurs(val vitesses: List<Int>, val demis: List<Boolean>, val declic: Int, val lacher: Int)
    private val AUCUN = List(4) { false }; private val TOUT = List(4) { true }; private val STICKS = listOf(false, false, true, true)
    /** Les valeurs d'un réglage dans un jeu, avec la nuance de sa symbiose (fonction pure, testée). */
    fun valeurs(jeu: String, type: Int, nuance: Int = 0, anneau: Boolean = false): Valeurs { val v = base(jeu, type).let { b -> if (!anneau || jeu == "f1") b else Valeurs(b.vitesses.mapIndexed { i, n -> if (i == 0 || i == 3) maxOf(1, n - 1) else n }, b.demis, b.declic, b.lacher) }; return if (nuance == 0) v else Valeurs(v.vitesses.mapIndexed { i, n -> if (type == 2 && i in 1..2) n else (n + nuance).coerceIn(1, Vitesses.COMBIEN) }, v.demis, v.declic, v.lacher) }
    private fun base(jeu: String, type: Int): Valeurs {
        if (jeu == "f1") return Valeurs(listOf(7, 7, 7, 7), if (type == 1) listOf(true, true, false, false) else AUCUN, if (type == 2) 1 else 0, 0)
        val camera = when (jeu) { "fc24", "nba2k26" -> 4; "kcd2" -> 5; else -> 6 }
        if (type == 0) return Valeurs(if (jeu == "fc24" || jeu == "nba2k26") listOf(5, 4, 4, camera) else listOf(5, 3, 3, camera), AUCUN, 3, 3)
        val gauche = if (jeu == "fc24") 5 else 4
        if (type == 2) return Valeurs(listOf(gauche, 7, 7, camera), STICKS, 3, 3)
        return Valeurs(when (jeu) { "fc24" -> listOf(gauche, 4, 4, camera); "nba2k26" -> listOf(gauche, 3, 3, camera); else -> listOf(gauche, 3, 2, camera) }, TOUT, 3, 3) }
    /** Tout ce qui s'écrit dans les réglages (fonction pure, testée). */
    fun ecritures(jeu: String, type: Int, nuance: Int = 0, anneau: Boolean = false): Map<String, MonReglage.Valeur> { val v = valeurs(jeu, type, nuance, anneau); val m = LinkedHashMap<String, MonReglage.Valeur>()
        for (i in 0..3) m[Vitesses.cle(jeu, i)] = MonReglage.Valeur(v.vitesses[i] + Vitesses.MIN - 1, null)
        for (s in 0..3) m[DemiCourse.cle(jeu, s)] = MonReglage.Valeur(null, v.demis[s]); for (i in 0..3) m[Acceleration.cle(jeu, i)] = MonReglage.Valeur(Acceleration.AVANT, null)
        m[Declic.cle(jeu)] = MonReglage.Valeur(v.declic, null); m[DeclicLacher.cle(jeu)] = MonReglage.Valeur(v.lacher, null); val e = autres(jeu, type, nuance, anneau); m.putAll(e); if (anneau && jeu == TirAPart.JEU) m[TirAnneau.CLE10] = MonReglage.Valeur(PALIERS[type], null); return m }
    /** La vitesse de visée, de 1 à 10 : posée en Dosage, plus vive ailleurs (fonction pure, testée). */
    fun visee(jeu: String, type: Int, nuance: Int): Int = ((if (type == 0) 8 else 6) + nuance).coerceAtMost(if (DeclicVisee.possible(jeu)) 10 else 7)
    /** Tout le reste : départ ferme, gyroscope, visée. */
    private fun autres(jeu: String, type: Int, nuance: Int, anneau: Boolean): Map<String, MonReglage.Valeur> { val m = LinkedHashMap<String, MonReglage.Valeur>(); if (jeu == "f1") return m
        for (s in 0..1) m[DepartFerme.cle(jeu, s)] = MonReglage.Valeur(if (type != 0) 0 else if (s == 0) 2 else 1, null)
        if (jeu in GyroDur.JEUX) m[GyroDur.cle(jeu)] = MonReglage.Valeur(GyroDur.DEPART, null)
        if (jeu in TripleCamera.VISEE) { val v = visee(jeu, type, nuance - (if (anneau) 1 else 0)); m[ViseeSeule.CLE + jeu] = MonReglage.Valeur(minOf(v, ViseeSeule.CRANS) - 1, null); m["viseeAuto_$jeu"] = MonReglage.Valeur(null, false)
            if (DeclicVisee.possible(jeu)) { m[ViseeLente.cle(jeu)] = MonReglage.Valeur(maxOf(0, v - ViseeSeule.CRANS), null); m[DeclicVisee.cle(jeu)] = MonReglage.Valeur(0, null) } }
        return m }
    /** Le réglage en place dans ce jeu, ou null si une valeur a été changée à la main. */
    fun enPlace(jeu: String): Int? = (0..2).firstOrNull { t -> listOf(0, -1, 1).any { n -> val v = valeurs(jeu, t, n); (0..3).all { Vitesses.numero(Vitesses.de(jeu, it)) == v.vitesses[it] && DemiCourse.agit(jeu, it) == v.demis[it] && Acceleration.de(jeu, it) == Acceleration.AVANT } && Declic.de(jeu) == v.declic && DeclicLacher.de(jeu) == v.lacher } }
    /** 26.4 : le réglage choisi reste allumé quand il l'affine ; ses retouches sont gardées avec lui, jeu par jeu. */
    const val CHOIX = "choixTrois_"; const val POSE = "poseTrois_"; fun cleRetouches(jeu: String, type: Int, anneau: Boolean = false) = "retouchesTrois_${jeu}_$type" + (if (anneau) "a" else "")
    /** Ce qui a été changé à la main depuis que [pose] a été écrit (fonction pure, testée). */
    fun retouches(pose: Map<String, Any?>, tout: Map<String, *>): Map<String, Any?> = pose.keys.filter { tout[it] != pose[it] }.associateWith { tout[it] }
    fun simples(m: Map<String, MonReglage.Valeur>): Map<String, Any?> = m.mapValues { it.value.nombre ?: it.value.oui }
    /** Avant la 26.4 rien n'était noté : le réglage le plus ressemblant, ou null si moins des deux tiers des valeurs concordent (fonction pure, testée). */
    fun proche(jeu: String, nuance: Int, tout: Map<String, *>): Int? { val n = (0..2).map { t -> val s = simples(ecritures(jeu, t, nuance)); (s.size - retouches(s, tout).size) to s.size }; val t = n.indices.maxByOrNull { n[it].first } ?: return null; return if (n[t].first * 3 >= n[t].second * 2) t else null }
    /** L'interrupteur au dos à changer, ou null si tout va bien (fonction pure, testée). */
    fun interrupteur(type: Int, l2Longue: Boolean, r2Longue: Boolean): String? { val voulu = type != 2; val l = listOf("L2" to l2Longue, "R2" to r2Longue).filter { it.second != voulu }.map { it.first }
        return if (l.isEmpty()) null else "Mets ${l.joinToString(" et ")} sur ${if (voulu) "longue" else "courte"} au dos de la manette" } }
private fun MainActivity.trP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.conseilTrois(t: Int): String? = TroisReglages.interrupteur(t, gachetteEstLongue(0), gachetteEstLongue(1))
/** 26.4 : le réglage choisi dans ce jeu, même affiné à la main ; null : ses réglages à lui. */
internal fun MainActivity.reglageChoisi(jeu: String): Int? = if (trP().contains(TroisReglages.CHOIX + jeu)) trP().getInt(TroisReglages.CHOIX + jeu, -1).takeIf { it in 0..2 } else TroisReglages.enPlace(jeu)
/** Ce qu'il a changé à la main dans le réglage choisi de ce jeu. */
private fun MainActivity.retouches(jeu: String): Map<String, Any?> = TroisReglages.retouches(MonReglage.lire(trP().getString(TroisReglages.POSE + jeu, null) ?: ""), trP().all)
private fun MainActivity.origine(g: JeuReglage, t: Int) { val x = TroisReglages; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }
    ranger(g.id, t, origine = true); finTrois(); noterJournal("Réglage", "réglage en une touche", "${x.NOMS[t]} d'origine, ${g.id}", false); toast("${x.EMOJIS[t]} ${x.NOMS[t]} d'origine"); majBoutonsRapides(); rebuildKeepScroll() }
/** Ce que dit la notification. */
internal fun MainActivity.texteTrois(jeu: String): Pair<String, String> { val x = TroisReglages; val t = reglageChoisi(jeu); return (if (t == null) "Mes réglages" else "${x.EMOJIS[t]} ${x.NOMS[t]}") to (if (t == null) "Choisis un réglage" else conseilTrois(t) ?: "En place") }
/** Un appui, depuis l'appli ou la notification : attend que L2 et R2 soient lâchées, puis pose tout, dans tous les jeux. [auto] : l'interrupteur au dos a choisi. */
internal fun MainActivity.poserTrois(type: Int, essai: Int = 0, jeton: Int = ++BoutonsRapides.jeton, auto: Boolean = false) { val x = TroisReglages; if (type !in 0..2 || jeton != BoutonsRapides.jeton) return; val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) } ?: return
    if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { if (essai == 0) majBoutonsRapides("Lâche L2 et R2 : le réglage part"); if (essai < 900) main.postDelayed({ poserTrois(type, essai + 1, jeton, auto) }, 200L) else majBoutonsRapides("Pas encore posé : touche encore le bouton"); return }
    val jeux = if (g.id == "f1") listOf("f1") else JEUX_REGLAGE.map { it.id }.filter { it != "f1" }
    if (!auto) trP().edit().remove(x.AVANT_COURTE).apply(); for (j in jeux) ranger(j, type); finTrois()
    noterJournal("Réglage", if (auto) "réglage choisi par l'interrupteur au dos" else "réglage en une touche", "${x.NOMS[type]}, ${if (jeux.size == 1) "F1" else "${jeux.size} jeux"}", false)
    val c = conseilTrois(type); toast("${x.EMOJIS[type]} ${x.NOMS[type]}" + (if (c != null) ". $c" else "")); majBoutonsRapides(); rebuildKeepScroll() }
/** L'interrupteur au dos vient d'être reconnu : les deux gâchettes courtes posent Éclair, les deux longues remettent le réglage d'avant. */
internal fun MainActivity.suivreInterrupteur() { val x = TroisReglages; val j = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }?.id ?: return; if (j == "f1") return; val t = reglageChoisi(j) ?: return; val a = gachetteEstLongue(0); val b = gachetteEstLongue(1)
    if (!a && !b && t != 2) { trP().edit().putInt(x.AVANT_COURTE, t).apply(); poserTrois(2, auto = true) }
    else if (a && b && t == 2 && trP().contains(x.AVANT_COURTE)) { val r = trP().getInt(x.AVANT_COURTE, 1).coerceIn(0, 1); trP().edit().remove(x.AVANT_COURTE).apply(); poserTrois(r, auto = true) } }
/** Range un réglage pour un jeu, sans rien écrire dans la manette. Ses réglages à lui sont gardés une fois ; une nouveauté s'ajoute à ce qui est gardé. */
private fun MainActivity.ranger(jeu: String, type: Int, origine: Boolean = false) { val x = TroisReglages; val ann = trP().getBoolean(x.ANNEAU, false); val annAvant = trP().getBoolean(x.POSE_ANNEAU + jeu, false); val m = x.ecritures(jeu, type, x.nuance(accordD(jeu, 0)?.id), ann); val tout = trP().all; val e = trP().edit(); val garde = trP().getString(x.AVANT + jeu, null)
    val avant = reglageChoisi(jeu)
    if (avant == null) e.putString(x.AVANT + jeu, MonReglage.ecrire(m.keys.associateWith { tout[it] }))
    else if (garde != null) { val deja = MonReglage.lire(garde).keys; val neuf = m.keys.filter { it !in deja }; if (neuf.isNotEmpty()) e.putString(x.AVANT + jeu, garde + ";" + MonReglage.ecrire(neuf.associateWith { tout[it] })) }
    for ((k, v) in m) if (v.nombre != null) e.putInt(k, v.nombre) else e.putBoolean(k, v.oui == true)
    // 26.4 : les retouches du réglage quitté sont gardées, celles du réglage posé reviennent
    val faites = if (avant != null && trP().contains(x.POSE + jeu)) retouches(jeu) else null
    if (faites != null && avant != null) e.putString(x.cleRetouches(jeu, avant, annAvant), MonReglage.ecrire(faites))
    val siennes: Map<String, Any?> = if (origine) emptyMap() else if (faites != null && avant == type && ann == annAvant) faites else MonReglage.lire(trP().getString(x.cleRetouches(jeu, type, ann), null) ?: "")
    for ((k, v) in siennes) when (v) { is Int -> e.putInt(k, v); is Boolean -> e.putBoolean(k, v); else -> e.remove(k) }
    if (origine) e.remove(x.cleRetouches(jeu, type, ann))
    e.putBoolean(x.POSE_ANNEAU + jeu, ann)
    e.putInt(x.CHOIX + jeu, type).putString(x.POSE + jeu, MonReglage.ecrire(x.simples(m))).apply() }
/** 26.4, une fois : note le réglage déjà choisi dans chaque jeu, même s'il l'a affiné depuis. Aucune valeur ne change. */
private fun MainActivity.noterChoix() { val x = TroisReglages; val tout = trP().all; val e = trP().edit(); var n = 0
    for (g in JEUX_REGLAGE) if (!trP().contains(x.CHOIX + g.id)) { val s = x.nuance(accordD(g.id, 0)?.id); val t = x.proche(g.id, s, tout); e.putInt(x.CHOIX + g.id, t ?: -1); if (t != null) e.putString(x.POSE + g.id, MonReglage.ecrire(x.simples(x.ecritures(g.id, t, s)))); n++ }
    if (n > 0) e.apply() }
/** Une fois : tous les jeux reçoivent leurs valeurs ; un réglage déjà choisi reste le même, avec les nouveautés. */
internal fun MainActivity.preparerTout() { val x = TroisReglages; if (trP().getBoolean(x.PREPARE, false)) { noterChoix(); return }
    for (g in JEUX_REGLAGE) ranger(g.id, x.enPlace(g.id) ?: x.pourTous(g.id, 1)); trP().edit().putBoolean(x.PREPARE, true).apply(); lireTrois() }
private fun MainActivity.lireTrois() { lireViseeSeule(); lireDeclicVisee(); lireGyroDur(); lireTirAnneau() }
/** La symbiose du jeu vient de changer : le réglage en place la suit. */
internal fun MainActivity.suivreSymbiose(jeu: String) { val t = reglageChoisi(jeu) ?: return; ranger(jeu, t); finTrois() }
private fun MainActivity.finTrois() { LacherNet.enPlace = false; LacherL2.enPlace = false; lireTrois(); relireReglages() }
private fun MainActivity.reprendreMiens() { val x = TroisReglages; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }; val e = trP().edit().remove(x.AVANT_COURTE)
    for (g in JEUX_REGLAGE) if (trP().contains(x.AVANT + g.id)) { val t = reglageChoisi(g.id); if (t != null && trP().contains(x.POSE + g.id)) e.putString(x.cleRetouches(g.id, t, trP().getBoolean(x.POSE_ANNEAU + g.id, false)), MonReglage.ecrire(retouches(g.id))); e.putInt(x.CHOIX + g.id, -1) }   // 26.4
    for (g in JEUX_REGLAGE) for ((k, v) in MonReglage.lire(trP().getString(x.AVANT + g.id, null) ?: continue)) when (v) { is Int -> e.putInt(k, v); is Boolean -> e.putBoolean(k, v); else -> e.remove(k) }
    e.apply(); ++BoutonsRapides.jeton; finTrois(); noterJournal("Réglage", "réglage en une touche", "ses réglages à lui, remis", false); toast("↩ Tes réglages à toi sont remis"); majBoutonsRapides(); rebuildKeepScroll() }
/** 27.2 : avec ou sans l'anneau, un appui pour tous les jeux : le réglage choisi dans chacun passe dans l'autre version. */
private fun MainActivity.choisirAnneauTrois(avec: Boolean) { val x = TroisReglages; if (avec == trP().getBoolean(x.ANNEAU, false)) return; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); return }
    trP().edit().putBoolean(x.ANNEAU, avec).apply(); for (g in JEUX_REGLAGE) reglageChoisi(g.id)?.let { ranger(g.id, it) }; if (!avec) trP().edit().putInt(TirAnneau.CLE10, 0).apply(); ++BoutonsRapides.jeton; finTrois(); noterAnneau(avec)
    noterJournal("Réglage", "réglage en une touche", if (avec) "versions avec l'anneau, tous les jeux" else "versions sans l'anneau, tous les jeux", false); toast(if (avec) "⭕ Réglages avec l'anneau, dans tous tes jeux" else "Réglages sans l'anneau, dans tous tes jeux"); majBoutonsRapides(); rebuildKeepScroll() }
/** En haut de Jouer. */
internal fun MainActivity.carteTroisReglages(g: JeuReglage): View { val x = TroisReglages; val t = reglageChoisi(g.id); val garde = trP().contains(x.AVANT + g.id)
    val v = arrayListOf<View>(title("Réglage en une touche"), chipRow(List(3) { "${x.EMOJIS[it]} ${x.NOMS[it]}" }, t ?: -1, ACCENT2) { poserTrois(it) }, chipRow(listOf("Sans anneau", "⭕ Avec l'anneau"), if (trP().getBoolean(x.ANNEAU, false)) 1 else 0, ACCENT) { choisirAnneauTrois(it == 1) }, body(if (t == null) "En place : tes réglages à toi. Un appui règle tout, dans tous tes jeux" else if (g.id == "f1" && t == 2) "Les pédales courtes ne se dosent presque plus : garde plutôt Dosage en F1" else (if (SansAide.actif && t == 0 && g.id != "f1") "Gâchettes longues à doser, visée la plus fine" else x.AIDES[t]) + (if (g.id == "f1") "" else ". Tout est réglé, dans tous tes jeux")))
    if (t != null) conseilTrois(t)?.let { v.add(body("⚠ $it")) }
    val n = if (t == null) 0 else retouches(g.id).size
    if (t != null && n > 0) { v.add(body("✏ Affiné par toi dans ce jeu : ces changements restent avec ${x.NOMS[t]}${if (trP().getBoolean(x.ANNEAU, false)) ", version anneau" else ""}")); v.add(button("↩ ${x.NOMS[t]} d'origine, dans ce jeu") { origine(g, t) }) }
    if (t != null && garde) v.add(button("↩ Remettre mes réglages à moi") { reprendreMiens() }); return card(*v.toTypedArray()) }
