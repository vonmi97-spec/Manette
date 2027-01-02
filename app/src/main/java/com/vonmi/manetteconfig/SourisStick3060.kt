package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 30.6 : « ajoute quand même pour tous les jeux, y compris la visée au stick gauche pour FC ». La souris, c'est un début en ligne droite, puis le déclic ; l'endroit du déclic ne bouge pas.
 * Stick par stick et jeu par jeu, tout éteint au départ. Le stick droit des jeux d'aventure a déjà son bouton « Souris » (30.5).
 * Rejoué sur ses parties avec les anneaux : course de 2K26 et FC 24, 1 à 3 ms d'écart. Dribble de 2K26 : le tir se lâche au même endroit, les petits dribbles partent plus mous.
 * 31.1 : la visée de FC 24 au petit coup de L2 est retirée à sa demande (« ça fait buguer le joueur »). 31.2 : « laisse la visée souris stick gauche » : elle revient, sans L2.
 * F1 : un déclic rendrait le volant quatre fois plus nerveux au milieu ; il a donc la ligne droite seule : braquage à 80 % en 737 ms au lieu de 841, mais la roue bouge de 3,2 au lieu de 2,0 pouce tenu.
 */
internal object SourisStick { val actifs: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    const val VISEE_FOOT = "fc24_visee"; const val VOLANT = "f1_volant"
    fun cle(jeu: String, side: Int) = "${jeu}_$side"
    /** Les sticks réglables ici : 0 gauche, 1 droit. */
    fun sticks(jeu: String): List<Int> = if (jeu == "f1" || jeu !in DeclicSeul.JEUX) emptyList() else if (jeu in ViseeSouple.JEUX) listOf(0) else listOf(0, 1)
    fun agit(jeu: String, side: Int) = side in sticks(jeu) && cle(jeu, side) in actifs
    val volant get() = VOLANT in actifs
    /** 31.2 : la visée souris du stick gauche de FC 24, toujours là, sans L2 : une seule courbe, rien ne s'écrit en match. */
    fun viseeFoot(jeu: String, side: Int) = jeu == "fc24" && side == 0 && VISEE_FOOT in actifs
    /** Où toute la force arrive. Mesuré sur ses matchs du 2 janvier, R2 tenue : sans anneau, à 90 % il court à fond 96 % du temps ; avec l'anneau, ligne finie à l'anneau, 83 % du temps et 98 de force en moyenne (fonction pure, testée). */
    fun finVisee(niveau: Int) = if (niveau == 0) 90 else niveau.coerceIn(50, 85)
    /** 31.4 : la force suit le pouce, puis finit plus vite. Ses matchs du 2 janvier : sans anneau, 90 % de la vitesse en 193 ms au lieu de 256 ; avec, 148 au lieu de 225 ; il dose encore sur 61 et 44 % du stick, au lieu de 72 et 52 (fonction pure, testée). */
    fun coude(fin: Int): List<Pair<Int, Int>> { val a = Math.round(0.55f * fin); val b = Math.round(0.85f * fin); return (0..4).map { Math.round(a * it / 4f) to Math.round(65 * it / 4f) } + (1..3).map { a + Math.round((b - a) * it / 3f) to Math.round(65 + 35 * it / 3f) } + (1..3).map { b + (100 - b) * it / 3 to 100 } }
    /**
     * 31.4 : « dans 2K26 c'est lent », « les deux ». Course : le joueur part dès 5 % de course au lieu d'attendre le déclic. Rejoué sur ses 1142 courses, vitesse 1 : il part après 16 ms au lieu de 74, mi-vitesse 51 au lieu de 75, pleine vitesse pareil ; l'arrêt vient 13 ms plus tard (fonction pure, testée).
     */
    fun courseVive(c: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val b = c.first { it.second >= 98 }.first; if (b < 12) return c; val x1 = maxOf(5, Math.round(b * 0.25f)); val x2 = maxOf(x1 + 1, Math.round(b * 0.6f)); return listOf(0 to 0, x1 to 12, x2 to 55) + (0..7).map { b + (100 - b) * it / 7 to 100 } }
    /** Dribbles de 2K26 : la souris les ralentissait. La force part tout de suite, de 20 à 30, quelle que soit la dureté du gyroscope ; à partir du déclic rien ne bouge, donc le tir se lâche au même moment (fonction pure, testée). */
    fun dribbleVif(c: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val a = palier(c) ?: return c; val x1 = c[1].first; val l = (c[a].first - x1).coerceAtLeast(1); var d = 0
        return c.mapIndexed { i, (x, y) -> if (i == 0 || i > a) x to y else { d = maxOf(d, y, Math.round(20 + 10f * (x - x1) / l)).coerceAtMost(c[a + 1].second); x to d } } }
    private fun palier(c: List<Pair<Int, Int>>) = (2 until c.size - 1).lastOrNull { c[it].second <= 44 && c[it].second - c[it - 1].second <= 2 * (c[it].first - c[it - 1].first) }
    fun poser(jeu: String, side: Int, c: List<Pair<Int, Int>>) = if (jeu != TirAPart.JEU) redresser(c) else if (side == 0) courseVive(c) else dribbleVif(c)
    /** Le début de la courbe, jusqu'au déclic, devient une ligne droite ; le reste ne bouge pas (fonction pure, testée). */
    fun redresser(c: List<Pair<Int, Int>>): List<Pair<Int, Int>> { val a = palier(c) ?: return c; val x0 = minOf(6, c[1].first); val (xa, ya) = c[a]
        return c.mapIndexed { i, p -> if (i == 0 || i >= a) p else { val x = if (i == 1) x0 else p.first; x to Math.round(1 + (ya - 1) * (x - x0) / (xa - x0).toFloat()) } } } }
private fun MainActivity.soP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
internal fun MainActivity.lireSourisStick() { val x = SourisStick; x.actifs.clear(); x.actifs.addAll(soP().getStringSet("souris3060", null).orEmpty()) }
private fun MainActivity.choisirSouris(cle: String, nom: String, on: Boolean) { val x = SourisStick; if (gachetteTenue[0] || gachetteTenue[1] || jeuTousEnCours) { toast("Lâche L2 et R2, puis recommence"); rebuildKeepScroll(); return }
    if (on) x.actifs.add(cle) else x.actifs.remove(cle); soP().edit().putStringSet("souris3060", x.actifs.toSet()).apply(); noterJournal("Réglage", "souris, $nom", if (on) "allumée" else "éteinte", false)
    if (cle == x.VOLANT) { val g = JEUX_REGLAGE.first { it.id == "f1" }; if (jeuReglageActif(g, scufProfile)) jeuReglageAvecPack(g, packChoisi(g)) } else { oublierTramesPretes(); main.removeCallbacks(courseAEcrire); main.postDelayed(courseAEcrire, 300L) }
    toast("🖱️ Souris, $nom : ${if (on) "allumée" else "éteinte"}"); rebuildKeepScroll() }
/** Dans Jouer, pour tous les jeux. */
internal fun MainActivity.carteSouris(jeu: String): View? { val x = SourisStick; val v = arrayListOf<View>(title("🖱️ Souris"))
    fun ligne(cle: String, nom: String, label: String, aide: String) { v.add(switchRow(label, cle in x.actifs) { choisirSouris(cle, nom, it) }); v.add(body(aide)) }
    if (jeu == "f1") ligne(x.VOLANT, "volant", "Volant", "Le volant suit ton pouce en ligne droite. Il tourne plus vite, mais il est moins stable. Demande le volant en trois zones allumé")
    for (s in x.sticks(jeu)) if (s == 0) ligne(x.cle(jeu, 0), "stick gauche", "Stick gauche", if (jeu in ViseeSouple.JEUX || jeu == "kcd2") "La marche suit ton pouce, puis la course au déclic" else if (jeu == TirAPart.JEU) "Le joueur part dès que ton pouce bouge. Il s'arrête un tout petit peu plus tard" else "Le début de la course suit ton pouce. Très peu de différence") else ligne(x.cle(jeu, 1), "stick droit", "Stick droit", if (jeu == TirAPart.JEU) "Les dribbles partent tout de suite, même avec un gyroscope dur. Le tir se lâche au même moment" else if (jeu == "kcd2") "Le début suit ton pouce. Éteins-la si tes coups partent dans la mauvaise direction" else "Le début des gestes suit ton pouce. Peu de différence")
    if (jeu == "fc24") ligne(x.VISEE_FOOT, "visée au stick gauche", "Visée au stick gauche", "La force suit ton pouce tout le temps, sans L2, et la pleine vitesse arrive vite. Pousse un peu moins pour envoyer moins fort ; à fond, tu cours à fond. Elle remplace « Stick gauche » juste au-dessus")
    if (jeu in ViseeSouple.JEUX) v.add(body("Stick droit : choisis « Souris » dans « Visée du stick droit », juste au-dessus"))
    if (x.sticks(jeu).any { !DeclicSeul.stick(jeu, it) }) v.add(body("⚠ N'agit que si le déclic est allumé dans ce jeu : choisis Nerveux ou Éclair"))
    return if (v.size < 2) null else card(*v.toTypedArray()) }
