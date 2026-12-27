package com.vonmi.manetteconfig

import android.content.Context

/**
 * 17.3 : L2 et R2 en deux étages. Étage 1 : juste après le début plat de l'anti-rebond, la force se pose sur un palier et n'en bouge plus. Étage 2 : plus loin, elle monte d'un coup à 100 %.
 * L'endroit du deuxième étage suit ses parties : il pousse L2 loin (89 % de course au milieu de ses appuis), mais R2 seulement à 55 % ; un étage 2 placé à 76 % n'aurait plus donné le plein que dans 27 % de ses appuis de FC 24.
 * Le palier a sa propre courbe : la fermeté ne s'y ajoute pas. L'anti-rebond reste. F1 et le lâcher net gardent la leur.
 */
internal object DeuxEtages {
    val NOMS = listOf("éteint", "premier étage léger", "premier étage moyen"); val FORCES = listOf(0, 30, 50)
    private val DEBUT2 = listOf(60, 54); private val MARGE = 12; private const val MONTEE = 4; private const val FIN2 = 8
    val niveaux = IntArray(2)
    /** Course où commence l'étage 2 ; il s'éloigne si le début plat est long (fonction pure, testée). */
    fun debut2(side: Int, pied: Int) = maxOf(DEBUT2[side], pied + MARGE)
    fun plein(side: Int, pied: Int) = debut2(side, pied) + FIN2
    /** Course longue : 11 points ; le palier monte de 1 % par point, pour rester stable (fonction pure, testée). */
    fun longue(side: Int, niveau: Int, pied: Int): List<Pair<Int, Int>>? { val f = FORCES.getOrElse(niveau) { 0 }; if (f == 0) return null
        val p = maxOf(pied, 4); val a = p + MONTEE; val b = debut2(side, p); val c = plein(side, p); val pas = (100 - c) / 4
        return CurvePoints.clean(listOf(0 to 0, p to 0, a to f, (a + b) / 2 to f + 1, b to f + 2, (b + c) / 2 to (f + 2 + 100) / 2, c to 100, c + pas to 100, c + 2 * pas to 100, c + 3 * pas to 100, 100 to 100)) }
    /** Course courte : chaque pas avant le dernier donne la force de l'étage 1 (fonction pure, testée). */
    fun courte(p: List<Pair<Int, Int>>, niveau: Int): List<Pair<Int, Int>> { val f = FORCES.getOrElse(niveau) { 0 }; return if (f == 0) p else p.map { (x, y) -> x to if (y in 1..99) f else y } }
    fun agit(side: Int, jeu: String?) = niveaux[side] > 0 && jeu != null && jeu != "f1"
    fun pied(side: Int): Int = when (RebondG.niveaux.get(side)) { 3 -> RebondG.PIEDS_EXTREME[side]; 2 -> RebondG.PIEDS[side]; else -> 6 }
    fun signature(side: Int, jeu: String?) = if (agit(side, jeu)) "|de${niveaux[side]}" else ""
}
private fun MainActivity.deP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireDeuxEtages() { for (s in 0..1) DeuxEtages.niveaux[s] = deP().getInt("deuxEtages_$s", 0).coerceIn(0, 2) }
internal fun detailDeuxEtages(): String = "L2 : ${DeuxEtages.NOMS[DeuxEtages.niveaux[0]]} · R2 : ${DeuxEtages.NOMS[DeuxEtages.niveaux[1]]}"
internal fun MainActivity.choisirDeuxEtages() {
    dialogue().setTitle("Course en deux étages").setItems(Array(2) { s -> "${if (s == 0) "L2" else "R2"} : ${DeuxEtages.NOMS[DeuxEtages.niveaux[s]]}" }) { _, s -> choisirDeuxEtages(s) }.setNegativeButton("Fermer", null).show() }
private fun MainActivity.choisirDeuxEtages(s: Int) { val x = DeuxEtages; val nom = if (s == 0) "L2" else "R2"; val p = x.pied(s); val fin = CourseSticks.texteDegres(Math.round(x.debut2(s, p) / 2.5f))
    val aide = if (gachetteEstLongue(s)) "l'étage 2 commence à $fin" else "l'étage 2 est tout au bout"
    dialogue().setTitle("$nom : deux étages").setSingleChoiceItems(arrayOf("Éteint\ncomme avant", "Premier étage léger\n30 % de force, puis tout ; $aide", "Premier étage moyen\n50 % de force, puis tout ; $aide"), x.niveaux[s]) { d, i -> d.dismiss()
        if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); return@setSingleChoiceItems }
        deP().edit().putInt("deuxEtages_$s", i).apply(); x.niveaux[s] = i; main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L)
        noterJournal(nom, "deux étages", x.NOMS[i], false); toast("$nom : ${x.NOMS[i]}"); rebuildKeepScroll() }.setNegativeButton("Fermer", null).show() }
