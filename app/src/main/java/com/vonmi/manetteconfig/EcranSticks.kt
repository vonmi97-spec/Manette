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

// Écran des joysticks.

internal fun MainActivity.liveSticksCard(): View {
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    val place = (hauteurUtile() - dp(62)).coerceAtLeast(0)
    val gauche = StickView(this, "Stick gauche").apply { forme = advByte(0x13, 0, 0) ?: 0; hauteurMax = place }
    val droit = StickView(this, "Stick droit").apply { forme = advByte(0x13, 1, 0) ?: 0; hauteurMax = place }
    liveL = gauche; liveR = droit
    majZonesLive()
    row.addView(formeButton(0), LinearLayout.LayoutParams(dp(80), dp(46)))
    row.addView(gauche, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    row.addView(droit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    row.addView(formeButton(1), LinearLayout.LayoutParams(dp(80), dp(46)))
    liveInfo = body(if (scuf.ready) "Point gris : le stick. Point orange : ce que reçoit le jeu. Rouge : zone intérieure. Bleu : zone extérieure. Vert : zones d'un préréglage actif." else "Connecte la manette pour voir les mouvements.")
        .apply { gravity = Gravity.CENTER }
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    fun appliquer() {
        val g = prefs.getBoolean("pointGris", true); val o = prefs.getBoolean("pointOrange", true)
        for (sv in listOf(gauche, droit)) { sv.showRaw = g; sv.showOut = o; sv.invalidate() }
    }
    appliquer()
    val interrupteurs = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(switchRow("⚫ Point gris : le stick réel (mécanique)", prefs.getBoolean("pointGris", true)) { on ->
            prefs.edit().putBoolean("pointGris", on).apply(); appliquer() })
        addView(switchRow("🟠 Point orange : ce que reçoit le jeu", prefs.getBoolean("pointOrange", true)) { on ->
            prefs.edit().putBoolean("pointOrange", on).apply(); appliquer() })
    }
    return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(row); addView(interrupteurs); addView(liveInfo) }
}

/** Bouton « Forme » d'un stick ; la valeur envoyée à la manette est la position dans la liste. */
internal fun MainActivity.formeButton(side: Int): View {
    val forme = advByte(0x13, side, 0)
    return barButton("Forme ${if (side == 0) "G" else "D"}\n" + (forme?.let { FORMES.getOrNull(it) } ?: "?")) {
        dialogue().setTitle("Forme du joystick ${if (side == 0) "gauche" else "droit"}")
            .setSingleChoiceItems(FORMES, forme ?: -1) { d, i ->
                d.dismiss()
                writeAdv(0x13, side) { it[0] = i.toByte() }
            }
            .setNegativeButton("Annuler", null).show()
    }.apply { gravity = Gravity.CENTER; setPadding(dp(4), dp(4), dp(4), dp(4)) }
}

internal fun MainActivity.buildSticks() {
    content.addView(button("🕹️ Action de chaque stick : dans IA et automatismes") { showTab(ONGLET_IA) })   // 3.567
    if (stickSub == 0) {
        content.addView(liveSticksCard())
        content.addView(neutreCard("stick"))
        content.addView(sensitivityCard())
        content.addView(zonesPlusCard(listOf("stick")))
        for (side in 0..1) content.addView(essentialStickCard(side))
        content.addView(mesZonesCard())
    } else {
        buildAdvanced(true)   // 3.565 : l'éditeur « Mes préréglages » est retiré
    }
}

internal fun MainActivity.sensitivityCard(): View {
    val actif = (0..1).any { sensIndex(scufProfile, it) != null }
    return card(*(listOf(
        title("🎯 Préréglages de sensibilité" + if (actif) " — actif" else ""),
        body("Choisis le stick, puis active un niveau (un seul par stick). Désactiver remet tes réglages d'avant. " +
            "Profil ${scufProfile + 1}. En 80 %, la sortie remonte à 100 % en bout de course. En Très lent et Ultra lent (en bas), le stick reste doux et n'atteint 100 % qu'à fond. " +
            "En Extrême et Instantané, le stick devient presque tout ou rien : un léger décentrage peut faire bouger seul.")
    ) + presetSwitches("sens", listOf("Les deux", "Gauche", "Droit"), SENSIBILITES.map { it.first }, SENSIBILITES.indices.toList(),
        { sensCible }, { sensCible = it },
        sections = mapOf(0 to "Niveaux de sensibilité", 5 to "Très réactif", 7 to "Lent", 9 to "Courbes maison", 15 to "Très raide"))).toTypedArray())
}

/** Réglages essentiels d'un stick : zones mortes (la forme est dans « Mouvements en direct »). */
internal fun MainActivity.essentialStickCard(side: Int): View {
    val nom = if (side == 0) "Joystick gauche" else "Joystick droit"
    val v = mutableListOf<View>(title(nom))
    deadzoneSliders(v, 0x11, side)
    if (cfg[cfgKey(0x11, scufProfile, side)] == null) v.add(body("Pas encore lu : connecte la manette puis « Relire »."))
    else v.add(body("Zone intérieure : plus basse = réagit plus tôt. Zone extérieure : plus haute = 100 % atteint plus tôt."))
    return card(*v.toTypedArray())
}

internal fun MainActivity.curvesRow(code: Int, a: String, b: String): View = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    for ((side, nom) in listOf(0 to a, 1 to b)) {
        val col = LinearLayout(this@curvesRow).apply { orientation = LinearLayout.VERTICAL }
        col.addView(label(nom))
        val pts = points(cfg[cfgKey(code, scufProfile, side)])
        col.addView(if (pts != null) PointsView(this@curvesRow).apply { set(pts) } else body("pas encore lue"))
        addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (side == 0) marginEnd = dp(8) })
    }
}

/** Points d'une forme de courbe pour l'aperçu (sans envoi à la manette). */
internal fun MainActivity.courbeTest(c: Curve): List<Pair<Int, Int>> = pointsDeForme(c)

/** Quatre couches de courbe par élément ; chaque interrupteur allume une couche. Les couches allumées s'associent en une seule, envoyée à la manette. */
internal fun MainActivity.dualCurveCard(stick: Boolean): View {
    val kind = if (stick) "" else "trig"
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val pr = scufProfile
    val v = mutableListOf<View>(
        title(if (stick) "Courbes par stick" else "Courbes par gâchette"),
        body("Chaque ${if (stick) "stick" else "gâchette"} peut avoir jusqu'à quatre couches. Interrupteur allumé = la couche s'applique. Les couches allumées s'associent en une seule courbe, envoyée à la manette. Aucune allumée = linéaire."),
        body("Pack de courbes : ${PACK_COURBES.size} courbes créées pour tes jeux. Les anciennes ne sont plus proposées ; celle qui est en place reste tant que tu n'en choisis pas une autre."),
        body("Repères : stick gauche en bleu, stick droit en turquoise, L2 en violet, R2 en rose. Courbe 1 en orange, courbe 2 en vert, courbe 3 en jaune, courbe 4 en blanc.")
    )
    for (side in 0..1) {
        val bloc = ArrayList<View>()
        val nom = if (stick) (if (side == 0) "Joystick gauche" else "Joystick droit") else (if (side == 0) "Gâchette L2" else "Gâchette R2")
        val formes = IntArray(4)
        val allumees = BooleanArray(4)
        val apercus = Array(4) { CourbeApercu(this) }
        val place = IntArray(4)
        var lisse = prefs.getBoolean("${kind}lisse_${pr}_$side", true)
        for (i in 0..3) {
            // Un numéro enregistré d'une courbe retirée devient sa remplaçante : l'aperçu, la liste et la courbe envoyée disent la même chose
            formes[i] = courbeEnregistree(prefs.getInt("${kind}curve${'A' + i}_${pr}_$side", COUCHES_DEFAUT[i])).ordinal
            allumees[i] = prefs.getBoolean("${kind}curveOn${'A' + i}_${pr}_$side", i < 2)
            place[i] = prefs.getInt("${kind}curveH${'A' + i}_${pr}_$side", 0).coerceIn(-20, 20)
            apercus[i].pts = decaler(courbeTest(Curve.values()[formes[i]]), place[i])
            apercus[i].couleur = COULEURS_COURBES[i]
            apercus[i].lisse = lisse
        }
        fun courbeFinale(): List<Pair<Int, Int>> {
            val allumeesIdx = (0..3).filter { allumees[it] }
            val actives = allumeesIdx.map { decaler(courbeTest(Curve.values()[formes[it]]), place[it]) }
            val habituelle = when (actives.size) {
                0 -> courbeTest(Curve.LINEAR)
                1 -> actives[0]
                else -> if (lisse) CurvePoints.evenLisse(actives.reduce { x, y -> CurvePoints.composeLisse(x, y) })
                    else CurvePoints.even(actives.reduce { x, y -> CurvePoints.compose(x, y) })
            }
            // Placement automatique : les 11 points se resserrent là où la courbe se plie, seulement si la manette s'en rapproche mieux
            return if (actives.isEmpty()) habituelle else CurvePoints.adapter(couchesContinues(allumeesIdx.map { Curve.values()[formes[it]] to place[it] }), habituelle)
        }
        fun appliquer() {
            if (stick) majDiagonale(side)
            // Réglage fait à la main : la gâchette n'est plus rattachée à une action prédéfinie
            if (!stick) prefs.edit().remove("actionGachette_${pr}_$side").apply()
            if (!layersReady()) return
            val pts = courbeFinale()
            if (stick) saveStickPreset(side, pts) else saveTrigPreset(side, pts)
            applyLayers()
            val nb = allumees.count { it }
            toast("$nom : " + (if (nb == 0) "linéaire" else "$nb couche(s) associée(s)") + ", envoyé à la manette")
            main.removeCallbacks(rebuildR); main.postDelayed(rebuildR, 1200)
        }
        bloc.add(switchRow("Lissage entre les couches (courbe plus douce)", lisse) { on ->
            lisse = on
            prefs.edit().putBoolean("${kind}lisse_${pr}_$side", on).apply()
            apercus.forEach { it.lisse = on; it.invalidate() }
            appliquer()
            rebuildKeepScroll()
        })
        for (i in 0..3) {
            val lettre = 'A' + i
            val nbAllumees = allumees.count { it }
            val etat = when {
                !allumees[i] -> "○ Courbe ${i + 1} — coupée"
                nbAllumees >= 2 -> "● Courbe ${i + 1} — associée"
                else -> "● Courbe ${i + 1} — active seule"
            }
            bloc.add(texte(etat, 14f, if (allumees[i]) COULEURS_COURBES[i] else MUTED, allumees[i]))
            bloc.add(switchRow("Courbe ${i + 1} activée", allumees[i]) { on ->
                allumees[i] = on
                prefs.edit().putBoolean("${kind}curveOn${lettre}_${pr}_$side", on).apply()
                appliquer()
                rebuildKeepScroll()
            })
            if (allumees[i]) {
                val ordre = choixCourbes(Curve.values()[formes[i]])   // 3.627
                bloc.add(spinner(ordre.map { if (it in PACK_COURBES) it.label else "En place : ${it.label}" }, ordre.indexOf(Curve.values()[formes[i]])) { k ->
                    val ord = ordre[k].ordinal
                    if (ord == formes[i]) return@spinner
                    formes[i] = ord
                    prefs.edit().putInt("${kind}curve${lettre}_${pr}_$side", ord).apply()
                    apercus[i].pts = decaler(courbeTest(Curve.values()[ord]), place[i])
                    appliquer()
                    if (stick) main.post { rebuildKeepScroll() }
                })
                bloc.add(slider("Place de la courbe (− bas, + haut)", -20, 20, place[i], " %") { d ->
                    place[i] = d
                    prefs.edit().putInt("${kind}curveH${lettre}_${pr}_$side", d).apply()
                    apercus[i].pts = decaler(courbeTest(Curve.values()[formes[i]]), d)
                    appliquer()
                })
                if (stick) {
                    // Forme du stick de cette couche : automatique (suit la courbe), choisie ou aucune. Les couches allumées se combinent (la plus ouverte).
                    val auto = formeAutoPour(Curve.values()[formes[i]])
                    bloc.add(spinner(listOf("Forme : automatique — " + (auto?.let { FORMES[it] } ?: "aucune pour cette courbe"),
                        "Forme : Cercle", "Forme : Carré arrondi", "Forme : Carré", "Forme : aucune"),
                        prefs.getInt("curveForme${lettre}_${pr}_$side", 0).coerceIn(0, 4)) { k ->
                        if (k == prefs.getInt("curveForme${lettre}_${pr}_$side", 0)) return@spinner
                        prefs.edit().putInt("curveForme${lettre}_${pr}_$side", k).apply()
                        appliquer()
                    })
                }
                bloc.add(apercus[i])
            }
        }
        bloc.add(button("Enregistrer comme préréglage") {
            // Nom par défaut : côté + couches allumées, ex. « Gauche : Douce + Linéaire »
            val cote = if (stick) (if (side == 0) "Gauche" else "Droit") else (if (side == 0) "L2" else "R2")
            val couches = (0..3).filter { allumees[it] }.map { Curve.values()[formes[it]].label.substringBefore(" (") }
            val nomDefaut = "$cote : " + couches.ifEmpty { listOf("Linéaire") }.joinToString(" + ")
            val et = EditText(this@dualCurveCard).apply { hint = "Nom du préréglage"; setText(nomDefaut) }
            AlertDialog.Builder(this@dualCurveCard).setTitle("Enregistrer ce préréglage").setView(et)
                .setPositiveButton("Enregistrer") { _, _ ->
                    val n = et.text.toString().trim().ifEmpty { nomDefaut }
                    val liste = savedPresets(stick); liste.removeAll { it.first == n }
                    liste.add(n to courbeFinale()); storePresets(stick, liste)
                    toast("« $n » enregistré ✔"); rebuildKeepScroll()
                }.setNegativeButton("Annuler", null).show()
        })
        v.add(repliable(nom, bloc, couleur = couleurCote(stick, side)))
    }
    return card(*v.toTypedArray())
}

internal fun MainActivity.zonesPlusCard(kinds: List<String> = listOf("stick", "trig")): View {
    val pr = scufProfile
    fun b(kind: String, zone: Int, nom: String) =
        button("$nom : +${zonePlus(pr, kind, zone)} %") { saisirPlus(kind, zone, nom) }
    return card(
        title("➕ Ajouter aux zones des préréglages — profil ${pr + 1}"),
        body("Ajoute un nombre de % à la zone intérieure ou extérieure, par-dessus le préréglage choisi. 0 retire l'ajout."),
        *(kinds.flatMap { k ->
            val n = if (k == "stick") "Stick" else "Gâchette"
            listOf(b(k, 0, "$n, zone intérieure"), b(k, 1, "$n, zone extérieure"))
        }).toTypedArray()
    )
}

internal fun MainActivity.mesZonesCard(): View {
    val pr = scufProfile
    val resume = BLOCS_ZONES.mapNotNull { (code, side) ->
        memoDe(pr, code, side)?.let { m ->
            (if (code == 0x11) "Stick " else "Gâchette ") + (if (side == 0) "G" else "D") + " : ${m[0] * 256 + m[1]} % / ${m[2] * 256 + m[3]} %"
        }
    }.joinToString("  ·  ").ifEmpty { "rien de mémorisé" }
    return card(
        title("Mes zones mortes (profil ${pr + 1})"),
        body("Tes zones sont mémorisées automatiquement à chaque changement, et remises toutes seules si la manette les perd (reconnexion, extinction). Mémorisé : $resume"),
        button("Mémoriser mes zones actuelles") { memoriserZones() },
        button("Remettre mes zones") { remettreMesZones() }
    )
}

/** Carte en haut de la page Sticks : action de chaque stick, réglages de chaque jeu, et ce qui change quand on tient ou lâche L2 / R2. */
internal fun MainActivity.actionsSticksCard(): View {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val jeuxSticks = JEUX_REGLAGE.filter { OBJECTIFS_JEU[it.id] != null }
    fun entreesJeux(s: Int): List<Pair<JeuReglage, ReglageStick?>> {
        val type = capuchonType(pr, s)
        val liste = ArrayList<Pair<JeuReglage, ReglageStick?>>()
        val choisi = prefs.getString("reglageStick_${pr}_$s", null)
        for (g in jeuxSticks) {
            // Le préréglage du jeu (et le réglage « changements automatiques du jeu » qui en part) n'est plus proposé : il ne reste que s'il est encore le choix en cours (ancien choix)
            if (choisi == g.id) liste.add(g to null)
            // Les réglages créés du jeu, dont les préréglages « stick concave / dôme / creux » : tous tant que le type n'est pas choisi, sinon celui du type choisi
            REGLAGES_STICKS.filter { it.jeu == g.id && it.side == s && (it.id != "auto" || choisi == "${g.id}:auto") && (!it.id.startsWith("m_") || choisi == "${g.id}:${it.id}") && (techniqueVisible(g.id, it.id, packChoisi(g)?.id) || choisi == "${g.id}:${it.id}") && (type == null || !it.id.startsWith("cap_") || it.id == "cap_$type") }.forEach { liste.add(g to it) }
        }
        for (t in TYPES_STICK) if (type == null || t.id == type)
            REGLAGES_STICKS.filter { it.jeu == t.id && it.side == s }.forEach { liste.add(t to it) }
        return liste
    }
    fun nomObjectif(id: String) = ACTIONS_STICK.firstOrNull { it.id == id }?.nom ?: id
    fun baseDuJeu(g: JeuReglage, s: Int): String = OBJECTIFS_JEU[g.id]?.let { if (s == 0) it.first else it.second } ?: "equilibre"
    // Après un changement de capuchon : le réglage déjà choisi pour ce stick est réappliqué avec le nouveau décalage
    fun reappliquer(s: Int) {
        val choisi = prefs.getString("reglageStick_${pr}_$s", null)
        if (choisi != null) {
            val g = (JEUX_REGLAGE + TYPES_STICK).firstOrNull { it.id == choisi.substringBefore(":") } ?: return
            val rid0 = if (choisi.contains(":")) choisi.substringAfter(":") else null
            // Pour un jeu, « auto » et les préréglages de type suivent le type choisi maintenant (sans type : le changement automatique du jeu)
            val rid = if (JEUX_REGLAGE.any { it.id == g.id } && (rid0 == "auto" || rid0?.startsWith("cap_") == true)) (if (capuchonType(pr, s) != null) "cap" else "auto") else rid0
            val r = rid?.let { reglageDe(g.id, s, it) }
            if (r == null && rid != null && TYPES_STICK.any { it.id == g.id }) return
            actionStickAppliquer(s, r?.base ?: baseDuJeu(g, s), jeuId = g.id, reglageId = r?.id)
        } else {
            val id = prefs.getString("actionStick_${pr}_$s", null) ?: return
            actionStickAppliquer(s, id)
        }
    }
    val generiques = ACTIONS_STICK.map { "${it.emoji} ${it.nom}" }
    fun libEntree(g: JeuReglage, r: ReglageStick?, s: Int) =
        if (r != null) "${if (TYPES_STICK.any { it.id == g.id }) "🕹️" else "🎮"} ${g.nom} — ${r.nom}" else "🎮 " + nomEntreeJeu(g, s, true)
    fun sousStick(g: JeuReglage, r: ReglageStick?): String = when {
        TYPES_STICK.any { it.id == g.id } -> ""
        r == null -> "Préréglage du jeu"
        r.id.startsWith("cap_") -> "Selon ton capuchon"
        r.id.startsWith("c_") -> "Packs créés"
        r.id.startsWith("auto") -> "Changements automatiques"
        r.id.startsWith("src") || r.id.startsWith("solo_") -> "Autres façons de jouer"
        else -> "Réglages du jeu"
    }
    // Liste groupée : les actions de base, puis une section par jeu (ou par type de capuchon) avec des sous-titres
    fun choixItems(premiers: List<String>, s: Int, entrees: List<Pair<JeuReglage, ReglageStick?>>): List<ChoixItem> =
        premiers.map { ChoixItem(it, "Actions de base", it) } + entrees.map { (g, r) ->
            ChoixItem(libEntree(g, r, s), "${g.emoji} ${g.nom}",
                (r?.nom ?: "Préréglage complet (${nomObjectif(baseDuJeu(g, s))})").replaceFirstChar { c -> c.uppercaseChar() }, sousStick(g, r))
        }
    // Menus « Quand je… passe à » : Rien, les trois actions, puis les réglages 🎮 des jeux (sauf « changements automatiques », qui n'est pas une action)
    fun menuRegle(bloc: ArrayList<View>, s: Int, clePref: String, titre: String) {
        val entrees = entreesJeux(s).filter { (_, r) -> r?.id?.startsWith("auto") != true }
        val vals = (listOf<String?>(null) + ACTIONS_STICK.map { it.id } + entrees.map { (g, r) -> cleStick(g.id, r) }).toMutableList()
        val items = choixItems(listOf("Rien") + generiques, s, entrees).toMutableList()
        val courant = prefs.getString(clePref, null)
        if (courant != null && courant !in vals) {
            vals.add(courant)
            val l = regleStickDe(courant, s)?.let { "🎮 ${it.nom}" } ?: courant
            items.add(ChoixItem(l, "Autre", l))
        }
        bloc.add(choixGroupe(titre, items, vals.indexOf(courant).coerceAtLeast(0)) { k ->
            val nouveau = vals[k]
            if (nouveau == prefs.getString(clePref, null)) return@choixGroupe
            prefs.edit().apply { if (nouveau == null) remove(clePref) else putString(clePref, nouveau) }.apply()
            setStreams(modeFor(currentTab))
        })
    }
    val v = mutableListOf<View>(
        title("🕹️ Action de chaque stick"),
        body("Choisis ce que fait chaque stick : la courbe et la forme sont écrites dans la manette tout de suite."),
        repliable("ℹ️ Comment lire ces menus", listOf(body(
            "• Précis (cercle, courbe douce), Équilibré ou Vif (carré, courbe réactive) : les trois actions de base.\n" +
            "• Une section par jeu (🎮) : les réglages créés pour ce jeu, avec une variante quand L2 ou R2 est tenue ou quand l'autre stick est poussé.\n" +
            "• 🕹️ Selon ton capuchon : réglages par type de stick (concave, dôme, creux). Indique ton type et ta hauteur dans « Capuchon » : tant que le type n'est pas choisi, les trois sont listés.\n" +
            "• Activer un jeu dans « Jeux et packs » applique tout seul le pack du profil : un réglage créé pour chaque stick et chaque gâchette, et les règles « Quand je… passe à ».\n" +
            "• « Rien » = aucune règle. Si tu tiens L2 et R2 ensemble, le menu « L2 + R2 ensemble » décide ; sans règle, le stick garde celle de la dernière tenue.\n" +
            "• La hauteur ajuste toutes les courbes du stick : court = un peu plus bas (il est déjà nerveux), long = un peu plus haut.")),
            ouvert = false, couleur = MUTED),
        body("Dernier changement : $dernierChangementStick")
    )
    for (side in 0..1) {
        val cote = if (side == 0) "gauche" else "droit"
        val bloc = ArrayList<View>()
        val choisi = prefs.getString("reglageStick_${pr}_$side", null)
        val entreesCote = entreesJeux(side)
        val pos = entreesCote.indexOfFirst { (g, r) -> choisi == g.id + (r?.let { ":" + it.id } ?: "") }
        val idx = if (pos >= 0) 1 + ACTIONS_STICK.size + pos
            else ACTIONS_STICK.indexOfFirst { it.id == prefs.getString("actionStick_${pr}_$side", null) } + 1
        val typesCap = listOf("concave", "dome", "creux")
        val hautCap = listOf("court", "long")
        val idxType = typesCap.indexOf(capuchonType(pr, side)) + 1
        val idxHaut = hautCap.indexOf(capuchonHauteur(pr, side)) + 1
        // Capuchon : type et hauteur, repliés avec un résumé dans le titre
        val capBloc = ArrayList<View>()
        capBloc.add(label("Type du capuchon"))
        capBloc.add(spinner(listOf("Non précisé", "Concave", "Dôme", "Creux"), idxType) { k ->
            if (k == idxType) return@spinner
            prefs.edit().apply { if (k == 0) remove("capType_${pr}_$side") else putString("capType_${pr}_$side", typesCap[k - 1]) }.apply()
            reappliquer(side)
            rebuildKeepScroll()
        })
        capBloc.add(label("Hauteur du capuchon"))
        capBloc.add(spinner(listOf("Non précisée", "Court", "Long"), idxHaut) { k ->
            if (k == idxHaut) return@spinner
            prefs.edit().apply { if (k == 0) remove("capHaut_${pr}_$side") else putString("capHaut_${pr}_$side", hautCap[k - 1]) }.apply()
            reappliquer(side)
            rebuildKeepScroll()
        })
        val resumeCap = listOfNotNull(listOf("concave", "dôme", "creux").getOrNull(idxType - 1), hautCap.getOrNull(idxHaut - 1)).joinToString(", ").ifEmpty { "non précisé" }
        bloc.add(repliable("🧢 Capuchon — $resumeCap", capBloc, ouvert = false, couleur = TEXT))
        bloc.add(label("Action du stick $cote"))
        bloc.add(choixGroupe("Action du stick $cote", choixItems(listOf("Aucune — réglages libres") + generiques, side, entreesCote), idx) { k ->
            if (k == idx) return@choixGroupe
            when {
                k == 0 -> actionStickAppliquer(side, null)
                k <= ACTIONS_STICK.size -> actionStickAppliquer(side, ACTIONS_STICK[k - 1].id)
                else -> {
                    val (g, r) = entreesCote[k - 1 - ACTIONS_STICK.size]
                    actionStickAppliquer(side, r?.base ?: baseDuJeu(g, side), jeuId = g.id, reglageId = r?.id)
                }
            }
        })
        // Règles automatiques, repliées avec le nombre de règles réglées
        val regBloc = ArrayList<View>()
        regBloc.add(body("Ce stick change tout seul d'action quand tu tiens ou lâches L2 ou R2, ou quand tu pousses ou relâches l'autre stick. « Rien » = aucune règle."))
        var nbRegles = 0
        // Tenue / lâchée : L2 ou R2 fait passer ce stick à l'action choisie (suivi en direct, voir suiviGachettes)
        for (src in 0..1) for ((cle, quand) in listOf("sTient" to "tiens", "sRelache" to "lâche")) {
            val clePref = "${cle}_${pr}_${src}_$side"
            if (prefs.getString(clePref, null) != null) nbRegles++
            val q = "Quand je $quand ${if (src == 0) "L2" else "R2"}, ce stick passe à"
            regBloc.add(label(q))
            menuRegle(regBloc, side, clePref, q)
        }
        // L2 et R2 tenues ensemble : ce stick passe à l'action choisie, puis reprend celle de la gâchette encore tenue
        run {
            val clePref = "sDeux_${pr}_$side"
            if (prefs.getString(clePref, null) != null) nbRegles++
            val q = "Quand je tiens L2 + R2 ensemble, ce stick passe à"
            regBloc.add(label(q))
            menuRegle(regBloc, side, clePref, q)
        }
        // Ce stick poussé à fond, et les deux sticks poussés ensemble
        val plus = (0..3).map { d -> "sDir_${pr}_${d}_$side" to "Quand je pousse ce stick ${DIRECTIONS[d]}, il passe à" } +
            (if (packComplet(prefs, pr) && side == 1) SUFFIXES_POSTES.flatMap { x -> val n = nomsPostes(); val g = when (x) { "R2" -> "R2 (${n[1]})"; "L2" -> "L2 (${n[2]})"; else -> "L2 + R2 (${n[3]})" }
                (0..3).map { d -> "sDir${x}_${pr}_${d}_1" to "Quand je pousse ce stick ${DIRECTIONS[d]} en tenant $g, il passe à" } + listOf("sFond${x}_${pr}_1" to "Quand je pousse ce stick à fond en tenant $g, il passe à") } else emptyList()) +
            (if (side == 1) listOf("sCoup_${pr}_$side" to "Quand je donne un coup rapide sur ce stick (aller-retour), il passe à (0,7 s)",
                "sCoup2_${pr}_$side" to "Quand je donne deux coups rapides de suite (moins de 0,4 s entre les deux), il passe à",
                "sCoupL2_${pr}_$side" to "Quand je donne un coup rapide en tenant L2, il passe à (avant les directions)",
                "sStable_${pr}_$side" to "Visée stabilisée : L2 tenue et ce stick presque immobile 0,4 s, il passe à",
                "sApresTir_${pr}_$side" to "Après un tir (R2 appuyée), pendant 0,5 s, il passe à") +
                (0..3).map { k -> "sRot_${pr}_${k}_$side" to "Quand je fais un ${ROTATIONS[k]} avec ce stick, il passe à (avant le coup rapide)" } +
                // 3.502 : rotations avec L2 tenue (jongles de FC 24), affichées seulement quand une est remplie
                (if ((0..3).any { prefs.contains("sRotL2_${pr}_${it}_$side") }) (0..3).map { k -> "sRotL2_${pr}_${k}_$side" to "Quand je fais un ${ROTATIONS[k]} en tenant L2, il passe à (avant la rotation simple)" } else emptyList()) +
                (0..3).map { d -> "sCoupDir_${pr}_${d}_$side" to "Quand je donne un coup rapide ${DIRECTIONS[d]} sur ce stick, il passe à (0,7 s ; avant le coup rapide simple)" } +
                // Diagonales : affichées seulement quand une est remplie (KCD2, étoile de combat)
                (if ((4..7).any { prefs.contains("sCoupDir_${pr}_${it}_$side") }) (4..7).map { d -> "sCoupDir_${pr}_${d}_$side" to "Quand je donne un coup rapide ${DIRECTIONS[d]} sur ce stick, il passe à (0,7 s ; avant haut, bas, gauche, droite)" } else emptyList())
                else emptyList()) +
            (0..1).map { src -> "sLong_${pr}_${src}_$side" to "Quand je tiens ${if (src == 0) "L2" else "R2"} longtemps (0,6 s), ce stick passe à" }
        for ((clePref, q) in listOf("sFond_${pr}_$side" to "Quand je pousse ce stick à fond, il passe à", "sDeuxSticks_${pr}_$side" to "Quand je pousse les deux sticks ensemble, ce stick passe à") + plus) {
            if (prefs.getString(clePref, null) != null) nbRegles++
            regBloc.add(label(q))
            menuRegle(regBloc, side, clePref, q)
        }
        // Quand l'autre stick est poussé (plus de 50 % pendant 0,3 s) ou relâché : ce stick passe à l'action choisie (suivi en direct des deux sticks)
        val autre = if (side == 0) "droit" else "gauche"
        for ((cle, quand) in listOf("sPousse" to "pousse", "sRepos" to "relâche")) {
            val clePref = "${cle}_${pr}_$side"
            if (prefs.getString(clePref, null) != null) nbRegles++
            val q = "Quand je $quand le stick $autre, ce stick passe à"
            regBloc.add(label(q))
            menuRegle(regBloc, side, clePref, q)
        }
        bloc.add(repliable("⚡ Changements automatiques — " + (if (nbRegles == 0) "aucune règle" else if (nbRegles == 1) "1 règle" else "$nbRegles règles"), regBloc, ouvert = nbRegles > 0, couleur = TEXT))
        v.add(repliable("Stick $cote", bloc, ouvert = false, couleur = couleurCote(true, side), cle = "action_stick_$side"))
    }
    v.add(body("Le suivi de L2, R2 et des sticks passe par la connexion Bluetooth de l'appli avec la manette. Deux changements se suivent au plus vite selon la vitesse choisie, une fois que la manette a fini d'écrire le précédent, et seuls les réglages qui changent sont écrits : un stick doit rester poussé un court instant pour déclencher quelque chose, et l'appli doit rester connectée. « Selon le jeu activé » prend la vitesse conseillée du jeu (course et sport : maximum, action et aventure : rapide). Plus c'est rapide, plus la manette reçoit d'écritures : si elle se comporte mal, reviens à Normal ou Prudent."))
    return card(*v.toTypedArray())
}

/** Interrupteur visible du lissage automatique : points placés là où la courbe se plie et lissage des couches, pour les trois profils. S'applique à chaque envoi de courbe (jeu choisi, couche ou préréglage modifié). */
internal fun MainActivity.lissageCard(): View {
    val pr = scufProfile
    val on = CurvePoints.placementAuto
    fun etat(p: List<Pair<Int, Int>>?) = when {
        p == null -> "aucune courbe réglée par l'appli"
        p.map { it.first } != CurvePoints.EVEN -> "points placés automatiquement ✔"
        else -> "points tous les 10 %"
    }
    return card(
        title("〰️ Lissage des courbes — profil ${pr + 1}"),
        body("Les 11 points d'une courbe se placent là où elle se plie, pour que la manette suive la vraie courbe de plus près. Valable pour les sticks et les gâchettes, les couches, les préréglages et chaque jeu choisi. Les points tracés à la main ne bougent pas."),
        switchRow("Lissage automatique", on) { v ->
            CurvePoints.placementAuto = v
            val ed = getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putBoolean("placementAuto", v)
            for (p in 0..2) for (s in 0..1) ed.putBoolean("lisse_${p}_$s", v).putBoolean("triglisse_${p}_$s", v)
            ed.apply()
            if (layersReady(false)) applyLayers()
            toast(if (v) "Lissage automatique allumé" else "Lissage automatique coupé")
            rebuildKeepScroll()
        },
        body((if (on) "Allumé : appliqué à la prochaine courbe envoyée (jeu choisi, couche ou préréglage modifié).\n" else "Coupé : les points restent tous les 10 %.\n") +
            "Stick gauche : ${etat(stickPreset(pr, 0))}\nStick droit : ${etat(stickPreset(pr, 1))}\n" +
            "L2 : ${etat(trigPreset(pr, 0))}\nR2 : ${etat(trigPreset(pr, 1))}")
    )
}
