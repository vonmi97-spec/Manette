package com.vonmi.manetteconfig

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice

/*
 * 5.1 : la voix naturelle. Les phrases fixes sont enregistrées d'avance (modèle libre Kokoro, voix ff_siwis) dans assets/voix : rien ne passe par Internet.
 * Une phrase sans enregistrement (chiffres de l'ingénieur F1) est dite par la meilleure voix française installée sur le téléphone.
 */
internal object VoixNaturelle {
    var lecteur: MediaPlayer? = null; var fichiers: Set<String>? = null
    /** Nom du fichier d'une phrase : minuscules sans accents, le reste en tirets bas (fonction pure, testée). */
    fun cle(t: String) = java.text.Normalizer.normalize(t.lowercase(java.util.Locale.FRANCE), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), "_").trim('_').take(80)
    /** Toutes les phrases qui doivent avoir leur enregistrement (vérifié par un test). */
    val PHRASES: List<String> = Annonces.PHRASES.values + Annonces.REMARQUES + listOf("Gauche", "Droite", "Tire", "Passe", "Le dé est prêt.", "Bon", "Trop court", "Trop tard", "Va tout droit", "Tourne plus", "Tourne moins", "Relâche plus vite", "Commence par la feinte",
        "Garde le stick au bord après la feinte", "Garde le stick au bord plus longtemps", "Lâche R2 avant le geste", "Lâche L2 avant le geste", "Lâche L2 et R2 avant le geste", "Il faut R2 tenue avant de bouger le stick", "Il faut L2 tenue avant de bouger le stick", "Il faut L2 et R2 tenues avant de bouger le stick",
        Guetteur.GAUCHE, Guetteur.DROITE, Guetteur.DEUX, Guetteur.LIBRE, "Encore à gauche", "Encore à droite")
    /** La meilleure voix : bien installée, sans Internet, la meilleure qualité. */
    fun meilleure(v: TextToSpeech): Voice? = try { v.voices?.filter { it.locale.language == "fr" && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }?.maxWithOrNull(compareBy<Voice>({ it.quality }, { if (it.locale.country == "FR") 1 else 0 }, { if (it.name == v.voice?.name) 1 else 0 })) } catch (_: Throwable) { null }
    fun taire() { try { lecteur?.release() } catch (_: Throwable) { }; lecteur = null }
}

/** Joue l'enregistrement de la phrase ; faux s'il n'existe pas. [oreille] : −1 à gauche, 1 à droite, 0 des deux côtés. */
internal fun MainActivity.jouerVoix(t: String, oreille: Float): Boolean {
    val n = VoixNaturelle; val f = n.fichiers ?: (try { assets.list("voix")?.toSet() } catch (_: Throwable) { null }.orEmpty()).also { n.fichiers = it }
    val nom = n.cle(t) + ".ogg"; if (nom !in f) return false
    return try {
        n.taire(); val m = MediaPlayer(); n.lecteur = m
        m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        assets.openFd("voix/$nom").use { m.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        m.setVolume(if (oreille > 0f) 0f else 1f, if (oreille < 0f) 0f else 1f); m.setOnCompletionListener { if (n.lecteur === it) n.taire() else it.release() }; m.prepare(); m.start(); true
    } catch (_: Throwable) { n.taire(); false }
}
