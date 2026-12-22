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
    // 3.566 : le jeu et le pack d'abord, puis les options du jeu, puis la détection
    content.addView(jeuxCard())
    content.addView(modesCard())
    content.addView(neutreJeuCard())
    content.addView(comptePsnCard())
    content.addView(detectionJeuCard())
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



/** 3.600 : une carte par jeu, le pack est dans le préréglage. Un jeu actif montre ses options et sa sauvegarde. */
internal fun MainActivity.jeuxCard(): View {
    val actifs = JEUX_REGLAGE.filter { jeuReglageActif(it, 0) }
    val vues = ArrayList<View>()
    vues.add(title("🎮 Préréglages de jeux" + if (actifs.isNotEmpty()) " — ${actifs.joinToString(", ") { it.nom }}" else ""))
    vues.add(body("Le jeu s'écrit sur le profil 1, avec tout son pack. Les profils 2 et 3 sont réservés au cache : reste sur le profil 1 pour jouer."))
    JEUX_REGLAGE.forEach { g ->
        val actif = jeuReglageActif(g, 0)
        vues.add(switchRow("${g.emoji} ${g.nom}", actif) { on ->
            if (jeuTousEnCours) { toast("Patiente : un jeu est en train de se régler"); rebuildKeepScroll(); return@switchRow }
            jeuSurTousProfils(g, on)
        })
        vues.add(repliable("Options de ${g.nom}", optionsJeuVues(g), ouvert = actif, couleur = CouleursSections.JEUX, cle = "options_${g.id}"))
    }
    vues.add(repliable("ℹ️ Comment ça marche", listOf(
        body("Un interrupteur par jeu : il règle d'un coup, sur le profil 1, les courbes, les zones mortes, l'anti-dérive, les sensibilités, la course des gâchettes et toutes les techniques du jeu. Tout est écrit en une fois, puis relu dans la manette. Désactiver remet tes réglages d'avant. Ce sont des valeurs que j'ai choisies pour chaque jeu, pas un calcul : ajuste-les ensuite dans les cartes « Action de chaque stick » et « Action de chaque gâchette », puis touche « Sauvegarder ce jeu ». Les boutons doivent être les mêmes sur les 3 profils, sinon le cache ne marche pas. Appui long sur l'icône de l'appli : un raccourci par jeu (les derniers utilisés en premier).")
    ), ouvert = false, couleur = MUTED, cle = "jeux_aide"))
    actifs.forEach { vues.add(body("${it.emoji} ${it.nom} : ${resumeDuJeu(it)}")) }
    vues.add(button("Refaire les préréglages de tous les jeux") {
        val n = refairePreReglagesJeux()
        toast("$n préréglages de jeux refaits (un par réglage de gâchette et de stick)")
        rebuildKeepScroll()
    })
    return card(*vues.toTypedArray())
}
