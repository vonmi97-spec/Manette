package com.vonmi.manetteconfig

import android.content.Context

/**
 * 15.7 : NBA 2K26, le tir à part. Stick droit tenu vers le bas (sans L2 ni R2) : il prend la courbe du tir et la garde jusqu'à la fin de la poussée vers le haut.
 * Le jeu regarde la vitesse du stick entre le bas et le haut, le tempo. Avant, la courbe pouvait changer au passage par le centre, en plein milieu de ce geste.
 * Pendant ce geste, la poussée vers le haut n'est plus prise pour un coup rapide. Le moment de la poussée reste celui du pouce.
 */
internal object TirAPart {
    const val JEU = "nba2k26"; const val REGLE = "$JEU:tq_tirapart"
    const val ETEINT = 0; const val RAPIDE = 1; const val NORMAL = 2; const val LENT = 3; const val DEUX = 4
    val NOMS = listOf("éteint", "tempo plus rapide", "tempo normal", "tempo plus lent", "en deux temps")
    /** Tenue au bord avant de poser la courbe. */
    const val TENUE_MS = 200L
    @Volatile var niveau = ETEINT
    /** Tir reconnu ; vaut seulement tant que le stick droit est « à fond ». */
    var pris = false
    fun actif(jeu: String): Boolean = niveau != ETEINT && jeu.substringBefore(".") == JEU
    /** 15.9 : gâchettes permises pendant le tir : 1 R2, 2 L2. */
    @Volatile var gachettes = 0
    val NOMS_GACHETTES = listOf("sans gâchette seulement", "aussi en course (R2)", "aussi au poste (L2)", "aussi avec R2 et L2")
    /** Ce geste est-il un tir ? Vers le bas, avec les gâchettes permises (fonction pure, testée). */
    fun geste(jeu: String, secteur: Int, l2: Boolean, r2: Boolean): Boolean = actif(jeu) && secteur == 1 && (!r2 || gachettes and 1 != 0) && (!l2 || gachettes and 2 != 0)
    /** Le tempo lent demande presque toute la course : ses degrés sont déjà ceux de la manette, hauteur et fermeté ne les changent pas. */
    private val DEGRES_LENT = DegresFoot.Prereglage("tempolent", "Tempo plus lent", "le stick reste longtemps entre le bas et le haut", mapOf(25 to 13, 50 to 25, 75 to 37, 98 to 43))
    /**
     * 16.4 : en deux temps. Le stick quitte le bord : la force tombe tout de suite sur un palier à 30 %, y reste presque toute la course, et ne remonte qu'au bout. Avec « plus lent », un jeu qui regarde la moitié de la force
     * ne voyait que 54 ms sur 100 ; ici 78, et presque pareil quel que soit son seuil. Palier fini à 74 % et maximum à 86 % : plus loin, un doigt un peu mou en bas lâchait le tir (149 tirs sur 472 au lieu de 27).
     */
    val COURBE_DEUX = listOf(0 to 0, 9 to 12, 18 to 25, 32 to 26, 46 to 27, 60 to 28, 74 to 30, 78 to 53, 82 to 77, 86 to 100, 100 to 100)
    /** Points exacts de la courbe, sans hauteur, fermeté, latitude, longitude ni altitude ; null : la courbe suit les degrés. */
    fun points(regle: String?): List<Pair<Int, Int>>? = if (niveau == DEUX && regle == REGLE) COURBE_DEUX else null
    fun fixe(n: Int): Boolean = n == LENT || n == DEUX
    fun degres(n: Int): DegresFoot.Prereglage? = when (n) { RAPIDE -> DegresFoot.CHEVILLES; NORMAL -> DegresFoot.LOINTAIN; LENT, DEUX -> DEGRES_LENT; else -> null }
    /** Pour un geste régulier de 100 ms du bas vers le haut : temps passé entre 80 % en bas et 80 % en haut, vu par le jeu (fonction pure, testée). */
    fun tempo(c: List<Pair<Int, Int>>, seuil: Int = 80): Int = (0..100).firstOrNull { CurvePoints.atLisse(c, it) >= seuil } ?: 100
    fun signature(side: Int) = if (side != 1 || niveau == ETEINT) "" else "|ta$niveau"

    /** Mesure du pouce, par tir reconnu : poussé vers le haut, ou lâché. */
    var pousses = 0; var laches = 0; var pouceMs = 0L; private var dernierBas = 0L; private var vuHaut = false
    fun debut(t: Long) { pris = true; dernierBas = t; vuHaut = false }
    /** [y] : -1 en bas, 1 en haut. */
    fun suivre(y: Float, t: Long) { if (!pris || vuHaut) return; if (y <= -0.8f) dernierBas = t else if (y >= 0.8f) { vuHaut = true; pousses++; pouceMs += t - dernierBas } }
    fun fin() { if (pris && !vuHaut) laches++; pris = false }
    fun mesure(): String? = if (pousses + laches == 0) null else "Tes tirs : $pousses poussés vers le haut" + (if (pousses > 0) " (pouce : ${pouceMs / pousses} ms en moyenne)" else "") + ", $laches lâchés"
}
private fun MainActivity.taP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireTirAPart() { TirAPart.niveau = taP().getInt("tirAPart", TirAPart.ETEINT).coerceIn(0, 4) }
/** Un tir reconnu garde sa courbe : rien d'autre ne s'écrit sur le stick droit. */
internal fun MainActivity.tirAPartEnCours(): Boolean = TirAPart.pris && stickAFond[1]
internal fun MainActivity.gesteTirAPart(): Boolean = !modePrudent() && TirAPart.geste(jeuAnticipation(), secteurCourant[1], gachetteTenue[0], gachetteTenue[1])

internal fun MainActivity.degresTirAPart(n: Int): DegresFoot.Prereglage? = TirAPart.degres(n)?.let { if (TirAPart.fixe(n)) it else HauteurSticks.regler(it, TirAPart.JEU, 1) }
private fun MainActivity.tempoVu(n: Int): String = degresTirAPart(n)?.let { d -> val c = if (n == TirAPart.DEUX) TirAPart.COURBE_DEUX else DegresFoot.appliquer(d, 0, Altitude.pour(1, TirAPart.JEU)); "\nPour un geste de 100 ms, le jeu voit ${TirAPart.tempo(c, 50)} à ${TirAPart.tempo(c)} ms" } ?: "\nTes tirs gardent leur courbe actuelle"
internal fun MainActivity.detailTirAPart(): String = "Tir : ${TirAPart.NOMS[TirAPart.niveau]}" + (if (TirAPart.niveau == TirAPart.ETEINT) "" else "\nStick tenu vers le bas, puis poussé vers le haut") + (TirAPart.mesure()?.let { "\n$it" } ?: "")

internal fun reglagesTirAPart(): List<ReglageStick> = listOf(ReglageStick(TirAPart.JEU, 1, TirAPart.REGLE.substringAfter(":"), "Technique — Tir à part (stick tenu en bas, puis poussé en haut)", "precis", ajuste = TirInfiniPrecis.AJUSTE,
    regles = List(3) { TirAPart.REGLE }, formes = listOf(Curve.TIR_DEBUT_DOUX), explicite = true, forme = TirInfiniPrecis.FORME))

internal fun MainActivity.choisirTirAPart() {
    dialogue().setTitle("Stick droit : le tir à part\nTiens le stick en bas, puis pousse vers le haut")
        .setSingleChoiceItems(TirAPart.NOMS.mapIndexed { i, t -> t.replaceFirstChar { it.uppercase() } + tempoVu(i) }.toTypedArray(), TirAPart.niveau) { d, i -> d.dismiss(); poserTirAPart(i) }
        .setNegativeButton("Fermer", null).show()
}
private fun MainActivity.poserTirAPart(n: Int) {
    if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return }
    taP().edit().putInt("tirAPart", n).apply(); TirAPart.niveau = n; TirAPart.pris = false
    main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
    noterJournal("Stick droit", "tir à part", TirAPart.NOMS[n], false); toast("Tir : ${TirAPart.NOMS[n]}"); rebuildKeepScroll()
}
