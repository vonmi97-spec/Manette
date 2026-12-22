package com.vonmi.manetteconfig

/*
 * 3.581 : cache préparé et mis à jour en rafale (les blocs partent sans attendre la réponse de chacun), puis relu.
 * Mesuré sur la manette : 107 ms au lieu de 332 ms pour 12 blocs, 6 essais sur 6 bien reçus. Un bloc faux est réécrit avec réponse, puis relu ;
 * un cache qui reste faux n'est jamais utilisé : le profil est remis comme avant.
 */
internal fun MainActivity.rafalePossible(): Boolean = ecritureSansReponseActive() && scuf.sansReponsePossible()

/** Envoie des blocs (« code:côté ») vers un profil libre. */
internal fun MainActivity.envoyerBlocs(slot: Int, blocs: Map<String, ByteArray>, rafale: Boolean) {
    for ((k, d) in blocs) {
        val code = k.substringBefore(":").toInt(); val side = k.substringAfter(":").toInt()
        Miroir.reponsesEcriture++
        scuf.send(ScufProtocol.read(code + 1, slot, side, *IntArray(d.size) { d[it].toInt() and 0xFF }), sansReponse = rafale)
    }
}

/** Relit ces blocs du profil et rend ceux qui sont faux ou sans réponse (2 s au plus). Ce que l'appli savait du profil n'est pas changé. */
internal fun MainActivity.relireBlocs(slot: Int, blocs: Map<String, ByteArray>, suite: (Map<String, ByteArray>) -> Unit) {
    if (blocs.isEmpty()) { suite(emptyMap()); return }
    fun cle(k: String) = cfgKey(k.substringBefore(":").toInt(), slot, k.substringAfter(":").toInt())
    val avant = blocs.keys.associateWith { cfg[cle(it)] }
    val dates = blocs.keys.associateWith { lectureMs.remove(cle(it)) }
    for (k in blocs.keys) scuf.send(ScufProtocol.read(k.substringBefore(":").toInt(), slot, k.substringAfter(":").toInt()))
    fun attendre(n: Int) {
        if (scuf.ready && n < 40 && blocs.keys.any { lectureMs[cle(it)] == null }) { main.postDelayed({ attendre(n + 1) }, 50L); return }
        val faux = blocs.filter { (k, d) -> val lu = cfg[cle(k)]; lectureMs[cle(k)] == null || lu == null || lu.size <= 3 || !lu.copyOfRange(3, lu.size).contentEquals(d) }
        TempsRafale.lus = faux.keys.joinToString(" ; ") { k -> "attendu ${ScufProtocol.hex(faux[k]!!)}, lu ${cfg[cle(k)]?.takeIf { it.size > 3 && lectureMs[cle(k)] != null }?.let { ScufProtocol.hex(it.copyOfRange(3, it.size)) } ?: "rien"}" }   // 3.603
        blocs.keys.mapNotNull { lectureMs[cle(it)] }.let { l -> TempsRafale.premiere = l.minOrNull() ?: 0L; TempsRafale.derniere = l.maxOrNull() ?: 0L }   // 3.601
        for (k in blocs.keys) { avant[k]?.let { cfg[cle(k)] = it }; dates[k]?.let { lectureMs[cle(k)] = it } }
        suite(faux)
    }
    attendre(0)
}

/** Envoi en rafale, relecture, et une seconde chance avec réponse pour les blocs faux. Rend vrai si tout est exact. */
internal fun MainActivity.ecrireEtVerifier(slot: Int, blocs: Map<String, ByteArray>, fin: (Boolean) -> Unit) {
    envoyerBlocs(slot, blocs, rafalePossible())
    relireBlocs(slot, blocs) { faux ->
        if (faux.isEmpty() || !scuf.ready) { fin(faux.isEmpty()); return@relireBlocs }
        noterJournal("Miroir", "envoi en rafale : ${faux.size} blocs à refaire", "profil ${slot + 1} : ${faux.keys.joinToString(", ") { nomBlocEnvoi(it.substringBefore(":").toInt(), it.substringAfter(":").toInt()) }} (${TempsRafale.lus})", false)
        envoyerBlocs(slot, faux, false)
        relireBlocs(slot, faux) { fin(it.isEmpty()) }
    }
}

/** Courbe changée de 1 % en un point du milieu, sans jamais la faire redescendre : la manette refuse une courbe qui redescend (fonction pure, testée). Null si impossible. */
internal fun varianteCourbe(d: ByteArray): ByteArray? {
    val n = d.firstOrNull()?.toInt()?.and(0xFF) ?: return null
    if (n < 3 || d.size < 1 + 2 * n) return null
    fun y(i: Int) = d[2 + 2 * i].toInt() and 0xFF
    for (i in 1..n - 2) {
        val v = if (y(i) + 1 <= y(i + 1)) y(i) + 1 else if (y(i) - 1 >= y(i - 1)) y(i) - 1 else continue
        return d.copyOf().also { it[2 + 2 * i] = v.toByte() }
    }
    return null
}
