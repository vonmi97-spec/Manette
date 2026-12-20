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
import android.widget.AbsListView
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

// Écran des préréglages de jeux.

internal fun MainActivity.modesCard(): View {
    val pr = scufProfile
    val actifs = modesActifs(pr)
    val v = mutableListOf<View>(
        title("📋 Modes actifs — profil ${pr + 1}"),
        body(if (actifs.isEmpty()) "Aucun mode actif." else actifs.joinToString("\n") { "• $it" })
    )
    if (actifs.isNotEmpty()) v.add(button("Tout désactiver (remettre mes réglages d'origine)") {
        if (!layersReady()) return@button
        dialogue().setMessage("Désactiver tous les modes du profil ${pr + 1} et remettre tes réglages d'origine ?")
            .setPositiveButton("Tout désactiver") { _, _ ->
                if (!scuf.ready || scufProfile != pr) return@setPositiveButton
                oublierModes(pr)
                applyLayers()
            }.setNegativeButton("Annuler", null).show()
    })
    return card(*v.toTypedArray())
}

/** Photo des réglages d'un profil, sans les modes, pour y revenir après des essais. */
internal fun MainActivity.backupCard(): View {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val date = prefs.getString("profilDate_$pr", null)
    val v = mutableListOf<View>(
        title("💾 Sauvegarde du profil ${pr + 1}"),
        body("Enregistre les courbes, zones mortes, réglages avancés et taux de réponse (sans les modes actifs). " +
            "L'assignation des boutons n'est pas comprise. " + (date?.let { "Dernière sauvegarde : $it." } ?: "Aucune sauvegarde."))
    )
    v.add(button("Sauvegarder maintenant") {
        if (!layersReady()) return@button
        fun enregistrer() {
            val base = baseMap(pr)
            val entries = ScufProtocol.SIDE_READS.flatMap { c -> (0..1).mapNotNull { side ->
                val k = cfgKey(c, pr, side)
                (base[k] ?: cfg[k]?.let { ScufProtocol.hex(it).replace(" ", "") })?.let { "$k=$it" }
            } }.toMutableList()
            (base["poll"] ?: pollingIdx?.toString())?.let { entries.add("poll=$it") }
            val quand = java.text.SimpleDateFormat("dd/MM à HH:mm", java.util.Locale.FRANCE).format(java.util.Date())
            prefs.edit().putString("profil_$pr", entries.joinToString(";")).putString("profilDate_$pr", quand).apply()
            toast("Profil ${pr + 1} sauvegardé ✔")
            rebuildKeepScroll()
        }
        if (date == null) enregistrer()
        else dialogue().setMessage("Remplacer la sauvegarde du $date ?")
            .setPositiveButton("Remplacer") { _, _ -> enregistrer() }.setNegativeButton("Annuler", null).show()
    })
    if (date != null) v.add(button("Restaurer cette sauvegarde") {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
        dialogue().setMessage("Désactiver les modes et remettre la sauvegarde du $date sur le profil ${pr + 1} ?")
            .setPositiveButton("Restaurer") { _, _ ->
                if (!scuf.ready || scufProfile != pr) return@setPositiveButton
                oublierModes(pr)
                prefs.edit().remove("base_$pr").apply()
                prefs.getString("profil_$pr", "")!!.split(";").forEach { restoreEntry(it) }
                scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING))
                main.postDelayed({ rebuildKeepScroll() }, 1500)
                startVerify()
            }.setNegativeButton("Annuler", null).show()
    })
    return card(*v.toTypedArray())
}

/** Interrupteurs « Réglages actifs » : chaque catégorie coupée est mise en neutre (zones à 0, courbe linéaire, anti-dérive coupée). */
internal fun MainActivity.neutreCard(kind: String): View {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val cats = if (kind == "stick") NEUTRE_CATS else listOf("zones", "courbe")
    fun regler(cat: String, actif: Boolean) {
        if (!layersReady()) { rebuildKeepScroll(); return }
        prefs.edit().putBoolean("neutre_${pr}_${kind}_$cat", !actif).putBoolean("neutre_${pr}_${kind}_${cat}_0", !actif).putBoolean("neutre_${pr}_${kind}_${cat}_1", !actif).apply()
        applyLayers()
    }
    val v = ArrayList<View>()
    v.add(title(if (kind == "stick") "Réglages actifs — sticks (profil ${pr + 1})" else "Réglages actifs — gâchettes (profil ${pr + 1})"))
    v.add(body("Un bloc par " + (if (kind == "stick") "stick" else "gâchette") + ". Un interrupteur coupé remet ce réglage au neutre (zone 0, courbe droite, pas d'anti-dérive)."))
    val cotes = if (kind == "stick") listOf("Stick gauche", "Stick droit") else listOf("Gâchette L2", "Gâchette R2")
    v.add(switchRow("🤖 Adaptation automatique des autres réglages", adaptationAuto(pr, kind)) { on ->
        if (!layersReady()) { rebuildKeepScroll(); return@switchRow }
        prefs.edit().putBoolean("adapt_${pr}_$kind", on).apply()
        applyLayers() })
    v.add(body("Active par défaut. Quand une courbe raide est choisie (très raide, ultra raide, ou curseur à 100 ou plus), l'appli règle seule la zone intérieure au minimum utile" + (if (kind == "stick") " (8 % très raide, 15 % ultra raide) et active l'anti-dérive" else " (2 % très raide, 4 % ultra raide)") + ". Ce sont des règles fixes, pas une vraie IA ; un réglage coupé reste coupé." + (if (kind == "stick") " Pour les sticks, la hauteur choisit aussi le type : ultra hauts → ultra raide, hauts → très raide, mi-hauteur et plus bas → réglable." else " Pour les gâchettes, la course choisit aussi le type : 100 % à 2 % ou moins → ultra raide, 100 % à 5 % ou 10 % → très raide, sinon réglable.")))
    fun bascule(cat: String, sd: Int) = { actif: Boolean ->
        if (!layersReady()) rebuildKeepScroll() else {
            prefs.edit().putBoolean("neutre_${pr}_${kind}_${cat}_$sd", !actif).apply()
            applyLayers()
        }
    }
    // Curseur de −100 à +100 ; la valeur envoyée croît au carré, pour régler finement près du centre
    fun versT(c: Int) = Integer.signum(c) * Math.round(Math.pow(Math.abs(c) / 100.0, 2.0) * 1000.0).toInt()
    fun versCurseur(t: Int) = Integer.signum(t) * Math.round(Math.sqrt(Math.abs(t) / 1000.0) * 100.0).toInt()
    for (sd in 0..1) {
        val bloc = ArrayList<View>()
        bloc.add(switchRow("Zones mortes", !neutreS(pr, kind, "zones", sd), bascule("zones", sd)))
        if (kind == "stick") bloc.add(switchRow("Anti-dérive", !neutreS(pr, kind, "anti", sd), bascule("anti", sd)))
        bloc.add(switchRow("Courbes des préréglages (en plus de la courbe ci-dessous)", !neutreS(pr, kind, "courbe", sd), bascule("courbe", sd)))
        val mode = if (ultraRaide(pr, kind, sd)) 2 else if (tresRaide(pr, kind, sd)) 1 else 0
        bloc.add(label("Ma courbe pour ${cotes[sd].lowercase()}"))
        bloc.add(chipRow(listOf("Réglable", "🚀 Très raide", "⚡ Ultra raide"), mode, ACCENT) { i ->
            if (!layersReady()) { rebuildKeepScroll(); return@chipRow }
            prefs.edit().putBoolean("tresRaide_${pr}_${kind}_$sd", i == 1).putBoolean("ultraRaide_${pr}_${kind}_$sd", i == 2).apply()
            applyLayers() })
        val vue = CourbeApercu(this).apply { pts = courbePerso(pr, kind, sd) ?: (0..10).map { it * 10 to it * 10 }; lisse = CurvePoints.placementAuto }
        bloc.add(vue)
        when (mode) {
            1 -> bloc.add(body("Très raide : démarre à 25 %, atteint 100 % dès 1 % de course."))
            2 -> bloc.add(body("Ultra raide : démarre à 60 %, atteint 100 % dès 1 % de course. Garde la zone morte intérieure."))
            else -> bloc.add(liveSlider("◀ Doux · Raide ▶  (0 = droite)", -5000, 5000, versCurseur(courbeIntensite(pr, kind, sd)), "",
                onProgress = { c -> vue.pts = courbeDepuis(versT(c)) ?: (0..10).map { it * 10 to it * 10 }; vue.invalidate() }) { c ->
                if (!layersReady()) { rebuildKeepScroll(); return@liveSlider }
                prefs.edit().putInt("courbeInt_${pr}_${kind}_$sd", versT(c)).apply()
                applyLayers() })
        }
        v.add(repliable(cotes[sd], bloc, couleur = couleurCote(kind == "stick", sd)))
    }
    v.add(dualCurveCard(kind == "stick"))
    return card(*v.toTypedArray())
}

/** Choix du côté (les deux, gauche, droit) puis un interrupteur par préréglage. */
internal fun MainActivity.presetSwitches(pref: String, cibles: List<String>, noms: List<String>, valeurs: List<Int>,
                           cible: () -> Int, setCible: (Int) -> Unit, sections: Map<Int, String> = emptyMap()): List<View> {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    fun sides() = when (cible()) { 1 -> listOf(0); 2 -> listOf(1); else -> listOf(0, 1) }
    fun maj() {
        chips.removeAllViews(); rows.removeAllViews()
        cibles.forEachIndexed { i, n ->
            chips.addView(Button(this).apply {
                text = n; isAllCaps = false
                background = rounded(if (i == cible()) ACCENT else CHIP, 40f)
                setTextColor(if (i == cible()) 0xFF000000.toInt() else TEXT)
                setOnClickListener { setCible(i); maj() }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        }
        fun courant(side: Int) = valeurs.indexOf(prefs.getInt("${pref}_${pr}_$side", -1))
        val cs = sides().map { courant(it) }
        val commun = if (cs.all { it == cs[0] }) cs[0] else -2
        val texte = when {
            commun >= 0 -> noms[commun]
            commun == -1 -> "Aucun"
            else -> "Différents (voir ci-dessous)"
        }
        rows.addView(button("▾  $texte") {
            val sel = if (commun >= 0) commun else if (commun == -1) -1 else -2
            lateinit var dlg: AlertDialog
            fun choisir(which: Int) {
                dlg.dismiss()
                if (!layersReady()) { maj(); return }
                val ed = prefs.edit()
                for (side in sides()) if (which < 0) ed.remove("${pref}_${pr}_$side") else ed.putInt("${pref}_${pr}_$side", valeurs[which])
                ed.apply()
                maj()
                applyLayers()
            }
            val liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(4), dp(8), dp(4)) }
            fun ligne(texte: String, indice: Int) {
                val actifL = indice == sel
                val principal = texte.substringBefore(" — ").substringBefore(" : ")
                val detail = when { " — " in texte -> texte.substringAfter(" — "); " : " in texte -> texte.substringAfter(" : "); else -> "" }
                liste.addView(TextView(this).apply {
                    val sb = android.text.SpannableStringBuilder((if (actifL) "✓  " else "") + principal)
                    sb.setSpan(android.text.style.StyleSpan(Typeface.BOLD), 0, sb.length, 0)
                    if (detail.isNotEmpty()) {
                        val d0 = sb.length + 1
                        sb.append("\n").append(detail)
                        sb.setSpan(android.text.style.RelativeSizeSpan(0.82f), d0, sb.length, 0)
                        sb.setSpan(android.text.style.ForegroundColorSpan(MUTED), d0, sb.length, 0)
                    }
                    text = sb; textSize = 15f; setTextColor(if (actifL) 0xFF000000.toInt() else TEXT)
                    setPadding(dp(14), dp(9), dp(14), dp(9))
                    background = rounded(if (actifL) ACCENT else 0x00000000, dp(12).toFloat())
                    setOnClickListener { choisir(indice) }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(2) })
            }
            ligne("Aucun — retrouve mes réglages d'avant", -1)
            noms.forEachIndexed { i, nom ->
                sections[i]?.let { t ->
                    liste.addView(TextView(this).apply {
                        text = t.uppercase(); textSize = 11.5f; setTextColor(ACCENT); typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(14), dp(12), dp(14), dp(2))
                    })
                }
                ligne(nom, i)
            }
            dlg = dialogue().setTitle("Choisir (${cibles[cible()]})")
                .setView(android.widget.ScrollView(this).apply { addView(liste) })
                .setNegativeButton("Annuler", null).show()
        })
        for (side in 0..1) {
            val i = courant(side)
            rows.addView(body("${cibles[side + 1]} : " + (if (i >= 0) noms[i] else "aucun")))
        }
    }
    maj()
    return listOf(chips, rows)
}

internal fun MainActivity.buildPresetsTab() {
    content.addView(body("Chaque préréglage s'applique au profil choisi en haut et vérifie le résultat dans la manette. Les modes se combinent entre eux."))
    content.addView(lissageCard())
    content.addView(jeuxCard())
    content.addView(packsCard())
    content.addView(neutreJeuCard())
    content.addView(detectionJeuCard())
    content.addView(comptePsnCard())
    content.addView(modesCard())
    content.addView(mesZonesCard())
    content.addView(mesPresetsCard())
    content.addView(title("Sécurité"))
    content.addView(backupCard())
}

/** Monte (+) ou baisse (−) la courbe au milieu, sans toucher aux extrémités (0 et 100). */
internal fun MainActivity.decaler(p: List<Pair<Int, Int>>, d: Int): List<Pair<Int, Int>> = decalerPoints(p, d)

/** Remet d'un coup l'assignation d'origine : boutons standard, croix et palettes modifiées par l'appli. */
internal fun MainActivity.toutRemettreCard(): View {
    val pr = scufProfile
    return card(
        title("↩️ Remettre l'assignation des touches — profil ${pr + 1}"),
        body("Boutons standard et croix reprennent leur action normale ; les palettes modifiées ici retrouvent l'assignation mémorisée avant ton changement."),
        button("Tout remettre") {
            if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
            dialogue().setTitle("Remettre les touches du profil ${pr + 1} ?")
                .setMessage("Les changements faits sur les boutons standard, la croix et les palettes de ce profil seront annulés.")
                .setPositiveButton("Remettre") { _, _ ->
                    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
                    val codes = BOUTONS_STANDARD.mapNotNull { stdCode(it) }
                    attenteStandard = pr to codes
                    codes.forEach { scuf.send(ScufProtocol.writeRemap(pr, it, it)) }
                    val ed = prefs.edit()
                    for (k in prefs.all.keys.filter { it.startsWith("palOrig_${pr}_") }) {
                        val code = k.removePrefix("palOrig_${pr}_").toIntOrNull() ?: continue
                        val o = prefs.getInt(k, -1)
                        if (o >= 0) scuf.send(ScufProtocol.writeRemap(pr, code, o))
                        ed.remove(k)
                    }
                    ed.apply()
                    scuf.send(ScufProtocol.readRemap(pr))
                    main.postDelayed({ rebuildKeepScroll() }, 1800)
                }.setNegativeButton("Annuler", null).show()
        })
}

/** Liste des préréglages enregistrés, avec un bouton de suppression pour chacun. */
internal fun MainActivity.mesPresetsCard(): View {
    val v = mutableListOf<View>(title("Mes préréglages"))
    for (stick in listOf(true, false)) for ((nom, _) in savedPresets(stick)) {
        v.add(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(label("★ $nom — ${if (stick) "joysticks" else "gâchettes"}"),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(button("Supprimer") { supprimerPreset(stick, nom) }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        })
    }
    if (v.size == 1) v.add(body("Aucun préréglage enregistré. Pour en créer un : Joysticks ou Gâchettes → « Avancé » → « Enregistrer »."))
    return card(*v.toTypedArray())
}

internal fun MainActivity.buildPresetEditor(stick: Boolean, side: Int) {
    val key = (if (stick) "s" else "t") + side
    val nom = if (stick) (if (side == 0) "joystick gauche" else "joystick droit") else (if (side == 0) "gâchette gauche (L2)" else "gâchette droite (R2)")
    val read = if (stick) 0x63 else 0x65
    val builtins: List<String> = if (stick) COURBES.map { it.label } else TRIG_ALL
    val saved = savedPresets(stick)
    // Ligne cachée de la liste (jamais proposée) : l'état « points modifiés à la main » ou « courbe actuelle de la manette », sans courbe de la liste choisie
    val customIdx = builtins.size
    val options = builtins + listOf("Courbe actuelle (modifiable)") + saved.map { "★ " + it.first }
    val actuelle = points(cfg[cfgKey(read, scufProfile, side)])?.takeIf { it.size == 11 }
    val nomActif = getSharedPreferences("etat", Context.MODE_PRIVATE).getString("presetNom_${scufProfile}_$key", null)
    val indexActif = nomActif?.let { n -> saved.indexOfFirst { it.first == n }.takeIf { it >= 0 }?.let { customIdx + 1 + it } }
    var sel = (presetSel[key] ?: indexActif ?: customIdx).coerceIn(0, options.size - 1)

    val txt = body("")
    val suppr = button("") { if (sel > customIdx) supprimerPreset(stick, saved[sel - customIdx - 1].first) }
    fun majSuppr() {
        suppr.visibility = if (sel > customIdx) View.VISIBLE else View.GONE
        if (sel > customIdx) suppr.text = "Supprimer « ${saved[sel - customIdx - 1].first} »"
    }
    fun fmt(p: List<Pair<Int, Int>>) = "Réponse : " + listOf(25, 50, 75).joinToString("  ·  ") { x -> "à $x % de course → ${CurvePoints.at(p, x)} %" }
    var programmatic = false
    val sp = Spinner(this)
    val sliders = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    // Sensibilité de la courbe personnalisée : multiplie la courbe de base (50 à 200 %)
    val sensBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val sensLbl = label("Sensibilité : ${customSens[key] ?: 100} %")
    val sensBar = SeekBar(this).apply { max = 150; progress = (customSens[key] ?: 100) - 50 }
    sensBox.addView(sensLbl); sensBox.addView(sensBar)
    sensBox.addView(body("Au-dessus de 100 % : réponse plus forte dès les petits mouvements."))
    fun resetSens() { customSens[key] = 100; sensBar.progress = 50; sensLbl.text = "Sensibilité : 100 %" }
    val ed = EditablePointsView(this, freeX = true) { p ->
        customPts[key] = p; txt.text = fmt(p)
        customBase[key] = p; resetSens()
        if (sel != customIdx) { sel = customIdx; presetSel[key] = customIdx; programmatic = true; sp.setSelection(customIdx); sliders.visibility = View.GONE }
        majSuppr()
    }

    // La position dans la liste est celle des courbes proposées ; le numéro enregistré reste celui de l'énumération
    fun generate(i: Int): List<Pair<Int, Int>> =
        if (stick) { stickType[side] = COURBES[i].ordinal; stickPoints(side) }
        else { trigMode[side] = if (i < TRIG_MODES.size) i else TRIG_MODES.size + COURBES[i - TRIG_MODES.size].ordinal; triggerPoints(side) }

    fun applyPreset(i: Int) {
        val pts = when {
            i < customIdx -> generate(i)
            i == customIdx -> customPts[key] ?: actuelle ?: (0..10).map { it * 10 to it * 10 }
            else -> saved[i - customIdx - 1].second
        }
        ed.setPoints(pts); txt.text = fmt(ed.points())
        if (stick) saveStickPreset(side, if (i < customIdx) stickBase(side) else pts)
        else saveTrigPreset(side, if (i < customIdx) triggerBase(side) else pts)
        sliders.visibility = if (i < customIdx) View.VISIBLE else View.GONE
        sensBox.visibility = if (i >= customIdx) View.VISIBLE else View.GONE
        if (i >= customIdx && (customBase[key] == null || i != customIdx)) { customBase[key] = ed.points(); resetSens() }
        majSuppr()
    }

    // Réglages des préréglages intégrés
    var refreshTrigSliders: () -> Unit = {}
    if (stick) {
        sliders.addView(slider("Zone morte", 0, 30, stickDz[side], "%") { stickDz[side] = it; if (sel < customIdx) applyPreset(sel) })
        sliders.addView(slider("Sensibilité", 50, 150, stickSens[side], "%") { stickSens[side] = it; if (sel < customIdx) applyPreset(sel) })
    } else {
        refreshTrigSliders = {
            sliders.removeAllViews()
            sliders.addView(slider("Début de course", 0, 60, trigStart[side], "%") { trigStart[side] = it; if (sel < customIdx) applyPreset(sel) })
            sliders.addView(slider("100 % atteint à", 1, 100, trigEnd[side], "%") { trigEnd[side] = it; if (sel < customIdx) applyPreset(sel) })
        }
        refreshTrigSliders()
    }

    sp.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, options) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
            (super.getView(position, convertView, parent) as TextView).apply { setTextColor(ACCENT); textSize = 16f }
        // La ligne « courbe actuelle (modifiable) » n'apparaît pas dans la liste déroulante : elle ne s'affiche que quand elle est l'état en cours
        override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
            if (position == customIdx) View(context).apply { layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0) }
            else super.getDropDownView(position, convertView?.takeIf { it is TextView }, parent)
    }.also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
    sp.setSelection(sel)
    var first = true
    sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
            if (first) { first = false; return }
            if (programmatic) { programmatic = false; return }
            sel = position; presetSel[key] = position
            // Une forme de gâchette règle sa course automatiquement, les curseurs suivent
            if (!stick && position >= TRIG_MODES.size && position < customIdx) {
                trigStart[side] = 0; trigEnd[side] = formeCourse(COURBES[position - TRIG_MODES.size])
                refreshTrigSliders()
            }
            applyPreset(position)
            // Le préréglage de gâchette s'applique tout de suite, adapté à la course et à la raideur
            if (scuf.ready && layersReady()) applyLayers()
        }
        override fun onNothingSelected(parent: AdapterView<*>?) {}
    }
    applyPreset(sel)
    sensBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(sb: SeekBar?, pr: Int, fromUser: Boolean) {
            if (!fromUser) return
            val f = pr + 50
            customSens[key] = f; sensLbl.text = "Sensibilité : $f %"
            val base = customBase[key] ?: ed.points().also { customBase[key] = it }
            val scaled = base.map { (x, y) -> x to (if (x == 0) 0 else if (x == 100) 100 else (y * f / 100).coerceIn(0, 100)) }
            ed.setPoints(scaled); customPts[key] = scaled; txt.text = fmt(scaled)
        }
        override fun onStartTrackingTouch(sb: SeekBar?) {}
        override fun onStopTrackingTouch(sb: SeekBar?) {}
    })

    val views = mutableListOf<View>(
        title("Préréglage — $nom (profil ${scufProfile + 1})"),
        label("1. Choisis une courbe de base"),
        sp, sliders, sensBox,
        // Type de zone : forme réelle du stick dans la manette (cercle, carré arrondi, carré) ou axiale / pentagone (calcul de l'appli seulement)
        *(if (stick) arrayOf<View>(
            spinner(listOf("Cercle (manette)", "Carré arrondi (manette)", "Carré (manette)", "Axiale (appli)", "Pentagone (appli)"),
                if (if (side == 0) store.active.leftAxial else store.active.rightAxial) 3
                else if (if (side == 0) store.active.leftPenta else store.active.rightPenta) 4
                else (advByte(0x13, side, 0) ?: 0).coerceIn(0, 2)
            ) { idx ->
                val ax = idx == 3; val pe = idx == 4
                if (side == 0) { store.active.leftAxial = ax; store.active.leftPenta = pe } else { store.active.rightAxial = ax; store.active.rightPenta = pe }
                store.save()
                // Cercle, carré arrondi, carré : réglage connu de la manette (code 0x13, octet 0), écrit seulement sur ton choix
                if (idx in 0..2) writeAdv(0x13, side) { it[0] = idx.toByte() }
            }
        ) else arrayOf<View>()),
        label("2. Ajuste les points si besoin"),
        body("Glisse chaque barre vers le haut pour une réponse plus forte à ce niveau de course, vers le bas pour une réponse plus douce."),
        ed, txt,
        label("3. Garde ou enregistre ta courbe"),
        button("Remettre les points tous les 10 %") {
            val even = CurvePoints.even(ed.points())
            customPts[key] = even; customBase[key] = even; resetSens()
            sel = customIdx; presetSel[key] = customIdx; programmatic = sp.selectedItemPosition != customIdx
            sp.setSelection(customIdx); applyPreset(customIdx)
        },
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
            addView(button("Courbe actuelle") {
                if (actuelle == null) { toast("Pas encore lue : « Relire »"); return@button }
                customPts[key] = actuelle; sel = customIdx; presetSel[key] = customIdx; programmatic = true; sp.setSelection(customIdx); applyPreset(customIdx)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
            addView(button("Enregistrer") {
                val et = EditText(this@buildPresetEditor).apply { hint = "Nom du préréglage" }
                AlertDialog.Builder(this@buildPresetEditor).setTitle("Enregistrer ce préréglage").setView(et)
                    .setPositiveButton("Enregistrer") { _, _ ->
                        val n = et.text.toString().trim().ifEmpty { "Préréglage ${saved.size + 1}" }
                        val list = savedPresets(stick); list.removeAll { it.first == n }
                        list.add(n to ed.points()); storePresets(stick, list)
                        presetSel[key] = customIdx + 1 + list.indexOfFirst { it.first == n }
                        toast("« $n » enregistré ✔"); rebuildKeepScroll()
                    }.setNegativeButton("Annuler", null).show()
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    )
    views.add(suppr)
    views.add(button("Écrire dans la manette") {
        if (!scuf.ready) { toast("Connecte d'abord la manette"); return@button }
        val pts = ed.points()
        dialogue().setMessage("Écrire ${if (sel == customIdx) "la courbe modifiée" else "« ${options[sel]} »"} pour le $nom dans le profil ${scufProfile + 1} ?")
            .setPositiveButton("Écrire") { _, _ ->
                sendCurve(read, side, pts)
                startVerify()
                if (stick) {
                    val f = if (sel < customIdx) formeAutoPour(COURBES[sel])
                        else if (sel > customIdx) getSharedPreferences("etat", Context.MODE_PRIVATE).getInt("presetForme_${saved[sel - customIdx - 1].first}", -1).takeIf { it in 0..2 }
                        else null
                    if (f != null) {
                        majDiagonale(side, f)
                        main.postDelayed({ writeAdv(0x13, side) { it[0] = f.toByte() } }, 800)
                    }
                }
            }.setNegativeButton("Annuler", null).show()
    })
    content.addView(card(*views.toTypedArray()))
}

/** Carte de l'onglet Préréglages : un pack par jeu (compétitif, précision, tournoi), appliqué automatiquement à l'activation du jeu. Seuls ces packs créés s'appliquent. */
internal fun MainActivity.packsCard(): View {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val v = mutableListOf<View>(
        title("📦 Packs par jeu"),
        body("Un pack par jeu règle d'un coup les deux sticks et L2 / R2. Par défaut : profil 1 Tournoi, profil 2 Compétitif, profil 3 Précision."),
        repliable("ℹ️ Comment ça marche", listOf(
            body("Par défaut : profil 1 = Tournoi, profil 2 = Compétitif, profil 3 = Précision. Seuls ces packs, créés pour la manette, s'appliquent à un jeu : le préréglage intégré du jeu n'est plus proposé. Pour chaque jeu, un pack règle d'un coup les deux sticks et L2 / R2 avec leurs variantes (précision en plus quand une gâchette est tenue). Le pack choisi s'applique tout de suite si le jeu est activé, et automatiquement à chaque activation du jeu ensuite.")
        ), ouvert = false, couleur = MUTED, cle = "packs_aide")
    )
    for (g in JEUX_REGLAGE) {
        val packs = packsDuJeu(g)
        if (packs.isEmpty()) continue
        val choisi = packChoisi(g) ?: continue
        val actif = jeuReglageActif(g, pr)
        val aj = jeuAjusteAuPack(g, choisi)
        fun nomSens(i: Int) = SENSIBILITES[i].first.substringBefore(" —")
        val bloc = listOf<View>(
            spinner(packs.map { it.nom }, packs.indexOfFirst { it.id == choisi.id }.coerceAtLeast(0)) { k ->
                val nouveau = packs[k]
                prefs.edit().putString("packJeu_${pr}_${g.id}", nouveau.id).apply()
                if (jeuReglageActif(g, pr)) jeuReglageAvecPack(g, packChoisi(g)) else rebuildKeepScroll()
            },
            body(RESUMES_PACKS["${choisi.jeu}|${choisi.id}"] ?: RESUMES_PACKS[choisi.id] ?: ""),
            body("Zones mortes du pack : ${aj.zones[0]} / ${aj.zones[1]} % (sticks), ${aj.zones[2]} / ${aj.zones[3]} % (L2 / R2) ; sensibilité ${nomSens(aj.sens[0])} / ${nomSens(aj.sens[1])}.")
        ) + (if (g.id == "f1") listOf<View>(
                switchRow("Changer de pack au stick droit (gauche = Pluie, droite = Course sur le sec)", prefs.getBoolean("raccourciF1", false)) { c ->
                    prefs.edit().putBoolean("raccourciF1", c).apply(); setStreams(modeFor(currentTab))
                },
                body("Tiens le stick droit à gauche ou à droite 0,6 s, puis ramène-le au centre. Le haut et le bas (rapports) ne changent rien.")
            ) else emptyList()) + (SOUS_PACKS[g.id]?.let { (pk, sous) -> listOf<View>(
                switchRow("Changer de pack en tapant 2 fois sur L2 (${packs.firstOrNull { it.id == pk }?.nom} ↔ ${packs.firstOrNull { it.id == sous }?.nom})", prefs.getBoolean("raccourciSousPack", true)) { c ->
                    prefs.edit().putBoolean("raccourciSousPack", c).apply(); setStreams(modeFor(currentTab))
                },
                body("Deux appuis sur L2 en moins de 0,4 s. Ça marche seulement depuis ces deux packs.")
            ) } ?: emptyList()) + (if (g.id == "f1" && choisi.id == AntiBlocage.PACK) plafondFreinVues(g) else emptyList()) +
            (if (g.id == "nba2k26") listOf<View>(body(TirInfiniPrecis.RESUME)) else emptyList())
        v.add(repliable("${g.emoji} ${g.nom} — ${choisi.nom}" + (if (actif) " · activé" else ""), bloc, ouvert = actif, couleur = CouleursSections.JEUX, cle = "packs_${g.id}"))
    }
    v.add(body("Ce sont des valeurs que j'ai choisies d'après les commandes des jeux, à ajuster ensuite dans les cartes « Action de chaque stick » et « Action de chaque gâchette »."))
    return card(*v.toTypedArray())
}

internal fun MainActivity.jeuxCard(): View {
    val pr = scufProfile
    val actifs = JEUX_REGLAGE.filter { jeuReglageActif(it, pr) }
    val vues = ArrayList<View>()
    vues.add(title("🎮 Préréglages de jeux" + if (actifs.isNotEmpty()) " — ${actifs.joinToString(", ") { it.nom }}" else ""))
    vues.add(switchRow("Appliquer aux 3 profils, chacun avec son pack (environ 30 s par profil, ne touche à rien)", getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("jeuxTousProfils", true)) { on ->
        getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("jeuxTousProfils", on).apply()
        rebuildKeepScroll()
    })
    JEUX_REGLAGE.forEach { g ->
        vues.add(switchRow("${g.emoji} ${g.nom}", jeuReglageActif(g, pr)) { on ->
            if (jeuTousEnCours) { toast("Patiente : un jeu se règle sur les 3 profils"); rebuildKeepScroll(); return@switchRow }
            if (getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("jeuxTousProfils", true)) { jeuSurTousProfils(g, on); return@switchRow }
            if (!layersReady()) { rebuildKeepScroll(); return@switchRow }
            if (on) jeuReglageActiver(g) else jeuReglageRetirer(g)
        })
    }
    vues.add(body("Un interrupteur par jeu règle d'un coup, pour le profil ${pr + 1}, les courbes, zones mortes, anti-dérive et sensibilités. Désactiver remet tes réglages d'avant."))
    vues.add(repliable("ℹ️ Comment ça marche", listOf(
        body("Un interrupteur par jeu : il règle d'un coup, pour le profil ${pr + 1} (ou pour les trois, avec « Appliquer aux 3 profils » : environ 30 s, ne touche à rien pendant ce temps ; un profil sans pack choisi reçoit Tournoi, Compétitif ou Précision pour les profils 1, 2 et 3), les courbes, les zones mortes, l'anti-dérive (forme ronde) et choisit le préréglage de sensibilité des sticks et de course des gâchettes. Tes autres modes restent actifs. Désactiver remet tes réglages d'avant. Ce sont des valeurs que j'ai choisies pour chaque jeu, pas un calcul : ajuste-les ensuite à ta main. Appui long sur l'icône de l'appli : un raccourci par jeu (les derniers utilisés en premier), qui ouvre l'appli et applique le jeu dès que la manette est prête.")
    ), ouvert = false, couleur = MUTED, cle = "jeux_aide"))
    actifs.forEach { vues.add(body("${it.emoji} ${it.nom} : ${resumeDuJeu(it)}")) }
    vues.add(button("Refaire les préréglages de tous les jeux") {
        val n = refairePreReglagesJeux()
        toast("$n préréglages de jeux refaits (un par réglage de gâchette et de stick)")
        rebuildKeepScroll()
    })
    return card(*vues.toTypedArray())
}
