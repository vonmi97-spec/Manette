package com.vonmi.manetteconfig

import android.content.Context

/**
 * 17.8 : lâcher lourd du stick gauche. Après une course à fond, la force tombe d'un coup dès que le pouce revient, comme un poids qu'on lâche.
 * L'arrêt net d'avant coupait vers 48 à 67 % de course ; avec la fermeté « extrême + », la courbe normale coupe déjà là : il ne servait plus à rien (91 ms dans les deux cas pour passer sous 25 % de force).
 * Calculé sur ses lâchers (1 993 dans FC 24, 1 123 dans NBA 2K26, 1 169 dans Dragon Age) : « lourd » 74, 73 et 75 ms ; « très lourd » 61, 60 et 62 ms.
 * En échange, quand le pouce se relâche sans vouloir s'arrêter, la force tombe sous 25 % dans 29 puis 35 % des cas au lieu de 18 (FC 24).
 * Aucune écriture de plus : c'est la courbe de l'arrêt net qui change. Le réglage en ligne n'a pas d'arrêt net : il n'y agit pas.
 */
internal object LacherLourd {
    val NOMS = listOf("comme maintenant", "lourd", "très lourd"); @Volatile var niveau = 0
    /** Course où la force est presque nulle, puis où elle est entière. */
    private val COUPES = listOf(null, 62 to 76, 68 to 80)
    private val REGLES = setOf("tq_arretlarge", ArretNet.REGLAGE, ArretNet.REGLAGE_VIF)
    /** Courbe à poser à la place de l'arrêt net, null : rien à changer (fonction pure, testée). */
    fun courbe(side: Int, regle: String?, niveau: Int): List<Pair<Int, Int>>? { val (a, b) = COUPES.getOrNull(niveau) ?: return null
        if (side != 0 || regle == null || regle.substringAfter(":").substringBefore("__") !in REGLES) return null
        val m = (a + b) / 2; return CurvePoints.clean(listOf(0 to 0, a / 4 to 1, a / 2 to 1, a * 3 / 4 to 2, a to 3, m to 51, b to 100, b + (100 - b) / 4 to 100, b + (100 - b) / 2 to 100, b + (100 - b) * 3 / 4 to 100, 100 to 100)) }
    fun signature(side: Int) = if (side == 0 && niveau > 0) "|ll$niveau" else ""
}
private fun MainActivity.llP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireLacherLourd() { LacherLourd.niveau = llP().getInt("lacherLourd", 0).coerceIn(0, 2) }
internal fun detailLacherLourd(): String = "Quand tu lâches après une course à fond : " + LacherLourd.NOMS[LacherLourd.niveau]
internal fun MainActivity.choisirLacherLourd() { val x = LacherLourd
    dialogue().setTitle("Stick gauche : le lâcher").setSingleChoiceItems(arrayOf("Comme maintenant\nla force tombe en 91 ms environ", "Lourd\nenviron 74 ms", "Très lourd\nenviron 61 ms ; garde bien le pouce au bord en courant"), x.niveau) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        llP().edit().putInt("lacherLourd", i).apply(); x.niveau = i; oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal("Stick gauche", "lâcher", x.NOMS[i], false); toast("Lâcher : ${x.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
