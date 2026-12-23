package com.vonmi.manetteconfig

import android.content.Context
import android.net.wifi.WifiManager
import android.view.View
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.nio.ByteBuffer
import java.nio.ByteOrder

/*
 * 4.3 : « Le jeu vous parle ». F1 25 envoie ses données (télémétrie UDP, réglage officiel du jeu, port 20777) au téléphone par le réseau de la maison.
 * L'appli écoute seulement. Elle voit les pneus (pluie ou sec), les roues qui bloquent au freinage, celles qui patinent, et le temps perdu sur chaque partie du tour.
 * Format 2024 et 2025 : en-tête de 29 octets, 22 voitures ; tailles vérifiées : tour 57, commandes 60, état 55 octets par voiture.
 */
internal const val PORT_F1 = 20777
private const val ENTETE = 29
internal val CIRCUITS_F1 = listOf("Melbourne", "Paul Ricard", "Shanghai", "Sakhir", "Barcelone", "Monaco", "Montréal", "Silverstone", "Hockenheim", "Budapest", "Spa", "Monza", "Singapour", "Suzuka", "Abou Dabi", "Austin", "São Paulo", "Autriche", "Sotchi", "Mexico", "Bakou",
    "Sakhir court", "Silverstone court", "Austin court", "Suzuka court", "Hanoï", "Zandvoort", "Imola", "Portimão", "Djeddah", "Miami", "Las Vegas", "Losail")

/** Étude d'une session, message par message (testée, sans Android). */
internal class EtudeF1 {
    var messages = 0; var formatInconnu = 0; var circuit = -1; var abs = -1; var antipatinage = -1; var pneus = -1
    var vitesse = 0; var accel = 0f; var frein = 0f; var distance = 0f; private var tour = -1; private var chrono = 0L
    // 4.4 : pour le tableau de bord et l'ingénieur
    var direction = 0f; var rapport = 0; var regime = 0; var voyants = 0; var drs = false; var position = 0; var meteo = -1; var longueur = 0; var drapeau = 0; var essence = 99f
    val usure = FloatArray(4) { -1f }; val numeroTour: Int get() = tour; val tempsTour: Long get() = chrono; var dernierTour = 0; var stand = false; var bloqueA = 0L; var compte = 0; var session = -1
    var voisines: List<Pair<Float, Float>> = emptyList(); var numeroVoisines = 0; val contreLaMontre: Boolean get() = session == 18   // 4.5 : les fantômes ne comptent pas
    var glisseAvant = 0f; var glisseArriere = 0f
    class Faute(val metre: Int, val doigt: Float)
    val blocages = ArrayList<Faute>(); val patinages = ArrayList<Faute>(); var freinages = 0
    private var suiteBloc = 0; private var suitePat = 0; private var blocCompte = false; private var patCompte = false; private var freine = false
    /** Temps du tour (ms) à l'entrée de chaque tranche de 50 m ; −1 si pas vue. */
    class Tour(val temps: IntArray, val total: Int, val vitesses: IntArray = IntArray(TRANCHES), val freins: FloatArray = FloatArray(TRANCHES), val accels: FloatArray = FloatArray(TRANCHES))
    val tours = ArrayList<Tour>(); private var cours = IntArray(TRANCHES) { -1 }; private var coursBon = false
    private var cVit = IntArray(TRANCHES); private var cFrein = FloatArray(TRANCHES); private var cAccel = FloatArray(TRANCHES)
    /** Pneus pluie (7) ou intermédiaires (8 dans certains formats) : null tant qu'on ne sait pas. */
    val pneusPluie: Boolean? get() = if (pneus < 0) null else pneus == 7 || pneus == 8

    fun recu(b: ByteArray, n: Int, doigtFrein: Float, doigtAccel: Float) {
        if (n < ENTETE) return
        val d = ByteBuffer.wrap(b, 0, n).order(ByteOrder.LITTLE_ENDIAN); val format = d.getShort(0).toInt() and 0xFFFF
        if (format != 2024 && format != 2025) { formatInconnu++; return }
        messages++
        val voiture = b[27].toInt() and 0xFF; if (voiture > 21) return
        fun u8(i: Int) = b[i].toInt() and 0xFF
        when (u8(6)) {
            0 -> if (n >= ENTETE + 22 * 60) {
                fun f(c: Int, o: Int) = d.getFloat(ENTETE + c * 60 + o)
                fun dir(o: Int) = d.getShort(ENTETE + voiture * 60 + o) / 32767f
                val l = ArrayList<Pair<Float, Float>>(4); val x = f(voiture, 0); val y = f(voiture, 4); val z = f(voiture, 8)
                for (c in 0..21) { if (c == voiture) continue; val ox = f(c, 0); val oz = f(c, 8); if (ox == 0f && oz == 0f) continue
                    val dx = ox - x; val dz = oz - z; if (dx * dx + dz * dz < 400f && Math.abs(f(c, 4) - y) < 3f) l.add(Guetteur.place(dx, dz, dir(24), dir(28), dir(30), dir(34))) }
                voisines = l; numeroVoisines++
            }
            1 -> if (n >= ENTETE + 8) { session = u8(ENTETE + 6); circuit = b[ENTETE + 7].toInt(); meteo = u8(ENTETE); longueur = d.getShort(ENTETE + 4).toInt() and 0xFFFF }
            2 -> { val o = ENTETE + voiture * 57; if (n >= o + 57) { position = u8(o + 32); stand = u8(o + 34) != 0; noterTour(u8(o + 33), d.getInt(o).toLong() and 0xFFFFFFFFL, d.getInt(o + 4).toLong() and 0xFFFFFFFFL, d.getFloat(o + 20), u8(o + 37) != 0 || stand) } }
            6 -> { val o = ENTETE + voiture * 60; if (n >= o + 60) { vitesse = d.getShort(o).toInt() and 0xFFFF; accel = d.getFloat(o + 2); frein = d.getFloat(o + 10)
                direction = d.getFloat(o + 6); rapport = b[o + 15].toInt(); regime = d.getShort(o + 16).toInt() and 0xFFFF; drs = u8(o + 18) == 1; voyants = u8(o + 19)
                val i = (distance / 50f).toInt(); if (i in cVit.indices) { cVit[i] = vitesse; cFrein[i] = maxOf(cFrein[i], frein); cAccel[i] = maxOf(cAccel[i], accel) } } }
            7 -> { val o = ENTETE + voiture * 55; if (n >= o + 55) { antipatinage = u8(o); abs = u8(o + 1); pneus = u8(o + 26); essence = d.getFloat(o + 13); drapeau = b[o + 28].toInt() } }
            10 -> { val t = (n - ENTETE) / 22; val o = ENTETE + voiture * t; if (t in 42..46 && n >= o + 16) for (i in 0..3) usure[i] = d.getFloat(o + i * 4) }
            13 -> if (n >= ENTETE + 80) { fun g(i: Int) = Math.abs(d.getFloat(ENTETE + 64 + i * 4))
                noterRoues(maxOf(g(2), g(3)), maxOf(g(0), g(1)), doigtFrein, doigtAccel) }
        }
    }

    private fun noterRoues(avant: Float, arriere: Float, doigtFrein: Float, doigtAccel: Float) {
        if (avant.isNaN() || arriere.isNaN()) return
        if (frein > 0.1f && !freine) { freine = true; freinages++ } else if (frein < 0.03f) { freine = false; blocCompte = false }
        if (accel < 0.05f) patCompte = false
        if (frein > 0.15f && vitesse > 50) { glisseAvant = maxOf(glisseAvant, avant); suiteBloc = if (avant > BLOCAGE) suiteBloc + 1 else 0
            if (suiteBloc == 2 && !blocCompte) { blocCompte = true; bloqueA = System.currentTimeMillis(); if (blocages.size < 500) blocages.add(Faute(distance.toInt(), doigtFrein)) } } else suiteBloc = 0
        if (accel > 0.15f && frein < 0.03f && vitesse > 30) { glisseArriere = maxOf(glisseArriere, arriere); suitePat = if (arriere > PATINAGE) suitePat + 1 else 0
            if (suitePat == 2 && !patCompte) { patCompte = true; if (patinages.size < 500) patinages.add(Faute(distance.toInt(), doigtAccel)) } } else suitePat = 0
    }

    private fun noterTour(numero: Int, dernier: Long, actuel: Long, dist: Float, mauvais: Boolean) {
        if (numero != tour) {
            if (tour >= 0 && numero == tour + 1 && coursBon && dernier in 20_000L..400_000L && cours.count { it >= 0 } > 20 && tours.size < 80) tours.add(Tour(cours, dernier.toInt(), cVit, cFrein, cAccel))
            if (tour >= 0 && numero == tour + 1 && dernier > 0) { dernierTour = dernier.toInt(); compte++ }
            cVit = IntArray(TRANCHES); cFrein = FloatArray(TRANCHES); cAccel = FloatArray(TRANCHES)
            tour = numero; cours = IntArray(TRANCHES) { -1 }; coursBon = dist < 200f; distance = dist; chrono = actuel
        }
        if (mauvais || dist < distance - 100f || actuel < chrono) coursBon = false   // tour annulé, stand ou retour en arrière
        distance = dist; chrono = actuel
        val i = (dist / 50f).toInt(); if (dist >= 0f && i in cours.indices && cours[i] < 0) cours[i] = actuel.toInt()
    }

    /** Temps perdu en moyenne par tour face au meilleur tour, par morceaux de 200 m : (mètre, ms), les 3 pires (testée). */
    val meilleur: Tour? get() = tours.minByOrNull { it.total }
    /** Écart en direct avec le meilleur tour, en ms ; null s'il n'y en a pas (testée). */
    fun ecart(): Int? { val m = meilleur ?: return null; val x = distance / 50f; val i = x.toInt(); if (distance < 0f) return null; val a = m.temps.getOrNull(i) ?: return null; val b = m.temps.getOrNull(i + 1) ?: return null
        return if (a < 0 || b < 0) null else (chrono - (a + (b - a) * (x - i))).toInt() }
    fun pertes(recents: Int = 80): List<Pair<Int, Int>> {
        val best = tours.minByOrNull { it.total } ?: return emptyList(); val autres = tours.filter { it !== best }.takeLast(recents); if (autres.isEmpty()) return emptyList()
        fun morceau(t: Tour, k: Int): Int? { val a = t.temps.getOrNull(k * 4) ?: return null; val b = t.temps.getOrNull(k * 4 + 4) ?: return null; return if (a < 0 || b < 0) null else b - a }
        return (0 until TRANCHES / 4 - 1).mapNotNull { k -> val r = morceau(best, k) ?: return@mapNotNull null; val l = autres.mapNotNull { morceau(it, k) }; if (l.isEmpty()) null else k * 200 to l.average().toInt() - r }
            .filter { it.second >= 30 }.sortedByDescending { it.second }.take(3)
    }

    fun texte(): String {
        fun s(ms: Int) = "%d:%06.3f".format(java.util.Locale.FRANCE, ms / 60000, ms % 60000 / 1000.0)
        fun lieu(m: Int) = "vers ${m / 50 * 50} m"
        val l = ArrayList<String>()
        l.add("Circuit : ${CIRCUITS_F1.getOrNull(circuit) ?: if (circuit >= 0) "n° $circuit" else "inconnu"} · pneus ${when (pneusPluie) { true -> "de pluie"; false -> "secs"; null -> "inconnus" }} · ABS ${when (abs) { 0 -> "coupé"; 1 -> "allumé"; else -> "?" }}, antipatinage ${when (antipatinage) { 0 -> "coupé"; 1 -> "moyen"; 2 -> "complet"; else -> "?" }}")
        l.add("Tours complets : ${tours.size}" + (tours.minOfOrNull { it.total }?.let { ", meilleur ${s(it)}" } ?: ""))
        l.add("Roues bloquées : ${blocages.size} fois sur $freinages freinages" + (pire(blocages)?.let { ", surtout ${lieu(it)}" } ?: "") + " · roues qui patinent : ${patinages.size} fois" + (pire(patinages)?.let { ", surtout ${lieu(it)}" } ?: ""))
        for ((m, ms) in pertes()) { val b = blocages.count { it.metre in m - 100..m + 200 }; val p = patinages.count { it.metre in m - 50..m + 250 }
            l.add("Temps perdu ${lieu(m)} : ${"%.2f".format(java.util.Locale.FRANCE, ms / 1000.0)} s par tour" + (if (b > 0) ", $b blocage(s)" else "") + (if (p > 0) ", $p patinage(s)" else "")) }
        return l.joinToString("\n")
    }
    private fun pire(l: List<Faute>): Int? = l.groupBy { it.metre / 150 }.maxByOrNull { it.value.size }?.takeIf { it.value.size >= 2 }?.value?.map { it.metre }?.average()?.toInt()
    fun positions(l: List<Faute>): IntArray = IntArray(SurMesure.CASES).also { h -> for (f in l) if (f.doigt > 0.05f) h[(f.doigt * SurMesure.CASES).toInt().coerceIn(0, SurMesure.CASES - 1)]++ }
    companion object { const val TRANCHES = 160; const val BLOCAGE = 0.35f; const val PATINAGE = 0.35f; const val MIN_FAUTES = 6 }
}

internal object EcouteF1 {
    @Volatile var prise: DatagramSocket? = null
    var etude = EtudeF1(); var ingenieur = Ingenieur(); val guetteur = Guetteur(); var vues = 0; @Volatile var guette = true; @Volatile var erreur: String? = null; @Volatile var dernier = 0L
    var verrou: WifiManager.WifiLock? = null; var pneusVus: Boolean? = null; var enAttente = false; var sauveA = 0L
}

internal fun MainActivity.ecouteF1Voulue(): Boolean = getSharedPreferences("etat", Context.MODE_PRIVATE).getBoolean("ecouteF1", false) && JEUX_REGLAGE.any { it.id == "f1" && jeuReglageActif(it, 0) }

/** Ouvre ou ferme l'écoute selon le réglage et le jeu actif ; sans effet si rien ne change. */
@Suppress("DEPRECATION")
internal fun MainActivity.majEcouteF1() {
    val e = EcouteF1; val voulue = ecouteF1Voulue()
    if (!voulue) { e.prise?.let { e.prise = null; it.close(); garderBilanF1() }; try { e.verrou?.takeIf { it.isHeld }?.release() } catch (_: Throwable) { }; e.verrou = null; return }
    if (e.prise != null) return
    try {
        val pf = getSharedPreferences("etat", Context.MODE_PRIVATE); e.guette = pf.getBoolean("guetteurF1", true); e.guetteur.inverse = pf.getBoolean("guetteurInverse", false)
        val s = DatagramSocket(null).apply { reuseAddress = true; bind(InetSocketAddress(PORT_F1)) }; e.prise = s; e.erreur = null
        e.verrou = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "manetteconfig:f1").apply { setReferenceCounted(false); acquire() }
        Thread({
            val b = ByteArray(2048); val p = DatagramPacket(b, b.size)
            while (e.prise === s) try {
                p.length = b.size; s.receive(p); e.dernier = System.currentTimeMillis()
                val dire = synchronized(e) { e.etude.recu(b, p.length, gachetteVal[0], gachetteVal[1])
                    if (e.etude.numeroVoisines != e.vues) { e.vues = e.etude.numeroVoisines   // 4.5
                        val cri = if (!e.guette || e.etude.contreLaMontre || e.etude.stand) { e.guetteur.oublier(); null } else e.guetteur.voir(e.etude.voisines, e.etude.vitesse, e.dernier)
                        if (cri != null) main.post { crier(cri) } }
                    if (e.guetteur.gauche || e.guetteur.droite) null else e.ingenieur.suite(e.etude, e.dernier) }
                if (dire != null) main.post { direF1(dire) }   // 4.4
                val pluie = e.etude.pneusPluie
                if (pluie != null && pluie != e.pneusVus) { e.pneusVus = pluie; main.post { pneusChanges(pluie, 0) } }
                if (e.dernier - e.sauveA > 60_000L) { e.sauveA = e.dernier; main.post { garderBilanF1() } }
            } catch (_: Throwable) { if (e.prise === s) try { Thread.sleep(200) } catch (_: Throwable) { } }
        }, "telemetrie-f1").apply { isDaemon = true; start() }
        preparerVoix()   // 4.5
    } catch (t: Throwable) { e.erreur = "Écoute impossible : ${t.message ?: t.javaClass.simpleName}" }
}

private fun MainActivity.garderBilanF1() {
    val (n, t) = synchronized(EcouteF1) { EcouteF1.etude.messages to EcouteF1.etude.texte() }
    if (n > 200) getSharedPreferences("etat", Context.MODE_PRIVATE).edit().putString("bilanF1", "${heure()}\n$t").apply()
}

/** Les pneus ont changé : les courbes de pluie ou de sec partent dès que tout est lâché (au stand, en pause). */
private fun MainActivity.pneusChanges(pluie: Boolean, essai: Int) {
    if (essai == 0) { if (EcouteF1.enAttente) return; EcouteF1.enAttente = true }
    val g = JEUX_REGLAGE.first { it.id == "f1" }
    if (EcouteF1.pneusVus != pluie || EtatF1.pluie == pluie || !ecouteF1Voulue() || essai > 1500) { EcouteF1.enAttente = false; EcouteF1.pneusVus?.let { if (it != pluie && it != EtatF1.pluie && essai <= 1500) pneusChanges(it, 0) }; return }
    if (scuf.ready && scufActive == 0 && scufProfile == 0 && !jeuTousEnCours && !miroirActif() && auReposMiroir() && uneEcriturePossible()) {
        EcouteF1.enAttente = false; noterJournal("F1", "pneus ${if (pluie) "de pluie" else "secs"} vus par la télémétrie", "courbes changées", false); changerPluieF1(g, pluie); return
    }
    main.postDelayed({ pneusChanges(pluie, essai + 1) }, 200L)
}

internal fun adressesTelephone(): List<String> = try {
    NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }.flatMap { i -> i.inetAddresses.toList().filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }.map { it.hostAddress ?: "" } }.filter { it.isNotEmpty() }
} catch (_: Throwable) { emptyList() }

internal fun MainActivity.buildTelemetrie() {
    val p = getSharedPreferences("etat", Context.MODE_PRIVATE); val g = JEUX_REGLAGE.first { it.id == "f1" }; val on = p.getBoolean("ecouteF1", false); val e = EcouteF1
    content.addView(card(title("🏎️ Le jeu vous parle — F1 25"),
        body("Le jeu envoie ses données au téléphone par le Wi-Fi. L'appli voit tes pneus, tes roues qui bloquent ou patinent, et où tu perds du temps."),
        switchRow("Écouter F1 25", on) { c -> p.edit().putBoolean("ecouteF1", c).apply(); majEcouteF1(); rebuildKeepScroll() },
        body("Avec des pneus de pluie, les courbes de pluie se mettent seules dès que tu lâches tout : au stand ou en pause.")))
    if (!on) return
    content.addView(card(title("Dans le jeu, une seule fois"), body("Réglages, puis Télémétrie :\n• Télémétrie UDP : activée\n• Diffusion (broadcast) : désactivée\n• Adresse IP : ${adressesTelephone().firstOrNull() ?: "connecte le téléphone au Wi-Fi"}\n• Port : $PORT_F1\n• Fréquence : 60 Hz\n• Format : 2025\nLe téléphone et la PS5 doivent être sur le même réseau. Si l'adresse du téléphone change, remets-la dans le jeu.")))
    val (n, inconnu, t) = synchronized(e) { Triple(e.etude.messages, e.etude.formatInconnu, e.etude.texte()) }
    val etat = when { !jeuReglageActif(g, 0) -> "Active d'abord F1 dans « Mes jeux »."; e.erreur != null -> e.erreur!!; n > 0 && System.currentTimeMillis() - e.dernier < 3000 -> "✔ Le jeu parle à l'appli ($n messages)"; n > 0 -> "En pause : dernier message il y a ${(System.currentTimeMillis() - e.dernier) / 1000} s"
        inconnu > 0 -> "Le jeu parle, mais dans un autre format : choisis le format 2025 dans le jeu."; else -> "Rien reçu pour l'instant. Lance une session sur la piste." }
    content.addView(card(title("État"), body(etat), button("Actualiser") { majEcouteF1(); rebuildKeepScroll() }))
    vuesIngenieur()   // 4.4
    if (n > 200) {
        content.addView(card(title("Ma session"), texte(t, 14f, TEXT), button("Nouvelle session") { garderBilanF1(); synchronized(e) { e.etude = EtudeF1(); e.ingenieur = Ingenieur() }; e.pneusVus = null; rebuildKeepScroll() }))
        proposerPedale(e.etude, 2, "roues bloquées au freinage")?.let { content.addView(it) }; proposerPedale(e.etude, 3, "roues qui patinent")?.let { content.addView(it) }
    } else p.getString("bilanF1", null)?.let { content.addView(card(title("Dernière session"), texte(it, 14f, TEXT))) }
}

/** Courbe de pédale plus douce là où le doigt était quand la roue a bloqué ou patiné. */
private fun MainActivity.proposerPedale(etude: EtudeF1, element: Int, quoi: String): View? {
    val l = synchronized(EcouteF1) { (if (element == 2) etude.blocages else etude.patinages).toList() }; if (l.size < EtudeF1.MIN_FAUTES) return null
    val c = SurMesure.cibles("f1").firstOrNull { it.element == element } ?: return null
    val h = etude.positions(l); if (h.sum() < EtudeF1.MIN_FAUTES) return null
    val pts = SurMesure.courbe(h, c.courbe, c.fixe); if (pointsAcceptes("f1", c.cle.substringAfter(":")) == pts) return null
    return card(title("Proposition : ${c.nom}"), body("${l.size} fois des $quoi, le doigt vers ${SurMesure.position(h)} % de course. Cette courbe est plus facile à doser à cet endroit."),
        CourbeApercu(this).apply { this.pts = pointsPlaces(listOf(c.courbe), 0); lisse = false }, CourbeApercu(this).apply { this.pts = pts; couleur = CouleursSections.JEUX; lisse = false }, button("Mettre cette courbe") { choisirSurMesure(c, pts) })
}
