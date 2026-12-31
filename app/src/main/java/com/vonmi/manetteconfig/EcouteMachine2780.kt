package com.vonmi.manetteconfig

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.text.Normalizer
import java.util.Locale

/*
 * 27.8 : l'appli ne voit pas la machine, alors elle la demande. Après un combat : « Quelle machine ? », un bip, il dit le nom, elle dit la faiblesse.
 * Reconnaissance sur le téléphone seulement (createOnDeviceSpeechRecognizer) : si le téléphone ne sait pas le faire, rien n'est écouté. Rien n'est gardé : le journal note la machine reconnue, jamais les mots entendus.
 */
internal object MachinesHorizon {
    class Machine(val nom: String, val faible: String, val solide: String, vararg val autres: String) { fun reponse() = "$nom : " + (if (faible.isEmpty()) "aucune faiblesse connue" else "faible $faible") + (if (solide.isEmpty()) "." else ", mais peu sensible $solide.") }
    private fun m(n: String, f: String, s: String, vararg a: String) = Machine(n, f, s, *a)
    /** Celles des astuces, et les autres (Push Square et Game8 ; en désaccord, seule la faiblesse commune est gardée). */
    val TOUTES: List<Machine> = AstucesHorizon.MACHINES.map { (n, f, s) -> Machine(n.removePrefix("Le ").removePrefix("La ").removePrefix("L'"), f, s, *(when { "Brisevague" in n -> arrayOf("brise vague"); "Massacr" in n -> arrayOf("massacre épine"); "Carapeste" in n -> arrayOf("cara peste"); "Gueule" in n -> arrayOf("gueule orage"); "Grilleuse" in n -> arrayOf("la grilleuse"); else -> emptyArray() })) } + listOf(
        m("Brouteur", "au choc", "à l'acide"), m("Tunnelier", "au feu", ""), m("Pillard", "au givre", ""), m("Bondisseur", "à l'eau de purge", "au choc"), m("Charognarde", "au choc", "au plasma", "charognard"), m("Long-nez", "au feu", "au choc"), m("Razoptère", "au givre", "au feu", "rasoptère", "raz optère"),
        m("Laboureur", "à l'acide", "au givre et à l'eau de purge"), m("Coureuse", "au choc", "", "coureur"), m("Corne-filante", "au feu", "au givre"), m("Hautes-pattes", "au choc", "à l'acide", "haute patte"), m("Corne-sabre", "au givre", "au feu"), m("Veilleur rouge", "au choc", "au feu et au plasma", "veilleur"),
        m("Grande-bouche", "à l'eau de purge", "au reste"), m("Corrupteur", "au feu", ""), m("Testudien", "à l'acide", "au feu et au choc", "testu dien"), m("Pentacorne", "à l'acide et à l'eau de purge", "au feu et au choc", "penta corne"), m("Grimpeur", "à l'eau de purge", "au feu et au plasma"),
        m("Gyrodorse", "à l'acide", "au givre et au choc", "gyro dorse", "gyromorphe"), m("Vulpivol", "au feu", "au givre, au choc et à l'acide", "vulpi vol"), m("Spectre", "à l'acide et au plasma", "au feu, au choc et à l'eau de purge"))
    fun plat(s: String) = Normalizer.normalize(s.lowercase(Locale.FRANCE), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z]"), "")
    private fun ecart(a: String, b: String): Int { var p = IntArray(b.length + 1) { it }; for (i in 1..a.length) { val q = IntArray(b.length + 1); q[0] = i; for (j in 1..b.length) q[j] = minOf(p[j] + 1, q[j - 1] + 1, p[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1); p = q }; return p[b.length] }
    /** La machine dite, ou null si ce n'est pas clair : deux noms trop proches ne sont pas départagés (fonction pure, testée). */
    fun reconnaitre(entendu: List<String>): Machine? { for (t in entendu) { val e = plat(t); if (e.length < 4) continue; val sans = plat(t.trim().replace(Regex("^(c'est |une? |le |la |l')+", RegexOption.IGNORE_CASE), ""))
            val notes = TOUTES.map { x -> x to (listOf(x.nom) + x.autres).minOf { n -> val k = plat(n); if (k in e) 0f - k.length / 100f else minOf(ecart(e, k), ecart(sans, k)).toFloat() / k.length } }.sortedBy { it.second }
            if (notes[0].second <= 0.3f && notes[1].second > notes[0].second + 0.01f) return notes[0].first }
        return null }
}

internal object EcouteMachine { const val CLE = "ecouteMachine2780"; const val DEMANDE = 44; const val DUREE_MS = 6000L
    var oreille: SpeechRecognizer? = null; var attendus: List<String> = emptyList()
    fun voulue(c: Context) = c.getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean(CLE, false)
    fun permise(c: Context) = (voulue(c) || GuideVoix.actif) && accord(c)
    fun accord(c: Context) = c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun possible(c: Context) = Build.VERSION.SDK_INT >= 31 && try { SpeechRecognizer.isOnDeviceRecognitionAvailable(c) } catch (_: Throwable) { false }
    fun demande(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR").putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .also { if (Build.VERSION.SDK_INT >= 33) it.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(attendus)) } }

internal fun MainActivity.fermerOreille() { try { EcouteMachine.oreille?.destroy() } catch (_: Throwable) { }; EcouteMachine.oreille = null }
/** Écoute quelques secondes. Rend les phrases possibles, ou le numéro de l'erreur. */
private fun MainActivity.ecouterUnMot(rendre: (List<String>, Int) -> Unit) { val x = EcouteMachine; if (Build.VERSION.SDK_INT < 31) { rendre(emptyList(), -1); return }; fermerOreille(); var fait = false
    val o = try { SpeechRecognizer.createOnDeviceSpeechRecognizer(this) } catch (_: Throwable) { rendre(emptyList(), -1); return }; x.oreille = o
    fun fin(l: List<String>, e: Int) { if (fait) return; fait = true; main.post { if (x.oreille === o) fermerOreille() }; rendre(l, e) }
    o.setRecognitionListener(object : RecognitionListener { override fun onReadyForSpeech(p: Bundle?) { }; override fun onBeginningOfSpeech() { }; override fun onRmsChanged(v: Float) { }; override fun onBufferReceived(b: ByteArray?) { }; override fun onEndOfSpeech() { }; override fun onPartialResults(p: Bundle?) { }; override fun onEvent(t: Int, p: Bundle?) { }
        override fun onError(e: Int) { fin(emptyList(), e) }
        override fun onResults(r: Bundle?) { fin(r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty(), 0) } })
    try { o.startListening(x.demande()) } catch (_: Throwable) { fin(emptyList(), -1); return }
    main.postDelayed({ if (!fait) try { o.stopListening() } catch (_: Throwable) { } }, x.DUREE_MS); main.postDelayed({ fin(emptyList(), SpeechRecognizer.ERROR_SPEECH_TIMEOUT) }, x.DUREE_MS + 4000L) }
private fun raisonOreille(e: Int) = when (e) { SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "je n'ai rien entendu"; SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "le téléphone refuse le micro"; SpeechRecognizer.ERROR_AUDIO -> "le micro est occupé ou bloqué"; 12, 13 -> "le français n'est pas installé pour la reconnaissance sur le téléphone"; else -> "la reconnaissance du téléphone a échoué (code $e)" }
/** La question, le bip, l'écoute et la réponse, puis le canal est rendu. [repondre] reçoit ce qui a été entendu et rend la phrase à dire. [suite] : ce qui s'est passé, et ce qui a été entendu (montré à l'essai seulement, jamais noté). */
internal fun MainActivity.demanderVoix(question: String, mots: List<String>, connus: Set<String>, repondre: (List<String>) -> String, suite: (String, List<String>, Int) -> Unit) {
    fun clore(v: TextToSpeech, m: String, l: List<String> = emptyList(), e: Int = 0) { fermerOreille(); finirAppel(v) { suite(m, l, e) } }
    EcouteMachine.attendus = mots
    direParAppel(question, connus, { v -> val bip = try { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70) } catch (_: Throwable) { null }; try { bip?.startTone(ToneGenerator.TONE_PROP_BEEP, 150) } catch (_: Throwable) { }
        main.postDelayed({ try { bip?.release() } catch (_: Throwable) { }
            if (!AppelAstuce.ouvert) suite("coupée", emptyList(), 0)
            else ecouterUnMot { l, e -> if (!AppelAstuce.ouvert) suite("coupée", l, e) else if (l.isEmpty()) clore(v, raisonOreille(e), l, e) else direDansLeCanal(v, repondre(l)) { clore(v, "réponse dite", l) } } }, 300L) }) { r -> suite(r, emptyList(), 0) } }
internal fun MainActivity.demanderMachine(connus: Set<String>, suite: (String, List<String>, Int) -> Unit) { var m: MachinesHorizon.Machine? = null
    demanderVoix("Quelle machine ?", MachinesHorizon.TOUTES.map { it.nom }, connus, { l -> m = MachinesHorizon.reconnaitre(l); m?.reponse() ?: "Je n'ai pas compris." }) { r, l, e -> suite(if (r != "réponse dite") r else m?.let { "machine : ${it.nom}" } ?: "nom pas reconnu", l, e) } }
/** Le bouton d'essai et l'interrupteur, dans le menu des astuces. */
internal fun MainActivity.choisirEcouteMachine() { val x = EcouteMachine; val p = getSharedPreferences("etat", Context.MODE_PRIVATE); if (x.voulue(this)) { p.edit().putBoolean(x.CLE, false).apply(); fermerOreille(); majMaintien(); toast("🎤 L'appli n'écoute plus"); rebuildKeepScroll(); return }
    if (!x.possible(this)) { dialogue().setTitle("🎤 Pas possible ici").setMessage("Ton téléphone ne sait pas reconnaître la voix sans Internet. L'appli n'enverra pas ta voix ailleurs, donc elle n'écoute pas.").setPositiveButton("OK", null).show(); return }
    dialogue().setTitle("🎤 Dire le nom de la machine").setMessage("Après un combat, la voix demande « Quelle machine ? ». Après le bip, dis juste son nom.\n\nLe micro s'ouvre quelques secondes, seulement après la question. Rien n'est gardé ni envoyé.\n\nCette question remplace les astuces de combat. Celles d'exploration restent.").setPositiveButton("Allumer") { _, _ -> p.edit().putBoolean(x.CLE, true).apply()
        if (!x.accord(this)) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), x.DEMANDE) else majMaintien(); toast("🎤 Fais maintenant un essai"); rebuildKeepScroll() }.setNegativeButton("Annuler", null).show() }
internal fun MainActivity.installerFrancais() { if (Build.VERSION.SDK_INT < 33) return; try { val o = SpeechRecognizer.createOnDeviceSpeechRecognizer(this); o.triggerModelDownload(EcouteMachine.demande()); main.postDelayed({ try { o.destroy() } catch (_: Throwable) { } }, 60_000L); toast("Le téléphone télécharge le français. Réessaie dans quelques minutes") } catch (_: Throwable) { toast("Le téléphone a refusé le téléchargement") } }
