package com.vonmi.manetteconfig

import android.app.Activity
import android.app.AlertDialog
import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

// Sauvegarde de l'état de l'appli, noms et assignations.

internal fun MainActivity.outName(o: Int) = outNames[o] ?: "Action ${hex2(o)}"

internal fun MainActivity.inName(i: Int) = inNames[i] ?: if (i >= 0x11) "Bouton suppl. ${hex2(i)}" else "Bouton ${outName(i)}"

/** Pour chaque action, les boutons qui la déclenchent. */
internal fun MainActivity.formatRemap(): String {
    if (lastRemap.isEmpty()) return "Aucune table lue pour l'instant."
    val byOut = lastRemap.filter { it.second != null }.groupBy({ it.second!! }, { it.first })
    val lines = byOut.keys.sorted().map { o ->
        val btns = byOut[o]!!.sorted().joinToString(", ") { inName(it) }
        "• ${outName(o)}  ←  $btns"
    }
    val off = lastRemap.filter { it.second == null && it.first >= 0x11 }.joinToString(", ") { inName(it.first) }
    return "Profil ${scufProfile + 1} — action ← boutons qui la déclenchent :\n" + lines.joinToString("\n") +
        (if (off.isNotEmpty()) "\n\nDésactivés : $off" else "") +
        (if (outNames.isEmpty()) "\n\nAstuce : utilise « Nommer une action » pour remplacer les codes par les vrais noms." else "")
}

internal fun MainActivity.ptsToStr(p: List<Pair<Int, Int>>) = p.joinToString(",") { "${it.first}:${it.second}" }

internal fun MainActivity.strToPts(s: String): List<Pair<Int, Int>>? = s.split(",").mapNotNull {
    val a = it.split(":"); if (a.size == 2) a[0].toIntOrNull()?.let { x -> a[1].toIntOrNull()?.let { y -> x to y } } else null
}.takeIf { it.size == 11 }

internal fun MainActivity.saveState() {
    val e = getSharedPreferences("etat", Context.MODE_PRIVATE).edit()
    e.putInt("section", scufSection).putInt("profil", scufProfile).putInt("stickSub", stickSub).putInt("trigSub", trigSub)
    e.putString("presetSel", presetSel.entries.joinToString(";") { "${it.key}=${it.value}" })
    e.putInt("curveCount", Curve.values().size)
    e.putInt("trigCount", TRIG_MODES.size + Curve.values().size)
    // 403 : les positions de presetSel suivent la liste des courbes proposées (sans Linéaire, Exponentielle, Agressive ni « Personnalisé »)
    e.putInt("presetSelVer", 403)
    e.putInt("presetSelNb", COURBES.size)
    e.putString("customSens", customSens.entries.joinToString(";") { "${it.key}=${it.value}" })
    e.putString("customPts", customPts.entries.joinToString(";") { "${it.key}=${ptsToStr(it.value)}" })
    e.putString("customBase", customBase.entries.joinToString(";") { "${it.key}=${ptsToStr(it.value)}" })
    e.putString("ints", (stickType + stickSens + stickDz + trigMode + trigStart + trigEnd).joinToString(","))
    e.putString("cfg", cfg.entries.joinToString(";") { "${it.key}=${ScufProtocol.hex(it.value).replace(" ", "")}" })
    e.putString("remap", lastRemap.joinToString(",") { "${it.first}:${it.second ?: -1}" })
    pollingIdx?.let { e.putInt("polling", it) }
    scufBattery?.let { e.putInt("batterie", it) }
    scufSerial?.let { e.putString("serie", it) }
    if (scufInfos.isNotEmpty()) e.putString("infosStd", scufInfos.entries.joinToString(";") { "${it.key.replace("=", " ").replace(";", " ")}=${it.value.replace("=", " ").replace(";", " ")}" })
    e.apply()
}

internal fun MainActivity.loadState() {
    val pr = getSharedPreferences("etat", Context.MODE_PRIVATE)
    scufSection = pr.getInt("section", 0).coerceIn(0, 3); scufProfile = pr.getInt("profil", 0).coerceIn(0, 2)
    stickSub = pr.getInt("stickSub", 0).coerceIn(0, 1)
    trigSub = pr.getInt("trigSub", 0).coerceIn(0, 1)
    fun pairs(k: String) = pr.getString(k, "")!!.split(";").mapNotNull { val a = it.split("=", limit = 2); if (a.size == 2) a[0] to a[1] else null }
    // Anciennes sauvegardes (avant les courbes ajoutées) : l'index de la ligne après les courbes est décalé
    val nbSauvees = pr.getInt("curveCount", if (pr.getInt("curveVer", 1) >= 2) 8 else 5)
    val ajoutees = NB_COURBES_AVANT_RETRAIT - nbSauvees
    // Idem pour les gâchettes : les formes des sticks ont été ajoutées après les modes
    val nbTrig = pr.getInt("trigCount", TRIG_MODES.size)
    val ajouteesTrig = TRIG_MODES.size + NB_COURBES_AVANT_RETRAIT - nbTrig
    // Avant la 3.403 les positions comptaient toutes les courbes : on les ramène à la liste d'aujourd'hui (courbes retirées → plus proche)
    val listeActuelle = pr.getInt("presetSelVer", 0) >= 403
    // Depuis la 3.403 la liste ne compte que les courbes proposées ; on note combien, pour suivre les courbes ajoutées ensuite
    val nbCourbesListe = pr.getInt("presetSelNb", NB_COURBES_PROPOSEES_403)
    pairs("presetSel").forEach { (k, v) ->
        v.toIntOrNull()?.let { n ->
            val stick = k.startsWith("s")
            if (listeActuelle) { presetSel[k] = positionApresAjout(stick, n, nbCourbesListe); return@let }
            val ancienne = when {
                stick && n >= nbSauvees -> n + ajoutees
                !stick && n >= nbTrig -> n + ajouteesTrig
                else -> n
            }
            presetSel[k] = positionApresRetrait(stick, ancienne)
        }
    }
    pairs("customSens").forEach { (k, v) -> v.toIntOrNull()?.let { customSens[k] = it } }
    pairs("customPts").forEach { (k, v) -> strToPts(v)?.let { customPts[k] = it } }
    pairs("customBase").forEach { (k, v) -> strToPts(v)?.let { customBase[k] = it } }
    pr.getString("ints", null)?.split(",")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 12 }?.let { v ->
        for (i in 0..1) { stickType[i] = v[i]; stickSens[i] = v[2 + i]; stickDz[i] = v[4 + i]; trigMode[i] = v[6 + i]; trigStart[i] = v[8 + i]; trigEnd[i] = v[10 + i] }
    }
    pairs("cfg").forEach { (k, v) ->
        if (v.length % 2 == 0) cfg[k] = ByteArray(v.length / 2) { i -> v.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }
    lastRemap = pr.getString("remap", "")!!.split(",").mapNotNull {
        val a = it.split(":"); if (a.size == 2) a[0].toIntOrNull()?.let { k -> k to a[1].toIntOrNull()?.takeIf { o -> o >= 0 } } else null
    }
    if (pr.contains("polling")) pollingIdx = pr.getInt("polling", 3)
    if (pr.contains("batterie")) scufBattery = pr.getInt("batterie", 0)
    scufSerial = pr.getString("serie", null)
    scufInfos = pr.getString("infosStd", null)?.split(";")?.mapNotNull { p -> p.split("=").takeIf { it.size == 2 && it[0].isNotEmpty() }?.let { it[0] to it[1] } }?.toMap() ?: emptyMap()
}

internal fun MainActivity.loadNames() {
    val pr = getSharedPreferences("scuf", Context.MODE_PRIVATE)
    fun load(key: String, into: MutableMap<Int, String>) {
        pr.getString(key, "")!!.split(";").forEach { kv ->
            val parts = kv.split("=", limit = 2)
            if (parts.size == 2) parts[0].toIntOrNull()?.let { into[it] = parts[1] }
        }
    }
    load("out", outNames); load("in", inNames)
}

internal fun MainActivity.saveNames() {
    getSharedPreferences("scuf", Context.MODE_PRIVATE).edit()
        .putString("out", outNames.entries.joinToString(";") { "${it.key}=${it.value}" })
        .putString("in", inNames.entries.joinToString(";") { "${it.key}=${it.value}" })
        .apply()
}

internal fun MainActivity.allOutputs(): List<Int> = ((0x01..0x10) + listOf(0x81) + lastRemap.mapNotNull { it.second }).distinct()
    .sortedWith(compareBy<Int>({ OUT_CHOICES.indexOf(outNames[it]).let { i -> if (i < 0) OUT_CHOICES.size else i } }, { it }))

internal fun MainActivity.nameDialog(action: Boolean) {
    val codes = if (action) allOutputs() else (0x01..0x1D).toList()
    val labels = codes.map { (if (action) outName(it) else inName(it)) + "  (" + hex2(it) + ")" }.toTypedArray()
    AlertDialog.Builder(this).setTitle(if (action) "Quelle action nommer ?" else "Quel bouton nommer ?")
        .setItems(labels) { _, w ->
            val code = codes[w]
            val choices = if (action || code < 0x11) OUT_CHOICES else IN_CHOICES
            AlertDialog.Builder(this).setTitle("Nom pour ${hex2(code)}")
                .setItems(choices) { _, c ->
                    if (action) outNames[code] = choices[c] else inNames[code] = choices[c]
                    saveNames(); showTab(currentTab)
                }
                .setNeutralButton("Effacer le nom") { _, _ ->
                    if (action) outNames.remove(code) else inNames.remove(code); saveNames(); showTab(currentTab)
                }
                .setNegativeButton("Annuler", null).show()
        }
        .setNegativeButton("Annuler", null).show()
}

// Sauvegarde de la table d'un profil avant une série d'écritures risquées, pour pouvoir la remettre.
internal fun MainActivity.checkRestore(profile: Int, table: List<Pair<Int, Int?>>) {
    val pr = getSharedPreferences("scuf", Context.MODE_PRIVATE)
    // Réparation unique : l'assistant de la v1.2 a pu assigner toutes les palettes du profil 3 à 0x01.
    if (profile == 2 && !pr.getBoolean("fix396", false) && ScufProtocol.clavier.containsKey(0x18)) {
        // La palette 0x18 est restée en touche de clavier (Maj+T) après les essais : retour à son action d'origine.
        pr.edit().putBoolean("fix396", true).apply()
        scuf.send(ScufProtocol.writeRemap(2, 0x18, 0x0B))
        scuf.send(ScufProtocol.readRemap(2))
        toast("Palette 0x18 remise à l'origine ✔")
    }
    if (profile == 2 && !pr.getBoolean("fix378", false)) {
        // Remet les palettes 0x18 et 0x1C laissées par des essais (R1+Rond / R1+Triangle).
        pr.edit().putBoolean("fix378", true).apply()
        val t = table.toMap()
        var change = false
        if (t[0x18] == 0x07) { scuf.send(ScufProtocol.writeRemap(2, 0x18, 0x0B)); change = true }
        if (t[0x1C] == 0x0C) { scuf.send(ScufProtocol.writeRemap(2, 0x1C, 0x10)); change = true }
        if (change) { scuf.send(ScufProtocol.readRemap(2)); toast("Palettes d'essai remises à l'origine ✔") }
    }
    if (profile == 2 && !pr.getBoolean("fix12", false)) {
        val extras = table.filter { it.first >= 0x11 && it.second != null }
        if (extras.size >= 3 && extras.all { it.second == 0x01 }) {
            val origine = listOf(0x12 to 0x08, 0x13 to 0x0E, 0x14 to 0x08, 0x15 to 0x06, 0x16 to 0x05,
                0x18 to 0x0B, 0x1A to 0x81, 0x1C to 0x10, 0x1D to 0x0F)
            origine.forEach { (i, o) -> scuf.send(ScufProtocol.writeRemap(2, i, o)) }
            scuf.send(ScufProtocol.readRemap(2))
            toast("Assignations d'origine du profil 3 remises ✔")
        }
        pr.edit().putBoolean("fix12", true).apply()
    }
}
