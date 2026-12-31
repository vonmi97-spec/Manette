package com.vonmi.manetteconfig

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.util.Locale

/* 14.9 : ce qui reste après le retrait du Labo : la voix du livre et des annonces, et le nettoyage de ses données. */
private var voix: TextToSpeech? = null
private var voixPrete = false
internal fun taireVoix() { VoixNaturelle.taire(); try { voix?.stop() } catch (_: Throwable) { } }   // 27.5
internal fun fermerVoix() { VoixNaturelle.taire(); try { voix?.shutdown() } catch (_: Throwable) { }; voix = null; voixPrete = false }

/** 27.7 : la voix du téléphone, prête à parler ; null si elle manque ou se prépare encore. */
internal fun MainActivity.avecVoix(f: (TextToSpeech?) -> Unit) {
    voix?.let { f(if (voixPrete) it else null); return }
    voix = TextToSpeech(applicationContext) { ok -> main.post { val x = voix ?: return@post
        if (ok == TextToSpeech.SUCCESS && x.setLanguage(Locale.FRANCE) >= TextToSpeech.LANG_AVAILABLE) { voixPrete = true; VoixNaturelle.meilleure(x)?.let { m -> x.voice = m }; x.setSpeechRate(1.05f); f(x) }
        else { fermerVoix(); toast("Pas de voix française sur ce téléphone : installe-la dans Réglages, Synthèse vocale"); f(null) } } }
}

/** Dit une phrase tout de suite : l'enregistrement s'il existe, sinon la voix du téléphone, préparée la première fois. */
internal fun MainActivity.crier(t: String) {
    if (jouerVoix(t)) { try { voix?.stop() } catch (_: Throwable) { }; return }
    VoixNaturelle.taire()
    val v = voix; if (v != null) { if (voixPrete) v.speak(t, TextToSpeech.QUEUE_FLUSH, Bundle(), "appli"); return }
    voix = TextToSpeech(applicationContext) { ok -> main.post {
        val x = voix ?: return@post
        if (ok == TextToSpeech.SUCCESS && x.setLanguage(Locale.FRANCE) >= TextToSpeech.LANG_AVAILABLE) { voixPrete = true; VoixNaturelle.meilleure(x)?.let { m -> x.voice = m }; x.setSpeechRate(1.05f); x.speak(t, TextToSpeech.QUEUE_ADD, null, "appli") }
        else { fermerVoix(); toast("Pas de voix française sur ce téléphone : installe-la dans Réglages, Synthèse vocale") } } }
}

/** Réglage ou résultat d'un essai du Labo ; le réglage de l'arrêt net trouvé par « Votre double » (doublePerso_) est gardé, il agit sur le stick (fonction pure, testée). */
internal fun cleDuLabo(k: String): Boolean = k in setOf("ecouteF1", "voixF1", "voixF1Tout", "guetteurF1", "guetteurInverse", "bilanF1", "tirsVus", "deOreille", "dePas", "voixLisible", "chronoTele", "duelNom") ||
    listOf("lisible_", "regardFiable_", "regardModele_", "regardNiveau_", "oeil_", "oeilHaut_", "oeilAvant_", "duelMoi_", "duelAmi_").any { k.startsWith(it) }
internal fun MainActivity.nettoyerLabo() { val p = getSharedPreferences("etat", Context.MODE_PRIVATE); if (p.getBoolean("laboRetire1490", false)) return
    val e = p.edit(); for (k in p.all.keys.filter { cleDuLabo(it) }) e.remove(k); e.putBoolean("laboRetire1490", true).apply(); java.io.File(filesDir, "tirs").deleteRecursively() }
