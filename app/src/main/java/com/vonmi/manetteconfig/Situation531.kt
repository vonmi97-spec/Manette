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

/* ---------------- 3.533 : le pack qui suit votre jeu ---------------- */
/*
 * Vos 3 profils portent vos 3 packs et ont les mêmes boutons : la manette passe d'un pack entier à l'autre (une trame, environ 40 ms) selon ce que vous faites :
 *  - Finisseur : L2 tenue longtemps (jeu au poste), ou course (stick gauche à fond depuis 0,7 s) ;
 *  - Meneur : série de dribbles (2 coups rapides au stick droit en moins de 1,5 s), bascule entre deux gestes (stick droit revenu au centre) ;
 *  - sinon : le pack choisi (celui du profil de départ).
 * Sortie : L2 lâchée, stick gauche sous 50 % depuis 0,3 s, ou 2 s sans coup rapide. Pendant une bascule, rien n'est écrit sur le profil de départ (voir 3.532).
 */
internal object Situation { var actif = false; var source = -1; var cible = -1; var bascules = 0; var refus = ""; var raison = "" }
internal const val COURSE_ENTREE_MS = 700L
internal const val COURSE_SORTIE_MS = 300L
internal const val DRIBBLE_FENETRE_MS = 1500L
internal const val DRIBBLE_SORTIE_MS = 2000L

internal fun MainActivity.situationAutorisee(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("situationPack", true)
private fun MainActivity.situationOption(cle: String): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean(cle, cle != "situationCourse")   // 3.534 : course coupée par défaut

/** Profil qui porte le pack donné de 2K26, s'il y en a un. */
internal fun MainActivity.profilDuPack(pack: String): Int? {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val g = JEUX_REGLAGE.firstOrNull { it.id == "nba2k26" } ?: return null
    return (0..2).firstOrNull { pr -> jeuReglageActif(g, pr) && packRetenu(p.getString("packJeu_${pr}_${g.id}", null), packParDefaut(pr, g.id), PACKS_JEU.filter { it.jeu == g.id }.map { it.id }) == pack }
}

/** Situation voulue (fonction pure, testée) : « fin » (Finisseur), « men » (Meneur) ou null. */
internal fun situationVoulue(l2Longue: Boolean, courseMs: Long, sortieCourseMs: Long, coupsRecents: Int, depuisDernierCoupMs: Long, dejaFin: Boolean, dejaMen: Boolean,
                             avecL2: Boolean = true, avecCourse: Boolean = true, avecDribble: Boolean = true): String? = when {
    avecL2 && l2Longue -> "fin"
    avecCourse && (courseMs >= COURSE_ENTREE_MS || (dejaFin && sortieCourseMs < COURSE_SORTIE_MS && courseMs > 0L)) -> "fin"
    avecDribble && (coupsRecents >= 2 || (dejaMen && depuisDernierCoupMs < DRIBBLE_SORTIE_MS)) -> "men"
    else -> null
}

private var courseDepuis = 0L
private var sousCourseDepuis = 0L
private val coupsSituation = ArrayDeque<Long>()
private var evaluationJeton = 0
private var vouluClef = "aucune"
private var vouluDepuis = 0L
internal const val SITUATION_ENTREE_MS = 1000L
internal const val SITUATION_ENTREE_L2_MS = 300L
internal const val SITUATION_SORTIE_MS = 500L

/** Coup rapide confirmé au stick droit : compte pour la série de dribbles. */
internal fun noterCoupSituation() { val t = System.currentTimeMillis(); coupsSituation.addLast(t); while (coupsSituation.size > 6) coupsSituation.removeFirst() }

internal fun MainActivity.planifierSituations() {
    val j = ++evaluationJeton
    fun tick() { main.postDelayed({ if (j == evaluationJeton) { evaluerSituation(); tick() } }, 50L) }
    tick()
}

internal fun MainActivity.evaluerSituation() {
    if (!scuf.ready) return
    if (!situationAutorisee() || miroirActif() || bancActif || prechauffeEnCours) { if (Situation.actif) situationFin("situation coupée"); return }
    val t = System.currentTimeMillis()
    if (stickAmplitude[0] >= 0.9f) { if (courseDepuis == 0L) courseDepuis = t; sousCourseDepuis = 0L }
    else if (stickAmplitude[0] < 0.5f) { if (sousCourseDepuis == 0L) sousCourseDepuis = t; if (t - sousCourseDepuis >= COURSE_SORTIE_MS) courseDepuis = 0L }
    val recents = coupsSituation.count { t - it < DRIBBLE_FENETRE_MS }
    val dernier = coupsSituation.lastOrNull()?.let { t - it } ?: Long.MAX_VALUE
    val fin = profilDuPack("nbafinisseur"); val men = profilDuPack("nbameneur")
    val voulu = situationVoulue(gachetteTenue[0] && gachetteLongue[0], if (courseDepuis > 0L) t - courseDepuis else 0L, if (sousCourseDepuis > 0L) t - sousCourseDepuis else 0L,
        recents, dernier, Situation.actif && Situation.cible == fin, Situation.actif && Situation.cible == men,
        situationOption("situationL2"), situationOption("situationCourse"), situationOption("situationDribble"))
    val cible = when (voulu) { "fin" -> fin; "men" -> men; else -> null }
    val source = if (Situation.actif) Situation.source else scufProfile
    // 3.534 : durées minimales : une situation doit tenir (0,3 s pour L2 tenue longtemps, 1 s sinon) avant la bascule, et le calme 0,5 s avant le retour
    val clef = if (cible == null || cible == source) "aucune" else "$voulu:$cible"
    if (clef != vouluClef) { vouluClef = clef; vouluDepuis = t }
    val tenu = t - vouluDepuis
    if (cible == null || cible == source) { if (Situation.actif && tenu >= SITUATION_SORTIE_MS) situationFin(if (voulu == null) "situation finie" else "retour au pack choisi"); return }
    if (Situation.actif && Situation.cible == cible) return
    if (tenu < (if (gachetteTenue[0] && gachetteLongue[0]) SITUATION_ENTREE_L2_MS else SITUATION_ENTREE_MS)) return
    // une série de dribbles bascule entre deux gestes (stick droit revenu au centre), jamais en plein geste
    if (voulu == "men" && (stickAmplitude[1] >= 0.2f || coupEnCours())) return
    basculerSituation(cible, when (voulu) { "fin" -> if (gachetteTenue[0] && gachetteLongue[0]) "L2 tenue longtemps" else "course"; else -> "série de dribbles" })
}

private fun MainActivity.basculerSituation(cible: Int, raison: String) {
    if (Situation.actif && Situation.cible == cible) return
    if (!Situation.actif) { if (scufActive != scufProfile) return; Situation.source = scufProfile }
    if (!assignationsIdentiques(Miroir.remapLu[Situation.source], Miroir.remapLu[cible])) { Situation.refus = "boutons différents entre le profil ${Situation.source + 1} et le profil ${cible + 1}"; return }
    Situation.refus = ""
    if (Miroir.slot != null || MiroirFond.slot != null || MiroirOracle.slot != null) restaurerMiroir("pack qui suit votre jeu")
    Situation.actif = true; Situation.cible = cible; Situation.raison = raison; Situation.bascules++
    Miroir.ackAttendus++
    scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, cible), enTete = true)
    main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L)
    noterJournal("Situation", "$raison : pack ${nomPackDuProfil(cible)}", "profil ${cible + 1}", true)
    // 3.534 : le pack basculé vit : l'appli applique ses règles sur ce profil, comme si vous l'aviez choisi
    passerAuProfil(cible, "bascule sur le pack ${nomPackDuProfil(cible)}")
}

private fun MainActivity.nomPackDuProfil(pr: Int): String = when (pr) { profilDuPack("nbafinisseur") -> "Finisseur"; profilDuPack("nbameneur") -> "Meneur"; profilDuPack("nbashooteur") -> "Shooteur"; else -> "du profil ${pr + 1}" }

/** Gardée pour les appels existants : L2 tenue longtemps évalue tout de suite. */
internal fun MainActivity.situationL2Longue(s: Int) { if (s == 0) evaluerSituation() }

internal fun MainActivity.situationFin(raison: String) {
    if (!Situation.actif) return
    Situation.actif = false
    Miroir.ackAttendus++
    scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, Situation.source), enTete = true)
    main.postDelayed({ Miroir.ackAttendus = 0 }, 1500L)
    Miroir.retourA = System.currentTimeMillis()
    noterJournal("Situation", raison, "retour sur le profil ${Situation.source + 1}", true)
    passerAuProfil(Situation.source, "retour au pack choisi")
}

/** Réponse « profil actif » pendant une situation : la bascule de l'appli n'est pas un changement de profil. */
internal fun situationReponse(lu: Int): Boolean = (Situation.actif && lu == Situation.cible) || (!Situation.actif && Situation.cible == lu && System.currentTimeMillis() - Miroir.retourA < 1500L)

internal fun MainActivity.texteSituation(): String =
    "Pack qui suit votre jeu : ${if (!situationAutorisee()) "coupé" else if (Situation.refus.isNotEmpty()) "en attente (${Situation.refus})" else "prêt"} · ${Situation.bascules} bascules"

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

/*
 * 3.534 : l'appli passe au profil basculé : ses règles, ses coups armés et ses écritures visent ce profil. Les changements en attente (calculés
 * pour l'autre pack) sont abandonnés, puis chaque stick et chaque gâchette reprend le réglage voulu maintenant dans ce pack (rien n'est écrit s'il y est déjà).
 */
internal fun MainActivity.passerAuProfil(pr: Int, raison: String) {
    fileAuto.vider()
    scufProfile = pr; scufActive = pr
    passeDroit = true
    for (st in 0..1) retourStick(st)?.let { demanderStick(st, it, raison) }
    for (c in 0..1) retourGachette(c)?.let { demanderAction(c, it, raison) }
    planifierArmement()
}
