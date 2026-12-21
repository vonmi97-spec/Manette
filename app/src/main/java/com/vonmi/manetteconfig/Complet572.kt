package com.vonmi.manetteconfig

import android.content.Context
import android.content.SharedPreferences

/*
 * 3.572 :
 * 1. Gâchettes en course courte : la position envoyée par la manette reste petite (mesuré : L2 20, R2 14 à fond, 0 au repos). L'ancien seuil fixe de 20
 *    ne voyait jamais R2. Chaque gâchette a maintenant son échelle : la plus forte valeur de ses 30 derniers appuis.
 * 2. Pack Shooteur complet (NBA 2K26) : R2 tenue sans L2, le stick droit tenu prend les finitions du Finisseur ; sans R2, ou avec L2, les tirs du Shooteur ;
 *    double coup et rotations : les dribbles du Meneur (avec L2 tenue, les rotations gardent les step-backs du Shooteur).
 */

/** Plus petite valeur qui compte comme un appui, et valeur sous laquelle la gâchette est lâchée. Au repos, la manette envoie 0. */
internal const val GACHETTE_APPUI_MIN = 6
internal const val GACHETTE_LACHEE_MAX = 2
internal const val GACHETTE_MEMOIRE = 30

/** Échelle d'une gâchette d'après ses appuis récents (pur, testé) : marche en course courte comme en course longue. */
internal class EchelleGachette {
    private val pics = ArrayDeque<Int>()
    private var pic = 0
    var appuis = 0; private set
    var maximum = 0; private set

    fun valeur(b: Int): Float {
        if (b > maximum) maximum = b
        if (b > pic) pic = b
        if (b <= GACHETTE_LACHEE_MAX) {
            if (pic >= GACHETTE_APPUI_MIN) { pics.addLast(pic); appuis++; while (pics.size > GACHETTE_MEMOIRE) pics.removeFirst() }
            pic = 0
            return 0f
        }
        val echelle = maxOf(pic, pics.maxOrNull() ?: 0)
        return if (echelle < GACHETTE_APPUI_MIN) 0f else (b.toFloat() / echelle).coerceAtMost(1f)
    }
}
internal val echellesGachettes = arrayOf(EchelleGachette(), EchelleGachette())

/** Règles du stick droit R2 tenue : celles du Finisseur, dans l'ordre haut, bas, gauche, droite, puis stick à fond. */
internal const val PACK_COMPLET = "nbashooteur"
internal val FINITIONS_R2: List<Pair<String, String>> = listOf(
    "sDirR2_PR_0" to "tir_dunk", "sDirR2_PR_1" to "tir_layup", "sDirR2_PR_2" to "tir_eurostep", "sDirR2_PR_3" to "tir_reverse", "sFondR2_PR" to "tir_dunkcontact")
/** L2 tenue : les rotations du Shooteur. */
internal val ROTATIONS_L2_SHOOTEUR: List<Pair<String, String>> = listOf(
    "sRotL2_PR_0" to "nba_stepback", "sRotL2_PR_1" to "nba_tmstepback", "sRotL2_PR_2" to "tir_arcencielplus", "sRotL2_PR_3" to "tir_arcenciel")

internal object Finition { var tir = false; var reporte = false; var tirs = 0 }

/** Finition au panier : R2 tenue et pas L2 (fonction pure, testée). */
internal fun finitionVoulue(l2: Boolean, r2: Boolean): Boolean = r2 && !l2

internal fun packComplet(p: SharedPreferences, pr: Int): Boolean = p.contains("sFondR2_${pr}_1")

/** Règle d'une direction du stick : avec R2 au départ du geste, celle du Finisseur si le pack en a une. */
internal fun regleDirectionTir(p: SharedPreferences, pr: Int, d: Int, st: Int): String? =
    (if (st == 1 && Finition.tir) p.getString("sDirR2_${pr}_${d}_1", null) else null) ?: p.getString("sDir_${pr}_${d}_$st", null)

internal fun regleFondTir(p: SharedPreferences, pr: Int, st: Int): String? =
    (if (st == 1 && Finition.tir) p.getString("sFondR2_${pr}_1", null) else null) ?: p.getString("sFond_${pr}_$st", null)

/** À chaque position des sticks : le choix finition ou tir se fait au départ du geste et ne change plus jusqu'au retour du stick au centre. */
internal fun MainActivity.suiviFinition() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (!packComplet(p, scufProfile)) { Finition.tir = false; Finition.reporte = false; return }
    if (kotlin.math.hypot(stickX[1], stickY[1]) >= 0.3f) return
    Finition.tir = finitionVoulue(gachetteTenue[0], gachetteTenue[1])
    if (Finition.reporte && !coupEnCours()) {
        Finition.reporte = false
        retourStick(1)?.let { demanderStick(1, it, if (gachetteTenue[1]) "tenue de R2" else "relâchement de R2") }
    }
}

/** R2 prise ou lâchée pendant que le stick droit tire : sa règle attend la fin du geste (vrai), pour ne rien changer en plein tir. */
internal fun MainActivity.reporterR2(source: Int, st: Int): Boolean {
    if (source != 1 || st != 1 || kotlin.math.hypot(stickX[1], stickY[1]) < 0.3f) return false
    if (!packComplet(getSharedPreferences("etat", Context.MODE_PRIVATE), scufProfile)) return false
    Finition.reporte = true
    return true
}

internal fun texteGachettes572(): String = "Gâchettes (position envoyée par la manette) : " +
    (0..1).joinToString(" ; ") { "${if (it == 0) "L2" else "R2"} au plus ${echellesGachettes[it].maximum}, ${echellesGachettes[it].appuis} appuis" } +
    " · tirs maintenus avec R2 (finitions) : ${Finition.tirs}"
