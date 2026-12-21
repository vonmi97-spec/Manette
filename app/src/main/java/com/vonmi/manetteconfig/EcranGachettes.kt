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

// Écran des gâchettes.

internal fun MainActivity.liveTriggersCard(): View {
    val l = TriggerView(this, "L2", true); val r = TriggerView(this, "R2", true)
    l.hauteurMax = dp(210); r.hauteurMax = l.hauteurMax
    liveT = listOf(l, r)
    majZonesLive()
    liveInfo = body(if (scuf.ready) "Orange : ce que reçoit le jeu. Trait blanc : la gâchette. Rouge : zone intérieure. Bleu : zone extérieure. Vert : zones d'un préréglage actif." else "Connecte la manette pour voir les mouvements.")
        .apply { gravity = Gravity.CENTER }
    val milieu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
    row.addView(l, LinearLayout.LayoutParams(dp(80), ViewGroup.LayoutParams.WRAP_CONTENT))
    row.addView(milieu, LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT))
    row.addView(r, LinearLayout.LayoutParams(dp(80), ViewGroup.LayoutParams.WRAP_CONTENT))
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    fun appliquer() {
        val g = prefs.getBoolean("gachBlanc", true); val o = prefs.getBoolean("gachOrange", true)
        for (tv in listOf(l, r)) { tv.showRaw = g; tv.showOut = o; tv.invalidate() }
    }
    appliquer()
    val interrupteurs = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(switchRow("⚪ Trait blanc : la gâchette réelle (mécanique)", prefs.getBoolean("gachBlanc", true)) { on ->
            prefs.edit().putBoolean("gachBlanc", on).apply(); appliquer() })
        addView(switchRow("🟠 Barre orange : ce que reçoit le jeu", prefs.getBoolean("gachOrange", true)) { on ->
            prefs.edit().putBoolean("gachOrange", on).apply(); appliquer() })
    }
    return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(row); addView(interrupteurs); addView(liveInfo) }
}

internal fun MainActivity.buildTriggers() {
    content.addView(button("🎯 Action de chaque gâchette : dans IA et automatismes") { showTab(ONGLET_IA) })   // 3.567
    if (trigSub == 0) {
        content.addView(liveTriggersCard())
        content.addView(neutreCard("trig"))
        content.addView(triggerPresetsCard())
        content.addView(zonesPlusCard(listOf("trig")))
        for (side in 0..1) content.addView(essentialTriggerCard(side))
    } else {
        buildAdvanced(false)   // 3.565 : l'éditeur « Mes préréglages » est retiré
    }
}

/** Préréglages de course pour L2, R2 ou les deux. */
internal fun MainActivity.triggerPresetsCard(): View {
    val actif = (0..1).any { courseFin(scufProfile, it) != null }
    return card(*(listOf(
        title("⚡ Préréglages de course" + if (actif) " — actif" else ""),
        body("Choisis la gâchette, puis active une course (une seule par gâchette). Désactiver remet tes réglages d'avant. " +
            "Profil ${scufProfile + 1}. En instantanée ou ultra-courte, un doigt posé peut suffire à déclencher.")
    ) + presetSwitches("course", listOf("L2 et R2", "L2", "R2"), COURSES.map { it.first }, COURSES.map { it.second },
        { courseCible }, { courseCible = it },
        sections = mapOf(0 to "Déclenche très vite", 4 to "Course moyenne", 7 to "Course complète", 8 to "Réagit au toucher"))).toTypedArray())
}

/** Réglages essentiels d'une gâchette : course et zones mortes. */
internal fun MainActivity.essentialTriggerCard(side: Int): View {
    val nom = if (side == 0) "Gâchette L2" else "Gâchette R2"
    val v = mutableListOf<View>(title(nom))
    val type = travelType(points(cfg[cfgKey(0x65, scufProfile, side)]))
    v.add(label("Course actuelle : " + when (type) { 1 -> "courte"; 0 -> "longue"; 2 -> "personnalisée"; else -> "pas encore lue" }))
    v.add(switchRow("Course courte (100 % à mi-course)", type == 1) { on ->
        if (!scuf.ready) { toast("Connecte d'abord la manette"); rebuildKeepScroll(); return@switchRow }
        writeTriggerCurve(side, travelPoints(on))
        toast((if (side == 0) "L2" else "R2") + " : course " + if (on) "courte" else "longue")
        main.postDelayed({ rebuildKeepScroll() }, 1200)
    })
    deadzoneSliders(v, 0x15, side)
    v.add(button("✔ Écrire ces réglages dans la manette") { ecrireGachette(side) })
    v.add(body("Pour un vrai déclic instantané, bascule aussi l'interrupteur physique au dos de la manette."))
    return card(*v.toTypedArray())
}

/** Carte en haut de la page Gâchettes : action de chaque gâchette, et ce qui change quand on la lâche. */
internal fun MainActivity.actionsGachettesCard(): View {
    val pr = scufProfile
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Throwable) { "?" }
    val v = mutableListOf<View>(
        title("🎯 Action de chaque gâchette"),
        body("Choisis ce que fait chaque gâchette : la courbe et la course sont écrites dans la manette tout de suite. Chaque entrée a aussi son préréglage de courbe, du même nom, dans la liste des préréglages de gâchette. Version $version."),
        repliable("ℹ️ Comment lire ces menus", listOf(body(
            "• Une section par jeu (🎮) : les réglages créés pour ce jeu, chacun avec sa variante quand l'autre gâchette est tenue. Activer un jeu applique tout seul le pack du profil (Jeux et packs), sans passer par le préréglage du jeu.\n" +
            "• « Quand je tiens ou lâche… passe à » : une gâchette peut changer l'autre. « Quand je pousse ou relâche le stick… » : un stick peut changer la gâchette. « Rien » = aucune règle.")),
            ouvert = false, couleur = MUTED)
    )
    val info = body("En attente d'un signal des gâchettes : appuie sur L2 ou R2 (la manette doit être connectée à l'appli).")
    suiviInfo = info
    v.add(info)
    main.removeCallbacks(infoTick); main.postDelayed(infoTick, 500)
    fun libellesPour(s: Int) = listOf("Aucune — réglages libres") + ACTIONS_GACHETTE.map { "${it.emoji} ${nomAction(s, it)} — ${objectifTexte(it.objectif)}" }
    // Un réglage par jeu et par gâchette, créé à partir du préréglage du jeu : action de base + variante quand l'autre gâchette est tenue
    val jeuxGachettes = JEUX_REGLAGE.filter { OBJECTIFS_GACHETTES[it.id] != null }
    // Pour chaque jeu : les réglages créés (REGLAGES_GACHETTES). Le préréglage du jeu n'est plus proposé ; il ne reste dans la liste que s'il est encore le choix en cours (ancien choix).
    fun entreesJeux(s: Int): List<Pair<JeuReglage, ReglageGachette?>> = jeuxGachettes.flatMap { g ->
        val ancien = prefs.getString("reglageGachette_${pr}_$s", null) == g.id
        (if (ancien) listOf<Pair<JeuReglage, ReglageGachette?>>(g to null) else emptyList()) + REGLAGES_GACHETTES.filter { it.jeu == g.id && it.side == s && (!it.id.startsWith("m_") || prefs.getString("reglageGachette_${pr}_$s", null) == "${g.id}:${it.id}") && (techniqueVisible(g.id, it.id, packChoisi(g)?.id) || prefs.getString("reglageGachette_${pr}_$s", null) == "${g.id}:${it.id}") }.map { g to it }
    }
    fun libellesAction(s: Int) = libellesPour(s) + entreesJeux(s).map { (g, r) ->
        if (r != null) "🎮 ${g.nom} — ${r.nom}" else "🎮 " + nomEntreeJeu(g, s, false)
    }
    // Liste groupée : les actions de base, puis une section par jeu avec des sous-titres (rien = true pour les menus « passe à »)
    fun choixItemsG(s: Int, rien: Boolean): List<ChoixItem> {
        val bases = libellesPour(s).let { if (rien) listOf("Rien") + it.drop(1) else it }
        val entrees = entreesJeux(s)
        val complets = libellesAction(s).drop(libellesPour(s).size)
        return bases.map { ChoixItem(it, "Actions de base", it) } + entrees.mapIndexed { i, (g, r) ->
            val sous = when {
                r == null -> "Préréglage du jeu"
                r.id.startsWith("c_") -> "Packs créés"
                r.id.startsWith("n_") || r.id.endsWith("_v") -> "Autres combinaisons"
                else -> "Réglages du jeu"
            }
            ChoixItem(complets[i], "${g.emoji} ${g.nom}", complets[i].removePrefix("🎮 ${g.nom} — ").replaceFirstChar { c -> c.uppercaseChar() }, sous)
        }
    }
    prefs.getString("jeuGachettes_$pr", null)?.let { id -> JEUX_REGLAGE.firstOrNull { it.id == id } }
        ?.let { v.add(body("Noms des actions adaptés au jeu : ${it.emoji} ${it.nom}.")) }
    for (side in 0..1) {
        val cote = if (side == 0) "L2" else "R2"
        val bloc = ArrayList<View>()
        val choisi = prefs.getString("reglageGachette_${pr}_$side", null)
        val entreesCote = entreesJeux(side)
        val jeuChoisi = entreesCote.indexOfFirst { (g, r) -> choisi == g.id + (r?.let { ":" + it.id } ?: "") }
        val idx = if (jeuChoisi >= 0) 1 + ACTIONS_GACHETTE.size + jeuChoisi
            else ACTIONS_GACHETTE.indexOfFirst { it.id == prefs.getString("actionGachette_${pr}_$side", null) } + 1
        bloc.add(label("Action de $cote"))
        bloc.add(choixGroupe("Action de $cote", choixItemsG(side, false), idx) { k ->
            if (k == idx) return@choixGroupe
            when {
                k == 0 -> actionGachetteAppliquer(side, null)
                k <= ACTIONS_GACHETTE.size -> actionGachetteAppliquer(side, ACTIONS_GACHETTE[k - 1].id)
                else -> {
                    val (g, r) = entreesCote[k - 1 - ACTIONS_GACHETTE.size]
                    actionGachetteAppliquer(side, r?.base ?: reglagesOrigine(g)["act$side"], jeuId = g.id, reglageId = r?.id)
                }
            }
        })
        // Tenue / lâchée (suivi en direct, voir suiviGachettes). D'abord ce qui change CETTE gâchette quand on tient ou lâche l'autre,
        // puis ce que cette gâchette fait changer à l'autre. Chaque réglage figure donc dans la section des deux gâchettes.
        val regBloc = ArrayList<View>()
        regBloc.add(body("Une gâchette peut changer l'autre quand tu la tiens ou la lâches, et un stick poussé ou relâché peut la changer aussi. « Rien » = aucune règle."))
        var nbRegles = 0
        // Un menu « Quand je… passe à » : Rien, les actions, puis les réglages 🎮 des jeux pour la gâchette visée
        fun menuRegle(clePref: String, q: String, cible: Int) {
            if (prefs.getString(clePref, null) != null) nbRegles++
            regBloc.add(label(q))
            val vals = (listOf<String?>(null) + ACTIONS_GACHETTE.map { it.id } + entreesJeux(cible).map { (g, r) -> g.id + ":" + (r?.id ?: "base") }).toMutableList()
            val items = choixItemsG(cible, true).toMutableList()
            val courant = prefs.getString(clePref, null)
            if (courant != null && courant !in vals) {
                vals.add(courant)
                val l = regleGachetteDe(courant, cible)?.let { "🎮 ${it.nom}" } ?: courant
                items.add(ChoixItem(l, "Autre", l))
            }
            regBloc.add(choixGroupe(q, items, vals.indexOf(courant).coerceAtLeast(0)) { k ->
                val nouveau = vals[k]
                if (nouveau == prefs.getString(clePref, null)) return@choixGroupe
                prefs.edit().apply { if (nouveau == null) remove(clePref) else putString(clePref, nouveau) }.apply()
                setStreams(modeFor(currentTab))
            })
        }
        for (source in listOf(1 - side, side)) {
            val coteS = if (source == 0) "L2" else "R2"
            val cible = 1 - source
            val coteC = if (cible == 0) "L2" else "R2"
            for ((cle, quand) in listOf("tient" to "tiens", "relache" to "lâche")) {
                menuRegle("${cle}_${pr}_$source", "Quand je $quand $coteS, $coteC passe à", cible)
            }
        }
        // Stick poussé ou relâché : cette gâchette change
        for (src in 0..1) for ((cle, quand) in listOf("gPousse" to "pousse", "gRepos" to "relâche")) {
            menuRegle("${cle}_${pr}_${src}_$side", "Quand je $quand le stick ${if (src == 0) "gauche" else "droit"}, $cote passe à", side)
        }
        // Stick poussé à fond, deux sticks poussés ensemble
        for (src in 0..1) menuRegle("gFond_${pr}_${src}_$side", "Quand je pousse le stick ${if (src == 0) "gauche" else "droit"} à fond, $cote passe à", side)
        menuRegle("gDeuxSticks_${pr}_$side", "Quand je pousse les deux sticks ensemble, $cote passe à", side)
        // Appui long et double appui sur cette gâchette (3.434)
        menuRegle("gLong_${pr}_$side", "Quand je tiens $cote longtemps (0,6 s), elle passe à", side)
        menuRegle("gDouble_${pr}_$side", "Quand je tape $cote deux fois, elle passe à", side)
        // 3.456 : gâchette écrasée et gâchette à mi-course
        menuRegle("gVite_${pr}_$side", "Quand j'écrase $cote d'un coup (moins de 0,1 s), elle passe à", side)
        menuRegle("gMi_${pr}_$side", "Quand je tiens $cote à mi-course (entre 30 et 70 %), elle passe à", side)
        bloc.add(repliable("⚡ Changements automatiques — " + (if (nbRegles == 0) "aucune règle" else if (nbRegles == 1) "1 règle" else "$nbRegles règles"), regBloc, ouvert = nbRegles > 0, couleur = TEXT))
        v.add(repliable("Gâchette $cote", bloc, ouvert = false, couleur = couleurCote(false, side), cle = "action_gachette_$side"))
    }
    v.add(body("Le suivi passe par la connexion Bluetooth de l'appli avec la manette, la même que les barres : il ne dépend pas de l'endroit où tu joues. Il reste actif appli en arrière-plan, mais Android peut la fermer au bout d'un moment : l'appli doit rester connectée."))
    return card(*v.toTypedArray())
}
