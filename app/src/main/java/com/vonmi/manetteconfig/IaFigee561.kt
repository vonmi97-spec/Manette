package com.vonmi.manetteconfig

import android.content.Context

/*
 * 3.561 : l'IA figée, évolutive. Pour jouer sans le téléphone, ce que l'IA a appris est écrit dans la manette à la fin de chaque session
 * (2 minutes sans toucher un stick, ou le bouton « Figer maintenant ») :
 *  - les profils prêtés aux miroirs et à l'Oracle reprennent leurs packs (sinon, sans le téléphone, ils restaient des copies du profil joué) ;
 *  - le stick droit du profil joué reçoit la règle qui couvre le plus de vos gestes : le coup rapide armé ou votre tir le plus fréquent.
 *    Le choix suit vos sessions (coups et tirs comptés, les anciennes sessions pèsent de moins en moins) : il évolue avec votre jeu.
 * Dès que vous rejouez avec le téléphone, les miroirs et l'Oracle se reconstruisent comme d'habitude.
 */
internal object IaFigee { var active = false; var coupsSession = 0; var tirsSession = 0; var figees = 0 }
internal const val IA_FIGEE_MS = 2 * 60_000L
internal const val IA_FIGEE_OUBLI = 0.7f

internal fun MainActivity.iaFigeeAutorisee(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("iaFigee", true)

internal fun iaFigeeEvenement(action: String) { if (action == "COUP") IaFigee.coupsSession++ else if (action.startsWith("TIR")) IaFigee.tirsSession++ }

/** Choix de la règle figée (fonction pure, testée) : le coup armé si les coups pèsent au moins autant que les tirs, sinon le tir le plus fréquent. */
internal fun choisirRegleFigee(coups: Float, tirs: Float, coup: String?, tir: String?): String? = if (tir == null || (coup != null && coups >= tirs)) coup else tir

/** Mémoire évolutive (fonction pure, testée) : l'ancienne valeur compte pour 70 %, la session s'ajoute. */
internal fun cumulFigee(ancien: Float, session: Int): Float = ancien * IA_FIGEE_OUBLI + session

/** Tir le plus fréquent de vos derniers tirs (Oracle), sinon la règle de repos du stick droit. */
private fun MainActivity.tirDominant(): String? {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val hist = (p.getString("oracleHist_${jeuAnticipation()}", "") ?: "").split(";").filter { it.isNotEmpty() }
    return hist.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: p.getString("sRepos_${scufProfile}_1", null)
}

/** Appelée toutes les 30 s avec le temps écoulé depuis le dernier mouvement d'un stick. */
internal fun MainActivity.verifierIaFigee(sansMouvementMs: Long) {
    if (!IaFigee.active && sansMouvementMs >= IA_FIGEE_MS && (IaFigee.coupsSession + IaFigee.tirsSession) > 0) figerIa("fin de session")
}

internal fun MainActivity.figerIa(raison: String) {
    if (Fixe.gele || !iaFigeeAutorisee() || !scuf.ready || modePrudent()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = jeuAnticipation(); val pr = scufProfile
    val coups = cumulFigee(p.getFloat("figeeCoups_$k", 0f), IaFigee.coupsSession)
    val tirs = cumulFigee(p.getFloat("figeeTirs_$k", 0f), IaFigee.tirsSession)
    val coup = regleArmement() ?: p.getString("sRetour_${pr}_1", null)
    val regle = choisirRegleFigee(coups, tirs, coup, tirDominant())
    IaFigee.active = true; IaFigee.figees++
    restaurerMiroir("IA figée : $raison")
    regle?.let { demanderStick(1, it, "IA figée : $raison") }
    val ancienne = p.getString("figeeRegle_$k", null)
    val v = p.getInt("figeeVersion_$k", 0) + (if (ancienne != regle) 1 else 0)
    p.edit().putFloat("figeeCoups_$k", coups).putFloat("figeeTirs_$k", tirs).putString("figeeRegle_$k", regle).putInt("figeeVersion_$k", v).apply()
    noterJournal("IA figée", "version $v écrite dans la manette ($raison)",
        "stick droit : ${regle?.let { nomCourt(it) } ?: "inchangé"} (coups ${"%.0f".format(coups)} contre tirs ${"%.0f".format(tirs)}, sessions récentes comptées plus) · profils prêtés remis à leurs packs", true)
    IaFigee.coupsSession = 0; IaFigee.tirsSession = 0
}

/** Un stick bouge de nouveau : on rejoue avec le téléphone, les miroirs et l'Oracle se reconstruisent. */
internal fun MainActivity.iaFigeeReprise() {
    if (!IaFigee.active) return
    IaFigee.active = false
    planifierMiroir(3000L)
}

internal fun MainActivity.texteIaFigee(): String {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val k = jeuAnticipation()
    val r = p.getString("figeeRegle_$k", null)
    return "IA figée : ${if (!iaFigeeAutorisee()) "coupée" else if (IaFigee.active) "écrite dans la manette (jouable sans le téléphone)" else "active, écrite après 2 min sans toucher un stick"} · " +
        (if (r != null) "version ${p.getInt("figeeVersion_$k", 0)}, stick droit : ${nomCourt(r)}" else "pas encore écrite pour ce pack") +
        " · cette session : ${IaFigee.coupsSession} coups, ${IaFigee.tirsSession} tirs"
}
