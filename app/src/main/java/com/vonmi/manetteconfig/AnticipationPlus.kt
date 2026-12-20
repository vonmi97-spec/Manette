package com.vonmi.manetteconfig

import android.content.Context

/*
 * Coup anticipé, suite (3.491) :
 * 1. Habitudes : pour chaque jeu, l'appli compte quel coup rapide tu fais quand L2 ou R2 est tenue. Quand une habitude est nette
 *    (au moins 12 coups, et le même 3 fois sur 4), ce coup est écrit dès que tu prends la gâchette, avant même que le stick bouge.
 * 2. Écriture éclair : le lien Bluetooth passe en rapide dès que le stick droit part du centre, le coup anticipé n'attend pas la pause
 *    entre deux changements, et il n'est pas relu après l'écriture (une trame de moins).
 * 3. Enchaînements : l'appli retient le coup qui suit souvent un autre (moins de 1,5 s après). Quand c'est net (8 fois au moins, 7 sur 10),
 *    le suivant est préparé dès la fin du premier.
 * 4. Bilan : coups anticipés justes, corrigés et annulés, seuil, délai, habitudes et enchaînements appris, par jeu (journal et export).
 */
internal const val HABITUDE_MIN = 12
internal const val CHAINE_MIN = 8
internal const val CHAINE_MS = 1500L

/** Comptes « réglage visé → nombre » lus depuis les préférences (« a|3;b|5 »). */
internal fun lireComptes(texte: String?): MutableMap<String, Int> =
    texte.orEmpty().split(";").mapNotNull { e -> val p = e.split("|"); if (p.size == 2) p[1].toIntOrNull()?.let { p[0] to it } else null }.toMap().toMutableMap()

internal fun ecrireComptes(m: Map<String, Int>): String = m.entries.joinToString(";") { "${it.key}|${it.value}" }

/** Le coup le plus fréquent, s'il est assez net : au moins [min] coups et une part d'au moins [part] (fonction pure, testée). */
internal fun habitudeNette(m: Map<String, Int>, min: Int = HABITUDE_MIN, part: Double = 0.75): String? {
    val total = m.values.sum(); if (total < min) return null
    val (r, n) = m.maxByOrNull { it.value } ?: return null
    return if (n.toDouble() / total >= part) r else null
}

private fun MainActivity.prefsAnticipation() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.jeuEnCours(): String = jeuAnticipation()

/** Écriture éclair : vrai pendant l'écriture d'un coup anticipé (pas de relecture après l'envoi). */
internal var ecritureEclair = false
/** Le prochain changement passe sans attendre la pause entre deux changements. */
internal var passeDroit = false

/** Lien rapide dès que le stick droit quitte le centre, quand ce stick a des coups rapides. */
internal fun MainActivity.preparerLienRapide() {
    if (scuf.ready && anticipationActive()) scuf.lienRapide()
}

/** Bilan : « J » juste, « C » corrigé, « A » annulé. */
internal fun MainActivity.compterAnticipation(type: String) {
    val p = prefsAnticipation(); val k = "ant${type}_${jeuEnCours()}"
    p.edit().putInt(k, p.getInt(k, 0) + 1).apply()
}

private var dernierCoupRegle: String? = null
private var dernierCoupA = 0L

/** Coup rapide confirmé : retient l'habitude (gâchette tenue) et l'enchaînement, puis prépare le suivant s'il est net. */
/** Double coup préparé (3.492) : quand tu fais souvent un double coup (au moins 3 coups sur 10, sur 10 coups ou plus), son réglage est écrit
 *  juste après le premier coup ; sans second coup dans l'écart prévu, le premier reprend sa place. */
internal const val DOUBLE_PART = 0.3
internal fun doubleFrequent(doubles: Int, total: Int): Boolean = total >= 10 && doubles.toDouble() / total >= DOUBLE_PART

internal fun MainActivity.retenirCoup(regle: String?, l2: Boolean, r2: Boolean, double: Boolean = false, jeton: Int = 0, ecartDoubleMs: Long = 400L) {
    if (regle == null) return
    val maintenant = System.currentTimeMillis()
    val jeu = jeuEnCours()
    val p = prefsAnticipation()
    if (reglageAutoActif()) {
        val ed = p.edit()
        val ctx = if (l2) "L2" else if (r2) "R2" else if (autreStickPousse[0]) "G" else null
        if (ctx != null) { val k = "habit_${jeu}_$ctx"; val m = lireComptes(p.getString(k, null)); m[regle] = (m[regle] ?: 0) + 1; ed.putString(k, ecrireComptes(m)) }
        val avant = dernierCoupRegle
        if (avant != null && maintenant - dernierCoupA <= CHAINE_MS) {
            val k = "chaine_${jeu}_$avant"; val m = lireComptes(p.getString(k, null)); m[regle] = (m[regle] ?: 0) + 1; ed.putString(k, ecrireComptes(m))
        }
        val kd = "coupsDoubles_$jeu"; val kt = "coupsTotal_$jeu"
        ed.putInt(kt, p.getInt(kt, 0) + 1); if (double) ed.putInt(kd, p.getInt(kd, 0) + 1)
        ed.apply()
    }
    dernierCoupRegle = regle; dernierCoupA = maintenant
    if (!anticipationActive()) return
    val suivant = habitudeNette(lireComptes(p.getString("chaine_${jeu}_$regle", null)), CHAINE_MIN, 0.7)
    if (suivant != null) { if (suivant != regle) main.postDelayed({ demanderStick(1, suivant, "enchaînement prévu (après ${nomCourt(regle)})") }, 60L); return }
    // Double coup préparé
    if (double || !doubleFrequent(p.getInt("coupsDoubles_$jeu", 0), p.getInt("coupsTotal_$jeu", 0))) return
    val r2Double = p.getString("sCoup2_${scufProfile}_1", null) ?: return
    if (r2Double == regle) return
    main.postDelayed({ passeDroit = true; demanderStick(1, r2Double, "double coup préparé") }, 60L)
    main.postDelayed({ if (coupJetonPublic[1] == jeton) demanderStick(1, regle, "double coup préparé : pas de second coup") }, ecartDoubleMs + 60L)
}

/** Gâchette prise : si l'habitude est nette, le coup rapide habituel est écrit tout de suite. */
internal fun MainActivity.predireHabitude(s: Int) {
    if (!anticipationActive()) return
    val prefs = prefsAnticipation(); val pr = scufProfile
    if (!aUnCoupRapide(prefs, pr, 1)) return
    val ctx = if (s == 0) "L2" else "R2"
    val regle = habitudeNette(lireComptes(prefs.getString("habit_${jeuEnCours()}_$ctx", null))) ?: return
    preparerLienRapide()
    demanderStick(1, regle, "coup prévu (habitude : $ctx tenue)")
}

internal fun nomCourt(regle: String): String = regle.substringAfter(":").substringBefore("__")

/** Bilan par pack (3.492) pour le journal et l'export. */
internal fun MainActivity.bilanAnticipationTexte(): String {
    val p = prefsAnticipation()
    val cles = (JEUX_REGLAGE.map { it.id to it.nom } + PACKS_JEU.map { "${it.jeu}.${it.id}" to "${JEUX_REGLAGE.firstOrNull { g -> g.id == it.jeu }?.nom ?: it.jeu} — ${it.nom}" })
        .filter { (k, _) -> listOf("J", "C", "A").any { p.getInt("ant${it}_$k", 0) > 0 } || p.contains("anticipSeuil_$k") }
    if (cles.isEmpty()) return "Pas encore de coup anticipé."
    return cles.joinToString("\n\n") { (k, nom) ->
        val j = p.getInt("antJ_$k", 0); val c = p.getInt("antC_$k", 0); val a = p.getInt("antA_$k", 0); val t = (j + c + a).coerceAtLeast(1)
        val seuil = (p.getFloat("anticipSeuil_$k", ANTICIPATION_SEUIL) * 100).toInt(); val ms = p.getLong("anticipMs_$k", ANTICIPATION_MS)
        val hab = listOf("L2", "R2", "G").mapNotNull { ctx -> habitudeNette(lireComptes(p.getString("habit_${k}_$ctx", null)))?.let { "${if (ctx == "G") "en déplacement" else "$ctx tenue"} → ${nomCourt(it)}" } }
        val nbChaines = p.all.keys.count { it.startsWith("chaine_${k}_") && habitudeNette(lireComptes(p.getString(it, null)), CHAINE_MIN, 0.7) != null }
        val d = p.getInt("coupsDoubles_$k", 0); val tc = p.getInt("coupsTotal_$k", 0)
        "$nom : $j justes (${j * 100 / t} %), $c corrigés, $a annulés · seuil $seuil %, délai ${enSecondes(ms.toInt())}" +
            (if (hab.isNotEmpty()) "\nHabitudes : ${hab.joinToString(", ")}" else "") +
            (if (nbChaines > 0) "\nEnchaînements appris : $nbChaines" else "") +
            (if (tc > 0) "\nDoubles coups : $d sur $tc${if (doubleFrequent(d, tc)) " (préparés)" else ""}" else "") + directionsEviteesTexte(k)
    }
}

internal fun MainActivity.effacerApprentissageAnticipation() {
    val p = prefsAnticipation(); val ed = p.edit()
    for (k in p.all.keys) if (k.startsWith("habit_") || k.startsWith("chaine_") || k.startsWith("antJ_") || k.startsWith("antC_") || k.startsWith("antA_") ||
        k.startsWith("anticipSeuil_") || k.startsWith("anticipMs_") || k.startsWith("coupsDoubles_") || k.startsWith("coupsTotal_") || k.startsWith("antDir_")) ed.remove(k)
    ed.apply()
}


/*
 * Coup anticipé par direction (3.495) : pour chaque pack et chaque direction, l'appli garde les 4 derniers coups anticipés (confirmé ou annulé).
 * Une direction annulée au moins 3 fois sur 4 n'est plus anticipée (le coup rapide y marche toujours, écrit après le geste) ;
 * elle redevient anticipée si un vrai coup rapide y est fait 3 fois de suite.
 */
internal const val DIR_FENETRE = 4

/** Historique d'une direction : « 1 » confirmé, « 0 » annulé, le plus récent à la fin (fonction pure, testée). */
internal fun ajouterHistorique(h: String, confirme: Boolean): String = (h + if (confirme) "1" else "0").takeLast(DIR_FENETRE)
internal fun directionTropAnnulee(h: String): Boolean = h.length >= DIR_FENETRE && h.count { it == '0' } >= 3

/** 3.496 : contexte d'une direction, appris à part : au poste (L2 tenue) ou libre. */
internal fun contexteDirection(l2: Boolean, r2: Boolean = false): String = if (l2) "L2" else if (r2) "R2" else "libre"
/** Contexte noté au moment du coup anticipé (pour le bilan à la confirmation ou à l'annulation). */
internal var contexteAnticipe = "libre"

internal fun cleDirection(cle: String, ctx: String, d: Int) = "antDir_${cle}_${ctx}_$d"

internal fun MainActivity.directionEvitee(d: Int, ctx: String): Boolean =
    reglageAutoActif() && directionTropAnnulee(getSharedPreferences("etat", Context.MODE_PRIVATE).getString(cleDirection(jeuAnticipation(), ctx, d), "") ?: "")

private fun nomContexte(ctx: String) = when (ctx) { "L2" -> " avec L2 tenue"; "R2" -> " avec R2 tenue"; else -> "" }

internal fun MainActivity.noterDirection(d: Int, confirme: Boolean) {
    if (d < 0 || !reglageAutoActif()) return
    val ctx = contexteAnticipe
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = cleDirection(jeuAnticipation(), ctx, d)
    val avant = p.getString(k, "") ?: ""
    val apres = ajouterHistorique(avant, confirme)
    p.edit().putString(k, apres).apply()
    if (directionTropAnnulee(apres) && !directionTropAnnulee(avant)) noterJournal("Réglage auto", "coup anticipé ${DIRECTIONS[d]}${nomContexte(ctx)} : 3 annulés sur 4", "direction plus anticipée", false)
}

/** Coup rapide confirmé dans une direction non anticipée : il compte pour la rouvrir (3 vrais coups de suite), dans son contexte. */
internal fun MainActivity.coupDansDirection(d: Int, l2: Boolean, r2: Boolean = false) {
    if (d < 0 || !reglageAutoActif()) return
    val ctx = contexteDirection(l2, r2)
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = cleDirection(jeuAnticipation(), ctx, d)
    val h = p.getString(k, "") ?: ""
    if (!directionTropAnnulee(h)) return
    val apres = ajouterHistorique(h, true)
    p.edit().putString(k, apres).apply()
    if (!directionTropAnnulee(apres)) noterJournal("Réglage auto", "coup rapide ${DIRECTIONS[d]}${nomContexte(ctx)} : vrais coups répétés", "direction de nouveau anticipée", false)
}

internal fun MainActivity.directionsEviteesTexte(cle: String): String {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    return listOf("libre" to "", "L2" to " (L2 tenue)", "R2" to " (R2 tenue)").joinToString("") { (ctx, nom) ->
        val l = (0..7).filter { directionTropAnnulee(p.getString(cleDirection(cle, ctx, it), "") ?: "") }.map { DIRECTIONS[it] }
        if (l.isEmpty()) "" else "\nPas anticipé$nom : ${l.joinToString(", ")}"
    }
}


/** 3.497 : une fois, le seuil du coup anticipé du Shooteur de 2K26 repart de 50 % (il était monté au maximum à cause des tirs, désormais écartés par direction). */
internal fun MainActivity.seuilShooteurRemisUneFois() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (p.getBoolean("seuilShooteur50", false)) return
    p.edit().putFloat("anticipSeuil_nba2k26.nbashooteur", 0.50f).putBoolean("seuilShooteur50", true).apply()
}


/*
 * Armement (3.501) : quand les 8 coups rapides du stick droit mènent tous à la même technique (2K26 : le tir ultra-précis), la direction ne compte pas.
 * Cette technique est donc écrite d'avance, stick au repos depuis 0,5 s, et le stick y revient au lieu de sa base : au moment du coup, rien à écrire.
 * Pas d'armement quand une gâchette est tenue (ses règles passent avant), quand une direction est écartée (gestes tenus, comme le tir vers le bas),
 * ni quand une autre règle occupe le stick droit (il n'est armé que depuis sa base).
 */
internal const val ARMEMENT_MS = 500L

/** Technique commune aux 8 coups rapides, ou null si elles diffèrent ou manquent (fonction pure, testée). */
internal fun techniqueUnique(coupsDir: List<String?>, coup: String?): String? {
    if (coupsDir.all { it == null }) return coup
    if (coupsDir.any { it == null }) return null
    return coupsDir.distinct().singleOrNull()
}

internal fun MainActivity.armementActif(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("armement", true)

internal fun MainActivity.regleArmement(): String? {
    if (!anticipationActive() || !armementActif() || gachetteTenue[0] || gachetteTenue[1]) return null
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    val r = techniqueUnique((0..7).map { p.getString("sCoupDir_${pr}_${it}_1", null) }, p.getString("sCoup_${pr}_1", null)) ?: return null
    if ((0..7).any { directionEvitee(it, "libre") }) return null
    return r
}

/** Le stick droit porte déjà la technique armée. */
internal fun MainActivity.estArme(): Boolean {
    val r = regleArmement() ?: return false
    return getSharedPreferences("etat", Context.MODE_PRIVATE).getString("valeurStick_${scufProfile}_1", null) == r
}

private var jetonArmement = 0

/** Stick droit revenu au repos : s'il est sur sa base, il est armé 0,5 s plus tard (s'il est resté au repos). */
internal fun MainActivity.planifierArmement() {
    val jeton = ++jetonArmement
    main.postDelayed({
        if (jeton != jetonArmement || stickAmplitude[1] >= 0.2f || coupActif[1] || anticipe[1]) return@postDelayed
        val r = regleArmement() ?: return@postDelayed
        val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
        val v = p.getString("valeurStick_${pr}_1", null)
        if (v == r || (v != null && v != p.getString("sRetour_${pr}_1", null))) return@postDelayed
        passeDroit = true
        demanderStick(1, r, "armement : coup rapide prêt")
    }, ARMEMENT_MS)
}

/** 3.501 : habitude « en déplacement » (stick gauche poussé, sans gâchette) : écrite d'avance si aucune règle du stick gauche n'occupe déjà le stick droit. */
internal fun MainActivity.predireDeplacement() {
    if (!anticipationActive() || gachetteTenue[0] || gachetteTenue[1]) return
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    if (prefs.contains("sPousse_${pr}_1") || !aUnCoupRapide(prefs, pr, 1)) return
    val regle = habitudeNette(lireComptes(prefs.getString("habit_${jeuAnticipation()}_G", null))) ?: return
    preparerLienRapide()
    demanderStick(1, regle, "coup prévu (habitude : en déplacement)")
}
