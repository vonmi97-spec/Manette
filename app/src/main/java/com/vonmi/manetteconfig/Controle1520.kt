package com.vonmi.manetteconfig

import android.content.Context
import android.view.View

/** 15.2 : contrôle des touches. Ce que le joueur a choisi est comparé à ce qui est vraiment dans la manette, quand le jeu change et à chaque relecture, rien de tenu. Les palettes du jeu ont déjà leur carte (6.9). */
internal object ControleTouches { const val CLE = "touchesVoulues"; var dit = ""
    fun ecrire(m: Map<Int, Int>) = m.entries.joinToString(";") { "${it.key}:${it.value}" }
    /** L2 et R2 ne sont jamais contrôlées ici (fonction pure, testée). */
    fun lire(s: String?): Map<Int, Int> = s.orEmpty().split(";").mapNotNull { e -> val a = e.split(":").map { it.toIntOrNull() ?: return@mapNotNull null }; if (a.size == 2 && a[0] in 1..0x1D && a[1] >= 0 && a[0] != 0x0a && a[0] != 0x0d) a[0] to a[1] else null }.toMap() }
private fun MainActivity.coP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
/** Les palettes suivies jeu par jeu sont contrôlées avec leur jeu. */
private fun MainActivity.touchesVoulues(): Map<Int, Int> { val suivies = PalettesJeu.lire(coP().getString("palettesMiennes", null)).orEmpty().keys; return ControleTouches.lire(coP().getString(ControleTouches.CLE, null)).filterKeys { it !in suivies } }
internal fun MainActivity.noterVoulue(touche: Int, action: Int) { val x = ControleTouches; coP().edit().putString(x.CLE, x.ecrire(x.lire(coP().getString(x.CLE, null)) + (touche to action))).apply() }
/** Touches remises comme à l'origine ou copiées d'un autre profil : l'ancien choix ne compte plus. */
internal fun MainActivity.oublierVoulues() { coP().edit().remove(ControleTouches.CLE).apply(); ControleTouches.dit = "" }
/** Ce que la manette ne fait pas comme choisi : touche → ce qu'elle fait ; null : pas lisible maintenant. */
private fun MainActivity.ecartsTouches(): Map<Int, Int>? { if (!scuf.ready || ToucheL2.enPlace || ToucheL2.luPendant || PalettesJeu.enCours || coP().contains("toucheL2Sale") || coP().contains("identTouches")) return null
    return PalettesJeu.changees(entreesBoutons(Miroir.remapLu[scufProfile]) ?: return null, touchesVoulues()) }
private fun MainActivity.dire(m: Map<Int, Int>): String { val v = touchesVoulues(); fun n(a: Int?) = if (a == null || a == 0) "rien" else outName(a)
    return m.entries.joinToString("\n") { (t, a) -> "${nomTouche(t)} : ${n(a)} (tu avais choisi : ${n(v[t])})" } }
/** Après chaque relecture : prévient une seule fois par écart. */
internal fun MainActivity.controlerTouches() { val m = ecartsTouches() ?: return; if (reparerJumeaux(m)) return; val s = ControleTouches.ecrire(m); if (s == ControleTouches.dit) return; ControleTouches.dit = s; if (m.isEmpty()) return
    noterJournal("Boutons", "contrôle des touches", dire(m).replace("\n", " ; "), false); toast("⚠️ Une touche n'est pas comme tu l'as choisie : regarde l'écran Jouer"); if (currentTab == 0) rebuildKeepScroll() }
internal fun MainActivity.planifierControle() { main.postDelayed({ if (scuf.ready && !ToucheL2.enPlace && !PalettesJeu.enCours && !jeuTousEnCours) lireBoutonsDesProfils() }, 14_000L) }
internal fun MainActivity.touchesVerifiees(): Boolean = touchesVoulues().isNotEmpty() && ecartsTouches()?.isEmpty() == true
internal fun MainActivity.carteControle(): View? { val m = ecartsTouches()?.takeIf { it.isNotEmpty() } ?: return null
    return card(title("⚠️ Touches pas comme prévu").apply { tag = "fixe" }, body(dire(m)).apply { maxLines = 9 },
        button("Remettre mes choix") { val v = touchesVoulues(); for (t in m.keys) v[t]?.let { choisirTouche(scufProfile, t, it) }; toast("J'écris tes touches…"); main.postDelayed({ rebuildKeepScroll() }, 3500L) },
        button("Garder ce que fait la manette") { for ((t, a) in m) noterVoulue(t, a); rebuildKeepScroll() }) }
