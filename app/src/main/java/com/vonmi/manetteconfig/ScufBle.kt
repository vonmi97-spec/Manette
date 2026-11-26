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

/**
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
            repeat(8) { c = if (c and 0x8000 != 0) ((c shl 1) xor 0x1021) and 0xFFFF else (c shl 1) and 0xFFFF }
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
    const val BATTERY = 0x1D
    const val READ_REMAP = 0x19
    const val WRITE_REMAP = 0x1A

    fun readRemap(profile: Int) = frame(HDR_CMD, cmd(READ_REMAP, profile, 0))

    /** Assigne l'entrée [input] (palette, SAX, touche G…) à la sortie [output] dans le profil [profile] (0 à 2). */
    fun writeRemap(profile: Int, input: Int, output: Int) =
        frame(HDR_CMD, cmd(WRITE_REMAP, profile, 0x03, 0x00, 0x01, 0x03, 0x00, input, 0x01, output))

    /** Lit la table d'assignation : liste (entrée, sortie ou null si désactivée). */
    fun parseRemap(p: ByteArray): List<Pair<Int, Int?>>? {
        if (p.size < 9 || p[0].toInt() != READ_REMAP || p[2].toInt() != 0) return null
        var i = 8
        val count = p[i].toInt() and 0xFF; i++
        val list = mutableListOf<Pair<Int, Int?>>()
        repeat(count) {
            if (i >= p.size) return list
            val input = p[i].toInt() and 0xFF
            val enabled = p.getOrNull(i + 1)?.toInt() ?: return list
            if (enabled == 1) {
                val out = p.getOrNull(i + 2)?.toInt()?.and(0xFF) ?: return list
                list.add(input to out); i += 3
            } else {
                list.add(input to null); i += 2
            }
        }
        return list
    }

    fun hex(b: ByteArray) = b.joinToString(" ") { String.format("%02x", it.toInt() and 0xFF) }
}

@SuppressLint("MissingPermission")
class ScufBle(private val ctx: Context, var listener: Listener?) {

    interface Listener {
        fun onLog(line: String)
        fun onState(state: String)
        fun onPayload(payload: ByteArray)
        /** Plusieurs services peuvent être le canal de configuration : l'utilisateur doit choisir. */
        fun onChooseService(uuids: List<String>)
    }

    private class Channel(
        val service: UUID,
        val notify: BluetoothGattCharacteristic,
        val write: BluetoothGattCharacteristic
    )

    private var candidates: List<Channel> = emptyList()

    private val main = Handler(Looper.getMainLooper())
    private val prefs = ctx.getSharedPreferences("scuf_ble", Context.MODE_PRIVATE)
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    private val queue = ArrayDeque<ByteArray>()
    private var busy = false
    private val rxBuffer = ArrayList<Byte>()
    var ready = false
        private set

    private val keepAlive = object : Runnable {
        override fun run() {
            if (ready) send(ScufProtocol.frame(ScufProtocol.HDR_CMD, ScufProtocol.cmd(ScufProtocol.KEEPALIVE)))
            main.postDelayed(this, 60_000)
        }
    }

    private fun log(s: String) = main.post { listener?.onLog(s) }
    private fun state(s: String) = main.post { listener?.onState(s) }

    private val writeTimeout = Runnable { drop("La manette ne répond plus, reconnecte-la") }

    /** Ferme la liaison et signale la raison. À appeler sur le fil principal. */
    private fun drop(reason: String) {
        disconnect()
        listener?.onState(reason)
    }

    /** Traite un événement Bluetooth sur le fil principal, sauf s'il vient d'une ancienne connexion. */
    private fun onGatt(g: BluetoothGatt, action: () -> Unit) {
        main.post { if (g === gatt) action() }
    }

    fun connect(device: BluetoothDevice) {
        disconnect()
        state("Connexion à ${device.name ?: device.address}…")
        gatt = device.connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        ready = false
        main.removeCallbacks(keepAlive)
        main.removeCallbacks(writeTimeout)
        gatt?.disconnect(); gatt?.close(); gatt = null
        writeChar = null; notifyChar = null; candidates = emptyList()
        queue.clear(); busy = false
        synchronized(rxBuffer) { rxBuffer.clear() }
    }

    fun send(frame: ByteArray) {
        main.post {
            if (!ready) return@post
            queue.addLast(frame)
            pump()
        }
    }

    private fun pump() {
        if (busy) return
        val g = gatt ?: return
        val c = writeChar ?: return
        val f = queue.removeFirstOrNull() ?: return
        busy = true
        log("→ " + describe(f))
        val ok = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, f, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == 0
        } else {
            @Suppress("DEPRECATION")
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            @Suppress("DEPRECATION")
            c.value = f
            @Suppress("DEPRECATION")
            g.writeCharacteristic(c)
        }
        if (ok) main.postDelayed(writeTimeout, 5_000)
        else drop("Échec d'envoi, reconnecte la manette")
    }

    private fun describe(raw: ByteArray): String {
        val p = ScufProtocol.parse(raw) ?: return ScufProtocol.hex(raw)
        return ScufProtocol.hex(p.second)
    }

    private fun isStandard(u: UUID) = u.toString().endsWith("-0000-1000-8000-00805f9b34fb") &&
        u.toString().substring(4, 8) in setOf("1800", "1801", "180a", "180f", "1812", "1813")

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) = onGatt(g) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                state("Connectée, préparation…")
                if (!g.requestMtu(247)) g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                drop("Déconnectée (code $status)")
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) = onGatt(g) {
            log("MTU = $mtu")
            g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = onGatt(g) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                drop("Lecture des services impossible (code $status)")
            } else {
                findChannels(g)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = onGatt(g) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                drop("Activation des notifications refusée (code $status)")
            } else {
                ready = true
                state("Prête ✔")
                send(ScufProtocol.handshake())
                send(ScufProtocol.frame(ScufProtocol.HDR_CMD, ScufProtocol.cmd(ScufProtocol.BATTERY)))
                send(ScufProtocol.frame(ScufProtocol.HDR_CMD, ScufProtocol.cmd(ScufProtocol.ACTIVE_PROFILE)))
                main.removeCallbacks(keepAlive)
                main.postDelayed(keepAlive, 60_000)
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = onGatt(g) {
            main.removeCallbacks(writeTimeout)
            busy = false
            if (status != BluetoothGatt.GATT_SUCCESS) log("Écriture refusée (code $status)")
            pump()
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

    private fun findChannels(g: BluetoothGatt) {
        val found = mutableListOf<Channel>()
        for (s in g.services) {
            log("Service ${s.uuid}")
            for (c in s.characteristics) log("   car. ${c.uuid} props=0x${Integer.toHexString(c.properties)}")
            if (isStandard(s.uuid)) continue
            val n = s.characteristics.firstOrNull { it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0 }
            val w = s.characteristics.firstOrNull {
                it !== n && it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0
            }
            if (n != null && w != null) found.add(Channel(s.uuid, n, w))
        }
        candidates = found
        val saved = prefs.getString(g.device.address, null)
        val known = found.indexOfFirst { it.service.toString() == saved }
        when {
            found.isEmpty() -> drop("Service de configuration introuvable")
            known >= 0 -> useService(known)
            found.size == 1 -> useService(0)
            else -> {
                state("Choisis le service de configuration")
                listener?.onChooseService(found.map { it.service.toString() })
            }
        }
    }

    /** Active le canal choisi parmi les candidats et le retient pour cette manette. */
    fun useService(index: Int) {
        val g = gatt ?: return
        val channel = candidates.getOrNull(index) ?: return
        notifyChar = channel.notify
        writeChar = channel.write
        if (candidates.size > 1) prefs.edit().putString(g.device.address, channel.service.toString()).apply()
        log("Canal : notif ${channel.notify.uuid} / écriture ${channel.write.uuid}")
        g.setCharacteristicNotification(channel.notify, true)
        val d = channel.notify.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
        if (d == null) { drop("Notification impossible"); return }
        val ok = if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == 0
        } else {
            @Suppress("DEPRECATION")
            d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            g.writeDescriptor(d)
        }
        if (!ok) drop("Notification impossible")
    }

    /** Oublie le service retenu, pour pouvoir en choisir un autre à la prochaine connexion. */
    fun forgetServices() = prefs.edit().clear().apply()

    private fun handle(value: ByteArray) = synchronized(rxBuffer) {
        for (b in value) {
            rxBuffer.add(b)
            if (b.toInt() == 0 && rxBuffer.size >= 5) {
                val raw = rxBuffer.toByteArray(); rxBuffer.clear()
                val p = ScufProtocol.parse(raw)
                if (p == null) { log("← trame illisible"); continue }
                if (p.first[1].toInt() == 0x13) continue // flux des boutons/sticks
                log("← " + ScufProtocol.hex(p.second))
                main.post { listener?.onPayload(p.second) }
            } else if (b.toInt() == 0) rxBuffer.clear()
        }
    }
}
