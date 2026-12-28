package com.vonmi.manetteconfig

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.UUID
import kotlin.random.Random

/*
 * Protocole de configuration SCUF Omega (retrouvé à partir d'une capture Bluetooth de l'appli officielle).
 *
 * Trame = [en-tête 2 octets] + COBS( charge utile + CRC16 ) + 0x00
 *  - en-tête app -> manette : 84 01 (poignée de main) ou 84 11 (commandes)
 *  - en-tête manette -> app : 30 02 / 30 12 (réponses) / 30 13 (flux d'entrées, ignoré)
 *  - CRC-16/CCITT-FALSE (poly 0x1021, init 0xFFFF) calculé sur en-tête + charge utile, stocké poids faible d'abord
 *  - charge utile d'une commande : [cmd][00][arguments...]
 *  - réponse : [cmd][00][statut 00 = OK][données...]
 */
object ScufProtocol {
    val HDR_HANDSHAKE = byteArrayOf(0x84.toByte(), 0x01)
    val HDR_CMD = byteArrayOf(0x84.toByte(), 0x11)

    fun crc16(data: ByteArray): Int {
        var c = 0xFFFF
        for (b in data) {
            c = c xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) { c = if ((c and 0x8000) != 0) ((c shl 1) xor 0x1021) and 0xFFFF else (c shl 1) and 0xFFFF }
        }
        return c
    }

    fun cobsEncode(data: ByteArray): ByteArray {
        val out = ArrayList<Byte>()
        var codeIdx = 0; out.add(0); var code = 1
        for (b in data) {
            if (b.toInt() == 0) {
                out[codeIdx] = code.toByte(); codeIdx = out.size; out.add(0); code = 1
            } else {
                out.add(b); code++
                if (code == 0xFF) { out[codeIdx] = code.toByte(); codeIdx = out.size; out.add(0); code = 1 }
            }
        }
        out[codeIdx] = code.toByte()
        return out.toByteArray()
    }

    fun cobsDecode(b: ByteArray): ByteArray {
        val out = ArrayList<Byte>()
        var i = 0
        while (i < b.size) {
            val c = b[i].toInt() and 0xFF
            if (c == 0) break
            for (j in i + 1 until minOf(i + c, b.size)) out.add(b[j])
            i += c
            if (c < 0xFF && i < b.size && b[i].toInt() != 0) out.add(0)
        }
        return out.toByteArray()
    }

    fun frame(header: ByteArray, payload: ByteArray): ByteArray {
        val c = crc16(header + payload)
        return header + cobsEncode(payload + byteArrayOf((c and 0xFF).toByte(), (c shr 8).toByte())) + byteArrayOf(0)
    }

    /** Retourne (en-tête, charge utile) si la trame est valide, sinon null. */
    fun parse(raw: ByteArray): Pair<ByteArray, ByteArray>? {
        if (raw.size < 5) return null
        val header = raw.copyOfRange(0, 2)
        val dec = cobsDecode(raw.copyOfRange(2, raw.size))
        if (dec.size < 2) return null
        val payload = dec.copyOfRange(0, dec.size - 2)
        val crc = (dec[dec.size - 2].toInt() and 0xFF) or ((dec[dec.size - 1].toInt() and 0xFF) shl 8)
        if (crc16(header + payload) != crc) return null
        return header to payload
    }

    fun cmd(code: Int, vararg args: Int): ByteArray =
        byteArrayOf(code.toByte(), 0) + ByteArray(args.size) { args[it].toByte() }

    fun handshake(): ByteArray = frame(HDR_HANDSHAKE, byteArrayOf(0, 0) + Random.nextBytes(4))

    // Commandes connues
    const val KEEPALIVE = 0x02
    const val ACTIVE_PROFILE = 0x0D
    /** Change le profil actif de la manette : un seul argument, le numéro du profil (0 à 2). Code relevé dans l'appli officielle (journal Bluetooth du 17/12/2026) : la manette répond « OK » et la lecture 0x0D confirme. */
    const val WRITE_ACTIVE_PROFILE = 0x0E
    /** Éclairage d'un profil : lecture 0x0F (profil, 1, 0) et écriture 0x10. Codes et formats relevés dans le journal Bluetooth de l'appli officielle du 18/12/2026 (voir Eclairage.kt). */
    const val READ_LIGHTING = 0x0F
    const val WRITE_LIGHTING = 0x10
    const val BATTERY = 0x1D
    const val READ_REMAP = 0x19
    const val WRITE_REMAP = 0x1A
    const val DEVICE_INFO = 0x0B
    const val READ_POLLING = 0x20
    const val WRITE_POLLING = 0x21
    /** Directions opposées sur la croix : réglage global, 0 = Neutre … 4. */
    const val READ_SOCD = 0x56
    const val WRITE_SOCD = 0x57
    val POLLING_HZ = listOf(125, 250, 500, 1000)

    /** Commandes de lecture par profil et par côté (0 = gauche, 1 = droite). */
    val SIDE_READS = listOf(0x63, 0x65, 0x11, 0x13, 0x15, 0x17)

    /** Lectures envoyées par l'appli : elles ne changent rien dans la manette (0x2A, 0x2C et 0x2E : flux en direct des sticks et des gâchettes). */
    val LECTURES_CONNUES: Set<Int> = setOf(KEEPALIVE, BATTERY, DEVICE_INFO, ACTIVE_PROFILE, READ_REMAP, READ_POLLING, READ_SOCD, READ_LIGHTING, 0x2A, 0x2C, 0x2E) + SIDE_READS

    /**
     * Les seules écritures permises : le code de lecture + 1 pour chaque bloc par profil et par côté (courbes, zones, réglages avancés),
     * la table d'assignation, le taux de réponse, le changement de profil actif et l'éclairage. Tout autre code est refusé : on n'envoie jamais un code inconnu à la manette.
     */
    val ECRITURES_CONNUES: Set<Int> = SIDE_READS.map { it + 1 }.toSet() + WRITE_REMAP + WRITE_POLLING + WRITE_ACTIVE_PROFILE + WRITE_LIGHTING

    /** Écritures de courbes (stick 0x64, gâchette 0x66) : leur format est contrôlé en plus du code. */
    val ECRITURES_COURBE: Set<Int> = setOf(0x63 + 1, 0x65 + 1)

    /**
     * Format d'une courbe écrite : profil 0 à 2, côté 0 ou 1, 11 points exactement et longueur exacte,
     * entrées de 0 à 100 qui ne reculent jamais, sorties de 0 à 100. Null si tout est en règle.
     */
    fun refusCourbe(charge: ByteArray): String? {
        if (charge.size < 5) return "courbe trop courte"
        val profil = charge[2].toInt() and 0xFF
        val cote = charge[3].toInt() and 0xFF
        val n = charge[4].toInt() and 0xFF
        if (profil > 2 || cote > 1) return "courbe : profil ou côté hors limites"
        if (n != 11) return "courbe : $n points au lieu de 11"
        if (charge.size != 5 + 2 * n) return "courbe : longueur inattendue"
        var xPrecedent = 0
        for (i in 0 until n) {
            val x = charge[5 + 2 * i].toInt() and 0xFF
            val y = charge[6 + 2 * i].toInt() and 0xFF
            if (x > 100 || y > 100) return "courbe : point hors de 0 à 100 %"
            if (x < xPrecedent) return "courbe : entrées qui reculent"
            xPrecedent = x
        }
        return null
    }

    /** Changement de profil actif : le code, 0, puis un seul octet : le profil 0, 1 ou 2. Null si tout est en règle. */
    fun refusProfilActif(charge: ByteArray): String? {
        if (charge.size != 3) return "profil actif : longueur inattendue"
        if ((charge[2].toInt() and 0xFF) > 2) return "profil actif : profil hors de 0 à 2"
        return null
    }

    /**
     * Écriture d'éclairage : 0x10, 0, profil 0 à 2, 0, puis l'effet et ses réglages tels que l'appli officielle les envoie, jamais autrement :
     * « aucun » (0) seul ; sinon les réglages exacts de l'effet suivis de la fin de trame 0x0B, 0 à 10. Null si tout est en règle.
     */
    fun refusEclairage(charge: ByteArray): String? {
        if (charge.size < 5) return "éclairage : trame trop courte"
        val v = IntArray(charge.size) { charge[it].toInt() and 0xFF }
        if (v[1] != 0) return "éclairage : octet réservé inattendu"
        if (v[2] > 2) return "éclairage : profil hors de 0 à 2"
        if (v[3] != 0) return "éclairage : octet réservé inattendu"
        val effet = v[4]
        if (effet == Eclairages.AUCUN) return if (v.size == 5) null else "éclairage : « aucun » ne porte aucun réglage"
        if (effet > Eclairages.HORIZON) return "éclairage : effet inconnu"
        val finDeTrame = Eclairages.QUEUE.size
        if (v.size < 5 + finDeTrame) return "éclairage : fin de trame manquante"
        if (!v.copyOfRange(v.size - finDeTrame, v.size).contentEquals(Eclairages.QUEUE)) return "éclairage : fin de trame inattendue"
        val r = v.copyOfRange(5, v.size - finDeTrame)
        val bon = when (effet) {
            Eclairages.STATIQUE -> r.size == 3
            Eclairages.SPECTRE, Eclairages.ARC_EN_CIEL -> r.size == 1 && r[0] <= 2
            Eclairages.IMPULSION -> r.size == 2 && r[0] <= 2 && r[1] == 0
            Eclairages.CHANGEMENT -> (r.size == 2 && r[0] <= 2 && r[1] == 0) || (r.size == 8 && r[0] <= 2 && r[1] == 2)
            else -> r.size == 2 && r[0] <= 2 && r[1] <= 1
        }
        return if (bon) null else "éclairage : réglages de l'effet $effet hors de ceux de l'appli officielle"
    }

    /** Null si la trame peut partir ; sinon la raison du refus. Le code est contrôlé ; pour les courbes, le changement de profil et l'éclairage, le format l'est aussi. */
    fun refus(frame: ByteArray): String? {
        val (entete, charge) = parse(frame) ?: return "trame illisible"
        if (entete.contentEquals(HDR_HANDSHAKE)) return if (charge.size == 6 && charge[0].toInt() == 0 && charge[1].toInt() == 0) null else "poignée de main inattendue"
        if (!entete.contentEquals(HDR_CMD)) return "en-tête inconnu"
        if (charge.size < 2) return "commande vide"
        val code = charge[0].toInt() and 0xFF
        if (code !in LECTURES_CONNUES && code !in ECRITURES_CONNUES) return "code 0x%02X inconnu".format(code)
        return when {
            code in ECRITURES_COURBE -> refusCourbe(charge)
            code == WRITE_ACTIVE_PROFILE -> refusProfilActif(charge)
            code == WRITE_LIGHTING -> refusEclairage(charge)
            else -> null
        }
    }

    fun read(code: Int, vararg args: Int) = frame(HDR_CMD, cmd(code, *args))

    fun readRemap(profile: Int) = frame(HDR_CMD, cmd(READ_REMAP, profile, 0))

    /** Assigne l'entrée [input] (palette, SAX, touche G…) à la sortie [output] dans le profil [profile] (0 à 2). */
    fun writeRemap(profile: Int, input: Int, output: Int) =
        frame(HDR_CMD, cmd(WRITE_REMAP, profile, 0x03, 0x00, 0x01, 0x03, 0x00, input, 0x01, output))

    /** Entrées assignées à une touche de clavier : [touche, modif1, modif2, modif3] (codes USB HID). */
    val clavier = mutableMapOf<Int, List<Int>>()

    /** ESSAI : désactive une entrée (format supposé : entrée + « 0 »). */
    fun writeRemapOff(profile: Int, input: Int) =
        frame(HDR_CMD, cmd(WRITE_REMAP, profile, 0x02, 0x00, 0x01, 0x02, 0x00, input, 0x00))

    /** ESSAI : écrit une entrée avec un contenu libre après l'entrée (la longueur suit). */
    fun writeRemapBrut(profile: Int, input: Int, vararg corps: Int): ByteArray {
        val n = 1 + corps.size
        return frame(HDR_CMD, cmd(WRITE_REMAP, profile, n, 0x00, 0x01, n, 0x00, input, *corps))
    }

    /** Lit la table d'assignation : liste (entrée, sortie ou null si désactivée). */
    fun parseRemap(p: ByteArray): List<Pair<Int, Int?>>? {
        if (p.size < 9 || p[0].toInt() != READ_REMAP || p[2].toInt() != 0) return null
        clavier.clear()
        var i = 8
        val count = p[i].toInt() and 0xFF; i++
        val list = mutableListOf<Pair<Int, Int?>>()
        repeat(count) {
            if (i >= p.size) return list
            val input = p[i].toInt() and 0xFF
            val enabled = p.getOrNull(i + 1)?.toInt() ?: return list
            when (enabled) {
                1 -> {
                    val out = p.getOrNull(i + 2)?.toInt()?.and(0xFF) ?: return list
                    list.add(input to out); i += 3
                }
                2 -> {
                    if (i + 5 >= p.size) return list
                    clavier[input] = (2..5).map { p[i + it].toInt() and 0xFF }
                    list.add(input to null); i += 6
                }
                else -> { list.add(input to null); i += 2 }
            }
        }
        return list
    }

    fun hex(b: ByteArray) = b.joinToString(" ") { String.format("%02x", it.toInt() and 0xFF) }
}

@SuppressLint("MissingPermission")
/** 3.509 : mesures de la liaison, gardées pendant toute la vie de l'appli. */
object MesuresLiaison {
    var tramesRapide = 0; var msRapide = 0L; var tramesEquilibre = 0; var msEquilibre = 0L; var tramesSansReponse = 0; var msSansReponse = 0L
}

/** Le paquet groupé tient-il dans un seul envoi ? (fonction pure, testée) 3 octets sont pris par le Bluetooth. */
internal fun tientDansPaquet(tailles: List<Int>, mtu: Int): Boolean = tailles.sum() <= mtu - 3

class ScufBle(private val ctx: Context, var listener: Listener?) {

    interface Listener {
        fun onLog(line: String)
        fun onState(state: String)
        /** [request] = commande envoyée à laquelle cette réponse correspond (cmd, 00, arguments). */
        fun onPayload(payload: ByteArray, request: ByteArray?)
        /** Flux en direct (sticks : type 08, gâchettes : type 07). */
        fun onStream(payload: ByteArray) {}
        /** Informations standard de la manette (service Device Information : fabricant, modèle, matériel, firmware, logiciel), lues sans rien écrire. */
        fun onInfos(infos: Map<String, String>) {}
    }

    private val main: Handler = FilSur()   // 6.0
    /*
     * 3.517 : file d'envoi sur un fil à elle. Les envois Bluetooth (file, trame suivante après l'accusé) ne passent plus par le fil principal
     * de l'appli : un calcul ou l'écran ne retardent plus une trame. Choisi au lancement de l'appli (interrupteur « Fil d'envoi séparé »).
     */
    private val bleFil: Handler by lazy { val t = android.os.HandlerThread("envoi-manette", android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY); t.start(); Handler(t.looper) }
    var filDedie = true
    private val fileH: Handler get() = if (filDedie) bleFil else main
    @Volatile private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    private val queue = ArrayDeque<ByteArray>()
    @Volatile private var busy = false
    private val rxBuffer = ArrayList<Byte>()
    private val awaiting = ArrayList<ByteArray>()
    var ready = false
        private set

    // Lecture des informations standard (firmware…) : une lecture à la fois, jamais pendant une écriture, et les écritures attendent la fin d'une lecture
    private val aLire = ArrayDeque<Pair<String, BluetoothGattCharacteristic>>()
    private val infos = LinkedHashMap<String, String>()
    @Volatile private var lectureEnCours = false
    private var lectureNo = 0
    private fun uuid16(n: String) = UUID.fromString("0000$n-0000-1000-8000-00805f9b34fb")
    private val nomsInfos = listOf("2a29" to "Fabricant", "2a24" to "Modèle", "2a27" to "Matériel", "2a26" to "Firmware", "2a28" to "Logiciel")

    private val keepAlive = object : Runnable {
        override fun run() {
            if (ready) send(ScufProtocol.frame(ScufProtocol.HDR_CMD, ScufProtocol.cmd(ScufProtocol.KEEPALIVE)))
            main.postDelayed(this, 60_000)
        }
    }

    /** Vrai quand l'appli veut savoir si le profil change sur la manette (notification de profil). */
    var suivreProfil = false

    /**
     * Lecture seule du profil actif (code 0x0D), aucune écriture dans la manette. 3.445 : toutes les 2 s quand rien n'attend ; si la file est occupée
     * (changements automatiques en continu), la lecture passe quand même dans la file au bout de 4 s, pour que le profil suivi ne reste jamais en retard.
     */
    private var dernierSuiviProfil = 0L
    /** 3.516 : vrai quand les deux sticks sont au repos depuis 1 s (fourni par l'appli). */
    var sticksAuRepos: () -> Boolean = { true }
    /** 3.526 : un miroir occupe un profil : le profil actif est relu au plus toutes les 4 s, même en jeu. */
    var miroirPresent = false
    private val suiviProfil = object : Runnable {
        override fun run() {
            val maintenant = System.currentTimeMillis()
            // 3.516 : en jeu (un stick bougé depuis moins d'1 s), la lecture attend que les sticks se reposent, au plus 10 s
            val repos = sticksAuRepos()
            if (ready && suivreProfil && !lectureEnCours && ((inactif() && repos) || maintenant - dernierSuiviProfil >= (if (repos || miroirPresent) 4_000 else 10_000))) {
                dernierSuiviProfil = maintenant
                send(ScufProtocol.frame(ScufProtocol.HDR_CMD, ScufProtocol.cmd(ScufProtocol.ACTIVE_PROFILE)))
            }
            main.postDelayed(this, 2_000)
        }
    }

    private fun log(s: String) = main.post { listener?.onLog(s) }
    private fun state(s: String) = main.post { listener?.onState(s) }

    private var lastDevice: BluetoothDevice? = null
    private var userClosed = false
    private var retries = 0
    private var veilleDepuis = 0L
    @Volatile var veilleuses = 0; private set
    /** 20.1 : les 24 essais ont échoué, la porte veilleuse attend la manette. */
    val enVeille: Boolean get() = !userClosed && dejaPrete && !ready && retries > Reprise.MAX && Reprise.veille(android.os.SystemClock.elapsedRealtime() - veilleDepuis)
    /** 20.0 : liaisons coupées en cours de route, et temps pour revenir. */
    @Volatile var coupures = 0; private set
    @Volatile var retourMs = 0L; private set
    private var coupeeA = 0L
    /** 6.0 : déjà connectée depuis le dernier choix : une coupure est alors reprise sans arrêter le suivi. */
    private var dejaPrete = false
    val enReprise: Boolean get() = !userClosed && dejaPrete && !ready && retries in 1..Reprise.MAX
    private var bloques = 0; private var echecs = 0

    /** Liaison perdue ou bloquée : tout est vidé, puis nouvel essai. Toujours sur le fil principal. */
    private fun reprendre(raison: String) {
        if (ready && !userClosed) { coupures++; coupeeA = android.os.SystemClock.elapsedRealtime() }
        ready = false; lectureEnCours = false; aLire.clear()
        main.removeCallbacks(keepAlive); main.removeCallbacks(suiviProfil); lienRapideRaz()
        try { gatt?.disconnect() } catch (_: Throwable) { }; try { gatt?.close() } catch (_: Throwable) { }; gatt = null
        synchronized(awaiting) { awaiting.clear() }
        fileH.post { bloques = 0; echecs = 0; queue.clear(); busy = false; enCours = null; sansRep.clear(); suivis.clear(); prioritaires.clear(); groupes.clear() }
        val dev = lastDevice
        if (userClosed || dev == null) { state("Non connectée"); return }
        if (!Reprise.encore(retries)) {   // 20.1 : la porte veilleuse : le Bluetooth du téléphone attend la manette, sans essais répétés
            val deja = retries > Reprise.MAX; retries = Reprise.MAX + 1
            if (veilleDepuis == 0L) { veilleDepuis = android.os.SystemClock.elapsedRealtime(); main.postDelayed({ if (!userClosed && !ready && retries > Reprise.MAX) state(TEXTE_VEILLE) }, Reprise.VEILLE_MS + 1_000L) }
            state(TEXTE_VEILLE)
            main.postDelayed({ if (!userClosed && !ready && gatt == null && retries > Reprise.MAX) open(dev, true) }, Reprise.delaiVeille(deja)); return }
        retries++; val n = retries
        state("Connexion perdue ($raison), nouvelle tentative $n sur ${Reprise.MAX}…")
        main.postDelayed({ if (!userClosed && !ready && gatt == null && retries == n) open(dev) }, Reprise.delai(n))
    }

    fun connect(device: BluetoothDevice) {
        disconnect()
        lastDevice = device; userClosed = false; retries = 0; dejaPrete = false; coupeeA = 0L; veilleDepuis = 0L
        open(device)
    }

    private fun open(device: BluetoothDevice, veilleuse: Boolean = false) {
        if (!veilleuse) state("Connexion à ${device.name ?: device.address}…")
        val g = try { device.connectGatt(ctx, veilleuse, callback, BluetoothDevice.TRANSPORT_LE) } catch (e: Exception) { log("Connexion refusée par Android : ${e.message}"); null }
        gatt = g
        if (g == null) main.post { reprendre("Bluetooth indisponible") }
    }

    fun disconnect() {
        userClosed = true
        ready = false
        lectureEnCours = false; aLire.clear()
        main.removeCallbacks(keepAlive)
        main.removeCallbacks(suiviProfil)
        lienRapideRaz()
        gatt?.disconnect(); gatt?.close(); gatt = null
        fileH.post { queue.clear(); busy = false; enCours = null; sansRep.clear(); suivis.clear(); prioritaires.clear(); groupes.clear() }
        synchronized(awaiting) { awaiting.clear() }
    }

    /** 3.511 : trames qui attendent ou partent (pour mesurer ce qui passe devant un coup). */
    fun enAttente(): Int = queue.size + (if (busy) 1 else 0)

    /** Vrai quand plus rien n'attend d'être écrit dans la manette : le changement précédent est fini. */
    fun inactif(): Boolean = !busy && queue.isEmpty()

    // Lien rapide pendant les envois en série : priorité haute demandée à Android, remise en équilibré 2 s après le dernier envoi.
    // Rien n'est écrit dans la manette : seul le rythme des échanges Bluetooth change, et la manette peut le refuser.
    var lienRapideActif = false
        private set

    private val retourEquilibre = Runnable {
        lienRapideActif = false
        demanderPriorite(BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
    }

    /*
     * 3.571 : mode radio double débit (« 2M »), facultatif en Bluetooth 5 : demandé seulement au banc d'essai, puis à la connexion si le banc l'a gardé.
     * Rien n'est écrit dans la manette ; elle ou le téléphone peuvent refuser (phyActuel reste alors à 1).
     */
    @Volatile var phyActuel = 0
        private set
    /** Mode choisi d'eux-mêmes par le téléphone et la manette (0 = pas encore lu) : s'il est déjà à 2, il n'y a rien à demander. */
    @Volatile var phyInitial = 0
        private set
    private var phyDemande = false
    var garder2M = false
    fun demanderPhy(double: Boolean) {
        if (Build.VERSION.SDK_INT < 26 || phyInitial == 2 || (!double && !phyDemande)) return
        phyDemande = true
        val m = if (double) BluetoothDevice.PHY_LE_2M_MASK else BluetoothDevice.PHY_LE_1M_MASK
        try { gatt?.setPreferredPhy(m, m, BluetoothDevice.PHY_OPTION_NO_PREFERRED) } catch (_: Throwable) { }
    }

    private fun demanderPriorite(priorite: Int) {
        try { gatt?.requestConnectionPriority(priorite) } catch (_: Throwable) { }
    }

    /** Demande le lien rapide (priorité haute) et arme son retour en équilibré 2 s plus tard ; chaque nouvel appel repousse ce retour. */
    fun lienRapide() {
        if (!lienRapideActif) { lienRapideActif = true; demanderPriorite(BluetoothGatt.CONNECTION_PRIORITY_HIGH) }
        main.removeCallbacks(retourEquilibre)
        main.postDelayed(retourEquilibre, maxOf(2000L, garderJusqua - android.os.SystemClock.uptimeMillis()))
    }

    /** 3.506 : garde le lien rapide pendant « ms » (coups rapides fréquents). */
    private var garderJusqua = 0L
    fun garderLienRapide(ms: Long) {
        garderJusqua = finMaintienLien(garderJusqua, android.os.SystemClock.uptimeMillis(), ms)   // 3.568
        lienRapide()
    }

    /** 3.517 : lien équilibré tout de suite (banc d'essai). */
    fun lienEquilibre() { garderJusqua = 0L; main.removeCallbacks(retourEquilibre); main.post(retourEquilibre) }

    private fun lienRapideRaz() {
        main.removeCallbacks(retourEquilibre)
        lienRapideActif = false
        lotTrames = 0; lotMs = 0L
    }

    // Mesure du temps de chaque envoi (écriture avec réponse) : écrite dans le journal à la fin de chaque série, pour voir si le lien rapide change quelque chose
    private var debutTrame = 0L
    private var lotTrames = 0
    private var lotMs = 0L

    /** Envois mesurés depuis le dernier effacement du journal : nombre et durée totale, lien rapide ou équilibré. */
    // 3.509 : compteurs gardés hors de la liaison (ils survivaient mal quand l'écran de l'appli était recréé)
    var tramesRapide by MesuresLiaison::tramesRapide
    var msRapide by MesuresLiaison::msRapide
    var tramesEquilibre by MesuresLiaison::tramesEquilibre
    var msEquilibre by MesuresLiaison::msEquilibre
    fun effacerMesures() { tramesRapide = 0; msRapide = 0L; tramesEquilibre = 0; msEquilibre = 0L; tramesSansReponse = 0; msSansReponse = 0L }

    private fun mesurerTrame() {
        if (debutTrame > 0L) {
            val ms = android.os.SystemClock.elapsedRealtime() - debutTrame
            lotTrames++; lotMs += ms
            // 3.498 : cumul pour le journal exporté, selon la priorité du lien
            if (enCoursSansRep) { tramesSansReponse++; msSansReponse += ms }
            else if (lienRapideActif) { tramesRapide++; msRapide += ms } else { tramesEquilibre++; msEquilibre += ms }
        }
        if (queue.isEmpty()) {
            if (lotTrames >= 4) log("Envois : $lotTrames trames, ${lotMs / lotTrames} ms par trame en moyenne (${if (lienRapideActif) "priorité haute demandée" else "priorité équilibrée"})")
            lotTrames = 0; lotMs = 0L
        }
    }

    /*
     * 3.508 : écriture sans réponse (gestes anticipés) : la trame part sans attendre l'accusé de la manette, si l'écriture le permet.
     * Trame suivie : on prévient l'appli quand elle est partie (mesure de l'arrivée du coup anticipé par rapport au pic du geste).
     */
    private val sansRep = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<ByteArray, Boolean>())
    private val suivis = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<ByteArray, Boolean>())
    private val prioritaires = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<ByteArray, Boolean>())
    /** 3.516 : écritures périmées retirées de la file (une plus récente du même bloc est arrivée). */
    var tramesRetirees = 0
    /** Bloc visé par une trame d'écriture (code, profil, côté) ; null pour une lecture ou une autre commande. */
    private fun cleBloc(f: ByteArray): String? {
        val p = ScufProtocol.parse(f)?.second ?: return null
        if (p.size == 3 && (p[0].toInt() and 0xFF) == ScufProtocol.WRITE_ACTIVE_PROFILE) return "profil"   // 19.9 : un changement de profil dépassé ne part plus
        if (p.size < 4) return null
        val c = p[0].toInt() and 0xFF
        return if ((c - 1) in ScufProtocol.SIDE_READS) "$c:${p[2]}:${p[3]}" else null
    }
    private var enCours: ByteArray? = null
    /** 19.9 : mode stable : chaque écriture attend la réponse, et un même réglage n'est pas réécrit trop vite. */
    @Volatile var stable = false
    private val derniers = HashMap<String, Long>()
    /** 19.9 : écritures refusées par le Bluetooth : avant, elles passaient pour réussies. */
    private var enCoursPaquet: List<ByteArray>? = null; private var enCoursLibre = false; private var rateDe: ByteArray? = null; private var rateFois = 0
    @Volatile var ecrituresRefaites = 0; private set
    @Volatile var ecrituresAbandonnees = 0; private set
    private var enCoursSansRep = false
    var surSuiviParti: (() -> Unit)? = null
    var surSuiviDebut: (() -> Unit)? = null
    var tramesSansReponse by MesuresLiaison::tramesSansReponse
    var msSansReponse by MesuresLiaison::msSansReponse
    /** Vrai si la caractéristique d'écriture accepte l'écriture sans réponse. */
    fun sansReponsePossible(): Boolean = writeChar?.let { (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0 } == true

    fun send(trame: ByteArray, sansReponse: Boolean = false, suivi: Boolean = false, enTete: Boolean = false) {
        val frame = trame
        // Dernier garde-fou : aucune trame ne part si son code n'est pas dans les listes connues
        val raison = ScufProtocol.refus(frame)
        if (raison != null) { log("⛔ envoi refusé : $raison"); return }
        fileH.post {
            // 3.516 : une écriture plus ancienne du même bloc qui attend encore est retirée (sinon elle partirait après et écraserait la nouvelle)
            var remplacePrioritaire = false
            cleBloc(frame)?.let { if (retirerBloc(it)) remplacePrioritaire = true }
            // 3.519 : la trame qui remplace une trame prioritaire (geste) garde sa place devant
            val enTete = enTete || remplacePrioritaire
            if (sansReponse && !stable) sansRep.add(frame)
            if (suivi) suivis.add(frame)
            // 3.510 : les gestes anticipés passent devant tout ce qui attend (relectures, autres changements)
            // 3.516 : dans l'ordre où ils sont demandés (la courbe, calculée la première, part la première)
            if (enTete) { var i = 0; while (i < queue.size && queue[i] in prioritaires) i++; queue.add(i, frame); prioritaires.add(frame) } else queue.addLast(frame)
            pump()
        }
    }

    /*
     * 3.571 : plusieurs trames connues dans un seul paquet Bluetooth (elles finissent toutes par 0 : la manette peut les séparer si elle lit un flux).
     * Chaque trame passe par le même contrôle qu'un envoi normal. Faux si le paquet ne tient pas : l'appelant envoie alors les trames une par une.
     */
    @Volatile private var mtuActuel = 23
    /** 3.578 : octets utiles d'un paquet Bluetooth. */
    fun placePaquet(): Int = mtuActuel - 3
    private val groupes = java.util.IdentityHashMap<ByteArray, List<ByteArray>>()

    fun sendGroupe(demandees: List<ByteArray>, suivi: Boolean = false, enTete: Boolean = false): Boolean {
        val trames = demandees
        if (stable || trames.size < 2 || !sansReponsePossible() || !tientDansPaquet(trames.map { it.size }, mtuActuel)) return false
        if (trames.any { ScufProtocol.refus(it) != null }) return false
        fileH.post {
            var devant = enTete
            for (f in trames) cleBloc(f)?.let { if (retirerBloc(it)) devant = true }
            val paquet = concat(trames)
            groupes[paquet] = trames; sansRep.add(paquet)
            if (suivi) suivis.add(paquet)
            if (devant) { var i = 0; while (i < queue.size && queue[i] in prioritaires) i++; queue.add(i, paquet); prioritaires.add(paquet) } else queue.addLast(paquet)
            pump()
        }
        return true
    }

    private fun concat(l: List<ByteArray>): ByteArray { var r = ByteArray(0); for (f in l) r += f; return r }

    /** Retire de la file l'écriture en attente de ce bloc (seule, ou dans un paquet : les autres trames du paquet restent). Vrai si elle était prioritaire. */
    private fun retirerBloc(k: String): Boolean {
        var prio = false; var i = 0
        while (i < queue.size) {
            val f = queue[i]; val g = groupes[f]
            if (if (g != null) g.none { cleBloc(it) == k } else cleBloc(f) != k) { i++; continue }
            tramesRetirees++
            val reste = g?.filter { cleBloc(it) != k } ?: emptyList()
            val etaitSuivi = suivis.remove(f); val etaitPrio = prioritaires.remove(f); sansRep.remove(f); groupes.remove(f)
            if (etaitPrio) prio = true
            if (reste.isEmpty()) { queue.removeAt(i); continue }
            val n = if (reste.size == 1) reste[0] else concat(reste)
            if (reste.size > 1) groupes[n] = reste
            sansRep.add(n); if (etaitSuivi) suivis.add(n); if (etaitPrio) prioritaires.add(n)
            queue[i] = n; i++
        }
        return prio
    }

    /** Lit le fabricant, le modèle, le matériel, le firmware et le logiciel par le service standard Device Information : lecture seule, aucune écriture dans la manette. */
    fun lireInfos() {
        main.post {
            if (!ready || gatt == null) return@post
            aLire.clear(); infos.clear()
            val s = gatt?.getService(uuid16("180a"))
            if (s != null) for ((id, nom) in nomsInfos) {
                val c = s.getCharacteristic(uuid16(id)) ?: continue
                if ((c.properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0) aLire.addLast(nom to c)
            }
            infoSuivante()
        }
    }

    private fun infoSuivante() {
        if (lectureEnCours) return
        val g = gatt
        if (g == null) { aLire.clear(); return }
        val prochain = aLire.firstOrNull()
        if (prochain == null) { listener?.onInfos(LinkedHashMap(infos)); return }
        if (busy) { main.postDelayed({ infoSuivante() }, 300); return }
        lectureEnCours = true
        val no = ++lectureNo
        val ok = try { g.readCharacteristic(prochain.second) } catch (_: Throwable) { false }
        if (!ok) { lectureEnCours = false; aLire.removeFirstOrNull(); pump(); main.post { infoSuivante() }; return }
        main.postDelayed({
            if (lectureEnCours && no == lectureNo) { lectureEnCours = false; aLire.removeFirstOrNull(); log("Lecture d'info sans réponse"); pump(); infoSuivante() }
        }, 3000)
    }

    private fun infoLue(c: BluetoothGattCharacteristic, valeur: ByteArray?, status: Int) {
        main.post {
            if (!lectureEnCours) return@post
            lectureEnCours = false
            val prochain = aLire.removeFirstOrNull()
            if (status == BluetoothGatt.GATT_SUCCESS && valeur != null && prochain != null && prochain.second.uuid == c.uuid) {
                val t = String(valeur, Charsets.UTF_8).trim { it.code <= 32 }
                if (t.isNotEmpty()) { infos[prochain.first] = t; log("Info ${prochain.first} : $t") }
            }
            pump()
            infoSuivante()
        }
    }

    private fun pump() { val h = fileH; if (Looper.myLooper() == h.looper) pumpIci() else h.post { pumpIci() } }
    private fun pumpIci() {
        if (busy || lectureEnCours) return
        val g = gatt ?: return
        val c = writeChar ?: return
        val tete = queue.firstOrNull() ?: return
        if (stable) cleBloc(tete)?.let { k -> val t = android.os.SystemClock.uptimeMillis(); val reste = ModeStable.attente(true, derniers[k], t)
            if (reste > 0L) { fileH.postDelayed({ pumpIci() }, reste); return }; derniers[k] = t }
        val f = queue.removeFirst()
        prioritaires.remove(f)
        // Série d'au moins 4 trames (activation d'un jeu, lecture complète) : lien rapide ; un changement isolé (2 trames) ou la lecture du profil toutes les 10 s n'en demandent pas
        if (queue.size >= 3) lienRapide()
        busy = true
        debutTrame = android.os.SystemClock.elapsedRealtime()
        val paquet = groupes.remove(f); val demandes = (paquet ?: listOf(f)).mapNotNull { ScufProtocol.parse(it)?.second }
        synchronized(awaiting) { for (d in demandes) { awaiting.add(d); if (awaiting.size > 50) awaiting.removeAt(0) } }
        log("→ " + describe(f))
        enCours = f; enCoursPaquet = paquet
        if (f in suivis) surSuiviDebut?.invoke()
        val libre = sansRep.remove(f); enCoursLibre = libre; enCoursSansRep = libre && (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
        val type = if (enCoursSansRep) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        val ok = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, f, type) == 0
        } else {
            @Suppress("DEPRECATION")
            c.writeType = type
            @Suppress("DEPRECATION")
            c.value = f
            @Suppress("DEPRECATION")
            g.writeCharacteristic(c)
        }
        // 6.0 : Android occupé : la trame était perdue, et la réponse suivante était prise pour la sienne. Elle est remise en tête et refaite.
        if (!ok) {
            synchronized(awaiting) { for (d in demandes) { val k = awaiting.indexOfLast { it === d }; if (k >= 0) awaiting.removeAt(k) } }
            remettreEnTete(f, paquet, libre); busy = false; enCours = null
            if (++echecs == 1) log("Android occupé : envoi refait")
            if (echecs >= Reprise.ECHECS) { echecs = 0; main.post { if (gatt === g) reprendre("envois refusés") } } else fileH.postDelayed({ pumpIci() }, if (echecs < 5) 20L else 200L)
            return
        }
        echecs = 0
        fileH.postDelayed({ if (busy && enCours === f && gatt === g) { log("Envoi sans accusé : refait"); busy = false; enCours = null
            if (++bloques >= Reprise.BLOCAGES) main.post { if (gatt === g) reprendre("envois bloqués") } else { remettreEnTete(f, paquet, libre); pumpIci() } } }, Reprise.ENVOI_MS)
    }

    /** 6.6 : une réponse perdue décalait toutes les suivantes du même genre, pour toujours : chaque réponse était prise pour celle d'avant. Les attentes de ce genre sont oubliées. */
    fun oublierAttentes(cmd: Int) { synchronized(awaiting) { awaiting.removeAll { (it.firstOrNull()?.toInt() ?: -1) and 0xFF == cmd } } }

    /** Remet une trame en tête, sauf si une écriture plus récente du même bloc attend déjà. */
    private fun remettreEnTete(f: ByteArray, paquet: List<ByteArray>?, libre: Boolean) {
        val k = if (paquet == null) cleBloc(f) else null
        if (k != null && queue.any { q -> (groupes[q] ?: listOf(q)).any { cleBloc(it) == k } }) { suivis.remove(f); return }
        if (paquet != null) groupes[f] = paquet; if (libre) sansRep.add(f); prioritaires.add(f); queue.addFirst(f)
    }

    private fun describe(raw: ByteArray): String {
        val p = ScufProtocol.parse(raw) ?: return ScufProtocol.hex(raw)
        return ScufProtocol.hex(p.second)
    }

    private fun isStandard(u: UUID) = u.toString().endsWith("-0000-1000-8000-00805f9b34fb") &&
        u.toString().substring(4, 8) in setOf("1800", "1801", "180a", "180f", "1812", "1813")

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                main.post { if (gatt === g && retries > Reprise.MAX) { retries = Reprise.MAX; veilleuses++ } }   // 20.1 : la veilleuse a trouvé la manette
                state("Connectée, préparation…")
                main.postDelayed({ if (gatt === g && !ready && !userClosed) reprendre("préparation trop longue") }, Reprise.PREPARATION_MS)   // 6.0
                rxBuffer.clear(); mtuActuel = 23; phyActuel = 1; phyInitial = 0; phyDemande = false
                g.requestMtu(247)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                // 6.0 : l'ancienne liaison qui se ferme en retard ne coupe plus la nouvelle
                main.post { val actuelle = gatt; if (actuelle === g) reprendre("code $status") else try { g.close() } catch (_: Throwable) { } }
            }
        }

        override fun onPhyRead(g: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) { phyActuel = minOf(txPhy, rxPhy); if (!phyDemande) phyInitial = phyActuel }
            log("Mode radio au départ : envoi $txPhy, réception $rxPhy")
            if (garder2M) demanderPhy(true)
        }

        override fun onPhyUpdate(g: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) { phyActuel = minOf(txPhy, rxPhy); if (!phyDemande) phyInitial = phyActuel }
            log("Mode radio : envoi $txPhy, réception $rxPhy (code $status)")
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) mtuActuel = mtu
            log("MTU = $mtu")
            g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            var found = false
            for (s in g.services) {
                log("Service ${s.uuid}")
                for (c in s.characteristics) log("   car. ${c.uuid} props=0x${Integer.toHexString(c.properties)}")
                if (isStandard(s.uuid) || found) continue
                val n = s.characteristics.firstOrNull { (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 }
                val w = s.characteristics.firstOrNull {
                    it !== n && (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                }
                if (n != null && w != null) { notifyChar = n; writeChar = w; found = true }
            }
            if (!found) { userClosed = true; state("Service de configuration introuvable"); return }
            log("Canal : notif ${notifyChar!!.uuid} / écriture ${writeChar!!.uuid}")
            g.setCharacteristicNotification(notifyChar, true)
            val d = notifyChar!!.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
            if (d == null) { state("Notification impossible"); return }
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(d)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            ready = true; dejaPrete = true
            if (coupeeA > 0L) { retourMs = maxOf(retourMs, android.os.SystemClock.elapsedRealtime() - coupeeA); coupeeA = 0L }
            retries = 0; veilleDepuis = 0L
            state("Prête ✔")
            if (Build.VERSION.SDK_INT >= 26) try { g.readPhy() } catch (_: Throwable) { }   // 3.571
            send(ScufProtocol.handshake())
            send(ScufProtocol.frame(ScufProtocol.HDR_CMD, ScufProtocol.cmd(ScufProtocol.BATTERY)))
            send(ScufProtocol.read(ScufProtocol.DEVICE_INFO))
            send(ScufProtocol.frame(ScufProtocol.HDR_CMD, ScufProtocol.cmd(ScufProtocol.ACTIVE_PROFILE)))
            main.removeCallbacks(keepAlive)
            main.postDelayed(keepAlive, 60_000)
            main.removeCallbacks(suiviProfil)
            main.postDelayed(suiviProfil, 4_000)
            main.postDelayed({ try { lireInfos() } catch (_: Throwable) { } }, 4000)
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            infoLue(c, value, status)
        }

        @Deprecated("Android < 13")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT < 33) {
                @Suppress("DEPRECATION")
                infoLue(c, c.value, status)
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            fileH.post {
                if (gatt !== g) return@post   // 6.0 : accusé d'une ancienne liaison
                bloques = 0; val f = enCours; enCours = null
                if (f != null && status != BluetoothGatt.GATT_SUCCESS) {   // 19.9
                    val p = enCoursPaquet; for (d in (p ?: listOf(f)).mapNotNull { ScufProtocol.parse(it)?.second }) synchronized(awaiting) { val k = awaiting.indexOfLast { it.contentEquals(d) }; if (k >= 0) awaiting.removeAt(k) }
                    rateFois = if (rateDe === f) rateFois + 1 else 1; rateDe = f
                    if (Reprise.refaire(rateFois)) { ecrituresRefaites++; log("Écriture refusée (code $status) : refaite"); remettreEnTete(f, p, enCoursLibre); enCoursSansRep = false; busy = false; fileH.postDelayed({ pumpIci() }, 30L); return@post }
                    ecrituresAbandonnees++; log("Écriture refusée ${rateFois} fois (code $status) : abandonnée") }
                rateDe = null
                if (f != null && suivis.remove(f)) surSuiviParti?.invoke()
                mesurerTrame(); enCoursSansRep = false; busy = false; pump()
            }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            handle(value)
        }

        @Deprecated("Android < 13")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) {
                @Suppress("DEPRECATION")
                handle(c.value ?: return)
            }
        }
    }

    private fun handle(value: ByteArray) {
        for (b in value) {
            rxBuffer.add(b)
            if (b.toInt() == 0 && rxBuffer.size >= 5) {
                val raw = rxBuffer.toByteArray(); rxBuffer.clear()
                val p = ScufProtocol.parse(raw)
                if (p == null) { log("← trame illisible"); continue }
                if (p.first[1].toInt() == 0x13) { val pl = p.second; main.post { listener?.onStream(pl) }; continue }
                log("← " + ScufProtocol.hex(p.second))
                val cmd = p.second.firstOrNull()
                val req = synchronized(awaiting) {
                    val idx = awaiting.indexOfFirst { it.firstOrNull() == cmd }
                    if (idx >= 0) awaiting.removeAt(idx) else null
                }
                main.post { listener?.onPayload(p.second, req) }
            } else if (b.toInt() == 0) rxBuffer.clear()
        }
    }
}
