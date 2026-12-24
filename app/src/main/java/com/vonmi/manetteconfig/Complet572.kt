package com.vonmi.manetteconfig

import android.content.Context
import android.content.SharedPreferences

/*
 * 3.572 :
 * 1. Gâchettes en course courte : la position envoyée par la manette reste petite (mesuré : L2 20, R2 14 à fond, 0 au repos). L'ancien seuil fixe de 20
 *    ne voyait jamais R2. Chaque gâchette a maintenant son échelle : la plus forte valeur de ses 30 derniers appuis.
 * 2. Pack de NBA 2K26 dont les techniques du stick droit dépendent des gâchettes (3.574 : les 5 postes, plus bas).
 */

/** Plus petite valeur qui compte comme un appui, et valeur sous laquelle la gâchette est lâchée. Au repos, la manette envoie 0. */
internal const val GACHETTE_APPUI_MIN = 6
internal const val GACHETTE_LACHEE_MAX = 2
internal const val GACHETTE_MEMOIRE = 30

/**
 * Échelle d'une gâchette d'après ses appuis récents (pur, testé) : marche en course courte comme en course longue.
 * 5.53 : l'échelle était le plus fort des 30 derniers appuis. Un seul appui profond (111, l'interrupteur touché ou forcé) au milieu d'une course courte (22 à fond) et les 29 appuis suivants n'étaient plus vus :
 * sur son journal du 24/12, 13 appuis de L2 mesurés, 2 vus. Maintenant, dès que le dernier appui est court, seuls les appuis courts qui le précèdent comptent ; un appui profond reprend l'échelle longue tout de suite.
 */
internal class EchelleGachette {
    private val pics = ArrayDeque<Int>()
    private var pic = 0
    var appuis = 0; private set
    var maximum = 0; private set

    /** 3.618 : course courte : les 5 derniers appuis ne dépassent pas 40 sur 255 (en course longue, un appui normal dépasse 100). */
    val courte: Boolean get() = pics.size >= 5 && pics.takeLast(5).all { it < COURSE_COURTE_MAX } && pic < COURSE_COURTE_MAX

    /** 5.53 : rien ne dit que la course est longue en ce moment (dernier appui et appui en cours sous 40) : un retour à 0 peut être un rebond, dès le premier appui. */
    val petite: Boolean get() = pic < COURSE_COURTE_MAX && (pics.lastOrNull() ?: 0) < COURSE_COURTE_MAX

    /** 5.30 : course longue vue à coup sûr : les 5 derniers appuis dépassent 100 sur 255. */
    val longue: Boolean get() = pics.size >= 5 && pics.takeLast(5).all { it > 100 }

    fun valeur(b: Int): Float {
        if (b > maximum) maximum = b
        if (b > pic) pic = b
        if (b <= GACHETTE_LACHEE_MAX) {
            if (pic >= GACHETTE_APPUI_MIN) { pics.addLast(pic); appuis++; while (pics.size > GACHETTE_MEMOIRE) pics.removeFirst() }
            pic = 0
            return 0f
        }
        val recents = if (petite) pics.takeLastWhile { it < COURSE_COURTE_MAX } else pics
        val echelle = maxOf(pic, recents.maxOrNull() ?: 0)
        return if (echelle < GACHETTE_APPUI_MIN) 0f else (b.toFloat() / echelle).coerceAtMost(1f)
    }
}
internal val echellesGachettes = arrayOf(EchelleGachette(), EchelleGachette())

/**
 * 3.574 : un seul pack de 2K26, les 5 postes. Sans gâchette : Arrière ; R2 : Ailier ; L2 : Pivot ; L2 + R2 : Ailier fort ; rotations et double coup : Meneur.
 * Règles du stick droit par poste : haut, bas, gauche, droite, puis stick à fond.
 */
internal const val PACK_COMPLET = "nbapostes"
internal val POSTES = listOf("Arrière", "Ailier", "Pivot", "Ailier fort")
internal val SUFFIXES_POSTES = listOf("R2", "L2", "LR")
internal val TIRS_POSTES: Map<String, List<String>> = mapOf(
    "R2" to listOf("tir_dunk", "tir_layup", "tir_eurostep", "tir_reverse", "tir_dunkcontact"),
    "L2" to listOf("tir_crochet", "tir_fadeposte", "tir_brasroule", "tir_dunkposte", "tir_poste"),
    "LR" to listOf("tir_dunk2mains", "tir_hopposte", "tir_doublepasposte", "tir_pardessous", "tir_claquette"))
internal val REGLES_POSTES: List<Pair<String, String>> = TIRS_POSTES.flatMap { (x, l) -> l.mapIndexed { d, t -> (if (d < 4) "sDir${x}_PR_$d" else "sFond${x}_PR") to t } } +
    listOf("sRotL2_PR_0" to "nba_dropstep", "sRotL2_PR_1" to "nba_renverseposte", "sRotL2_PR_2" to "nba_retourner", "sRotL2_PR_3" to "nba_stepaway")

internal object Finition { var poste = 0; var reporte = false; val tirs = IntArray(4) }

/** Poste selon les gâchettes : 0 Arrière, 1 Ailier (R2), 2 Pivot (L2), 3 Ailier fort (L2 + R2) (fonction pure, testée). */
internal fun posteVoulu(l2: Boolean, r2: Boolean): Int = (if (r2) 1 else 0) + (if (l2) 2 else 0)

private fun suffixePoste(st: Int): String? = if (st == 1) SUFFIXES_POSTES.getOrNull(Finition.poste - 1) else null

internal fun packComplet(p: SharedPreferences, pr: Int): Boolean = p.contains("sFondR2_${pr}_1")

/** Règle d'une direction du stick : celle du poste choisi par les gâchettes au départ du geste, si le pack en a une. */
internal fun regleDirectionTir(p: SharedPreferences, pr: Int, d: Int, st: Int): String? =
    suffixePoste(st)?.let { p.getString("sDir${it}_${pr}_${d}_1", null) } ?: p.getString("sDir_${pr}_${d}_$st", null)

internal fun regleFondTir(p: SharedPreferences, pr: Int, st: Int): String? =
    suffixePoste(st)?.let { p.getString("sFond${it}_${pr}_1", null) } ?: p.getString("sFond_${pr}_$st", null)

/** À chaque position des sticks : le choix du poste se fait au départ du geste et ne change plus jusqu'au retour du stick au centre. */
internal fun MainActivity.suiviFinition() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (!packComplet(p, scufProfile)) { Finition.poste = 0; Finition.reporte = false; return }
    if (kotlin.math.hypot(stickX[1], stickY[1]) >= 0.3f) return
    Finition.poste = posteVoulu(gachetteTenue[0], gachetteTenue[1])
    if (Finition.reporte && !coupEnCours()) {
        Finition.reporte = false
        retourStick(1)?.let { demanderStick(1, it, "gâchette changée pendant un tir : poste ${nomsPostes()[Finition.poste]}") }
    }
}

/** L2 ou R2 prise ou lâchée pendant que le stick droit tire : sa règle attend la fin du geste (vrai), pour ne rien changer en plein tir. */
internal fun MainActivity.reporterR2(st: Int): Boolean {
    if (st != 1 || kotlin.math.hypot(stickX[1], stickY[1]) < 0.3f) return false
    if (!packComplet(getSharedPreferences("etat", Context.MODE_PRIVATE), scufProfile)) return false
    Finition.reporte = true
    return true
}

internal fun MainActivity.nomsPostes(): List<String> = if (jeuAnticipation().startsWith("fc24")) POSTES_FC24 else POSTES

internal fun MainActivity.texteGachettes572(): String = "Rebonds de gâchette évités : $rebondsEvites · lâcher net posé : ${LacherNet.poses} fois · R2 en course ${if (echellesGachettes[1].courte) "courte" else "longue"}\nGâchettes (position envoyée par la manette) : " +
    (0..1).joinToString(" ; ") { "${if (it == 0) "L2" else "R2"} au plus ${echellesGachettes[it].maximum}, ${echellesGachettes[it].appuis} appuis" } +
    " · stick droit tenu, par poste : " + POSTES.indices.joinToString(", ") { "${nomsPostes()[it]} ${Finition.tirs[it]}" }
