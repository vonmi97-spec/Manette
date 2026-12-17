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

// Écran des boutons et de leurs assignations.

internal fun MainActivity.buildButtons() {
    scufSection = scufSection.coerceIn(0, 3)
    val zones = listOf(3, 0, 1, 2)
    content.addView(subTabs(listOf("Avant", "Arrière", "Dessus", "Touches G"), zones.indexOf(scufSection)) {
        scufSection = zones[it]; showTab(1)
    })
    buildLayoutSection(scufSection)
    content.addView(assignationsCard())
    content.addView(toutRemettreCard())
}

/** Liste de toutes les assignations lues dans la manette ; touche une ligne pour la changer. */
internal fun MainActivity.assignationsCard(): View {
    val pr = scufProfile
    val lue = if (remapProfile == pr) lastRemap else emptyList()
    val sorties = BOUTONS_STANDARD.mapNotNull { n -> stdCode(n)?.let { n to it } }
    val stdCodes = sorties.map { it.second }
    val v = mutableListOf<View>(title("🎮 Assignation des touches — profil ${pr + 1}"))
    if (lue.isEmpty()) {
        v.add(body("Table pas encore lue : connecte la manette puis touche « Relire »."))
    } else {
        v.add(body("Touche une ligne pour changer l'action de cette touche (une seule action). Pour deux touches ensemble, utilise la carte plus bas."))
        for ((code, sortie) in lue) {
            val nom = inNames[code] ?: outNames[code] ?: physMap().entries.firstOrNull { it.value == code }?.let { "Palette ${it.key}" } ?: "Touche supplémentaire ${hex2(code)}"
            val actuel = actionTexte(code, sortie)
            v.add(button("$nom → $actuel") {
                if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
                AlertDialog.Builder(this).setTitle("$nom envoie…")
                    .setItems((sorties.map { it.first } + "➕ Deux touches ensemble…").toTypedArray()) { _, i ->
                        val cle = "palOrig_${pr}_$code"
                        val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
                        if (code !in stdCodes && !prefs.contains(cle) && sortie != null) prefs.edit().putInt(cle, sortie).apply()
                        if (i >= sorties.size) { deuxTouches(code, sortie); return@setItems }
                        run {
                            prefs.edit().remove("comboOut_${pr}_$code").apply()
                            scuf.send(ScufProtocol.writeRemap(pr, code, sorties[i].second))
                            scuf.send(ScufProtocol.readRemap(pr))
                            verifierEcriture(code, sorties[i].second)
                        }
                    }.setNegativeButton("Annuler", null).show()
            })
        }
    }
    v.add(button("Relire") { relire() })
    v.add(body(if (tableBrute.isEmpty()) "Aucune table reçue." else "Table brute (pour diagnostic) :\n$tableBrute"))
    return card(*v.toTypedArray())
}

internal fun MainActivity.boutonsStandardCard(): View {
    val pr = scufProfile
    val codes = BOUTONS_STANDARD.mapNotNull { stdCode(it) }
    val lue = if (remapProfile == pr) lastRemap.toMap() else null
    val etat = when {
        lue == null -> "Table du profil pas encore lue : touche le bandeau en haut ou le bouton « Relire »."
        else -> "Lu dans la manette : ${codes.count { lue[it] == it }} boutons standard sur ${codes.size}, " +
            "${codes.count { !lue.containsKey(it) }} absents de la table."
    }
    return card(
        title("Réparer les boutons — profil ${pr + 1}"),
        body(etat),
        twoButtons("Relire", { relire() }, "Remettre les boutons standard", {
            if (!scuf.ready) toast("Connecte d'abord la manette")
            else AlertDialog.Builder(this).setTitle("Boutons standard sur le profil ${pr + 1} ?")
                .setMessage("Croix, Rond, Carré, Triangle, directions, L1, R1, L2, R2, L3, R3, Options et Create " +
                    "reprendront chacun leur action normale. Les inversions et changements faits sur ces boutons " +
                    "dans ce profil seront perdus. Les palettes et touches supplémentaires ne sont pas modifiées.")
                .setPositiveButton("Remettre") { _, _ ->
                    attenteStandard = pr to codes
                    codes.forEach { scuf.send(ScufProtocol.writeRemap(pr, it, it)) }
                    scuf.send(ScufProtocol.readRemap(pr))
                }.setNegativeButton("Annuler", null).show()
        }),
        body(if (tableBrute.isEmpty()) "Aucune table reçue." else "Table reçue (pour diagnostic) :\n$tableBrute")
    )
}

internal fun MainActivity.clavierTexte(l: List<Int>): String {
    val mods = l.drop(1).filter { it != 0 }.map { m -> MODIFS.firstOrNull { it.second == m }?.first ?: hex2(m) }
    val touche = TOUCHES_CLAVIER.firstOrNull { it.second == l[0] }?.first ?: hex2(l[0])
    return "Clavier : " + (mods + touche).joinToString(" + ")
}

internal fun MainActivity.actionTexte(code: Int, sortie: Int?): String {
    val nomFusion = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("comboOut_${scufProfile}_$code", null)
    return ScufProtocol.clavier[code]?.let { if (nomFusion != null) "$nomFusion (combinaison)" else clavierTexte(it) }
        ?: sortie?.let { outName(it) } ?: "désactivée"
}

/** Choix de deux boutons de manette, puis envoi d'une seule entrée « deux touches » pour la touche [code]. */
internal fun MainActivity.deuxTouches(code: Int, sortieAvant: Int?) {
    val noms = BOUTONS_STANDARD.mapNotNull { n -> stdCode(n)?.let { n to it } }
    val coches = BooleanArray(noms.size)
    val dlg = AlertDialog.Builder(this).setTitle("Choisis deux touches")
        .setMultiChoiceItems(noms.map { it.first }.toTypedArray(), coches) { d, i, on ->
            coches[i] = on
            if (coches.count { it } > 2) { coches[i] = false; (d as AlertDialog).listView.setItemChecked(i, false) }
            (d as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = coches.count { c -> c } == 2
        }
        .setPositiveButton("Assigner") { _, _ ->
            val choisis = noms.filterIndexed { k, _ -> coches[k] }
            if (choisis.size != 2) return@setPositiveButton
            val pr = scufProfile
            if (!scuf.ready) { toast("Connecte d'abord la manette"); return@setPositiveButton }
            val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
            val cle = "palOrig_${pr}_$code"
            if (!prefs.contains(cle) && sortieAvant != null) prefs.edit().putInt(cle, sortieAvant).apply()
            prefs.edit().putString("comboOut_${pr}_$code", choisis[0].first + " + " + choisis[1].first).apply()
            scuf.send(ScufProtocol.writeRemapBrut(pr, code, 2, choisis[0].second, choisis[1].second, 0, 0))
            scuf.send(ScufProtocol.readRemap(pr))
            verifierEcriture(code, null, clavier = true)
        }
        .setNegativeButton("Annuler", null).show()
    dlg.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
}

internal fun MainActivity.physMap(): MutableMap<String, Int> {
    val m = mutableMapOf<String, Int>()
    getSharedPreferences("scuf", Context.MODE_PRIVATE).getString("phys", "")!!.split(";").forEach { kv ->
        val p = kv.split("=", limit = 2)
        if (p.size == 2) p[1].toIntOrNull()?.let { m[p[0]] = it }
    }
    return m
}

internal fun MainActivity.stdCode(name: String): Int? = outNames.entries.firstOrNull { it.value == name }?.key

internal fun MainActivity.slotInput(s: Slot): Int? = if (s.std != null) stdCode(s.std) else physMap()[s.id]

internal fun MainActivity.slotText(s: Slot): String {
    val input = slotInput(s) ?: return if (s.std != null) s.std else "?"
    if (lastRemap.isEmpty()) return "…"
    val e = lastRemap.firstOrNull { it.first == input } ?: return "?"
    return e.second?.let { outName(it) } ?: "Désactivé"
}

internal fun MainActivity.slotModified(s: Slot): Boolean {
    val input = slotInput(s) ?: return false
    val e = lastRemap.firstOrNull { it.first == input } ?: return false
    return if (s.std != null) e.second != input else e.second != null
}

/** L2 et R2 sont-ils croisés ? null tant que la table de ce profil n'a pas été lue. */
internal fun MainActivity.gachettesInversees(): Boolean? {
    val l2 = stdCode("L2") ?: return null
    val r2 = stdCode("R2") ?: return null
    if (remapProfile != scufProfile) return null
    val table = lastRemap.toMap()
    if (!table.containsKey(l2) || !table.containsKey(r2)) return null
    return table[l2] == r2 && table[r2] == l2
}

internal fun MainActivity.inverserGachettes(on: Boolean) {
    val l2 = stdCode("L2")
    val r2 = stdCode("R2")
    if (l2 == null || r2 == null || !scuf.ready) {
        toast("Connecte d'abord la manette")
        majInversion()
        return
    }
    val profile = scufProfile
    scuf.send(ScufProtocol.writeRemap(profile, l2, if (on) r2 else l2))
    scuf.send(ScufProtocol.writeRemap(profile, r2, if (on) l2 else r2))
    scuf.send(ScufProtocol.readRemap(profile))
    // Si la manette ne répond pas, l'interrupteur revient à l'état réellement lu.
    main.postDelayed({ majInversion() }, 3000)
}

internal fun MainActivity.majInversion() {
    val sw = inversionSwitch ?: return
    val etat = gachettesInversees()
    sw.setOnCheckedChangeListener(null)
    sw.isChecked = etat == true
    sw.isEnabled = etat != null
    sw.setOnCheckedChangeListener { _, c -> inverserGachettes(c) }
}

internal fun MainActivity.updateLayout() {
    majInversion()
    val v = controllerView ?: return
    val slots = ScufLayout.SLOTS[scufSection] ?: return
    v.texts = slots.associate { it.id to slotText(it) }
    v.modified = slots.filter { slotModified(it) }.map { it.id }.toSet()
    v.unknown = slots.filter { slotInput(it) == null }.map { it.id }.toSet()
    v.invalidate()
}

internal fun MainActivity.buildLayoutSection(sec: Int) {
    val slots = ScufLayout.SLOTS[sec] ?: return
    val v = ControllerView(this, slots, sec == 0) { onSlotTap(it) }
    controllerView = v
    updateLayout()
    v.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { gravity = Gravity.CENTER_HORIZONTAL }
    v.hauteurMax = (hauteurUtile() - dp(54)).coerceAtLeast(0)
    content.addView(v)
    content.addView(body("Touche un bouton pour le changer. Blanc : modifié. Pointillés : pas encore identifié.")
        .apply { gravity = Gravity.CENTER })
}

internal fun MainActivity.onSlotTap(s: Slot) {
    val input = slotInput(s)
    if (input == null) {
        AlertDialog.Builder(this).setTitle(s.label)
            .setMessage("Ce bouton n'est pas encore identifié : l'appli ne connaît pas encore son code.")
            .setPositiveButton("OK", null).show()
        return
    }
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    chooseAction(s, input)
}

/** Choix de l'action d'un bouton : groupes, couleurs de l'appli, action actuelle mise en évidence. */
internal fun MainActivity.chooseAction(slot: Slot, input: Int) {
    val current = lastRemap.firstOrNull { it.first == input }?.second
    val profile = scufProfile
    val groups = listOf(
        "Touches d'action" to listOf("Croix", "Rond", "Carré", "Triangle"),
        "Pavé directionnel" to listOf("Haut", "Droite", "Bas", "Gauche"),
        "Gâchettes" to listOf("L1", "R1", "L2", "R2"),
        "Sticks et menu" to listOf("L3", "R3", "Options", "Create", "PS", "Pavé tactile", "Muet", "Désactivé")
    )
    val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(6), dp(14), dp(6)) }
    var dialog: AlertDialog? = null
    val remaining = allOutputs().toMutableList()

    val colonnes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    if (paysage()) list.addView(colonnes)

    fun addGroup(name: String, codes: List<Int>, enColonne: Boolean) {
        if (codes.isEmpty()) return
        val cible = if (enColonne && paysage()) LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            .also { colonnes.addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }) }
        else list
        cible.addView(label(name))
        codes.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { code ->
                row.addView(Button(this).apply {
                    text = (if (code == current) "✓ " else "") + outName(code); isAllCaps = false; textSize = 15f
                    background = rounded(if (code == current) ACCENT else CHIP, dp(12).toFloat())
                    setTextColor(if (code == current) 0xFF000000.toInt() else TEXT)
                    setOnClickListener {
                        dialog?.dismiss()
                        if (!scuf.ready) { toast("Connecte d'abord la manette"); return@setOnClickListener }
                        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().remove("comboOut_${profile}_$input").apply()
                        scuf.send(ScufProtocol.writeRemap(profile, input, code))
                        scuf.send(ScufProtocol.readRemap(profile))
                    }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
            cible.addView(row)
        }
    }

    list.addView(button("🚫 Ne rien mettre (bouton désactivé)") {
        dialog?.dismiss()
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
        val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
        if (current != null && !prefs.contains("palOrig_${profile}_$input")) prefs.edit().putInt("palOrig_${profile}_$input", current).apply()
        prefs.edit().remove("comboOut_${profile}_$input").apply()
        scuf.send(ScufProtocol.writeRemapOff(profile, input))
        scuf.send(ScufProtocol.readRemap(profile))
        toast("${slot.label} : rien d'assigné")
    })
    for ((name, actions) in groups) {
        val codes = actions.flatMap { action -> remaining.filter { outNames[it] == action } }
        remaining.removeAll(codes)
        addGroup(name, codes, true)
    }
    addGroup("Autres codes", remaining, false)
    list.addView(label("Deux touches en même temps"))
    list.addView(button("➕ Choisir deux touches de manette…") {
        dialog?.dismiss()
        deuxTouches(input, current)
    })

    dialog = AlertDialog.Builder(this).setTitle("${slot.label} — profil ${profile + 1}")
        .setView(ScrollView(this).apply { addView(list) })
        .setNegativeButton("Annuler", null).show()
    dialog?.window?.setBackgroundDrawable(rounded(CARD, dp(16).toFloat()))
    if (paysage()) dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    dialog?.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(ACCENT)
}
