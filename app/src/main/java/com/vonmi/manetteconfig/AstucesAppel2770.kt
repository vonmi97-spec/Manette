package com.vonmi.manetteconfig

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener

/*
 * 27.7 : son Bose est relié à la PS5 et au téléphone, et garde le son de la PS5 (« j'entends la PS5 mais pas l'application »). Un casque à deux appareils ne mélange pas les sons, mais il laisse passer un appel.
 * L'astuce est donc dite par le canal des appels du casque : le jeu se coupe quelques secondes, la voix parle, puis le canal est rendu. Le micro n'est pas ouvert. Jamais par le haut-parleur : sans ce canal, rien n'est dit.
 */
internal object AppelAstuce { @Volatile var ouvert = false; const val ATTENTE_MS = 1800L; const val MAX_MS = 25_000L; const val ID = "astuce"
    val VOIX_APPEL: AudioAttributes by lazy { AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build() }
    val VOIX_MEDIA: AudioAttributes by lazy { AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build() }
    /** Le canal d'appel d'un casque que le joueur a reconnu (fonction pure, testée). */
    fun canal(type: Int, nom: String, connus: Set<String>) = (type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || type == 26) && nom in connus }

private fun MainActivity.sonAppel() = getSystemService(Context.AUDIO_SERVICE) as AudioManager
/** Rend le canal : le casque revient au son du jeu. */
internal fun MainActivity.fermerAppelAstuce() { main.removeCallbacks(finAppel); if (!AppelAstuce.ouvert) return; AppelAstuce.ouvert = false; val a = sonAppel()
    if (Build.VERSION.SDK_INT >= 31) try { a.clearCommunicationDevice() } catch (_: Throwable) { }; try { a.mode = AudioManager.MODE_NORMAL } catch (_: Throwable) { } }
/** Dit la phrase par le canal des appels. [suite] reçoit ce qui s'est passé. */
internal fun MainActivity.direParAppel(t: String, connus: Set<String>, suite: (String) -> Unit) { val x = AppelAstuce; val a = sonAppel()
    if (Build.VERSION.SDK_INT < 31) { suite("téléphone trop ancien pour le canal d'appel"); return }
    if (x.ouvert || a.mode != AudioManager.MODE_NORMAL) { suite("un appel est en cours"); return }
    avecVoix { v -> if (v == null) { suite("la voix du téléphone n'est pas prête"); return@avecVoix }
        val d = try { a.availableCommunicationDevices.firstOrNull { x.canal(it.type, it.productName?.toString().orEmpty(), connus) } } catch (_: Throwable) { null }
        if (d == null) { suite("le casque n'a pas de canal d'appel : allume « Appels » pour lui dans les réglages Bluetooth du téléphone"); return@avecVoix }
        x.ouvert = true; val ok = try { a.mode = AudioManager.MODE_IN_COMMUNICATION; a.setCommunicationDevice(d) } catch (_: Throwable) { false }
        if (!ok) { fermerAppelAstuce(); suite("le téléphone a refusé le canal d'appel"); return@avecVoix }
        main.postDelayed(finAppel, x.MAX_MS)
        main.postDelayed({ if (x.ouvert) { if (a.communicationDevice?.id != d.id) { fermerAppelAstuce(); suite("le canal d'appel ne s'est pas ouvert") } else {
            v.setAudioAttributes(x.VOIX_APPEL)
            fun fini(ok: Boolean) { main.post { v.setAudioAttributes(x.VOIX_MEDIA); if (x.ouvert) { main.postDelayed({ fermerAppelAstuce() }, 400L); suite(if (ok) "dite par le canal d'appel" else "la voix s'est arrêtée") } } }
            v.setOnUtteranceProgressListener(object : UtteranceProgressListener() { override fun onStart(id: String?) { }
                override fun onDone(id: String?) { if (id == x.ID) fini(true) }
                @Deprecated("ancienne forme") override fun onError(id: String?) { if (id == x.ID) fini(false) }
                override fun onStop(id: String?, coupee: Boolean) { if (id == x.ID) fini(false) } })
            if (v.speak(t, TextToSpeech.QUEUE_FLUSH, Bundle(), x.ID) != TextToSpeech.SUCCESS) fini(false) } } }, x.ATTENTE_MS) } }
