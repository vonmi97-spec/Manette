package com.vonmi.manetteconfig

import android.content.Context

/*
 * Coup anticipé, suite (3.491) :
 * 1. Habitudes : pour chaque jeu, l'appli compte quel coup rapide tu fais quand L2 ou R2 est tenue. Quand une habitude est nette
 *    (au moins 12 coups, et le même 3 fois sur 4), ce coup est écrit dès que tu prends la gâchette, avant même que le stick bouge.
 * 2. Écriture éclair : le lien Bluetooth passe en rapide dès que le stick droit part du centre, le coup anticipé n'attend pas la pause
 *    entre deux changements, et il n'est pas relu après l'écriture (une trame de moins).
 * 3. Enchaînements : l'appli retient le coup qui suit souvent un autre (moins de 1,5 s après). Quand c'est net (8 fois au moins, 7 sur 10),
 *    le suivant est préparé dès la fin du premier.
 * 4. Bilan : coups anticipés justes, corrigés et annulés, seuil, délai, habitudes et enchaînements appris, par jeu (journal et export).
 */
internal const val HABITUDE_MIN = 12
internal const val CHAINE_MIN = 8
internal const val CHAINE_MS = 1500L

/** Comptes « réglage visé → nombre » lus depuis les préférences (« a|3;b|5 »). */
internal fun lireComptes(texte: String?): MutableMap<String, Int> =
    texte.orEmpty().split(";").mapNotNull { e -> val p = e.split("|"); if (p.size == 2) p[1].toIntOrNull()?.let { p[0] to it } else null }.toMap().toMutableMap()

internal fun ecrireComptes(m: Map<String, Int>): String = m.entries.joinToString(";") { "${it.key}|${it.value}" }

/** Le coup le plus fréquent, s'il est assez net : au moins [min] coups et une part d'au moins [part] (fonction pure, testée). */
internal fun habitudeNette(m: Map<String, Int>, min: Int = HABITUDE_MIN, part: Double = 0.75): String? {
    val total = m.values.sum(); if (total < min) return null
    val (r, n) = m.maxByOrNull { it.value } ?: return null
    return if (n.toDouble() / total >= part) r else null
}

private fun MainActivity.prefsAnticipation() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.jeuEnCours(): String = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, scufProfile) }?.id ?: "aucun"

/** Écriture éclair : vrai pendant l'écriture d'un coup anticipé (pas de relecture après l'envoi). */
internal var ecritureEclair = false
/** Le prochain changement passe sans attendre la pause entre deux changements. */
internal var passeDroit = false

/** Lien rapide dès que le stick droit quitte le centre, quand ce stick a des coups rapides. */
internal fun MainActivity.preparerLienRapide() {
    if (scuf.ready && anticipationActive()) scuf.lienRapide()
}

/** Bilan : « J » juste, « C » corrigé, « A » annulé. */
internal fun MainActivity.compterAnticipation(type: String) {
    val p = prefsAnticipation(); val k = "ant${type}_${jeuEnCours()}"
    p.edit().putInt(k, p.getInt(k, 0) + 1).apply()
}

private var dernierCoupRegle: String? = null
private var dernierCoupA = 0L

/** Coup rapide confirmé : retient l'habitude (gâchette tenue) et l'enchaînement, puis prépare le suivant s'il est net. */
internal fun MainActivity.retenirCoup(regle: String?, l2: Boolean, r2: Boolean) {
    if (regle == null) return
    val maintenant = System.currentTimeMillis()
    val jeu = jeuEnCours()
    val p = prefsAnticipation()
    if (reglageAutoActif()) {
        val ed = p.edit()
        val ctx = if (l2) "L2" else if (r2) "R2" else null
        if (ctx != null) { val k = "habit_${jeu}_$ctx"; val m = lireComptes(p.getString(k, null)); m[regle] = (m[regle] ?: 0) + 1; ed.putString(k, ecrireComptes(m)) }
        val avant = dernierCoupRegle
        if (avant != null && maintenant - dernierCoupA <= CHAINE_MS) {
            val k = "chaine_${jeu}_$avant"; val m = lireComptes(p.getString(k, null)); m[regle] = (m[regle] ?: 0) + 1; ed.putString(k, ecrireComptes(m))
        }
        ed.apply()
    }
    dernierCoupRegle = regle; dernierCoupA = maintenant
    if (!anticipationActive()) return
    val suivant = habitudeNette(lireComptes(p.getString("chaine_${jeu}_$regle", null)), CHAINE_MIN, 0.7) ?: return
    if (suivant != regle) main.postDelayed({ demanderStick(1, suivant, "enchaînement prévu (après ${nomCourt(regle)})") }, 60L)
}

/** Gâchette prise : si l'habitude est nette, le coup rapide habituel est écrit tout de suite. */
internal fun MainActivity.predireHabitude(s: Int) {
    if (!anticipationActive()) return
    val prefs = prefsAnticipation(); val pr = scufProfile
    if (!aUnCoupRapide(prefs, pr, 1)) return
    val ctx = if (s == 0) "L2" else "R2"
    val regle = habitudeNette(lireComptes(prefs.getString("habit_${jeuEnCours()}_$ctx", null))) ?: return
    preparerLienRapide()
    demanderStick(1, regle, "coup prévu (habitude : $ctx tenue)")
}

internal fun nomCourt(regle: String): String = regle.substringAfter(":").substringBefore("__")

/** Bilan par jeu pour le journal et l'export. */
internal fun MainActivity.bilanAnticipationTexte(): String {
    val p = prefsAnticipation()
    val jeux = JEUX_REGLAGE.filter { g -> listOf("J", "C", "A").any { p.getInt("ant${it}_${g.id}", 0) > 0 } || p.contains("anticipSeuil_${g.id}") }
    if (jeux.isEmpty()) return "Pas encore de coup anticipé."
    return jeux.joinToString("\n\n") { g ->
        val j = p.getInt("antJ_${g.id}", 0); val c = p.getInt("antC_${g.id}", 0); val a = p.getInt("antA_${g.id}", 0); val t = (j + c + a).coerceAtLeast(1)
        val seuil = (p.getFloat("anticipSeuil_${g.id}", ANTICIPATION_SEUIL) * 100).toInt(); val ms = p.getLong("anticipMs_${g.id}", ANTICIPATION_MS)
        val hab = listOf("L2", "R2").mapNotNull { ctx -> habitudeNette(lireComptes(p.getString("habit_${g.id}_$ctx", null)))?.let { "$ctx tenue → ${nomCourt(it)}" } }
        val nbChaines = p.all.keys.count { it.startsWith("chaine_${g.id}_") && habitudeNette(lireComptes(p.getString(it, null)), CHAINE_MIN, 0.7) != null }
        "${g.nom} : ${j} justes (${j * 100 / t} %), ${c} corrigés, ${a} annulés · seuil $seuil %, délai ${enSecondes(ms.toInt())}" +
            (if (hab.isNotEmpty()) "\nHabitudes : ${hab.joinToString(", ")}" else "") +
            (if (nbChaines > 0) "\nEnchaînements appris : $nbChaines" else "")
    }
}

internal fun MainActivity.effacerApprentissageAnticipation() {
    val p = prefsAnticipation(); val ed = p.edit()
    for (k in p.all.keys) if (k.startsWith("habit_") || k.startsWith("chaine_") || k.startsWith("antJ_") || k.startsWith("antC_") || k.startsWith("antA_") ||
        k.startsWith("anticipSeuil_") || k.startsWith("anticipMs_")) ed.remove(k)
    ed.apply()
}
