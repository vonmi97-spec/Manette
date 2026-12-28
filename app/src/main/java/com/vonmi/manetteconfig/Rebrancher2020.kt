package com.vonmi.manetteconfig

import android.content.Context

/**
 * 20.2 : « Rebrancher sans débrancher ». Une touche ne répond plus, « Réparer les touches » n'y fait rien et débrancher la manette la débloque (28/12/2026).
 * Changer la vitesse de réponse coupait la connexion (essais du 05/12/2026) : l'appli la change trois secondes puis remet celle du joueur.
 * La vitesse d'origine est notée avant toute écriture ; si la liaison coupe au milieu, elle est remise à la connexion. Commande déjà connue (0x21), rien d'autre n'est touché.
 */
internal object Rebrancher { const val NOTE = "rebrancherVitesse2020"; const val ATTENTE_MS = 3_000L; @Volatile var enCours = false; var jeton = 0
    /** Une autre vitesse que [origine], jamais au-dessus de 500 Hz (fonction pure, testée). */
    fun autre(origine: Int): Int = if (origine == 1) 2 else 1
}
private fun MainActivity.rbP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.vitesse(v: Int) { scuf.send(ScufProtocol.read(ScufProtocol.WRITE_POLLING, v)) }
internal fun MainActivity.rebrancherSansDebrancher() { val x = Rebrancher
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }; if (x.enCours) return
    if (gachetteTenue[0] || gachetteTenue[1] || ToucheL2.enPlace || miroirActif() || jeuTousEnCours || bancActif || PalettesJeu.enCours || ReparerTouches.enCours) { toast("Lâche tout, attends 3 secondes et recommence"); return }
    val o = pollingIdx?.takeIf { it in 0..3 }; if (o == null) { scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING)); toast("Je lis la manette : recommence dans 2 secondes"); return }
    dialogue().setTitle("Rebrancher sans débrancher").setMessage("Mets ton jeu en pause. La manette peut se couper quelques secondes, puis elle revient avec ta vitesse d'origine.")
        .setPositiveButton("Lancer") { _, _ -> if (!scuf.ready || x.enCours) return@setPositiveButton; x.enCours = true; val j = ++x.jeton
            rbP().edit().putInt(x.NOTE, o).commit(); vitesse(x.autre(o)); toast("Ne touche à rien 6 secondes")
            main.postDelayed({ if (j == x.jeton && scuf.ready) remettreVitesse(j, 0) }, x.ATTENTE_MS); main.postDelayed({ if (j == x.jeton) x.enCours = false }, 60_000L) }
        .setNegativeButton("Annuler", null).show() }
/** 20.8 : après une coupure, la vitesse est lue d'abord : si elle est déjà bonne, rien n'est écrit (l'écrire recoupait la liaison). */
private fun MainActivity.verifierVitesse(j: Int) { val x = Rebrancher; val o = rbP().getInt(x.NOTE, -1); if (j != x.jeton || o !in 0..3 || !scuf.ready) return
    pollingIdx = null; scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING)); main.postDelayed({ if (j != x.jeton) return@postDelayed
        if (pollingIdx == o) vitesseRemise() else remettreVitesse(j, 0) }, 1_000L) }
private fun MainActivity.vitesseRemise() { val x = Rebrancher; val demande = x.enCours; x.enCours = false; rbP().edit().remove(x.NOTE).apply(); saveState(); noterJournal("Liaison", "rebranchée sans débrancher", "vitesse d'origine remise et relue", true); if (demande) demanderSiRevenue() }
private fun MainActivity.remettreVitesse(j: Int, essai: Int) { val x = Rebrancher; val o = rbP().getInt(x.NOTE, -1); if (j != x.jeton || o !in 0..3 || !scuf.ready) return
    pollingIdx = null; vitesse(o); scuf.send(ScufProtocol.read(ScufProtocol.READ_POLLING))
    main.postDelayed({ if (j != x.jeton) return@postDelayed
        if (pollingIdx == o) vitesseRemise()
        else if (!scuf.ready) return@postDelayed   // la suite se fait à la reconnexion
        else if (scuf.ready && essai < 4) remettreVitesse(j, essai + 1)
        else { x.enCours = false; noterJournal("Liaison", "rebranchée sans débrancher", "vitesse d'origine pas confirmée, refaite à la prochaine connexion", false); toast("Vitesse pas confirmée : je la remettrai à la prochaine connexion") } }, 1_500L) }
/** À la connexion : une vitesse d'essai restée en place est remise. */
internal fun MainActivity.rebrancherConnexion() { val x = Rebrancher; if (rbP().contains(x.NOTE)) { val j = ++x.jeton; main.postDelayed({ verifierVitesse(j) }, 2_000L); main.postDelayed({ if (j == x.jeton) x.enCours = false }, 30_000L) } }
/** Sa réponse va dans le journal : c'est elle qui dira où est le blocage. */
private fun MainActivity.demanderSiRevenue() { fun dit(t: String) = noterJournal("Liaison", "touche revenue sans débrancher ?", t, false)
    try { dialogue().setTitle("Essaie ta touche dans le jeu").setMessage("Est-ce qu'elle remarche ?").setPositiveButton("Oui") { _, _ -> dit("oui") }.setNegativeButton("Non") { _, _ -> dit("non") }.setNeutralButton("Rien n'était bloqué", null).show() } catch (_: Throwable) { } }
