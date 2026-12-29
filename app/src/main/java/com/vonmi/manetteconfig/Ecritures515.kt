package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.515 : encore moins d'écritures.
 * 1. Coup couvert par le bord : avec la courbe mixte, quand le stick droit porte déjà le bord du coup simple qu'on fait, rien n'est écrit
 *    au moment du coup (ni le coup, ni le retour) : le pic du geste a déjà la sensibilité du coup.
 * 2. Écriture directe pour tous les changements : les blocs calculés pour chaque réglage (sticks et gâchettes) sont gardés et renvoyés tels quels
 *    la fois suivante, avant le calcul ; le calcul qui suit ne renvoie rien s'il trouve la même chose (et corrige sinon).
 * 3. Relectures espacées : après 200 écritures sans réponse vérifiées sans perte, une seule sur cinq est relue ; à la moindre perte, toutes.
 * 4. Bord de la gâchette : la base d'une gâchette prend, au milieu, la courbe de sa règle « mi-course » et, en fin de course, celle de sa règle
 *    « écrasée », quand elles ont le même objectif et la même course ; ces deux règles n'ont alors plus rien à écrire.
 */
internal val coupParBord = BooleanArray(2)
internal var coupsCouverts = 0
internal var gachettesCouvertes = 0
internal var directesAutres = 0
internal var relecturesSautees = 0

internal fun MainActivity.coupParBordActif(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("coupParBord", true)
internal fun MainActivity.ecritureDirecteToutActive(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("directeTout", true)
internal fun MainActivity.bordGachetteActif(): Boolean = !modePrudent() && getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("bordGachette", true)

/* ---------- 3. Relectures espacées ---------- */
internal const val RELECTURES_SURES = 200
internal const val RELECTURE_UNE_SUR = 5
private var compteurRelecture = 0
/** Faut-il relire cette écriture sans réponse ? (fonction pure, testée) */
internal fun relireEcriture(reussies: Int, rang: Int): Boolean = reussies < RELECTURES_SURES || rang % RELECTURE_UNE_SUR == 0
internal fun MainActivity.relireMaintenant(): Boolean {
    if (modePrudent()) return true
    val ok = getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("verifsOk", 0)
    val r = relireEcriture(ok, compteurRelecture++)
    if (!r) relecturesSautees++
    return r
}
internal fun MainActivity.noterVerification(reussie: Boolean) {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val avant = p.getInt("verifsOk", 0)
    if (reussie) { if (avant < 100000) p.edit().putInt("verifsOk", avant + 1).apply() }
    else { p.edit().putInt("verifsOk", 0).apply(); if (avant >= RELECTURES_SURES) noterJournal("Liaison", "relectures espacées arrêtées", "une perte : chaque écriture est de nouveau relue", false) }
    if (reussie && avant + 1 == RELECTURES_SURES) noterJournal("Liaison", "relectures espacées", "$RELECTURES_SURES écritures sans perte : une sur $RELECTURE_UNE_SUR est relue", false)
}

/* ---------- 4. Bord de la gâchette ---------- */
internal class InfoGachette(val objectif: String, val course: Int, val pts: List<Pair<Int, Int>>)
internal class CouvertureGachette(val mi: String?, val vite: String?)
internal val gachetteCouvre = arrayOf<Set<String>>(emptySet(), emptySet())

internal fun MainActivity.infoGachette(id: String, side: Int): InfoGachette? {
    val rg = regleGachetteDe(id, side) ?: return null
    val a = ACTIONS_GACHETTE.firstOrNull { it.id == rg.action } ?: return null
    val profil = rg.reglage?.profil ?: profilGachette(rg.jeu?.id ?: "", side, a.id)
    val place = hauteurPour(a.objectif)
    val pts = if (profil != null) pointsPlaces(profil.formes, place) else combinaisonPlacee(a.objectif, place).second
    return InfoGachette(a.objectif, profil?.course ?: courseObjectif(a.objectif), pts)
}

/** Règles « mi-course » et « écrasée » que la base de cette gâchette peut porter (même objectif, même course ; jamais en F1). */
internal fun MainActivity.couvertureGachette(side: Int, id: String): CouvertureGachette {
    val rien = CouvertureGachette(null, null)
    if (!bordGachetteActif() || accordG(DegresFoot.jeuDe(id), side) != null) return rien   // 9.7 : une gâchette réglée par la symbiose ne porte pas la mi-course dans sa courbe
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val pr = scufProfile
    val mi = p.getString("gMi_${pr}_$side", null); val vite = p.getString("gVite_${pr}_$side", null)
    if (id == mi || id == vite || id.substringBefore(":") == "f1") return rien
    val base = infoGachette(id, side) ?: return rien
    fun ok(r: String?): Boolean = r != null && r != id && infoGachette(r, side)?.let { it.objectif == base.objectif && it.course == base.course } == true
    return CouvertureGachette(mi.takeIf { ok(it) }, vite.takeIf { ok(it) })
}

internal fun MainActivity.suffixeGachette(side: Int, id: String): String {
    if (DeclicSeul.gachette(DegresFoot.jeuDe(id), side, gachetteEstLongue(side))) return ""   // 25.1
    val c = couvertureGachette(side, id)
    return (if (c.mi == null && c.vite == null) "" else "|gm:${c.mi}@${seuilRegle(2)}-${seuilRegle(3)}|gv:${c.vite}") + signatureAnglesG(side, id)   // 8.2, 9.3
}

internal fun MainActivity.avecBordGachette(side: Int, id: String, pts: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val c = couvertureGachette(side, id)
    val mi = c.mi?.let { infoGachette(it, side)?.pts }; val vite = c.vite?.let { infoGachette(it, side)?.pts }
    gachetteCouvre[side] = setOfNotNull(c.mi.takeIf { mi != null }, c.vite.takeIf { vite != null })
    if (mi == null && vite == null) return pts
    return courbeGachetteMixte(pts, mi, vite, seuilRegle(2).toInt(), seuilRegle(3).toInt())
}

/**
 * Courbe de gâchette mixte (fonction pure, testée) : la base, la courbe « mi-course » dans la bande (fondue sur 10 points de chaque côté),
 * et la courbe « écrasée » de 85 à 100 % ; jamais décroissante.
 */
internal fun courbeGachetteMixte(base: List<Pair<Int, Int>>, mi: List<Pair<Int, Int>>?, vite: List<Pair<Int, Int>>?, bas: Int = 30, haut: Int = 70): List<Pair<Int, Int>> {
    var prec = Int.MIN_VALUE
    return base.sortedBy { it.first }.map { (x, y) ->
        var v = y.toFloat()
        if (mi != null) {
            val w = when { x <= bas - 10 || x >= haut + 10 -> 0f; x < bas -> (x - (bas - 10)) / 10f; x > haut -> ((haut + 10) - x) / 10f; else -> 1f }
            v = v * (1 - w) + interpoler(mi, x) * w
        }
        if (vite != null) { val w = ((x - 85) / 15f).coerceIn(0f, 1f); v = v * (1 - w) + interpoler(vite, x) * w }
        val yy = maxOf(Math.round(v).coerceIn(0, 100), if (prec == Int.MIN_VALUE) 0 else prec)
        prec = yy
        x to yy
    }
}

/** Règle « mi-course » ou « écrasée » d'une gâchette : rien à écrire si la base la porte déjà. */
internal fun MainActivity.demanderGachetteSauf(s: Int, regle: String, raison: String) {
    if (regle in gachetteCouvre[s]) { gachettesCouvertes++; noterJournal(if (s == 0) "L2" else "R2", raison, "déjà dans la courbe de la gâchette : rien écrit", false); return }
    demanderAction(s, regle, raison)
}

internal fun texteEcritures515(): String? {
    if (coupsCouverts + gachettesCouvertes + directesAutres + relecturesSautees == 0) return null
    return "Écritures évitées : $coupsCouverts coups couverts par le bord, $gachettesCouvertes gestes de gâchette couverts, " +
        "$directesAutres changements écrits en direct, $relecturesSautees relectures sautées"
}
