package com.vonmi.manetteconfig

import android.content.Context
import org.json.JSONObject

/*
 * 3.518 :
 * 1. Réglages qui s'ajustent tout seuls : le retour rapide après un coup (courbe mixte) s'allonge quand un autre coup suit souvent juste après
 *    et raccourcit quand ce n'est jamais le cas ; le seuil du coup anticipé baisse quand les coups simples sont souvent écrits après le geste.
 * 2. Sauvegarde des réglages et apprentissages dans un fichier, et import (après une réinstallation ou sur un autre téléphone).
 * 3. Bilan lisible dans l'appli (sans exporter le journal).
 * 4. Armement par technique dominante : quand plusieurs directions mènent à la même technique (familles de gestes de FC 24), celle qui fait
 *    au moins 7 coups sur 10 est armée, même si aucune direction seule ne domine.
 */

/* ---------- 1. Retour rapide appris ---------- */
internal const val RETOUR_MIXTE_MIN = 300L
internal const val RETOUR_MIXTE_MAX = 1500L
internal fun MainActivity.retourMixteMs(): Long = getSharedPreferences("etat", Context.MODE_PRIVATE).getLong("retourMixte_${jeuAnticipation()}", RETOUR_MIXTE_MS)

/** Nouvelle durée du retour rapide d'après les 10 derniers (« 1 » = un coup a suivi juste après) : fonction pure, testée. */
internal fun retourMixteAppris(ms: Long, histo: String): Long {
    if (histo.length < 10) return ms
    val suivis = histo.takeLast(10).count { it == '1' }
    return when { suivis >= 3 -> (ms + 100L).coerceAtMost(RETOUR_MIXTE_MAX); suivis == 0 -> (ms - 50L).coerceAtLeast(RETOUR_MIXTE_MIN); else -> ms }
}

internal fun MainActivity.noterRetourMixte(suivi: Boolean) {
    if (!reglageAutoActif() || modePrudent()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val j = jeuAnticipation(); val kh = "antRetour_$j"
    val h = (p.getString(kh, "") + if (suivi) "1" else "0").takeLast(10)
    val avant = retourMixteMs(); val apres = retourMixteAppris(avant, h)
    if (apres != avant) {
        p.edit().putLong("retourMixte_$j", apres).putString(kh, "").apply()
        noterJournal("Réglage auto", "retour rapide après un coup : ${h.count { it == '1' }} coups sur 10 juste après", "${avant} → ${apres} ms", false)
    } else p.edit().putString(kh, h).apply()
}

/* ---------- 1. Seuil plus bas quand les coups arrivent après le geste ---------- */
/** Vrai quand au moins 3 des 10 derniers coups simples ont été écrits après le geste (fonction pure, testée). */
internal fun tropEcritsApres(histo: String): Boolean = histo.length >= 10 && histo.takeLast(10).count { it == 'R' } >= 3

internal fun MainActivity.noterRetardCoup(res: String) {
    if (!reglageAutoActif() || modePrudent()) return
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val j = jeuAnticipation(); val kh = "antRetard_$j"
    val h = (p.getString(kh, "") + res).takeLast(10)
    if (tropEcritsApres(h)) {
        val avant = seuilAnticipation(); val apres = (avant - 0.03f).coerceAtLeast(ANTICIP_SEUIL_MIN)
        p.edit().putString(kh, "").apply()
        if (apres != avant) {
            p.edit().putFloat("anticipSeuil_$j", apres).apply()
            noterJournal("Réglage auto", "coups simples écrits après le geste : ${h.count { it == 'R' }} sur 10", "seuil ${(avant * 100).toInt()} → ${(apres * 100).toInt()} %", false)
        }
    } else p.edit().putString(kh, h).apply()
}

/* ---------- 4. Technique dominante ---------- */
/** Technique (règle) qui fait au moins 70 % des coups, sur 20 coups ou plus, en additionnant ses directions (fonction pure, testée). */
internal fun techniqueDominante(regles: List<String?>, n: List<Int>): String? {
    val total = n.sum(); if (total < 20) return null
    val parRegle = HashMap<String, Int>()
    for (i in regles.indices) regles[i]?.let { parRegle[it] = (parRegle[it] ?: 0) + n.getOrElse(i) { 0 } }
    val (r, c) = parRegle.maxByOrNull { it.value } ?: return null
    return if (c * 10 >= total * 7) r else null
}

/* ---------- 2. Sauvegarde et import ---------- */
internal const val DEMANDE_SAUVEGARDE = 4812
internal const val DEMANDE_IMPORT = 4813
private val FICHIERS_PREFS = listOf("etat", "profiles")
/** Clés jamais sauvegardées : blocs prêts (propres à la manette) et toute clé secrète. */
internal fun cleSauvegardee(k: String): Boolean = !k.startsWith("trames_") && !k.contains("Cle") && !k.lowercase().contains("token") && !k.lowercase().contains("password")

internal fun MainActivity.texteSauvegarde(): String {
    val racine = JSONObject().put("app", "ManetteConfig").put("version", 1)
    for (f in FICHIERS_PREFS) {
        val o = JSONObject()
        for ((k, v) in getSharedPreferences(f, Context.MODE_PRIVATE).all) {
            if (!cleSauvegardee(k) || v == null) continue
            val t = when (v) { is String -> "s"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is Boolean -> "b"; is Set<*> -> "S"; else -> continue }
            o.put(k, JSONObject().put("t", t).put("v", if (v is Set<*>) org.json.JSONArray(v.toList()) else v))
        }
        racine.put(f, o)
    }
    return racine.toString()
}

internal fun MainActivity.lireSauvegarde(texte: String): Int {
    val racine = JSONObject(texte)
    if (racine.optString("app") != "ManetteConfig") throw IllegalArgumentException()
    var n = 0
    for (f in FICHIERS_PREFS) {
        val o = racine.optJSONObject(f) ?: continue
        val ed = getSharedPreferences(f, Context.MODE_PRIVATE).edit()
        for (k in o.keys()) {
            if (!cleSauvegardee(k)) continue
            val e = o.getJSONObject(k)
            when (e.getString("t")) {
                "s" -> ed.putString(k, e.getString("v")); "i" -> ed.putInt(k, e.getInt("v")); "l" -> ed.putLong(k, e.getLong("v"))
                "f" -> ed.putFloat(k, e.getDouble("v").toFloat()); "b" -> ed.putBoolean(k, e.getBoolean("v"))
                "S" -> { val a = e.getJSONArray("v"); ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                else -> continue
            }
            n++
        }
        ed.apply()
    }
    return n
}

internal fun MainActivity.demanderSauvegarde() {
    try {
        startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(android.content.Intent.CATEGORY_OPENABLE); type = "application/json"
            putExtra(android.content.Intent.EXTRA_TITLE, "manette-config-sauvegarde-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.FRANCE).format(java.util.Date()) + ".json")
        }, DEMANDE_SAUVEGARDE)
    } catch (_: Throwable) { toast("Sauvegarde impossible sur ce téléphone") }
}

internal fun MainActivity.demanderImport() {
    try {
        startActivityForResult(android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(android.content.Intent.CATEGORY_OPENABLE); type = "*/*"
        }, DEMANDE_IMPORT)
    } catch (_: Throwable) { toast("Import impossible sur ce téléphone") }
}

internal fun MainActivity.sauvegardeVers(uri: android.net.Uri) {
    try {
        contentResolver.openOutputStream(uri)?.use { it.write(texteSauvegarde().toByteArray(Charsets.UTF_8)) } ?: throw IllegalStateException()
        toast("Sauvegarde enregistrée")
    } catch (_: Throwable) { toast("La sauvegarde n'a pas pu être écrite") }
}

internal fun MainActivity.importDepuis(uri: android.net.Uri) {
    try {
        val t = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: throw IllegalStateException()
        val n = lireSauvegarde(t)
        oublierTramesPretes()
        noterJournal("Réglage auto", "sauvegarde importée", "$n réglages et apprentissages", false)
        toast("Sauvegarde importée ($n éléments) : l'appli redémarre")
        main.postDelayed({ recreate() }, 800L)
    } catch (_: Throwable) { toast("Ce fichier n'est pas une sauvegarde de Manette Config") }
}

/* ---------- 3. Bilan dans l'appli ---------- */
internal fun MainActivity.bilanAppliTexte(): String {
    val l = ArrayList<String>()
    l.add(comparaisonJournal(enregistrer = false))
    texteEcritures515()?.let { l.add(it) }
    if (scuf.tramesRetirees > 0 || calculsDifferes > 0) l.add("File d'envoi : ${scuf.tramesRetirees} écritures périmées retirées, $calculsDifferes calculs après l'envoi direct")
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val j = jeuAnticipation()
    l.add("Pack : $j · seuil du coup anticipé ${(seuilAnticipation() * 100).toInt()} % · retour rapide ${retourMixteMs()} ms · bord à partir de ${debutBord()} %")
    val g = gestesTexte(p, j).trim(); if (g.isNotEmpty()) l.add(g)
    return l.joinToString("\n")
}
