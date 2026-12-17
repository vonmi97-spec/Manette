package com.vonmi.manetteconfig

import android.app.AlertDialog

/** Ce que la manette a gardé après l'envoi d'une courbe qui n'a pas 11 points. */
enum class VerdictEssai { ACCEPTEE, IGNOREE, AJUSTEE, DIFFERENTE, SANS_REPONSE }

/** Essai « moins de 11 points » : une seule courbe, une seule fois, puis retour à la courbe d'origine. */
object EssaiPoints {
    /**
     * La courbe [pts] (11 points) réduite à [n] points : on retire un à un les points intérieurs dont l'absence change le moins la courbe
     * (ceux qui sont déjà presque sur la droite entre leurs voisins). Les points gardés sont exactement ceux d'origine, extrémités comprises.
     * Null si la courbe n'a pas 11 points ou si [n] n'est pas entre 2 et 10.
     */
    fun avecMoinsDePoints(pts: List<Pair<Int, Int>>, n: Int = ScufProtocol.POINTS_ESSAI): List<Pair<Int, Int>>? {
        if (pts.size != 11 || n !in 2..10) return null
        val p = pts.toMutableList()
        while (p.size > n) {
            var meilleur = -1
            var ecartMin = Double.MAX_VALUE
            for (i in 1 until p.size - 1) {
                val (x0, y0) = p[i - 1]
                val (x, y) = p[i]
                val (x1, y1) = p[i + 1]
                val ecart = if (x1 == x0) 0.0 else Math.abs(y - (y0 + (y1 - y0) * (x - x0).toDouble() / (x1 - x0)))
                if (ecart < ecartMin) { ecartMin = ecart; meilleur = i }
            }
            p.removeAt(meilleur)
        }
        return p
    }

    /** Compare la courbe relue dans la manette à celle qu'on lui a envoyée et à celle d'origine. */
    fun verdict(original: List<Pair<Int, Int>>, envoye: List<Pair<Int, Int>>, relu: List<Pair<Int, Int>>?): VerdictEssai = when {
        relu == null -> VerdictEssai.SANS_REPONSE
        relu == envoye -> VerdictEssai.ACCEPTEE
        relu == original -> VerdictEssai.IGNOREE
        relu.size != envoye.size -> VerdictEssai.AJUSTEE
        else -> VerdictEssai.DIFFERENTE
    }
}

private var essaiEnCours = false

/** Bouton d'essai (écran Réglages) : explique, demande confirmation, puis lance l'essai sur le stick gauche du profil actif. */
internal fun MainActivity.essaiMoinsDePoints() {
    if (essaiEnCours) { toast("Un essai est déjà en cours"); return }
    if (!scuf.ready) { toast("Connecte d'abord la manette"); return }
    if (!manetteFinie()) { toast("La manette est occupée : réessaie dans quelques secondes"); return }
    val pr = scufProfile
    val original = points(cfg[cfgKey(0x63, pr, 0)])
    val envoye = original?.let { EssaiPoints.avecMoinsDePoints(it) }
    if (original == null || envoye == null) { toast("Courbe du stick gauche pas encore lue : appuie sur « Relire »"); return }
    val n = ScufProtocol.POINTS_ESSAI
    AlertDialog.Builder(this)
        .setTitle("Essai : $n points")
        .setMessage("La manette attend officiellement 11 points par courbe, et elle a refusé 12 points. On ne sait pas comment elle réagit à $n.\n\n" +
            "Cet essai envoie au stick gauche du profil ${pr + 1} sa courbe actuelle réduite à $n points (on retire les points les moins utiles, " +
            "la forme reste très proche), relit la manette, puis remet ta courbe d'origine à 11 points.\n\n" +
            "Ne touche pas la manette pendant environ 10 secondes.")
        .setPositiveButton("Lancer l'essai") { _, _ -> lancerEssai(pr, original, envoye) }
        .setNegativeButton("Annuler", null)
        .show()
}

private fun MainActivity.lancerEssai(pr: Int, original: List<Pair<Int, Int>>, envoye: List<Pair<Int, Int>>) {
    essaiEnCours = true
    toast("Essai en cours, ne touche pas la manette…")
    ecrireCourbeEssai(pr, envoye)
    attendreRelecture(cfgKey(0x63, pr, 0), 6000L) { relu ->
        val verdict = EssaiPoints.verdict(original, envoye, relu)
        restaurerCourbe(pr, original, 2) { restauree ->
            essaiEnCours = false
            rapportEssai(verdict, relu?.size, restauree)
        }
    }
}

/** Envoie la courbe du stick gauche (écriture puis relecture), sans passer par le mode économique : l'essai doit toujours écrire pour de vrai. */
private fun MainActivity.ecrireCourbeEssai(pr: Int, pts: List<Pair<Int, Int>>) {
    envoiMs[cfgKey(0x63, pr, 0)] = System.currentTimeMillis()
    val args = mutableListOf(pr, 0, pts.size)
    pts.forEach { args.add(it.first); args.add(it.second) }
    // Le garde-fou contrôle la trame au moment de l'envoi : le droit à ce nombre de points ne dure que le temps de cet appel
    ScufProtocol.essaiPointsActif = pts.size == ScufProtocol.POINTS_ESSAI
    try {
        scuf.send(ScufProtocol.read(0x63 + 1, *args.toIntArray()))
    } finally {
        ScufProtocol.essaiPointsActif = false
    }
    scuf.send(ScufProtocol.read(0x63, pr, 0))
}

/** Attend la relecture faite après notre écriture (la manette a répondu), au plus tard après [maxMs] ; [suite] reçoit les points relus, ou null sans réponse. */
private fun MainActivity.attendreRelecture(cle: String, maxMs: Long, suite: (List<Pair<Int, Int>>?) -> Unit) {
    val limite = System.currentTimeMillis() + maxMs
    fun essai() {
        val relu = (lectureMs[cle] ?: 0L) > (envoiMs[cle] ?: 0L)
        if ((relu && scuf.inactif()) || System.currentTimeMillis() >= limite) suite(if (relu) points(cfg[cle]) else null)
        else main.postDelayed({ essai() }, 150)
    }
    main.postDelayed({ essai() }, 600)
}

/** Remet la courbe d'origine (11 points) et vérifie par relecture ; une deuxième tentative si la première n'est pas confirmée. */
private fun MainActivity.restaurerCourbe(pr: Int, original: List<Pair<Int, Int>>, essais: Int, fin: (Boolean) -> Unit) {
    ecrireCourbeEssai(pr, original)
    attendreRelecture(cfgKey(0x63, pr, 0), 6000L) { relu ->
        if (relu == original) fin(true)
        else if (essais > 1) restaurerCourbe(pr, original, essais - 1, fin)
        else fin(false)
    }
}

private fun MainActivity.rapportEssai(verdict: VerdictEssai, nbRelus: Int?, restauree: Boolean) {
    val n = ScufProtocol.POINTS_ESSAI
    val resultat = when (verdict) {
        VerdictEssai.ACCEPTEE -> "✔ La manette a gardé les $n points, relus un par un à l'identique."
        VerdictEssai.IGNOREE -> "La manette a gardé ta courbe de 11 points : elle a ignoré ou refusé l'envoi de $n points."
        VerdictEssai.AJUSTEE -> "La manette a changé le nombre de points : elle en a relu $nbRelus au lieu de $n."
        VerdictEssai.DIFFERENTE -> "La manette a relu une courbe différente de celle envoyée."
        VerdictEssai.SANS_REPONSE -> "Pas de réponse de la manette à la relecture."
    }
    val suite = if (verdict == VerdictEssai.ACCEPTEE) "Moins de 11 points est donc possible. Dis-le moi si tu veux l'utiliser pour les courbes."
                else "11 points reste le nombre sûr : rien à changer."
    val retour = if (restauree) "Ta courbe d'origine est remise et relue ✔."
                 else "⚠ Je n'ai pas pu confirmer la remise de ta courbe d'origine. Touche « Relire », puis réapplique ton profil ou ton jeu."
    AlertDialog.Builder(this)
        .setTitle("Résultat de l'essai")
        .setMessage("$resultat\n\n$retour\n\n$suite")
        .setPositiveButton("OK", null)
        .show()
    rebuildKeepScroll()
}
