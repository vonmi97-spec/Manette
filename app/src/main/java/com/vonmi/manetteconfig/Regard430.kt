package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 4.3 : « Il regarde le jeu », essai, jeux d'aventure hors ligne seulement. Le joueur montre deux situations (à pied, en véhicule…) 20 secondes chacune ;
 * l'appli retient ce qui reste stable à l'écran dans chacune (compteurs, cadrage, couleurs), puis les reconnaît et met la vivacité choisie. Elle n'appuie sur rien.
 */
internal const val REGARD_N = 16 * 12 * 3

internal class ModeleRegard(val m: Array<FloatArray>, val v: Array<FloatArray>) {
    /** 0 ou 1 : situation reconnue ; −1 : ni l'une ni l'autre (fonction pure, testée). */
    fun situation(x: FloatArray): Int { val d = FloatArray(2) { c -> var s = 0f; for (i in x.indices) { val e = x[i] - m[c][i]; s += minOf(9f, e * e / (v[c][i] + 25f)) }; s / x.size }
        return if (minOf(d[0], d[1]) > 4f || Math.abs(d[0] - d[1]) < 0.05f) -1 else if (d[0] < d[1]) 0 else 1 }
    fun texte() = (m.toList() + v.toList()).joinToString("|") { l -> l.joinToString(",") { Math.round(it).toString() } }
    companion object {
        fun apprendre(a: List<FloatArray>, b: List<FloatArray>): ModeleRegard { fun moy(l: List<FloatArray>) = FloatArray(REGARD_N) { i -> var s = 0f; for (x in l) s += x[i]; s / l.size }
            fun va(l: List<FloatArray>, m: FloatArray) = FloatArray(REGARD_N) { i -> var s = 0f; for (x in l) s += (x[i] - m[i]) * (x[i] - m[i]); s / l.size }
            val ma = moy(a); val mb = moy(b); return ModeleRegard(arrayOf(ma, mb), arrayOf(va(a, ma), va(b, mb))) }
        fun lire(s: String?): ModeleRegard? { val l = s?.split("|")?.map { p -> p.split(",").mapNotNull { it.toFloatOrNull() }.toFloatArray() } ?: return null; return if (l.size == 4 && l.all { it.size == REGARD_N }) ModeleRegard(arrayOf(l[0], l[1]), arrayOf(l[2], l[3])) else null }
        /** Fiabilité en % : apprise sur une moitié des images, vérifiée sur l'autre (la pire des deux situations). */
        fun fiabilite(a: List<FloatArray>, b: List<FloatArray>): Int { if (a.size < 20 || b.size < 20) return 0
            val m = apprendre(a.take(a.size / 2), b.take(b.size / 2)); fun ok(l: List<FloatArray>, c: Int) = l.drop(l.size / 2).let { z -> z.count { m.situation(it) == c } * 100 / z.size }
            return minOf(ok(a, 0), ok(b, 1)) }
    }
}

/** Situation retenue : la même sur 12 des 15 dernières images (3 s) (testée). */
internal class Lisseur { private val l = ArrayDeque<Int>(); var retenue = -1
    fun ajouter(s: Int): Boolean { l.addLast(s); if (l.size > 15) l.removeFirst(); for (c in 0..1) if (c != retenue && l.count { it == c } >= 12) { retenue = c; return true }; return false } }

/** Image réduite à 16 × 12 cases, trois valeurs par case (fonction pure). */
internal fun resumeImage(y: FloatArray, u: FloatArray, v: FloatArray): FloatArray { val r = FloatArray(REGARD_N); val x0 = (COUL_L * CADRE_G).toInt(); val y0 = (COUL_H * 0.15f).toInt(); val l = (COUL_L * (CADRE_D - CADRE_G)).toInt(); val h = (COUL_H * 0.70f).toInt(); val n = IntArray(16 * 12)
    for (j in 0 until h) for (i in 0 until l) { val c = j * 12 / h * 16 + i * 16 / l; val k = (y0 + j) * COUL_L + x0 + i; n[c]++; r[c * 3] += y[k]; r[c * 3 + 1] += u[k] * 2; r[c * 3 + 2] += v[k] * 2 }
    for (c in n.indices) for (q in 0..2) r[c * 3 + q] = r[c * 3 + q] / maxOf(1, n[c]); return r }

internal object Regard { var phase = 0   // 1 ou 2 : apprentissage ; 3 : reconnaissance
    val vus = arrayOf(ArrayList<FloatArray>(), ArrayList<FloatArray>()); var modele: ModeleRegard? = null; var lisseur = Lisseur(); private var dernier = 0.0; var jeu = ""
    fun image(a: MainActivity, t: Double, y: FloatArray, u: FloatArray, v: FloatArray) {
        if (t - dernier < 0.2) return; dernier = t
        val x = resumeImage(y, u, v)
        if (phase in 1..2) synchronized(vus) { if (vus[phase - 1].size < 100) vus[phase - 1].add(x) } else modele?.let { if (lisseur.ajouter(it.situation(x))) { val s = lisseur.retenue; a.main.post { a.situationVue(s) } } }
    }
}
internal fun nomsSituations(jeu: String): List<String> = when (jeu) { "cp2077" -> listOf("À pied", "En voiture"); "swo" -> listOf("À pied", "En speeder"); "horizon" -> listOf("À pied", "Sur une monture"); "got", "w3", "kcd2" -> listOf("À pied", "À cheval"); else -> listOf("Exploration", "Combat") }

private fun MainActivity.situationVue(s: Int) {
    if (Oeil.mode != 4) return; val g = JEUX_REGLAGE.firstOrNull { it.id == Regard.jeu && jeuReglageActif(it, 0) } ?: return
    val n = getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("regardNiveau_${g.id}_$s", 0); val st = stickRapide(g.id) ?: return
    noterJournal("Il regarde", nomsSituations(g.id)[s], BoutonsRapides.texteNiveau(n), false)
    if (niveauVif(g.id, st) != n) choisirNiveauVif(g, st, n)
}

internal fun MainActivity.finirApprentissage() {
    val r = Regard; val (a, b) = synchronized(r.vus) { r.vus[0].toList() to r.vus[1].toList() }; arreterOeil()
    if (a.size < 40 || b.size < 40) { toast(if (a.size < 40) "Montre maintenant : ${nomsSituations(r.jeu)[0]}" else "Montre maintenant : ${nomsSituations(r.jeu)[1]}"); return }
    val f = ModeleRegard.fiabilite(a, b); val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("regardFiable_${r.jeu}", f)
    if (f >= 85) ed.putString("regardModele_${r.jeu}", ModeleRegard.apprendre(a, b).texte()) else ed.remove("regardModele_${r.jeu}")
    ed.apply(); noterJournal("Il regarde", "apprentissage", "${r.jeu} : reconnu à $f %", false); rebuildKeepScroll()
}

internal fun MainActivity.buildRegard() {
    if (Oeil.mode == 4) { carteEnCours(if (Regard.phase == 3) "🧠 Il regarde le jeu" else "🧠 Il apprend : ${nomsSituations(Regard.jeu)[Regard.phase - 1]}"); return }
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }
    if (g == null || g.id !in TripleCamera.JEUX) { content.addView(card(title("🧠 Il regarde le jeu — essai"), body("Seulement pour les 7 jeux d'aventure, qui se jouent hors ligne. Une appli qui lit l'écran pour changer les réglages peut être interdite en ligne."), button("Mes jeux") { showTab(ONGLET_JEUX) })); return }
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val noms = nomsSituations(g.id); if (Regard.jeu != g.id) { Regard.jeu = g.id; Regard.vus.forEach { it.clear() } }
    val n = Regard.vus.map { it.size }; val f = p.getInt("regardFiable_${g.id}", -1); val m = ModeleRegard.lire(p.getString("regardModele_${g.id}", null))
    fun montrer(i: Int) { Regard.vus[i].clear(); Regard.phase = i + 1; lancerOeil(4) }
    content.addView(card(title("🧠 Il regarde le jeu — essai"), body("Montre-lui deux situations de ${g.nom}, 20 secondes chacune, en bougeant normalement. Il les reconnaîtra ensuite et mettra la vivacité que tu as choisie, quand tu lâches les sticks. Ne déplace plus le téléphone après."),
        twoButtons("${if (n[0] >= 40) "✔ " else ""}Montrer : ${noms[0]}", { montrer(0) }, "${if (n[1] >= 40) "✔ " else ""}Montrer : ${noms[1]}", { montrer(1) }),
        body(when { m != null -> "Reconnu à $f % sur des images jamais vues."; f in 0..84 -> "Reconnu à $f % seulement : trop peu pour s'en servir. Recommence, télé bien dans le cadre."; else -> "Pas encore appris." })))
    if (m == null) return
    val st = stickRapide(g.id) ?: return; val v = arrayListOf<View>(title("Que mettre dans chaque situation ?"), body("Stick ${if (st == 0) "gauche" else "droit"}."))
    for (i in 0..1) { val c = "regardNiveau_${g.id}_$i"; val x = p.getInt(c, 0); v.add(label("${noms[i]} : ${BoutonsRapides.texteNiveau(x)}")); fun mettre(z: Int) { p.edit().putInt(c, z.coerceIn(-BoutonsRapides.MAX, BoutonsRapides.MAX)).apply(); rebuildKeepScroll() }; v.add(twoButtons("− Plus doux", { mettre(x - 1) }, "+ Plus vif", { mettre(x + 1) })) }
    v.add(button("Commencer à regarder") { Regard.modele = m; Regard.lisseur = Lisseur(); Regard.phase = 3; lancerOeil(4) }); content.addView(card(*v.toTypedArray()))
}
