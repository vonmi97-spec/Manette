package com.vonmi.manetteconfig

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent

/*
 * Export du journal (3.481) : après un match, tout ce qui s'est passé part en texte (partage ou copie) pour l'analyser et ajuster seuils et courbes.
 * Le journal à l'écran garde les 30 derniers changements ; le journal d'export en garde JOURNAL_EXPORT_MAX, à l'heure près à la milliseconde.
 */
internal class EntreeExport(val ms: Long, val profil: Int, val element: String, val raison: String, val cible: String, val ecrit: Boolean)
internal val journalExport = ArrayDeque<EntreeExport>()
internal const val JOURNAL_EXPORT_MAX = 3000

internal fun noterExport(ms: Long, profil: Int, element: String, raison: String, cible: String, ecrit: Boolean) {
    journalExport.addLast(EntreeExport(ms, profil, element, raison, cible, ecrit))
    while (journalExport.size > JOURNAL_EXPORT_MAX) journalExport.removeFirst()
}

private fun heureMs(ms: Long): String = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.FRANCE).format(java.util.Date(ms))

/** Une ligne du journal exporté (fonction pure, testée). */
internal fun ligneExport(e: EntreeExport): String =
    "${heureMs(e.ms)} | P${e.profil + 1} | ${e.element} | ${e.raison} | ${e.cible} | ${if (e.ecrit) "écrit" else "rien écrit"}"

/** Règles du profil : clés des changements automatiques (sticks, gâchettes) et préréglage visé. */
internal fun reglesDuProfil(toutes: Map<String, *>, pr: Int): List<String> =
    toutes.entries.filter { (k, v) -> v is String && (v as String).contains(":") && k.contains("_${pr}_") &&
        (k.startsWith("s") || k.startsWith("g") || k.startsWith("tient_") || k.startsWith("relache_")) }
        .map { "${it.key} = ${it.value}" }.sorted()

internal fun MainActivity.texteExportJournal(): String {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Throwable) { "?" }
    val sb = StringBuilder()
    sb.append("=== Journal Manette Config $version ===\n")
    sb.append("Exporté le ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.FRANCE).format(java.util.Date())}\n")
    sb.append("Profil actif sur la manette : ${scufProfile + 1}\n")
    sb.append("\n--- Jeu et pack par profil ---\n")
    for (pr in 0..2) {
        val jeux = JEUX_REGLAGE.filter { jeuReglageActif(it, pr) }
        val txt = if (jeux.isEmpty()) "aucun jeu" else jeux.joinToString(", ") { g ->
            val choix = prefs.getString("packJeu_${pr}_${g.id}", null)
            val id = packRetenu(choix, packParDefaut(pr, g.id), PACKS_JEU.filter { it.jeu == g.id }.map { it.id })
            "${g.nom} — pack ${PACKS_JEU.firstOrNull { it.jeu == g.id && it.id == id }?.nom ?: id ?: "?"}"
        }
        sb.append("Profil ${pr + 1} : $txt\n")
    }
    sb.append("\n--- Réglages des changements automatiques ---\n")
    sb.append("Vitesse ${prefs.getInt("vitesseAuto", 3)}, lissage ${prefs.getInt("lissageAuto", 0)}, coup rapide calibré : ${if (prefs.getBoolean("coupCalibre", false)) "oui" else "non"}\n")
    for (i in TEMPO_COUP.indices) sb.append("${TEMPO_COUP[i].nom} : ${tempoCoup(i)} ${TEMPO_COUP[i].unite}\n")
    for (i in SEUILS_REGLES.indices) sb.append("${SEUILS_REGLES[i].nom} : ${seuilRegle(i)} ${SEUILS_REGLES[i].unite}\n")
    sb.append("\n--- Règles du profil ${scufProfile + 1} ---\n")
    val regles = reglesDuProfil(prefs.all, scufProfile)
    sb.append(if (regles.isEmpty()) "aucune\n" else regles.joinToString("\n", postfix = "\n"))
    sb.append("\n--- Statistiques (total, dernière minute) ---\n")
    val tri = statsTotal.entries.sortedByDescending { it.value }
    sb.append(if (tri.isEmpty()) "aucune\n" else tri.joinToString("\n", postfix = "\n") { (cle, n) -> "$cle : $n, ${parMinute(cle)}/min" })
    sb.append("\n--- Journal (${journalExport.size} lignes, du plus ancien au plus récent) ---\n")
    sb.append("heure | profil | élément | règle | réglage visé | résultat\n")
    for (e in journalExport) sb.append(ligneExport(e)).append('\n')
    return sb.toString()
}

internal fun MainActivity.partagerJournal() {
    val texte = texteExportJournal()
    try {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Journal Manette Config")
            putExtra(Intent.EXTRA_TEXT, texte)
        }
        startActivity(Intent.createChooser(i, "Envoyer le journal"))
    } catch (_: Throwable) { copierJournal() }
}

internal fun MainActivity.copierJournal() {
    try {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Journal Manette Config", texteExportJournal()))
        toast("Journal copié : colle-le dans la conversation")
    } catch (_: Throwable) { toast("Copie impossible") }
}
