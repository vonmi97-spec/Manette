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

/** 6.8 : dans Touches, 0 = L2, R2 et stick (en tête), 1 = le dessin des boutons. */
internal var vueTouches = 0
/** Ce que les gâchettes et le stick changent, en une ligne : touches de L2, de R2, des deux, du stick (fonction pure, testée). */
internal fun resumeTouches(l2: Int, r2: Int, deux: Int): String { val l = listOf("L2" to l2, "R2" to r2, "L2 + R2" to deux).filter { it.second > 0 }
    return if (l.isEmpty()) "Rien de réglé pour ce jeu" else l.joinToString(" · ") { (n, c) -> "$n : $c touche${if (c > 1) "s" else ""}" } }

internal fun MainActivity.buildButtons() {
    rangerCodes()   // 6.7
    content.addView(subTabs(listOf("L2 et R2", "Boutons et palettes"), vueTouches) { vueTouches = it; showTab(1) })   // 6.8
    if (vueTouches == 0) {
        if (!palettesSures()) content.addView(carteRetrouverTouche())   // 8.1
        carteInverserPalettes()?.let { content.addView(it) }   // 16.2
        carteTechniquesFc()?.let { content.addView(it) }   // 5.59
        content.addView(carteToucheL2(0)); content.addView(carteToucheL2(1))   // 5.32
        if ((0..2).any { reglesT2(it).isNotEmpty() } || jeuT2()?.let { it.id != "f1" || TouchesPretes.de(it.id, 2).isNotEmpty() } == true) content.addView(carteToucheL2(2))
        content.addView(carteQuartCercle())   // 5.48
        return
    }
    scufSection = scufSection.coerceIn(0, 3)
    val zones = listOf(3, 0, 1, 2)
    content.addView(subTabs(listOf("Avant", "Arrière", "Dessus", "Touches G"), zones.indexOf(scufSection)) {
        scufSection = zones[it]; showTab(1)
    })
    cartePalettesAilleurs()?.let { content.addView(it) }   // 6.9
    carteIdentifier()?.let { content.addView(it) }   // 5.33
    buildLayoutSection(scufSection)
    if (scufSection == 0) carteInverserPalettes()?.let { content.addView(it) }   // 16.2
    if (scufSection == 0) content.addView(carteRetrouverTouche())   // 6.7
    content.addView(cartePalettesJeu())   // 5.47
    content.addView(memesBoutonsCard())   // 3.576
    content.addView(toutRemettreCard())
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
            else dialogue().setTitle("Boutons standard sur le profil ${pr + 1} ?")
                .setMessage("Croix, Rond, Carré, Triangle, directions, L1, R1, L2, R2, L3, R3, Options et Create " +
                    "reprendront chacun leur action normale. Les inversions et changements faits sur ces boutons " +
                    "dans ce profil seront perdus. Les palettes et touches supplémentaires ne sont pas modifiées.")
                .setPositiveButton("Remettre") { _, _ ->
                    attenteStandard = pr to codes; oublierVoulues()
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

internal fun MainActivity.physMap(): MutableMap<String, Int> {
    val m = mutableMapOf<String, Int>()
    getSharedPreferences("scuf", Context.MODE_PRIVATE).getString("phys", "")!!.split(";").forEach { kv ->
        val p = kv.split("=", limit = 2)
        if (p.size == 2) p[1].toIntOrNull()?.let { m[p[0]] = it }
    }
    return RetrouverTouche.ranger(Identifier.completer(m, inNames)).toMutableMap()   // 5.33, 6.7
}

internal fun MainActivity.stdCode(name: String): Int? = outNames.entries.firstOrNull { it.value == name }?.key

internal fun MainActivity.slotInput(s: Slot): Int? = if (s.std != null) stdCode(s.std) else physMap()[s.id]

internal fun MainActivity.slotText(s: Slot): String {
    if (s.id in RetrouverTouche.FIXES) return "Fixe"
    val input = slotInput(s) ?: return if (s.std != null) s.std else "?"
    ToucheL2.posees[input]?.let { return outName(it) }   // 5.47 : L2 ou R2 tenue, le dessin suit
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
    v.tenues = slots.filter { s -> slotInput(s)?.let { it in ToucheL2.posees } == true }.map { it.id }.toSet()
    v.unknown = slots.filter { slotInput(it) == null && it.id !in RetrouverTouche.FIXES }.map { it.id }.toSet()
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
    if (s.id in RetrouverTouche.FIXES) { toast("${s.label} : cette touche ne se change pas sur PS5"); return }
    val input = slotInput(s)
    if (input == null) {
        dialogue().setTitle(s.label)
            .setMessage("Je ne sais pas encore quel code elle a dans la manette. Une question suffit.")
            .setPositiveButton("Identifier") { _, _ -> identifierDepuis(s.id) }.setNegativeButton("Plus tard", null).show()   // 5.33
        return
    }
    chooseAction(s, input)
}

/** 6.6 : une touche choisie sur le dessin ; les autres profils suivent s'ils avaient les mêmes touches (le jeu tourne souvent sur l'un d'eux). [code] 0 : désactivée. */
internal fun MainActivity.choisirTouche(profile: Int, input: Int, code: Int) { val profils = listOf(profile) + (0..2).filter { it != profile && Miroir.remapLu[it] != null && Miroir.remapLu[profile] != null && assignationsIdentiques(Miroir.remapLu[profile], Miroir.remapLu[it]) }
    oublierAncienneAction(profils, input, code); noterVoulue(input, code)   // 15.1, 15.2
    if (!scuf.ready) { noterTouche(profils, input, code); return }   // 13.2
    for (p in profils) { scuf.send(if (code == 0) ScufProtocol.writeRemapOff(p, input) else ScufProtocol.writeRemap(p, input, code)); scuf.send(ScufProtocol.readRemap(p)) }
    main.postDelayed({ verifierTouche(profile, input, code) }, 2500L) }

/** 15.1 : une règle « avec L2 ou R2 » gardait l'ancienne action de la touche et la remettait au lâcher : le choix du joueur était effacé. */
private fun MainActivity.oublierAncienneAction(profils: List<Int>, input: Int, code: Int) { val x = ToucheL2; val p = getSharedPreferences("etat", Context.MODE_PRIVATE)
    x.connues.remove(input); ReparerTouches.repos = ReparerTouches.repos.filter { it.palette != input }; for (i in 0..2) x.ecrit.remove(ToucheL2.Place(i, input))
    p.getString("toucheL2Sale", null)?.let { p.edit().putString("toucheL2Sale", x.ecrireRemises(x.changerOrigine(x.lireRemises(it), input, profils, code))).apply() } }
/** Relu dans la manette : dit clairement si la touche est prise. */
private fun MainActivity.verifierTouche(profile: Int, input: Int, code: Int) { if (!scuf.ready || ToucheL2.enPlace) return
    val e = entreesBoutons(Miroir.remapLu[profile])?.firstOrNull { it.entree == input } ?: return; val ok = if (code == 0) e.etat == 0 else e.etat == 1 && e.sortie == code
    noterJournal("Boutons", "touche choisie", "profil ${profile + 1} : ${nomTouche(input)} = ${if (code == 0) "rien" else outName(code)}, ${if (ok) "prise par la manette" else "pas prise par la manette"}", ok); toast(if (ok) "C'est dans la manette ✔" else "La manette ne l'a pas pris : recommence") }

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
                        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().remove("comboOut_${profile}_$input").apply()
                        choisirTouche(profile, input, code); noterPaletteChoisie(input, code)
                    }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
            cible.addView(row)
        }
    }

    list.addView(button("🚫 Ne rien mettre (bouton désactivé)") {
        dialog?.dismiss()
        val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
        if (current != null && !prefs.contains("palOrig_${profile}_$input")) prefs.edit().putInt("palOrig_${profile}_$input", current).apply()
        prefs.edit().remove("comboOut_${profile}_$input").apply()
        choisirTouche(profile, input, 0); noterPaletteChoisie(input, 0)
        toast("${slot.label} : rien d'assigné")
    })
    for ((name, actions) in groups) {
        val codes = actions.flatMap { action -> remaining.filter { outNames[it] == action } }
        remaining.removeAll(codes)
        addGroup(name, codes, true)
    }
    addGroup("Autres codes", remaining, false)

    dialog = dialogue().setTitle("${slot.label} — profil ${profile + 1}")
        .setView(ScrollView(this).apply { addView(list) })
        .setNegativeButton("Annuler", null).show()
    dialog?.window?.setBackgroundDrawable(rounded(CARD, dp(16).toFloat()))
    if (paysage()) dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    dialog?.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(ACCENT)
}
