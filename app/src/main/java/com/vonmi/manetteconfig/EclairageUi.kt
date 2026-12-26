package com.vonmi.manetteconfig

import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout

// Carte « Éclairage de la manette » : les effets, la vitesse, le sens et les couleurs de l'appli officielle SCUF.

private val eclairageEtat = arrayOfNulls<Eclairage>(3)
private var eclairageDemande: Pair<Int, Eclairage>? = null

private val PALETTE = listOf(0xFF0000, 0xFF8F1C, 0xFFEB3B, 0x00C853, 0x00BCD4, 0x0000FF, 0x8E24AA, 0xFF0690, 0xFFFFFF)

private fun MainActivity.paletteCouleurs(courante: Int, onChoix: (Int) -> Unit): View {
    val rangee = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, dp(8)) }
    for (c in PALETTE) {
        val claire = c == 0xFFFFFF || c == 0xFFEB3B
        rangee.addView(Button(this).apply {
            text = if (c == courante) "✓" else ""
            setTextColor(if (claire) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            background = rounded(0xFF000000.toInt() or c, dp(22).toFloat())
            minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
            setPadding(0, 0, 0, 0)
            setOnClickListener { onChoix(c) }
        }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(6) })
    }
    return HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(rangee) }
}

private fun MainActivity.editeurCouleur(nom: String, courante: Int, onChoix: (Int) -> Unit): View {
    val boite = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    boite.addView(label(nom))
    boite.addView(paletteCouleurs(courante, onChoix))
    for ((canal, decalage) in listOf("Rouge" to 16, "Vert" to 8, "Bleu" to 0)) {
        boite.addView(liveSlider(canal, 0, 255, (courante shr decalage) and 0xFF, "") { v ->
            onChoix((courante and (0xFF shl decalage).inv()) or (v shl decalage))
        })
    }
    return boite
}

internal fun MainActivity.eclairageCard(): View {
    val p = scufProfile
    val e = eclairageEtat[p]
    val v = mutableListOf<View>()
    v.add(title("Éclairage de la manette — profil ${p + 1}"))
    v.add(body("Les effets de l'appli officielle SCUF. Chaque choix part tout de suite vers la manette, pour le profil affiché, puis la manette est relue pour vérifier."))
    v.add(label("Effet"))
    v.add(chipRow(Eclairages.ORDRE.map { Eclairages.nom(it) }, Eclairages.ORDRE.indexOf(e?.effet ?: -1), ACCENT) { i ->
        envoyerEclairage(Eclairages.parDefaut(Eclairages.ORDRE[i]))
    })
    if (e != null && e.effet in Eclairages.SPECTRE..Eclairages.HORIZON) {
        v.add(label("Vitesse"))
        v.add(chipRow(Eclairages.VITESSES, e.vitesse, ACCENT2) { envoyerEclairage(e.copy(vitesse = it)) })
    }
    if (e != null && (e.effet == Eclairages.VAGUE || e.effet == Eclairages.HORIZON)) {
        v.add(label("Sens"))
        v.add(chipRow(listOf("Sens A", "Sens B"), e.direction, ACCENT2) { envoyerEclairage(e.copy(direction = it)) })
        v.add(body("La manette ne dit pas lequel des deux sens est vers la gauche ou vers la droite : essaie les deux."))
    }
    if (e != null && e.effet == Eclairages.STATIQUE) {
        v.add(editeurCouleur("Couleur", e.couleurs.firstOrNull() ?: Eclairages.ROUGE) { envoyerEclairage(e.copy(couleurs = listOf(it))) })
    }
    if (e != null && e.effet == Eclairages.CHANGEMENT) {
        v.add(switchRow("Choisir deux couleurs (sinon automatiques)", e.couleurs.size >= 2) { on ->
            envoyerEclairage(e.copy(couleurs = if (on) listOf(Eclairages.ROUGE, Eclairages.BLEU) else emptyList()))
        })
        if (e.couleurs.size >= 2) {
            v.add(editeurCouleur("Couleur 1", e.couleurs[0]) { envoyerEclairage(e.copy(couleurs = listOf(it, e.couleurs[1]))) })
            v.add(editeurCouleur("Couleur 2", e.couleurs[1]) { envoyerEclairage(e.copy(couleurs = listOf(e.couleurs[0], it))) })
        }
    }
    if (e == null) v.add(body("Éclairage pas encore lu : connecte la manette, ou choisis un effet."))
    v.add(button("Relire l'éclairage") {
        if (scuf.ready) scuf.send(Eclairages.lecture(scufProfile)) else toast("Connecte d'abord la manette")
    })
    return card(*v.toTypedArray())
}

/** Envoie l'éclairage [e] au profil affiché (activé avant, comme le fait l'appli officielle), puis relit pour vérifier. */
internal fun MainActivity.envoyerEclairage(e: Eclairage) {
    val p = scufProfile
    if (!scuf.ready) { eclairageEtat[p] = e; noterAttente("eclairage:$p", Attente.hexa(Eclairages.ecriture(p, e))); rebuildKeepScroll(); return }   // 13.2
    activerProfilManette(p)
    eclairageDemande = p to e
    eclairageEtat[p] = e
    scuf.send(Eclairages.ecriture(p, e))
    scuf.send(Eclairages.lecture(p))
    rebuildKeepScroll()
}

/** Réponse de la manette à l'écriture : seul un refus est signalé ici, la confirmation vient de la relecture. */
internal fun MainActivity.eclairageEcrit(ok: Boolean) {
    if (!ok) { eclairageDemande = null; toast("La manette a refusé l'éclairage") }
}

/** Éclairage relu : confirme (ou non) le dernier envoi, sinon met l'écran à jour. */
internal fun MainActivity.eclairageLu(payload: ByteArray, profil: Int?) {
    if (profil == null || profil !in 0..2) return
    val lu = Eclairages.depuisLecture(payload)
    val demande = eclairageDemande
    if (demande != null && demande.first == profil) {
        eclairageDemande = null
        val confirme = lu != null && Eclairages.identiques(lu, demande.second, profil)
        toast(if (confirme) "✔ Éclairage appliqué sur la manette" else "⚠ Éclairage envoyé, mais la lecture de la manette ne le confirme pas")
        return
    }
    if (lu != null) {
        eclairageEtat[profil] = lu
        if (currentTab == 5) rebuildKeepScroll()
    }
}
