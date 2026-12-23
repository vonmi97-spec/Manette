package com.vonmi.manetteconfig

import android.app.Dialog
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout

/*
 * 5.1 : l'annonce avant l'attaque (NBA 2K26). Après une défense (L2 tenue 2 s en tout, lâchée depuis 2,5 s), une voix dit la prochaine technique à faire, puis si le geste était bon.
 * L'appli ne voit pas le ballon : sur la partie enregistrée du 22/12/2026, 58 annonces sur 100 tombaient juste avant un geste d'attaque, 23 avant une nouvelle défense. Elle parle, elle ne touche à rien.
 */
internal class Annonces {
    private var pt = 0L; private var defense = 0L; private var l2A = LOIN; private var droitA = LOIN; private var gaucheA = LOIN; private var debut = 0L; private var derniere = LOIN
    /** Technique annoncée, à réussir avant la fin de [FENETRE]. */
    var attendue: Technique500? = null; private set
    private var attendueA = 0L; private var jugee = false; private var id = ""; private var fois = 0; private var acquise = false
    var dites = 0; var reussies = 0

    /** Vrai s'il faut annoncer maintenant (testée). [pas] : secondes au moins entre deux annonces. */
    fun voir(t: Long, l2: Boolean, gauche: Float, droit: Float, pas: Int): Boolean {
        val d = if (pt == 0L) 0L else (t - pt).coerceIn(0L, 100L); pt = t
        if (l2) { l2A = t; defense += d }; if (droit > 0.2f) droitA = t; if (gauche > 0.3f) gaucheA = t
        if (attendue != null && t - attendueA > FENETRE) attendue = null
        if (t - gaucheA > 3000L) { debut = 0L; return false }   // pause, menu, temps mort
        if (debut == 0L) debut = t
        return defense >= 2000L && t - debut >= 4000L && t - l2A >= 2500L && t - droitA >= 1200L && t - derniere >= pas * 1000L
    }
    /** La technique à annoncer : la même jusqu'à ce qu'elle soit réussie, 3 fois au plus, puis la suivante de la liste. */
    fun annoncer(t: Long, liste: List<Technique500>): Technique500? {
        if (liste.isEmpty()) return null
        val i = liste.indexOfFirst { it.id == id }
        val k = if (i < 0) liste[0] else if (acquise || fois >= 3) liste[(i + 1) % liste.size] else liste[i]
        if (k.id != id || acquise || fois >= 3) { id = k.id; fois = 0; acquise = false }
        fois++; derniere = t; defense = 0L; attendue = k; attendueA = t; jugee = false; dites++; return k
    }
    /** Ce qu'il faut dire du geste, ou null si ce n'était pas une tentative. Une seule remarque par annonce, sauf la réussite. */
    fun geste(g: Geste, avant: Geste?, sortieLue: Boolean): String? {
        val k = attendue ?: return null; if (g.t < attendueA) return null
        val v = verdict(k, g, sortieLue, avant) ?: return null
        if (v == REUSSI) { reussies++; acquise = true; attendue = null; return v }
        if (jugee) return null
        jugee = true; return v
    }

    companion object {
        private const val LOIN = Long.MIN_VALUE / 2; const val FENETRE = 25_000L; const val REUSSI = "Bien, c'est ça."
        const val R2_TENUE = "Raté, R2 était encore tenue."; const val L2_TENUE = "Raté, L2 était encore tenue."; const val DEUX_TENUES = "Raté, lâche les deux gâchettes avant."
        const val IL_FAUT_R2 = "Raté, il fallait garder R2."; const val IL_FAUT_L2 = "Raté, il fallait garder L2."; const val IL_FAUT_DEUX = "Raté, il fallait garder L2 et R2."
        const val TROP_TARD = "Trop tard après la feinte, enchaîne plus vite."; const val AVANCE = "Bon geste, mais avance en même temps."; const val MANQUE_L2 = "Bon euro step, il manquait L2."; const val ETOUFFE = "Bon geste, mais la courbe l'a étouffé."
        val REMARQUES = listOf(REUSSI, R2_TENUE, L2_TENUE, DEUX_TENUES, IL_FAUT_R2, IL_FAUT_L2, IL_FAUT_DEUX, TROP_TARD, AVANCE, MANQUE_L2, ETOUFFE)

        /** En partie, le pouce fait aussi d'autres gestes : seuls ceux qui ressemblent à la technique sont jugés (fonction pure, testée). */
        fun verdict(k: Technique500, g: Geste, sortieLue: Boolean, avant: Geste?): String? {
            val e = Livre.erreur(k, g, sortieLue, avant) ?: return REUSSI
            if (e.startsWith(Livre.ETAPE)) return null
            if (k.type == "F") return if (e.startsWith("Trop tard") && avant != null && g.t - avant.t <= 1500L) TROP_TARD else null
            val forme = when (k.type) { "ML", "TM" -> g.type == "M"; "2" -> g.type == "T"; else -> g.type == k.type }
            if (!forme || k.dirs.isNotEmpty() && g.dir !in Livre.directions(k)) return null
            if (g.gachettes != k.gachettes) {
                if (k.course && g.gauche < 0.5f) return null
                return if (k.gachettes.isEmpty()) (when (g.gachettes) { "R" -> R2_TENUE; "L" -> L2_TENUE; else -> DEUX_TENUES }) else (when (k.gachettes) { "R" -> IL_FAUT_R2; "L" -> IL_FAUT_L2; else -> IL_FAUT_DEUX })
            }
            if (k.type == "ML" && !g.l2Pendant) return MANQUE_L2
            if (k.course && g.gauche < 0.5f) return AVANCE
            return if (sortieLue && g.sortie < 0.5f) ETOUFFE else null
        }

        /** Phrases courtes, à écouter en jouant. */
        val PHRASES = mapOf(
            "hesi" to "Hésitation. Petit coup du côté du ballon.", "inout" to "Aller-retour. Petit coup en haut, du côté du ballon.", "cross" to "Crossover. Petit coup en haut, à l'opposé du ballon.",
            "jambes" to "Entre les jambes. Petit coup à l'opposé du ballon.", "dos" to "Dans le dos. Petit coup en bas, à l'opposé du ballon.", "stepback" to "Stepback. Petit coup en bas.",
            "sizeup" to "Size-up. Des petits coups, en haut, en rythme.", "combo" to "Combo signature. Deux petits coups, en haut.", "spin" to "Spin. Fais un tour, puis relâche.", "demispin" to "Demi-spin. Un quart de cercle, du côté vers le haut.",
            "hesiR" to "Hésitation échappée. Garde R2, petit coup du côté du ballon.", "crossR" to "Crossover échappé. Garde R2, petit coup à l'opposé du ballon.", "stepbackR" to "Stepback crossover. Garde R2, petit coup en bas.", "breakdown" to "Combo breakdown. Garde R2, petit coup en haut.",
            "tir" to "Flotteur. En pénétrant, en bas, et garde le stick.", "goto" to "Layup. En pénétrant, en haut, et garde le stick.", "scoop" to "Layup en cuillère. En pénétrant, sur le côté, et garde le stick.",
            "spinP" to "Spin vers le panier. Fais un tour, puis tiens.", "demiP" to "Demi-spin vers le panier. Un quart de cercle, puis tiens.",
            "euro" to "Euro step. Lâche R2, puis en bas, à l'opposé du ballon, et garde le stick.", "euroLent" to "Euro step ralenti. Lâche R2, lance l'euro step, puis appuie sur L2.", "hop" to "Hop step. Garde R2, et va en bas, sur le côté.", "step" to "Step through. Petit coup en bas, puis tiens où tu veux passer.",
            "dunk2" to "Dunk à deux mains. Garde R2, en haut, et garde le stick.", "dunk1" to "Dunk à une main. Garde R2, sur le côté, et garde le stick.", "dunkS" to "Skill dunk. Garde R2, en bas, et garde le stick.",
            "spinL" to "Spin du poste. Garde L2, fais un tour, puis relâche.", "face" to "Face au panier. Garde L2, petit coup en haut.", "protege" to "Protège le ballon. Garde L2, petit coup en bas.", "crochet" to "Crochet. Garde L2, en haut sur le côté, et garde le stick.",
            "fade" to "Fadeaway. Garde L2, à l'opposé du panier, et garde le stick.", "gotoL" to "Tir signature du poste. Garde L2, en haut, et garde le stick.", "feinteLR" to "Feinte du poste. Garde L2 et R2, petit coup sur le côté.",
            "stepaway" to "Step-away. Garde L2 et R2, petit coup en bas.", "shimC" to "Crochet avec shimmy. Garde L2 et R2, en haut sur le côté, et garde le stick.", "shimF" to "Fadeaway avec shimmy. Garde L2 et R2, sur le côté, et garde le stick.")
    }
}

internal object SuiviAnnonces { val a = Annonces(); var actif = false; var pas = 30; var luA = 0L; var liste: List<Technique500> = emptyList(); var ecran: ((Technique500?, String) -> Unit)? = null }
internal fun MainActivity.annoncesActives() = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("annonces", true)

/** Mes objectifs ; sans objectif, les techniques encore jamais réussies 3 fois en jouant. */
internal fun MainActivity.techniquesAnnoncees(): List<Technique500> { val o = objectifsLivre(); val c = comptesLivre()
    return LIVRE_NBA.filter { it.id in o }.ifEmpty { LIVRE_NBA.filter { it.type != "2" && Livre.fait(it, c) < 3 } } }

/** À chaque trame des sticks, dans NBA 2K26. */
internal fun MainActivity.suiviAnnonces(t: Long, gauche: Float, droit: Float) {
    val s = SuiviAnnonces; val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    if (t - s.luA > 2000L) { s.luA = t; s.actif = annoncesActives() && Livre.exercice == null && LivreJeux.exercice == null; s.pas = p.getInt("annoncesPas", 30).coerceIn(20, 120); if (s.actif) s.liste = techniquesAnnoncees() }
    if (!s.actif) return
    if (s.a.voir(t, gachetteVal[0] > 0.2f, gauche, droit, s.pas)) s.a.annoncer(t, s.liste)?.let { k -> val m = Annonces.PHRASES.getValue(k.id); crier(m, essai = true); s.ecran?.invoke(k, ""); noterJournal("Annonce", "avant l'attaque", k.nom, false) }
}
internal fun MainActivity.jugerAnnonce(g: Geste, avant: Geste?) {
    val s = SuiviAnnonces; if (!s.actif) return
    val k = s.a.attendue; val m = s.a.geste(g, avant, Livre.sortieLue) ?: return
    noterJournal("Annonce", k?.nom ?: "", m, false); s.ecran?.invoke(k, m); main.postDelayed({ crier(m, essai = true) }, 700L)   // après l'action
}
internal fun MainActivity.texteAnnonces() = "Annonces : ${SuiviAnnonces.a.dites}, gestes réussis juste après : ${SuiviAnnonces.a.reussies}"

internal fun MainActivity.carteAnnonces(): View {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val on = annoncesActives(); val s = SuiviAnnonces; val l = techniquesAnnoncees()
    val v = arrayListOf<View>(title("📣 L'annonce avant l'attaque"), switchRow("M'annoncer la prochaine technique en jouant", on) { c -> p.edit().putBoolean("annonces", c).apply(); s.luA = 0L; rebuildKeepScroll() },
        body((if (objectifsLivre().isEmpty()) "Aucun objectif choisi : je prends les techniques que tu n'as pas encore faites." else "Dans l'ordre : ${l.joinToString(", ") { it.nom }}.") + " La même revient jusqu'à ce que tu la réussisses, 3 fois au plus."))
    if (on) { v.add(liveSlider("Au moins, entre deux annonces", 20, 120, p.getInt("annoncesPas", 30), "s") { x -> p.edit().putInt("annoncesPas", x).apply(); s.luA = 0L }); if (s.a.dites > 0) v.add(label(texteAnnonces())) }
    v.add(body("Je parle après ta défense, quand tu lâches L2. Je ne vois pas le ballon : il m'arrive de parler au mauvais moment. « Bien » veut dire que ton geste est bon, pas que le jeu a joué la technique."))
    v.add(twoButtons("Écouter", { l.randomOrNull()?.let { crier(Annonces.PHRASES.getValue(it.id), essai = true) } }, "Grand écran", { ouvrirEcranAnnonces() }))
    return card(*v.toTypedArray())
}

/** Le téléphone posé devant soi : le geste en grand, l'écran reste allumé. */
private fun MainActivity.ouvrirEcranAnnonces() {
    val d = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen); val boite = LinearLayout(this).apply { orientation = if (paysage()) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(20), dp(20), dp(20), dp(20)); setOnClickListener { d.dismiss() } }
    val montrer = { k: Technique500?, m: String -> boite.removeAllViews()
        if (k != null) boite.addView(DessinGeste(this, k), if (paysage()) LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f) else LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val t = texte(if (k == null) "La prochaine technique s'affichera ici.\n\nTouche l'écran pour en sortir." else "${k.nom}\n\n${m.ifEmpty { Livre.gesteDit(k).replaceFirstChar { it.uppercase() } }}", if (k == null) 20f else 30f, if (m == Annonces.REUSSI) CouleursSections.JEUX else TEXT, true).apply { gravity = Gravity.CENTER }
        boite.addView(t, if (paysage() && k != null) LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) else LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)) }
    montrer(SuiviAnnonces.a.attendue, ""); SuiviAnnonces.ecran = montrer
    d.setContentView(boite); d.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); d.setOnDismissListener { SuiviAnnonces.ecran = null }
    try { d.show() } catch (_: Throwable) { SuiviAnnonces.ecran = null }
}
