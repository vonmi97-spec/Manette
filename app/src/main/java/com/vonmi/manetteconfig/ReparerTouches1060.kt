package com.vonmi.manetteconfig

/**
 * 10.6 : L2, R2 ou les palettes ne répondent plus et il fallait débrancher la manette. Ce qui est dans la manette est relu à chaque appui et au repos, puis réécrit si ça ne correspond pas.
 * Si la manette dit que tout est bon mais que le jeu ne reçoit rien, « Réparer les touches » réécrit les touches normales et lui fait recharger son profil.
 */
internal object ReparerTouches {
    /** Touches trouvées perdues pendant un appui, et au repos ; réparations demandées. */
    var pertes = 0; var pertesRepos = 0; var reparations = 0; @Volatile var enCours = false
    /** Ce que les dernières touches changées doivent refaire une fois tout lâché. */
    var repos: List<RemiseL2> = emptyList()
    /** Places qui ne font pas leur action normale : profil, touche, valeur (fonction pure, testée). */
    fun perdues(tables: List<ByteArray?>, note: List<RemiseL2>): List<Triple<Int, Int, Int>> = tables.flatMapIndexed { p, t -> val m = entreesBoutons(t)?.associateBy { it.entree } ?: return@flatMapIndexed emptyList()
        note.mapNotNull { n -> val v = n.origines.getOrNull(p) ?: return@mapNotNull null; val e = m[n.palette] ?: return@mapNotNull null; if ((if (e.etat == 0) ToucheL2.ETEINTE else if (e.etat == 1) e.sortie else v) == v) null else Triple(p, n.palette, v) } }
    /** Les touches à réécrire : L2 et R2 redeviennent elles-mêmes, les autres gardent leur action de repos connue (fonction pure, testée). */
    fun normales(table: ByteArray?, touches: Collection<Int>, connues: Map<Int, Int>): Map<Int, Int> { val m = entreesBoutons(table)?.associateBy { it.entree } ?: return emptyMap()
        return touches.distinct().mapNotNull { t -> val e = m[t] ?: return@mapNotNull null; val v = if (t == 0x0a || t == 0x0d) t else connues[t] ?: if (e.etat == 0) ToucheL2.ETEINTE else if (e.etat == 1) e.sortie else null; v?.let { t to it } }.toMap() }
}
private fun MainActivity.ecrireNormale(p: Int, t: Int, v: Int) = scuf.send(if (v == ToucheL2.ETEINTE) ScufProtocol.writeRemapOff(p, t) else ScufProtocol.writeRemap(p, t, v))

/** Au repos, juste après une relecture : une touche restée changée est remise. */
internal fun MainActivity.verifierRepos() { val x = ReparerTouches; if (x.enCours || x.repos.isEmpty()) return
    val l = x.perdues((0..2).map { Miroir.remapLu[it] }, x.repos); x.repos = emptyList(); if (l.isEmpty()) return
    x.pertesRepos += l.size; noterJournal("Boutons", "touche restée changée", l.joinToString(", ") { (p, t, v) -> "profil ${p + 1} : %02x remise à %02x".format(t, v) }, true)
    for ((p, t, v) in l) ecrireNormale(p, t, v); main.postDelayed({ if (!ToucheL2.enPlace) lireBoutonsDesProfils() }, 600L) }

/** Sans débrancher : touches normales réécrites, profil rechargé par la manette, puis tout est relu. */
internal fun MainActivity.reparerTouches() { val x = ReparerTouches; val t = ToucheL2
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (x.enCours) return
    if (gachetteTenue[0] || gachetteTenue[1] || miroirActif()) { toast("Lâche L2, R2 et les sticks, puis recommence"); return }
    if (bancActif || jeuTousEnCours || PalettesJeu.enCours || miroirs.any { it.construction }) { toast("L'appli prépare la manette : réessaie dans quelques secondes"); return }
    if ((0..2).any { Miroir.remapLu[it] == null }) { lireBoutonsDesProfils(); toast("Je lis les touches : réessaie dans 3 secondes"); return }
    x.enCours = true; x.reparations++; toast("Réparation : ne touche à rien 3 secondes")
    val touches = listOf(0x0a, 0x0d) + physMap().values
    for (p in 0..2) for ((c, v) in x.normales(Miroir.remapLu[p], touches, t.connues.mapNotNull { (k, o) -> o.getOrNull(p)?.let { k to it } }.toMap())) ecrireNormale(p, c, v)
    t.toutLacher(); t.enRoute.clear(); t.ecrit.clear(); t.offRefusees.clear(); t.rates = 0; x.repos = emptyList()
    if (getSharedPreferences("etat", android.content.Context.MODE_PRIVATE).contains("toucheL2Sale")) toucheL2Remettre()
    val ici = scufProfile; val autre = miroirs.firstNotNullOfOrNull { it.slot }?.takeIf { it != ici } ?: (0..2).first { it != ici }
    fun profil(p: Int) { Miroir.retourA = System.currentTimeMillis(); Miroir.ackAttendus++; scuf.send(ScufProtocol.read(ScufProtocol.WRITE_ACTIVE_PROFILE, p)) }
    // Toujours revenir sur le profil joué, même si la liaison a coupé entre les deux
    main.postDelayed({ if (scuf.ready) profil(autre) }, 1500L); main.postDelayed({ if (scuf.ready) profil(ici) }, 1900L)
    main.postDelayed({ Miroir.ackAttendus = 0; lireBoutonsDesProfils() }, 2600L)
    main.postDelayed({ x.enCours = false; val faux = entreesBoutons(Miroir.remapLu[ici])?.filter { (it.entree == 0x0a || it.entree == 0x0d) && (it.etat != 1 || it.sortie != it.entree) }
        noterJournal("Boutons", "réparer les touches", if (faux == null) "pas relu" else if (faux.isEmpty()) "touches normales réécrites, profil rechargé, L2 et R2 relues normales" else "L2 ou R2 pas normale après réparation\n${texteBoutonsBruts()}", true)
        toast(if (faux != null && faux.isEmpty()) "Touches réparées ✔ Essaie dans le jeu" else "Pas confirmé : recommence, ou débranche la manette"); rebuildKeepScroll() }, 4000L) }
internal fun texteReparations(): String = ReparerTouches.let { "Touches perdues : ${it.pertes} fois pendant un appui (réécrites), ${it.pertesRepos} au repos (remises) · réparations demandées : ${it.reparations}" }
