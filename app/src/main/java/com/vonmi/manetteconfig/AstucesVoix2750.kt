package com.vonmi.manetteconfig

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.view.View

/*
 * 27.5 : des astuces dites à l'oreille pendant qu'il joue à Horizon, liées au moment et non à l'ennemi : la PS5 ne dit pas ce qu'il y a à l'écran.
 * Le moment vient de ses mains : plusieurs tirs en visant puis les mains posées, c'est la fin d'un combat ; une longue course sans viser, c'est l'exploration.
 * Rejoué sur ses 6 heures d'Horizon des 29 et 30 décembre : 71 combats ; à une astuce toutes les 10 minutes au plus, 32 astuces, 22 après un combat et 10 en exploration.
 * 27.6 : les machines sont choisies selon son avancée, lue dans ses trophées : le niveau conseillé de la prochaine quête principale, ou les trophées de niveau 20, 30 et 50. Sans compte relié, toutes peuvent sortir.
 * Rien n'est écrit dans la manette. Jamais par le haut-parleur : il joue dans un salon. Sans casque ni écouteur relié au téléphone, l'appli se tait.
 */
internal object AstucesHorizon {
    /** Faiblesses des versions normales, identiques dans deux guides (Push Square et Game8). */
    val MACHINES: List<Triple<String, String, String>> = listOf(
        Triple("Le Traqueur", "au choc", "au feu et à l'acide"), Triple("Le Ravageur", "à l'eau de purge et à l'acide", "au givre et au choc"), Triple("La Gueule-d'orage", "à l'eau de purge et à l'acide", "au givre et au choc"),
        Triple("L'Oiseau-tempête", "à l'acide et au plasma", "au feu et au choc"), Triple("Le Mastodonte", "au feu et à l'acide", "au givre et au choc"), Triple("Le Frappe-défense", "au givre", "au feu"),
        Triple("Le Rampant", "au feu, au givre et au plasma", "au choc, à l'acide et à l'eau de purge"), Triple("La Carapeste", "au feu et à l'acide", "au givre et au plasma"), Triple("Le Massacrépine", "au givre et à l'eau de purge", "au feu, au choc, à l'acide et au plasma"),
        Triple("Le Brisevague", "au givre et au choc", "au feu et à l'eau de purge"), Triple("La Griffe de feu", "au givre et à l'eau de purge", "au feu"), Triple("La Griffe de gel", "au feu et au choc", "au givre"),
        Triple("La Grilleuse", "au givre et au choc", "au feu"), Triple("Le Galop-griffe", "au choc", "à l'acide"), Triple("L'Aile-d'hélion", "à l'eau de purge", "au plasma"), Triple("Le Brise-roc", "au givre et au choc", "au feu"))
    /** Niveau de la version normale de chaque machine, dans le même ordre (guide eXputer). */
    val NIVEAUX: List<Int> = listOf(18, 20, 30, 27, 25, 36, 28, 27, 45, 27, 42, 30, 30, 16, 20, 25)
    /** Niveau conseillé de la quête principale qui suit chaque trophée d'histoire (JALONS de Horizon) ; en premier, aucun trophée. */
    private val SUITE = listOf(4, 5, 7, 10, 17, 20, 22, 24, 26, 30, 35, 50)
    /** Niveau probable du joueur (fonction pure, testée). [pos] : rang du dernier trophée d'histoire, −1 au début. */
    fun niveau(pos: Int, acquis: Collection<String>): Int { val n = acquis.map { it.lowercase() }; return maxOf(SUITE[(pos + 1).coerceIn(0, SUITE.size - 1)], listOf(50, 30, 20).firstOrNull { "reached level $it" in n } ?: 0) }
    /** Ce qu'il peut entendre, et d'abord ce qui va le mieux avec son avancée (fonction pure, testée). [niveau] null : inconnu, tout est permis. */
    fun choix(combat: Boolean, niveau: Int?, acquis: Collection<String> = emptyList()): Pair<List<Int>, List<Int>> {
        if (!combat) { val l = EXPLORATION.indices.filter { "Grand-cou" !in EXPLORATION[it] || acquis.none { n -> n.lowercase().startsWith("all tallnecks") } }; return l to l }
        val g = COMBAT.size - MACHINES.size; val tout = COMBAT.indices.toList(); if (niveau == null) return tout to tout
        val permis = tout.filter { it < g || NIVEAUX[it - g] <= niveau + 6 }; return permis.filter { it < g || NIVEAUX[it - g] >= niveau - 10 } to permis }
    val COMBAT: List<String> = listOf(
        "Avant d'attaquer, regarde la machine avec le Focus. Il montre ses points faibles et ce qu'elle craint.",
        "Vise d'abord les armes d'une machine. Une arme arrachée ne te tire plus dessus.",
        "Pendant la visée, clique le stick droit. La concentration ralentit le jeu et aide à toucher un point faible.",
        "Les réservoirs d'une machine peuvent exploser. Le Focus te dit quel élément les fait sauter.",
        "Cache-toi dans les hautes herbes rouges. Si la machine s'approche sans te voir, frappe en silence.",
        "Une machine à terre est sans défense. Approche-toi vite pour la frapper.",
        "Le Focus peut montrer le chemin d'une machine. Pose tes pièges dessus avant le combat.",
        "Deux versions d'une même machine peuvent craindre des éléments différents. Vérifie toujours avec le Focus.") +
        MACHINES.map { (n, f, r) -> "$n est faible $f, mais peu sensible $r." }
    val EXPLORATION: List<String> = listOf(
        "Garde le stick droit enfoncé un instant. Le Focus montre les objets autour de toi et les prises pour grimper.",
        "Un point d'interrogation sur la carte cache souvent quelque chose d'utile. Passe voir s'il est sur ta route.",
        "Ramasse les baies en chemin. Elles remplissent ta réserve de soin.",
        "Passe à un établi quand tu en croises un. Une arme améliorée change vraiment les combats.",
        "Tu cherches où grimper ? Dans les réglages visuels du jeu, les prises peuvent rester toujours visibles.",
        "Un Grand-cou dévoile une partie de la carte. Cherche un endroit haut pour monter dessus.",
        "Vends aux marchands ce qui ne te sert pas. Les éclats paient tes améliorations.",
        "Avant un gros combat, fais le plein de munitions et de soins.",
        "Arrête-toi à un feu de camp. Il sauvegarde ta partie.",
        "Regarde avec le Focus avant d'entrer dans un camp. Tu verras combien d'ennemis t'attendent.")
    fun liste(combat: Boolean) = if (combat) COMBAT else EXPLORATION
}

/** Reconnaît le moment d'après les mains (logique pure, testée). Un tic par seconde. */
internal class MomentJeu(private val ecart: Long = 600_000L) {
    private var tirs = 0; private var dernierTir = -HORS; private var bouge = -HORS; private var parle = -HORS; private var course = 0; private var total = 0; private var r2 = false
    /** Appelé à chaque position des gâchettes : un tir, c'est R2 enfoncée pendant que L2 est tenue. */
    fun gachettes(t: Long, l2: Float, droite: Float) { val d = droite > 0.5f; if (d && !r2 && l2 > 0.3f) { if (t - dernierTir > 30_000L) tirs = 0; tirs++; dernierTir = t }; r2 = d }
    /** Vrai : fin de combat. Faux : exploration. Null : rien à dire. */
    fun tic(t: Long, gauche: Float, droit: Float, l2: Float, droite: Float): Boolean? {
        if (gauche > 0.12f || droit > 0.12f || l2 > 0.1f || droite > 0.1f) bouge = t
        if (l2 > 0.3f) { total = 0; course = 0 } else { total++; if (gauche > 0.8f) course++ }
        if (t - parle < ecart) return null
        val r = if (tirs >= 6 && t - dernierTir < 120_000L && t - bouge >= 4000L) true else if (total >= 60 && course * 2 > total && t - dernierTir > 60_000L) false else return null
        parle = t; tirs = 0; total = 0; course = 0; return r }
    private companion object { const val HORS = 1_000_000_000L }
}

internal object AstucesVoix {
    const val JEU = "horizon"; const val CLE = "astucesVoix2750"; const val CASQUES = "astucesCasques2750"
    @Volatile var actif = false; var moment = MomentJeu(); var recepteur: BroadcastReceiver? = null
    /** Un câble ou un casque USB n'est jamais une enceinte ; en Bluetooth, il faut que le joueur ait dit que c'est un casque (fonction pure, testée). */
    fun permis(type: Int, nom: String, connus: Set<String>): Boolean = type in setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET) || bluetooth(type) && nom in connus
    fun bluetooth(type: Int) = type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == 26   // 26 : casque Bluetooth LE
    /** La prochaine astuce : au hasard parmi les [mieux] pas encore dites, puis parmi les [permises], puis on recommence (fonction pure, testée). Rend l'astuce et les dites. */
    fun suivante(mieux: List<Int>, permises: List<Int>, dites: Set<Int>, hasard: (Int) -> Int): Pair<Int, Set<Int>> { val a = mieux.filter { it !in dites }; val b = permises.filter { it !in dites }; val neuf = a.isEmpty() && b.isEmpty(); val l = if (neuf) mieux else a.ifEmpty { b }; val i = l[hasard(l.size)]; return i to ((if (neuf) dites - permises.toSet() else dites) + i) }
}
private fun MainActivity.avP() = getSharedPreferences("etat", Context.MODE_PRIVATE)
private fun MainActivity.audio() = getSystemService(Context.AUDIO_SERVICE) as AudioManager
private val PAROLE = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
/** Les sorties par où le son passerait maintenant. Avant Android 13, le téléphone ne dit pas laquelle : toute enceinte Bluetooth présente fait taire l'appli. */
private fun MainActivity.sorties(): List<AudioDeviceInfo> = try { if (Build.VERSION.SDK_INT >= 33) audio().getAudioDevicesForAttributes(PAROLE) else { val l = audio().getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList(); val b = l.filter { AstucesVoix.bluetooth(it.type) }; b.ifEmpty { l.filter { AstucesVoix.permis(it.type, "", emptySet()) } } } } catch (_: Throwable) { emptyList() }
internal fun MainActivity.casqueSansFil() = sorties().any { AstucesVoix.bluetooth(it.type) }
internal fun MainActivity.casquesConnus(): Set<String> = avP().getStringSet(AstucesVoix.CASQUES, null).orEmpty().toSet()
internal fun MainActivity.casquePret(): Boolean { val c = casquesConnus(); val s = sorties(); return s.isNotEmpty() && s.all { AstucesVoix.permis(it.type, it.productName?.toString().orEmpty(), c) } }

internal fun MainActivity.lireAstucesVoix() { AstucesVoix.actif = avP().getBoolean(AstucesVoix.CLE, false); if (AstucesVoix.actif) demarrerAstuces() }
private fun MainActivity.demarrerAstuces() { val x = AstucesVoix; x.moment = MomentJeu(); main.removeCallbacks(ticAstuces); main.postDelayed(ticAstuces, 1000L); ecouterDebranchement() }
/** Casque débranché ou éteint pendant une phrase : elle s'arrête, elle ne sort pas par le haut-parleur. */
private fun MainActivity.ecouterDebranchement() { val x = AstucesVoix; if (x.recepteur != null) return
    val r = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { taireVoix(); fermerAppelAstuce() } }; val f = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
    try { if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(r, f); x.recepteur = r } catch (_: Throwable) { } }
internal fun MainActivity.fermerAstucesVoix() { AstucesVoix.recepteur?.let { try { unregisterReceiver(it) } catch (_: Throwable) { } }; AstucesVoix.recepteur = null }
private fun MainActivity.choisirAstucesVoix(on: Boolean) { val x = AstucesVoix; if (on == x.actif) return; x.actif = on; avP().edit().putBoolean(x.CLE, on).apply(); if (on) demarrerAstuces() else { main.removeCallbacks(ticAstuces); taireVoix() }
    noterJournal("Réglage", "astuces à l'oreille", if (on) "allumées" else "éteintes", false); setStreams(modeFor(currentTab)); majMaintien(); toast(if (on) "🎧 Astuces allumées dans Horizon" else "Astuces éteintes"); rebuildKeepScroll() }
internal fun MainActivity.astucesAgissent(): Boolean = GuideVoix.actif || AstucesVoix.actif && jeuADegres() == AstucesVoix.JEU
internal fun MainActivity.suiviAstuces() { if (astucesAgissent()) AstucesVoix.moment.gachettes(System.currentTimeMillis(), gachetteVal[0], gachetteVal[1]) }
/** Chaque seconde, seulement quand c'est allumé. */
internal fun MainActivity.unTicAstuces() { if (GuideVoix.actif) { unTicGuide(); return }; val x = AstucesVoix; if (!x.actif) return; if (!astucesAgissent() || !scuf.ready) return
    val combat = x.moment.tic(System.currentTimeMillis(), stickAmplitude[0], stickAmplitude[1], gachetteVal[0], gachetteVal[1]) ?: return
    val nom = if (combat) "fin de combat" else "exploration"; if (!casquePret()) { noterJournal("Astuce", nom, "muette : pas de casque relié au téléphone", false); return }
    if (combat && EcouteMachine.voulue(this) && EcouteMachine.permise(this) && sorties().any { AstucesVoix.bluetooth(it.type) }) { demanderMachine(casquesConnus()) { r, _, _ -> noterJournal("Question", nom, r, false) }; return }   // 27.8
    noterJournal("Astuce", nom + (niveauAstuces()?.let { ", niveau $it" } ?: ""), direAstuce(combat), false) }
/** Null si les trophées ne sont pas lus : l'appli ne devine pas. */
private fun MainActivity.niveauAstuces(): Int? { val l = lus(AstucesVoix.JEU) ?: return null; val p = positionDe(AstucesVoix.JEU, l) ?: return null; return AstucesHorizon.niveau(p.pos, l.filter { it.acquis }.map { it.nomEn }) }
private fun MainActivity.direAstuce(combat: Boolean): String { val cle = "astucesDites_" + if (combat) "c" else "e"; val l = AstucesHorizon.liste(combat); val dites = avP().getStringSet(cle, null).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
    val tr = lus(AstucesVoix.JEU); val (m, p) = AstucesHorizon.choix(combat, niveauAstuces(), tr.orEmpty().filter { it.acquis }.map { it.nomEn }); val (i, d) = AstucesVoix.suivante(m, p, dites) { n -> (0 until n).random() }; avP().edit().putStringSet(cle, d.map { "$it" }.toSet()).apply(); parlerAuCasque(l[i]); return l[i] }
/** En Bluetooth, par le canal des appels, pour passer devant le son de la PS5 (27.7) ; par câble, normalement. */
internal fun MainActivity.parlerAuCasque(t: String, montrer: Boolean = false) { if (sorties().none { AstucesVoix.bluetooth(it.type) }) { crier(t); return }
    direParAppel(t, casquesConnus()) { r -> noterJournal("Voix", "casque Bluetooth", r, false); if (montrer && !r.startsWith("dite")) dialogue().setTitle("🎧 La voix n'est pas partie").setMessage(r.replaceFirstChar { it.uppercase() } + ".").setPositiveButton("OK", null).show() } }
private fun MainActivity.ecouterExemple() { val c = casquesConnus(); val s = sorties(); val inconnu = s.firstOrNull { AstucesVoix.bluetooth(it.type) && it.productName?.toString().orEmpty() !in c }?.productName?.toString()
    if (casquePret()) { ecouterDebranchement(); toast("🎧 La voix arrive dans ton casque"); parlerAuCasque(AstucesHorizon.COMBAT[0], true); return }
    if (!inconnu.isNullOrEmpty()) { dialogue().setTitle("🎧 « $inconnu »").setMessage("C'est un casque ou un écouteur que toi seul entends ?").setPositiveButton("Oui") { _, _ -> avP().edit().putStringSet(AstucesVoix.CASQUES, c + inconnu).apply(); ecouterExemple() }.setNegativeButton("Non, une enceinte", null).show(); return }
    dialogue().setTitle("🔇 Pas de casque").setMessage("Relie un casque ou un écouteur au téléphone. L'appli ne parle jamais par le haut-parleur.").setPositiveButton("OK", null).show() }
/** 27.8 : l'essai, sans jouer. */
private fun MainActivity.essayerEcoute() { val x = EcouteMachine; if (!x.voulue(this)) { choisirEcouteMachine(); return }; if (!x.accord(this)) { requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), x.DEMANDE); return }
    if (!casquePret() || sorties().none { AstucesVoix.bluetooth(it.type) }) { ecouterExemple(); return }; toast("🎧 Attends la question et le bip, puis dis une machine")
    demanderMachine(casquesConnus()) { r, l, e -> noterJournal("Question", "essai", r, false); if (!auPremierPlan) return@demanderMachine
        val b = dialogue().setTitle(if (r.startsWith("machine")) "✅ Ça marche" else "🎤 Pas encore").setMessage(r.replaceFirstChar { it.uppercase() } + "." + if (l.isEmpty()) "" else "\n\nJ'ai entendu : « ${l[0]} »").setPositiveButton("OK", null); if (e == 12 || e == 13) b.setNegativeButton("Installer le français") { _, _ -> installerFrancais() }; b.show() } }
/** Dans Jouer, pour Horizon seulement. */
internal fun MainActivity.ligneAstucesVoix(): View { val on = AstucesVoix.actif
    return ligne("🎧", "Astuces à l'oreille : ${if (on) "allumées" else "éteintes"}", if (on) niveauAstuces()?.let { "Choisies selon tes trophées : niveau $it environ" } ?: "Une toutes les 10 minutes au plus. Relie ton compte PlayStation pour qu'elles suivent ton avancée" else "Une voix te conseille après un combat ou pendant l'exploration") {
        dialogue().setTitle("🎧 Astuces à l'oreille").setItems(arrayOf("Écouter un exemple", if (on) "Éteindre les astuces" else "Allumer les astuces", if (EcouteMachine.voulue(this)) "🎤 Ne plus demander la machine" else "🎤 Me demander la machine", "🎤 Essayer de dire une machine")) { _, i -> when (i) { 0 -> ecouterExemple(); 1 -> choisirAstucesVoix(!on); 2 -> choisirEcouteMachine(); else -> essayerEcoute() } }.setNegativeButton("Fermer", null).show() } }
