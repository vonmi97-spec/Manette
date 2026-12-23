package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/*
 * 4.7 : le dé dans l'oreille (NBA 2K26, FC 24). Personne ne joue vraiment au hasard : une voix souffle « gauche », « droite » ou « tire », tirés au sort.
 * Le dé penche vers le côté délaissé, jamais plus de 3 fois sur 4, pour ne pas créer une nouvelle habitude. Il se tait en défense (L2 tenue il y a moins de 4 s),
 * pendant un geste et quand on ne joue pas. Il souffle, il ne touche à rien.
 */
internal class De(private val hasard: java.util.Random = java.util.Random()) {
    var pas = 20; private var prochain = 0L; private var l2A = Long.MIN_VALUE / 2; private var droitA = Long.MIN_VALUE / 2; private var gaucheA = Long.MIN_VALUE / 2
    /** Consigne en cours : 0 gauche, 1 droite, 2 tire ; −1 aucune. */
    var consigne = -1; private set
    private var consigneA = 0L; var dites = 0; var suivies = 0

    /** Rend la consigne à souffler maintenant, ou null. [g] et [d] : gestes déjà vus à gauche et à droite (testée). */
    fun voir(t: Long, l2: Boolean, gauche: Float, droit: Float, g: Int, d: Int): Int? {
        if (l2) l2A = t; if (droit > 0.2f) droitA = t; if (gauche > 0.3f) gaucheA = t
        if (consigne >= 0 && t - consigneA > DELAI) consigne = -1
        if (t - gaucheA > 3000L) { prochain = 0L; return null }   // pause, menu, temps mort
        if (prochain == 0L) { prochain = t + 4000L; return null }
        if (t < prochain || t - l2A < 4000L || t - droitA < 1200L) return null
        prochain = t + (pas * 1000L * (0.7f + 0.6f * hasard.nextFloat())).toLong()
        val c = if (hasard.nextFloat() < 0.2f) 2 else if (hasard.nextFloat() < partGauche(g, d)) 0 else 1
        consigne = c; consigneA = t; dites++; return c
    }
    /** Un geste a été vu : type 0 rapide, 1 tenu, 2 virage ; côté 0 gauche, 1 droite, −1 sans côté. Le premier après la consigne décide. */
    fun geste(type: Int, cote: Int, t: Long) {
        if (consigne < 0 || t - consigneA > DELAI) return
        if (consigne == 2) { if (type == 1) { suivies++; consigne = -1 } else return } else if (cote >= 0) { if (cote == consigne) suivies++; consigne = -1 }
    }
    companion object { const val DELAI = 8000L
        /** Chance de dire « gauche » : la part de droite dans vos habitudes, entre 1/4 et 3/4 ; une sur deux tant qu'on ne sait pas (fonction pure, testée). */
        fun partGauche(g: Int, d: Int): Float = if (g + d < 20) 0.5f else (d.toFloat() / (g + d)).coerceIn(0.25f, 0.75f)
        fun dit(c: Int, jeu: String) = when (c) { 0 -> "Gauche"; 1 -> "Droite"; else -> if (jeu == "nba2k26") "Tire" else "Passe" } }
}

internal object SuiviDe { val de = De(); var actif = false; var luA = 0L; var depart = IntArray(2) }

internal fun MainActivity.suiviDe(t: Long, gauche: Float, droit: Float) {
    val s = SuiviDe; val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (t - s.luA > 2000L) { s.luA = t; s.actif = p.getBoolean("deOreille", false); s.de.pas = p.getInt("dePas", 20).coerceIn(10, 60) }
    if (!s.actif || Livre.actif && SuiviAnnonces.actif) return   // 5.1 : une seule voix à la fois
    val l = SuiviLisible.l; val g = l.cotes.sumOf { it[0] }; val d = l.cotes.sumOf { it[1] }
    s.de.voir(t, gachetteTenue[0], gauche, droit, g, d)?.let { c -> val m = De.dit(c, SuiviLisible.jeu); crier(m, essai = true); noterJournal("Dé", "soufflé", m, false) }
}

internal fun MainActivity.carteDe(g: JeuReglage, l: Lisible): View {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val s = SuiviDe; val on = p.getBoolean("deOreille", false)
    val pg = Math.round(De.partGauche(l.cotes.sumOf { it[0] }, l.cotes.sumOf { it[1] }) * 100)
    val v = arrayListOf<View>(title("🎲 Le dé dans l'oreille"), switchRow("Me souffler une consigne pendant que j'attaque", on) { c -> p.edit().putBoolean("deOreille", c).apply(); s.luA = 0L; if (c) { s.de.dites = 0; s.de.suivies = 0; s.depart = IntArray(2) { i -> l.cotes.sumOf { it[i] } }; preparerVoixDe() }; rebuildKeepScroll() },
        body("« Gauche », « droite » ou « ${De.dit(2, g.id).lowercase()} », tirés au sort. Entre gauche et droite, le dé dit gauche $pg fois sur 100 : il penche vers le côté que tu oublies."))
    if (on) { v.add(liveSlider("Une consigne environ toutes les", 10, 60, p.getInt("dePas", 20), "s") { x -> p.edit().putInt("dePas", x).apply(); s.luA = 0L })
        if (s.de.dites > 0) { val a = l.cotes.sumOf { it[0] } - s.depart[0]; val b = l.cotes.sumOf { it[1] } - s.depart[1]
            v.add(label("Consignes : ${s.de.dites}, suivies : ${s.de.suivies}")); if (a >= 0 && b >= 0 && a + b >= 10) v.add(body("Depuis que le dé est allumé : à gauche ${a * 100 / (a + b)} fois sur 100 ($a contre $b).")) } }
    if (g.id == "nba2k26" && annoncesActives()) v.add(body("Il se tait tant que l'annonce avant l'attaque est allumée, dans le livre des techniques."))   // 5.1
    v.add(body("Il se tait en défense, quand tu tiens L2, et pendant tes gestes. Suis-le quand c'est jouable : si la voie est bouchée, garde ton idée."))
    v.add(twoButtons("Essayer", { crier(De.dit((0..2).random(), g.id), essai = true) }, "Remettre le compte à zéro", { s.de.dites = 0; s.de.suivies = 0; s.depart = IntArray(2) { i -> l.cotes.sumOf { it[i] } }; rebuildKeepScroll() }))
    return card(*v.toTypedArray())
}
private fun MainActivity.preparerVoixDe() = crier("Le dé est prêt.", essai = true)
