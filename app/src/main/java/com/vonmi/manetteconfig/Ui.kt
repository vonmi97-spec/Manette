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

// Composants d'interface partagés (cartes, titres, boutons, interrupteurs, curseurs).

/** Hauteur visible en horizontal ; 0 en vertical (les vues gardent alors leur taille habituelle). */
internal fun MainActivity.hauteurUtile(): Int {
    if (!paysage()) return 0
    val h = scrollView?.height ?: 0
    val ecran = resources.displayMetrics.heightPixels
    return if (h in 1 until ecran) h else ecran - dp(100)
}

internal fun MainActivity.paysage() = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

internal fun MainActivity.hex2(v: Int) = "0x" + String.format("%02X", v)

internal fun MainActivity.pliTout(replie: Boolean) {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val e = prefs.edit()
    if (replie) {
        for (i in TITRES.indices) { showTab(i); for (k in 0 until content.childCount) {
            val c = content.getChildAt(k) as? LinearLayout ?: continue
            val t = c.getChildAt(0) as? TextView ?: continue
            if (t.tag == "titre") e.putBoolean("pli_" + t.text.toString().removePrefix("▾  ").removePrefix("▸  ")
                .substringBefore(" (").substringBefore(" — actif").substringBefore(" — profil"), true)
        } }
    } else prefs.all.keys.filter { it.startsWith("pli_") }.forEach { e.remove(it) }
    e.remove("pli_Affichage des menus")
    e.apply()
    showTab(5)
    toast(if (replie) "Tous les menus sont repliés" else "Tous les menus sont dépliés")
}

internal fun MainActivity.twoButtons(a: String, fa: () -> Unit, b: String, fb: () -> Unit): View = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
    addView(button(a, fa), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
    addView(button(b, fb), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
}

internal fun MainActivity.texte(t: String, taille: Float, couleur: Int, gras: Boolean = false) = TextView(this).apply {
    text = t; textSize = taille; setTextColor(couleur)
    if (gras) typeface = Typeface.DEFAULT_BOLD
}

internal fun MainActivity.degrade(haut: Int, bas: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(haut, bas))
    .apply { cornerRadius = dp(10).toFloat() }

internal fun MainActivity.switchRow(label: String, on: Boolean?, onToggle: (Boolean) -> Unit): View =
    android.widget.Switch(this).apply {
        text = label; setTextColor(TEXT); textSize = 13.5f
        val etats = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = android.content.res.ColorStateList(etats, intArrayOf(ACCENT, 0xFFBDBDBD.toInt()))
        trackTintList = android.content.res.ColorStateList(etats, intArrayOf(0x88FF8A1F.toInt(), 0x55FFFFFF))
        isChecked = on == true; isEnabled = on != null
        setPadding(0, dp(3), 0, dp(3))
        setOnCheckedChangeListener { _, c -> onToggle(c) }
    }

internal fun MainActivity.liveSlider(name: String, min: Int, max: Int, value: Int?, suffix: String, onProgress: ((Int) -> Unit)? = null, onDone: (Int) -> Unit): View {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val lbl = label("$name : ${value ?: "?"} $suffix  (touche ici pour taper la valeur)")
    val sb = SeekBar(this).apply {
        this.max = max - min
        progress = ((value ?: min) - min).coerceIn(0, max - min)
        isEnabled = value != null
        minimumHeight = dp(64)
        setPadding(dp(18), dp(10), dp(18), dp(10))
        thumb = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(ACCENT); setSize(dp(34), dp(34))
        }
        thumbOffset = 0
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { lbl.text = "$name : ${p + min} $suffix"; onProgress?.invoke(p + min) }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) { onDone((s?.progress ?: 0) + min) }
        })
    }
    fun regler(v: Int) {
        val x = v.coerceIn(min, max)
        sb.progress = x - min
        lbl.text = "$name : $x $suffix"
        onDone(x)
    }
    fun pas(t: String, d: Int) = Button(this).apply {
        text = t; textSize = 18f; isAllCaps = false; isEnabled = value != null
        setOnClickListener { regler((sb.progress + min) + d) }
    }
    lbl.setOnClickListener {
        if (value == null) return@setOnClickListener
        val et = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or (if (min < 0) android.text.InputType.TYPE_NUMBER_FLAG_SIGNED else 0)
            setText((sb.progress + min).toString()); selectAll()
        }
        dialogue().setTitle(name.substringBefore(" ("))
            .setMessage("Valeur de $min à $max $suffix")
            .setView(et)
            .setPositiveButton("OK") { _, _ ->
                et.text.toString().toIntOrNull()?.let { regler(it) } ?: toast("Entre un nombre de $min à $max")
            }.setNegativeButton("Annuler", null).show()
    }
    val ligne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    ligne.addView(pas("−", -1), LinearLayout.LayoutParams(dp(56), dp(52)))
    ligne.addView(sb, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    ligne.addView(pas("+", 1), LinearLayout.LayoutParams(dp(56), dp(52)))
    box.addView(lbl); box.addView(ligne)
    return box
}

internal fun MainActivity.compact(b: Button) {
    b.minHeight = dp(36); b.minimumHeight = dp(36); b.minWidth = dp(64); b.minimumWidth = dp(64)
    b.setPadding(dp(18), 0, dp(18), 0); b.stateListAnimator = null
}

/** Sous-menu : une barre fine et centrée. */
internal fun MainActivity.subTabs(items: List<String>, selected: Int, onClick: (Int) -> Unit): View {
    val barre = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; background = rounded(CARD, dp(18).toFloat()); setPadding(dp(3), dp(3), dp(3), dp(3))
    }
    items.forEachIndexed { i, nom ->
        barre.addView(TextView(this).apply {
            text = nom; textSize = 13f; gravity = Gravity.CENTER; setPadding(dp(18), 0, dp(18), 0)
            background = rounded(if (i == selected) ACCENT else CARD, dp(15).toFloat())
            setTextColor(if (i == selected) 0xFF000000.toInt() else TEXT)
            setOnClickListener { onClick(i) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)))
    }
    barre.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(2); bottomMargin = dp(8) }
    return barre
}

internal fun MainActivity.chipRow(items: List<String>, selected: Int, color: Int, onClick: (Int) -> Unit): View {
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(8)) }
    items.forEachIndexed { i, name ->
        row.addView(Button(this).apply {
            text = name; isAllCaps = false; textSize = 12.5f; compact(this)
            background = rounded(if (i == selected) color else CHIP, dp(18).toFloat())
            setTextColor(if (i == selected) 0xFF000000.toInt() else TEXT)
            setOnClickListener { onClick(i) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
    }
    return HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
}

internal fun MainActivity.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

internal fun MainActivity.hex(v: Int) = String.format("%04X", v)

internal fun MainActivity.toast(s: String) { if (!FusionEssai.actif || !bancActif) Toast.makeText(this, s, Toast.LENGTH_SHORT).show() }   // 3.599 : muet pendant le test de fusion

internal fun MainActivity.rounded(color: Int, r: Float) = GradientDrawable().apply { setColor(color); cornerRadius = r }

/**
 * Sous-menu repliable : toucher le titre déplie ou replie son contenu. Avec une [cle], l'état ouvert ou fermé est gardé : il survit à la
 * reconstruction de l'écran (chaque changement d'interrupteur en fait une) et [ouvert] ne sert que la première fois.
 */
internal fun MainActivity.repliable(titre: String, contenu: List<View>, ouvert: Boolean = true, couleur: Int = CouleursSections.pour(titre), cle: String? = null): View {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val depart = if (cle != null) prefs.getBoolean("ouv_$cle", ouvert) else ouvert
    val corps = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        visibility = if (depart) View.VISIBLE else View.GONE
        contenu.forEach { addView(it) }
    }
    val entete = TextView(this).apply {
        text = (if (depart) "▾ " else "▸ ") + titre
        textSize = 15f; setTextColor(couleur); typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER_VERTICAL; minHeight = dp(44)
        setPadding(0, dp(6), 0, dp(6))
    }
    entete.setOnClickListener {
        val voir = corps.visibility != View.VISIBLE
        corps.visibility = if (voir) View.VISIBLE else View.GONE
        entete.text = (if (voir) "▾ " else "▸ ") + titre
        if (cle != null) prefs.edit().putBoolean("ouv_$cle", voir).apply()
    }
    return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(entete); addView(corps) }
}

internal fun MainActivity.card(vararg children: View): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = rounded(CARD, dp(14).toFloat())
    setPadding(dp(12), dp(8), dp(12), dp(8))
    children.forEach {
        addView(it)
        // Les courbes ont une largeur limitée : on les centre
        if (it is EditablePointsView || it is PointsView || it is CurveView)
            it.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { gravity = Gravity.CENTER_HORIZONTAL }
    }
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
    // Carte repliable : un appui sur le titre la replie / déplie (état mémorisé)
    val t = children.firstOrNull() as? TextView
    // Couleur de la famille de la section : titre et barre sur le côté de la carte
    val couleurCarte = if (t != null && t.tag == "titre") CouleursSections.pour(t.text.toString()) else null
    if (t != null && couleurCarte != null) {
        background = android.graphics.drawable.LayerDrawable(arrayOf<android.graphics.drawable.Drawable>(rounded(couleurCarte, dp(14).toFloat()), rounded(CARD, dp(14).toFloat())))
            .apply { setLayerInset(1, dp(5), 0, 0, 0) }
        setPadding(dp(17), dp(8), dp(12), dp(8))
        t.setTextColor(couleurCarte)
    }
    if (t != null && t.tag == "titre" && children.size > 1) {
        val base = t.text.toString()
        val key = "pli_" + base.substringBefore(" (").substringBefore(" — actif").substringBefore(" — profil")
        val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
        // Déplier rend à chaque élément sa visibilité d'avant : certains sont masqués exprès
        val avant = mutableMapOf<View, Int>()
        // En-tête sur deux lignes : titre en gras, détail (après « — ») en petit et grisé
        val principal = base.substringBefore(" — ")
        val detail = if (" — " in base) base.substringAfter(" — ") else ""
        t.gravity = Gravity.CENTER_VERTICAL
        t.minHeight = dp(46)
        t.setPadding(0, dp(6), 0, dp(6))
        fun appliquer(replie: Boolean) {
            val sb = android.text.SpannableStringBuilder()
            sb.append(if (replie) "▸  " else "▾  ")
            sb.setSpan(android.text.style.ForegroundColorSpan(couleurCarte ?: ACCENT), 0, sb.length, 0)
            val d0 = sb.length
            sb.append(principal)
            if (detail.isNotEmpty()) {
                sb.append("\n")
                val d1 = sb.length
                sb.append(detail)
                sb.setSpan(android.text.style.RelativeSizeSpan(0.82f), d1, sb.length, 0)
                sb.setSpan(android.text.style.StyleSpan(Typeface.NORMAL), d1, sb.length, 0)
                sb.setSpan(android.text.style.ForegroundColorSpan(MUTED), d1, sb.length, 0)
            }
            t.text = sb
            for (i in 1 until childCount) {
                val c = getChildAt(i)
                if (replie) { avant.getOrPut(c) { c.visibility }; c.visibility = View.GONE }
                else avant.remove(c)?.let { c.visibility = it }
            }
        }
        appliquer(prefs.getBoolean(key, false))
        t.setOnClickListener {
            val r = !prefs.getBoolean(key, false)
            prefs.edit().putBoolean(key, r).apply()
            appliquer(r)
        }
    }
}

internal fun MainActivity.title(s: String) = TextView(this).apply {
    tag = "titre"
    text = s; textSize = 15f; setTextColor(TEXT); typeface = Typeface.DEFAULT_BOLD; setPadding(0, 0, 0, dp(4))
}

/** Longueur au-delà de laquelle un texte d'aide est replié sur quelques lignes ; un appui le déplie en entier. */
internal const val TEXTE_LONG = 230

internal fun MainActivity.body(s: String) = TextView(this).apply {
    text = s; textSize = 12.5f; setTextColor(MUTED); setPadding(0, dp(1), 0, dp(5)); setLineSpacing(0f, 1.1f)
    // Un long texte d'aide ne prend plus l'écran : quatre lignes puis « … », un appui le lit en entier (et un second le replie)
    if (s.length > TEXTE_LONG) {
        maxLines = 4; ellipsize = android.text.TextUtils.TruncateAt.END
        var replie = true
        setOnClickListener { replie = !replie; maxLines = if (replie) 4 else Int.MAX_VALUE }
    }
}

internal fun MainActivity.label(s: String) = TextView(this).apply {
    text = s; textSize = 13f; setTextColor(TEXT); setPadding(0, dp(5), 0, dp(1))
}

internal fun MainActivity.button(s: String, onClick: () -> Unit) = Button(this).apply {
    text = s; isAllCaps = false; setTextColor(0xFF000000.toInt()); textSize = 13f
    background = rounded(ACCENT, dp(18).toFloat())
    compact(this)
    setOnClickListener { onClick() }
    // En horizontal, le bouton garde la largeur de son texte au lieu de toute la ligne
    layoutParams = LinearLayout.LayoutParams(
        if (paysage()) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6); gravity = Gravity.CENTER_HORIZONTAL }
}

internal fun MainActivity.slider(name: String, min: Int, max: Int, value: Int, suffix: String, onChange: (Int) -> Unit): View {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val lbl = label("$name : $value $suffix")
    val sb = SeekBar(this).apply {
        this.max = max - min
        progress = (value - min).coerceIn(0, max - min)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                val v = p + min
                lbl.text = "$name : $v $suffix"
                if (fromUser) onChange(v)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    }
    box.addView(lbl); box.addView(sb)
    return box
}

internal fun MainActivity.spinner(items: List<String>, selected: Int, onSelect: (Int) -> Unit): Spinner = Spinner(this).apply {
    adapter = object : ArrayAdapter<String>(this@spinner, android.R.layout.simple_spinner_item, items) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
            (super.getView(position, convertView, parent) as TextView).apply { setTextColor(ACCENT); textSize = 15f }
    }.also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
    setSelection(selected.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    var first = true
    onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
            if (first) { first = false; return }
            onSelect(position)
        }
        override fun onNothingSelected(parent: AdapterView<*>?) {}
    }
}

/**
 * Remplace un menu déroulant trop long : un champ qui ouvre une fenêtre avec une section repliable par jeu, des sous-titres et le choix actuel coché.
 * L'indice renvoyé est celui de la liste d'origine : les appelants gardent leur logique.
 */
internal fun MainActivity.choixGroupe(titre: String, items: List<ChoixItem>, selected: Int, onSelect: (Int) -> Unit): View {
    var courant = selected.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    fun texteDe(i: Int) = items.getOrNull(i)?.complet ?: ""
    fun couleurDe(i: Int) = if (items.getOrNull(i)?.complet == "Rien") MUTED else ACCENT
    val texte = TextView(this).apply {
        text = texteDe(courant); textSize = 14f; setTextColor(couleurDe(courant))
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }
    val fleche = TextView(this).apply { text = "▾"; textSize = 16f; setTextColor(MUTED); setPadding(dp(8), 0, 0, 0) }
    val champ = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(BG, dp(10).toFloat())
        setPadding(dp(12), dp(10), dp(12), dp(10))
        minimumHeight = dp(48)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2); bottomMargin = dp(4) }
        addView(texte); addView(fleche)
    }
    champ.setOnClickListener {
        ouvrirChoixGroupe(titre, items, courant) { i ->
            courant = i
            texte.text = texteDe(i); texte.setTextColor(couleurDe(i))
            onSelect(i)
        }
    }
    return champ
}

internal fun MainActivity.ouvrirChoixGroupe(titre: String, items: List<ChoixItem>, sel: Int, onChoix: (Int) -> Unit) {
    val groupes = LinkedHashMap<String, MutableList<Int>>()
    items.forEachIndexed { i, x -> groupes.getOrPut(x.groupe) { ArrayList() }.add(i) }
    val liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(4), dp(14), dp(10)) }
    var dialog: AlertDialog? = null
    var ligneChoisie: View? = null
    val groupeChoisi = items.getOrNull(sel)?.groupe
    val premier = groupes.keys.firstOrNull()
    for ((nom, indices) in groupes) {
        val corps = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // Sous-titres : les entrées de même sorte sont regroupées, dans l'ordre où elles apparaissent
        for (rang in indices.map { items[it].sous }.distinct()) {
            if (rang.isNotEmpty()) corps.addView(TextView(this).apply {
                text = rang; textSize = 12f; setTextColor(MUTED); typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), dp(10), 0, dp(2))
            })
            for (i in indices.filter { items[it].sous == rang }) {
                val choisi = i == sel
                val ligne = TextView(this).apply {
                    text = (if (choisi) "✓  " else "") + items[i].court
                    textSize = 14f; setTextColor(if (choisi) ACCENT else TEXT)
                    if (choisi) typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(8), dp(10)); minimumHeight = dp(44)
                    setOnClickListener { dialog?.dismiss(); onChoix(i) }
                }
                if (choisi) ligneChoisie = ligne
                corps.addView(ligne)
            }
        }
        // Ouvertes : les actions de base et la section du choix actuel ; les autres jeux restent repliés
        corps.visibility = if (nom == groupeChoisi || nom == premier) View.VISIBLE else View.GONE
        val entete = TextView(this).apply {
            textSize = 15f; setTextColor(ACCENT); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(44)
            setPadding(0, dp(8), 0, dp(4))
        }
        fun majEntete() { entete.text = (if (corps.visibility == View.VISIBLE) "▾  " else "▸  ") + nom + "  (" + indices.size + ")" }
        majEntete()
        entete.setOnClickListener { corps.visibility = if (corps.visibility == View.VISIBLE) View.GONE else View.VISIBLE; majEntete() }
        liste.addView(entete); liste.addView(corps)
    }
    val defil = ScrollView(this).apply { addView(liste) }
    val vue = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(CARD, dp(14).toFloat()) }
    vue.addView(TextView(this).apply { text = titre; textSize = 15f; setTextColor(TEXT); typeface = Typeface.DEFAULT_BOLD; setPadding(dp(18), dp(14), dp(18), dp(4)) })
    vue.addView(defil)
    val d = dialogue().setView(vue).create()
    dialog = d
    d.show()
    d.window?.setBackgroundDrawable(rounded(CARD, dp(14).toFloat()))
    defil.post { ligneChoisie?.let { r -> defil.scrollTo(0, ((r.parent as? View)?.top ?: 0) + r.top - dp(90)) } }
}

/** Un choix d'une liste longue : libellé complet (dans le champ), section, libellé court (dans la fenêtre) et sous-titre. */
internal class ChoixItem(val complet: String, val groupe: String, val court: String, val sous: String = "")


/**
 * Fenêtre de dialogue sûre (3.463) : elle ne s'ouvre que si l'appli est à l'écran et toujours vivante. Une vérification ou un message qui arrive
 * pendant que tu joues (appli en arrière-plan) ne fait plus planter l'appli ; son résultat reste visible dans l'appli.
 */
internal fun MainActivity.dialogue(): AlertDialog.Builder = object : AlertDialog.Builder(this) {
    override fun show(): AlertDialog {
        val d = create()
        if (auPremierPlan && !isFinishing && !isDestroyed) try { d.show() } catch (_: android.view.WindowManager.BadTokenException) { } catch (_: IllegalStateException) { }
        return d
    }
}


/** Durée affichée en secondes (3.474) : 1500 ms → « 1,5 s », 350 ms → « 0,35 s ». */
internal fun enSecondes(ms: Int): String {
    val t = java.lang.String.format(java.util.Locale.FRANCE, "%.2f", ms / 1000.0).trimEnd('0').trimEnd(',')
    return "$t s"
}

/** Curseur de durée en secondes (3.474) : réglé par pas de 0,05 s, enregistré en millisecondes. */
internal fun MainActivity.sliderSecondes(name: String, minMs: Int, maxMs: Int, valueMs: Int, onDone: (Int) -> Unit): View {
    val pas = 50
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val lbl = label("$name : ${enSecondes(valueMs)}")
    val sb = SeekBar(this).apply {
        max = (maxMs - minMs) / pas
        progress = ((valueMs - minMs) / pas).coerceIn(0, max)
        minimumHeight = dp(64)
        setPadding(dp(18), dp(10), dp(18), dp(10))
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { lbl.text = "$name : ${enSecondes(minMs + p * pas)}" }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) { onDone(minMs + (s?.progress ?: 0) * pas) }
        })
    }
    fun bouton(t: String, d: Int) = Button(this).apply {
        text = t; textSize = 18f; isAllCaps = false
        setOnClickListener { sb.progress = (sb.progress + d).coerceIn(0, sb.max); lbl.text = "$name : ${enSecondes(minMs + sb.progress * pas)}"; onDone(minMs + sb.progress * pas) }
    }
    val ligne = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(bouton("−", -1)); addView(sb, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)); addView(bouton("+", 1))
    }
    box.addView(lbl); box.addView(ligne)
    return box
}
