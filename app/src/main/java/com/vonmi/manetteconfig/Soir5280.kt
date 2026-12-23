package com.vonmi.manetteconfig

import android.view.View

/* 5.28 : l'écran Jouer ne garde qu'une carte, « Ce soir ». Tout ce qui prépare la partie (consigne, tournée, SOS, session, position) est passé dans son propre écran. */
internal const val ONGLET_SOIR = 29

internal class ResumeSoir(val titre: String, val lignes: List<String>)
/** L'essentiel en trois lignes ; null : rien à dire pour ce jeu. */
private fun MainActivity.resumeSoir(jeu: String): ResumeSoir? = (try { resumeTournee(jeu) } catch (_: Throwable) { null }) ?: (try { resumeMatch(jeu) } catch (_: Throwable) { null })
internal fun MainActivity.carteCeSoir(jeu: String): View { val r = resumeSoir(jeu); val v = arrayListOf<View>(title("🌙 Ce soir").apply { tag = "fixe" })
    if (r == null) v.add(body(if (jetonsGardes() == null) "Relie ton compte PlayStation : je te dirai quoi faire à chaque partie." else "Choisis un trophée ou prépare une session.")) else { v.add(texte(r.titre, 20f, ACCENT, true)); for (l in r.lignes.take(3)) v.add(texte(l, 15f, TEXT).apply { setPadding(0, dp(6), 0, 0) }) }
    v.add(button("Voir ma soirée") { showTab(ONGLET_SOIR) }); return card(*v.toTypedArray()) }

internal fun MainActivity.buildSoir() { val g = JEUX_REGLAGE.firstOrNull { jeuReglageActif(it, 0) }; if (g == null) { content.addView(card(title("Aucun jeu choisi"), body("Choisis ton jeu sur l'écran Jouer."), button("Choisir") { showTab(0) })); return }
    if (tourneeActive(g.id)) { carteTournee(g.id)?.let { content.addView(it) }; carteMatch(g.id)?.let { content.addView(it) } } else { carteMatch(g.id)?.let { content.addView(it) }; carteTournee(g.id)?.let { content.addView(it) } }
    cartePosition(g, tropheesDe(g.id), true)?.let { content.addView(it) }
    carteSos(g.id)?.let { content.addView(it) }
    content.addView(carteSession()) }
