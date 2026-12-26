package com.vonmi.manetteconfig

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.view.View

/*
 * 4.1 : trois boutons dans la notification qui reste affichée pendant le jeu : plus doux, plus vif, annuler. Ils règlent la courbe qui se dose
 * (la même liste que les courbes sur mesure) : jamais les tirs, les gestes ni l'arrêt net. Rien ne part tant que les sticks et les gâchettes ne sont pas lâchés.
 */
internal object BoutonsRapides {
    const val ACTION = "com.vonmi.manetteconfig.VIVACITE"
    const val MAX = 4
    const val PAS = 0.08
    @Volatile var recevoir: ((Int) -> Unit)? = null
    @Volatile var titre: String? = null
    @Volatile var texte: String = ""
    var jeton = 0

    /** Courbe plus vive (n > 0) ou plus douce (n < 0) : les deux bouts ne bougent pas, elle reste croissante et ne crée pas de zone vide (fonction pure, testée). */
    fun vivacite(p: List<Pair<Int, Int>>, n: Int): List<Pair<Int, Int>> = if (n == 0) p else p.map { (x, y) ->
        x to if (y <= 0) 0 else if (y >= 100) 100 else Math.round(100.0 * Math.pow(y / 100.0, 1.0 - PAS * n.coerceIn(-MAX, MAX))).toInt().coerceIn(1, 99) }

    fun toutes(jeu: String): List<CibleMesure> = SurMesure.cibles(jeu, false) + SurMesure.cibles(jeu, true).filter { c -> SurMesure.cibles(jeu, false).none { it.cle == c.cle } }
    /** Sticks qu'on peut régler dans ce jeu (fonction pure, testée). */
    fun sticks(jeu: String): List<Int> = toutes(jeu).map { it.element }.filter { it < 2 }.distinct().sorted()
    fun cleNiveau(jeu: String, element: Int) = "vif_$jeu:$element"
    fun texteNiveau(n: Int): String = when { n == 0 -> "réglage normal"; n > 0 -> "plus vif, $n sur $MAX"; else -> "plus doux, ${-n} sur $MAX" }

    /** Boutons ajoutés à la notification de suivi. */
    fun ajouter(s: Service, b: Notification.Builder) {
        val t = titre ?: return
        b.setContentTitle(t).setContentText(texte).setVisibility(Notification.VISIBILITY_PUBLIC)
        for ((i, x) in listOf("− Plus doux" to -1, "+ Plus vif" to 1, "Annuler" to 0).withIndex()) {
            val pi = PendingIntent.getService(s, 410 + i, Intent(s, SuiviService::class.java).setAction(ACTION).putExtra("sens", x.second), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, x.first, pi).build())
        }
    }
}

internal fun MainActivity.stickRapide(jeu: String): Int? {
    val l = BoutonsRapides.sticks(jeu); if (l.isEmpty()) return null
    val defaut = if (1 in l) 1 else l.first()   // jeux d'aventure : la caméra ; les autres n'ont que le stick gauche
    return getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("vifStick_$jeu", defaut).takeIf { it in l } ?: defaut
}
internal fun MainActivity.niveauVif(jeu: String, element: Int): Int = getSharedPreferences("etat", Context.MODE_PRIVATE).getInt(BoutonsRapides.cleNiveau(jeu, element), 0).coerceIn(-BoutonsRapides.MAX, BoutonsRapides.MAX)

/** Texte de la notification : jeu, stick réglé et niveau. */
internal fun MainActivity.majBoutonsRapides(etat: String? = null) {
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }; val st = g?.let { stickRapide(it.id) }
    val avant = BoutonsRapides.titre to BoutonsRapides.texte
    if (g == null || st == null) { BoutonsRapides.titre = null; BoutonsRapides.texte = "" }
    else {
        BoutonsRapides.titre = "${g.nom} : ${BoutonsRapides.texteNiveau(niveauVif(g.id, st))}"
        BoutonsRapides.texte = etat ?: "Réglage du stick ${if (st == 0) "gauche" else "droit"}"
    }
    if (avant != BoutonsRapides.titre to BoutonsRapides.texte) majMaintien()
}

/** Appui sur un bouton : sens −1, +1, ou 0 pour revenir au niveau d'avant. */
internal fun MainActivity.boutonRapide(sens: Int) {
    val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) } ?: return
    val st = stickRapide(g.id) ?: return
    val n = niveauVif(g.id, st)
    val avant = getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("vifAvant_${g.id}:$st", 0)
    choisirNiveauVif(g, st, if (sens == 0) avant else n + sens)
}

internal fun MainActivity.choisirNiveauVif(g: JeuReglage, element: Int, niveau: Int) {
    val v = niveau.coerceIn(-BoutonsRapides.MAX, BoutonsRapides.MAX); val n = niveauVif(g.id, element)
    if (v == n) { majBoutonsRapides(if (niveau == n) "Rien à annuler" else "Déjà au maximum"); return }
    getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt(BoutonsRapides.cleNiveau(g.id, element), v).putInt("vifAvant_${g.id}:$element", n).apply()
    noterJournal("Boutons rapides", "stick ${if (element == 0) "gauche" else "droit"}", "${g.nom} : ${BoutonsRapides.texteNiveau(v)}", false)
    if (!jeuReglageActif(g, 0)) { rebuildKeepScroll(); return }
    if (!scuf.ready) { jeuReglageAvecPack(g, packChoisi(g)); majBoutonsRapides("Gardé pour la connexion"); rebuildKeepScroll(); return }
    majBoutonsRapides("Lâche les sticks et les gâchettes : le réglage part")
    val j = ++BoutonsRapides.jeton
    main.postDelayed({ poserNiveauVif(g, j, 0) }, 700L)   // plusieurs appuis de suite = une seule écriture
}

/** Attend que tout soit lâché (3 minutes au plus), puis récrit le jeu en une fois. */
private fun MainActivity.poserNiveauVif(g: JeuReglage, jeton: Int, essai: Int) {
    if (jeton != BoutonsRapides.jeton || !jeuReglageActif(g, 0)) return
    if (scuf.ready && scufActive == 0 && scufProfile == 0 && !jeuTousEnCours && !miroirActif() && auReposMiroir() && uneEcriturePossible()) {
        jeuReglageAvecPack(g, packChoisi(g)); majBoutonsRapides("Réglage envoyé"); rebuildKeepScroll(); return
    }
    if (essai >= 900) { majBoutonsRapides("Pas encore envoyé : touche encore un bouton, sticks lâchés"); return }
    main.postDelayed({ poserNiveauVif(g, jeton, essai + 1) }, 200L)
}

/** Carte de l'écran Courbes. */
internal fun MainActivity.carteBoutonsRapides(g: JeuReglage): View? {
    val st = stickRapide(g.id) ?: return null; val l = BoutonsRapides.sticks(g.id); val n = niveauVif(g.id, st)
    val v = arrayListOf<View>(title("🎚️ Plus vif, plus doux"),
        body("Les mêmes boutons sont dans la notification du téléphone pendant que tu joues. Le réglage part quand tu lâches les sticks et les gâchettes. Les tirs, les gestes et l'arrêt net ne changent pas."))
    if (l.size > 1) v.add(chipRow(listOf("Stick gauche", "Stick droit"), st, ACCENT2) { i -> getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putInt("vifStick_${g.id}", i).apply(); majBoutonsRapides(); rebuildKeepScroll() })
    v.add(label("Stick ${if (st == 0) "gauche" else "droit"} : ${BoutonsRapides.texteNiveau(n)}"))
    v.add(twoButtons("− Plus doux", { choisirNiveauVif(g, st, n - 1) }, "+ Plus vif", { choisirNiveauVif(g, st, n + 1) }))
    if (n != 0) v.add(button("Revenir au réglage normal") { choisirNiveauVif(g, st, 0) })
    return card(*v.toTypedArray())
}
