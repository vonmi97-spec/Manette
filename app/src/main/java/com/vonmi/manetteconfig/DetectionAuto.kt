package com.vonmi.manetteconfig

import android.content.Context
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Détection automatique du jeu : tant que la manette est connectée, l'appli lit le jeu lancé sur la PS5 (activité du compte PlayStation, voir PsnPresence)
// et applique le préréglage du jeu quand il change. Lecture seule côté PlayStation ; côté manette, c'est la même activation que le widget ou les raccourcis.

/** Jeu de l'appli qui correspond au titre donné par PlayStation. Fonctions pures, testées. */
object CorrespondanceJeu {
    /** Un jeu de l'appli par ligne : son id et ce que contient son titre une fois simplifié (minuscules, sans accents ni symboles ®™). */
    private val REGLES: List<Pair<String, Regex>> = listOf(
        "fc24" to Regex("\\bfc 24\\b"),
        "f1" to Regex("\\bf1 (25|2025)\\b"),
        "dav" to Regex("\\bveilguard\\b"),
        "w3" to Regex("\\bwitcher 3\\b|\\bwild hunt\\b"),
        "nba2k26" to Regex("\\bnba 2k26\\b"),
        "swo" to Regex("\\bstar wars outlaws\\b"),
        "horizon" to Regex("\\bhorizon forbidden west\\b"),
        "cp2077" to Regex("\\bcyberpunk 2077\\b"),
        "kcd2" to Regex("\\bkingdom come:? deliverance (ii|2)\\b"),
        "got" to Regex("\\bghost of tsushima\\b"),
        "wolong" to Regex("\\bwo long\\b"),
        "banishers" to Regex("\\bbanishers\\b")
    )

    /** Ids des jeux reconnus (pour les tests). */
    fun ids(): List<String> = REGLES.map { it.first }

    /** Titre simplifié : « EA SPORTS FC™ 24 » donne « ea sports fc 24 ». */
    fun normaliser(titre: String): String = simplifies.getOrPut(titre) { simplifier(titre) }
    /** 5.8.1 : chaque nom n'est simplifié qu'une fois ; l'écran des trophées le refaisait des dizaines de milliers de fois et figeait l'appli. */
    private val simplifies = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun simplifier(titre: String): String =
        Normalizer.normalize(titre, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    /** Id du jeu de l'appli pour ce titre, null si aucun de tes jeux n'y correspond (ou pas de jeu). */
    fun jeuPour(titre: String?): String? {
        if (titre == null) return null
        val n = normaliser(titre)
        return REGLES.firstOrNull { it.second.containsMatchIn(n) }?.first
    }

    /** Ligne ajoutée à la fenêtre d'essai : le jeu de l'appli trouvé, ou pourquoi il n'y en a pas. */
    fun resume(titre: String?): String {
        if (titre == null) return ""
        val id = jeuPour(titre) ?: return "Aucun de tes jeux ne correspond à ce titre : l'appli ne change rien."
        return "Jeu de l'appli : " + (JEUX_REGLAGE.firstOrNull { it.id == id }?.nom ?: id)
    }

    /** Ligne d'état de la détection automatique, pour la carte. */
    fun etat(expire: Boolean, lectureMs: Long, titre: String?, jeuId: String?): String = when {
        expire -> "Accès au compte expiré : relie-le de nouveau."
        lectureMs == 0L -> "Pas encore de lecture."
        else -> "Dernière lecture à " + SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(lectureMs)) + " : " + (titre ?: "aucun jeu") +
            (jeuId?.let { id -> " → " + (JEUX_REGLAGE.firstOrNull { it.id == id }?.nom ?: id) } ?: "")
    }
}

/** État de la détection automatique (un seul exemplaire pour toute l'appli). */
object SondeJeu {
    /** Une lecture toutes les 30 secondes : Sony met de toute façon un peu de temps à afficher un changement de jeu. */
    const val PERIODE_MS = 30000L

    /** Change à chaque démarrage et arrêt : une boucle d'une ancienne activité s'arrête d'elle-même. */
    @Volatile var generation = 0
    @Volatile var enCours = false

    /** Vrai quand Sony refuse l'accès : il faut relier de nouveau le compte (jusque-là, plus aucune lecture). */
    @Volatile var expire = false
    @Volatile var dernier: String? = null
    @Volatile var titre: String? = null
    @Volatile var lectureMs = 0L

    fun etat(): String = CorrespondanceJeu.etat(expire, lectureMs, titre, CorrespondanceJeu.jeuPour(titre))
}

internal fun MainActivity.detectionJeuAutoVoulue(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("detectJeuAuto", true)

/** Active : l'interrupteur est sur marche, le compte est relié et Sony n'a pas refusé l'accès. */
internal fun MainActivity.detectionJeuAutoActive(): Boolean = detectionJeuAutoVoulue() && !SondeJeu.expire && jetonsGardes() != null

/** Lance la boucle de lecture (une seule à la fois) : une lecture 5 s après le démarrage, puis toutes les 30 s. */
internal fun MainActivity.demarrerSondeJeu() {
    val g = ++SondeJeu.generation
    fun tour() {
        if (g != SondeJeu.generation) return
        try { unTourSonde() } catch (_: Throwable) { }
        main.postDelayed({ tour() }, SondeJeu.PERIODE_MS)
    }
    main.postDelayed({ tour() }, 5000)
}

internal fun arreterSondeJeu() { SondeJeu.generation++ }

private fun MainActivity.unTourSonde() {
    if (SondeJeu.enCours || !detectionJeuAutoActive() || !scuf.ready) return
    val j = jetonsGardes() ?: return
    SondeJeu.enCours = true
    Thread {
        var l: LecturePsn? = null
        try { l = lirePresenceCompte(j) } catch (_: Exception) { /* pas de réseau : on réessaie au tour suivant */ } finally { SondeJeu.enCours = false }
        val lecture = l
        if (lecture != null) runOnUiThread { try { traiterLecture(lecture) } catch (_: Throwable) { } }
    }.start()
}

private fun MainActivity.traiterLecture(l: LecturePsn) {
    if (l.expire) {
        if (!SondeJeu.expire) toast("Compte PlayStation : relie-le de nouveau (accès expiré)")
        SondeJeu.expire = true
        return
    }
    val rep = l.reponse ?: return
    if (rep.code !in 200..299) return
    val p = PsnPresence.presence(rep.corps) ?: return
    SondeJeu.lectureMs = System.currentTimeMillis()
    SondeJeu.titre = p.jeu
    val id = CorrespondanceJeu.jeuPour(p.jeu)
    if (id == SondeJeu.dernier) return
    // Accueil de la PS5 ou jeu que l'appli ne connaît pas : rien ne change, et le retour à un jeu connu sera vu comme un changement
    if (id == null) { SondeJeu.dernier = null; return }
    // Jeu connu : appliqué quand la manette est prête et qu'aucune autre demande de jeu n'est en cours, sinon on réessaie au tour suivant
    if (jeuDemande != null || !layersReady(avertir = false)) return
    SondeJeu.dernier = id
    jeuDemande = id
    essaiJeuDemande(0, silencieux = true)
}
