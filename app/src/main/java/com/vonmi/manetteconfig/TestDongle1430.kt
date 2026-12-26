package com.vonmi.manetteconfig

import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.view.View

/**
 * 14.3 : test du dongle SCUF branché au téléphone. Lecture seule : l'appli lit la fiche USB du dongle (ses portes et la taille de leurs messages).
 * 14.5 : par la porte réservée (famille ff42), l'appli pose aussi des questions de lecture au dongle et à la manette. Seule la commande « lire » (02) existe ici : aucun réglage ne change. Le numéro de série n'est pas lu.
 */
internal object TestDongle {
    const val CORSAIR = 0x1B1C
    /** Un message décrit par le dongle : sens (0 reçu, 1 envoyé, 2 réglage), famille, numéro, taille en octets. */
    data class Message(val sens: Int, val famille: Int, val numero: Int, val octets: Int) { val prive get() = famille in 0xFF00..0xFFFF }
    @Volatile var enCours = false; var texte = ""
    /** Lit la description HID d'une porte (fonction pure, testée). */
    fun lire(d: ByteArray): List<Message> { val out = ArrayList<Message>(); var i = 0; var famille = 0; var taille = 0; var nombre = 0; var numero = 0; val pile = ArrayList<IntArray>()
        while (i < d.size) { val b = d[i].toInt() and 0xFF
            if (b == 0xFE) { if (i + 1 >= d.size) break; i += 3 + (d[i + 1].toInt() and 0xFF); continue }
            val n = if (b and 3 == 3) 4 else b and 3; if (i + n >= d.size) break
            var v = 0; for (k in 0 until n) v = v or ((d[i + 1 + k].toInt() and 0xFF) shl (8 * k))
            when (b and 0xFC) { 0x04 -> famille = v and 0xFFFF; 0x74 -> taille = v; 0x84 -> numero = v; 0x94 -> nombre = v
                0xA4 -> pile.add(intArrayOf(famille, taille, nombre, numero)); 0xB4 -> pile.removeLastOrNull()?.let { famille = it[0]; taille = it[1]; nombre = it[2]; numero = it[3] }
                0x80, 0x90, 0xB0 -> out.add(Message(if (b and 0xFC == 0x80) 0 else if (b and 0xFC == 0x90) 1 else 2, famille, numero, (taille.toLong() * nombre / 8).coerceIn(0L, 65535L).toInt())) }
            i += 1 + n }
        return out }
    /** 14.4 : taille exacte de la description de chaque porte HID, prise dans la fiche générale du dongle (fonction pure, testée). */
    fun tailles(d: ByteArray): Map<Int, Int> { val out = LinkedHashMap<Int, Int>(); var i = 0; var porte = -1; var hid = false; fun o(k: Int) = d[k].toInt() and 0xFF
        while (i + 1 < d.size) { val n = o(i); if (n < 2 || i + n > d.size) break
            if (o(i + 1) == 4 && n >= 9) { porte = o(i + 2); hid = o(i + 5) == 3 } else if (o(i + 1) == 0x21 && hid && n >= 9) out[porte] = o(i + 7) or (o(i + 8) shl 8)
            i += n }
        return out }
    const val PORTE = 0xFF42; const val DONGLE = 0x08; const val MANETTE = 0x09
    /** Ce qui est demandé : à qui, numéro, nom. */
    val QUESTIONS = listOf(Triple(DONGLE, 0x36, "appareils reliés"), Triple(DONGLE, 0x11, "fabricant"), Triple(DONGLE, 0x12, "modèle"), Triple(DONGLE, 0x13, "version"),
        Triple(MANETTE, 0x11, "fabricant"), Triple(MANETTE, 0x12, "modèle"), Triple(MANETTE, 0x13, "version"), Triple(MANETTE, 0x0F, "batterie"), Triple(MANETTE, 0x10, "charge"), Triple(MANETTE, 0x03, "mode"))
    /** Une demande de lecture, jamais autre chose (fonction pure, testée). */
    fun question(qui: Int, numero: Int): ByteArray = ByteArray(64).also { it[0] = qui.toByte(); it[1] = 0x02; it[2] = numero.toByte() }
    /** La réponse correspond-elle à la demande ? (fonction pure, testée) */
    fun estReponse(qui: Int, r: ByteArray, n: Int): Boolean = n >= 3 && (r[0].toInt() and 0x07) == (qui and 0x07) && r[1].toInt() == 0x02
    /** Réponse en clair (fonction pure, testée). */
    fun dire(numero: Int, r: ByteArray, n: Int): String { val e = r[2].toInt() and 0xFF; val brut = r.take(minOf(n, 12)).joinToString("") { "%02x".format(it) }; if (e != 0) return "refus $e ($brut)"
        fun o(k: Int) = if (k < n) r[k].toInt() and 0xFF else 0
        val v = o(3) or (o(4) shl 8)
        return when (numero) { 0x0F -> "${v / 10} %"; 0x11, 0x12 -> "%04x".format(v); 0x13 -> "${o(3)}.${o(4)}.${o(5) or (o(6) shl 8)}"; else -> "$v" } + " ($brut)" }
    /** Ce que le test permet de dire, sans plus (fonction pure, testée). */
    fun conclusion(m: List<Message>, porteFabricant: Boolean, illisibles: Int, portesEnvoi: Int = 0, dongle: Int = 0, manette: Int = 0): String = when {
        manette > 0 -> "🟢 La manette répond par le dongle : $manette réponse${if (manette > 1) "s" else ""}. Le chemin marche en lecture. Pour l'écriture des réglages, rien n'est encore prouvé."
        dongle > 0 -> "🟡 Le dongle répond, mais pas la manette. Vérifie qu'elle est allumée et en sans fil, puis recommence."
        m.any { it.prive && it.sens != 0 } || porteFabricant -> "🟡 Le dongle a une porte réservée au fabricant, qui accepte des messages. L'écriture est peut-être possible : reste à savoir dans quelle langue lui parler."
        illisibles > 0 && portesEnvoi > 1 -> "🟡 Le dongle a $portesEnvoi portes qui acceptent des messages, mais il ne dit pas à quoi elles servent. L'une est sans doute pour les réglages : ce n'est pas prouvé."
        illisibles > 0 -> "⚪ Test incomplet : une partie du dongle n'a pas pu être lue. Débranche-le, rebranche-le et recommence."
        else -> "🔴 Le dongle ne montre que les portes de jeu. Aucune porte pour des réglages n'est visible." }
}

private fun h4(v: Int) = "%04x".format(v)
private fun MainActivity.usb() = getSystemService(Context.USB_SERVICE) as? UsbManager

internal fun MainActivity.testerDongle() { val x = TestDongle; if (x.enCours) return
    val u = usb(); if (u == null || !packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) { finirDongle("❌ Ce téléphone ne sait pas lire un appareil USB."); return }
    val l = try { u.deviceList.values.toList() } catch (_: Throwable) { emptyList() }
    val d = l.firstOrNull { it.vendorId == x.CORSAIR }
    if (d == null) { finirDongle(if (l.isEmpty()) "❌ Aucun appareil USB vu. Vérifie que l'adaptateur est bien enfoncé, et que l'option OTG du téléphone est active s'il en a une." else "❌ Dongle SCUF non trouvé. Vu : ${l.joinToString { "${h4(it.vendorId)}:${h4(it.productId)}" }}"); return }
    if (u.hasPermission(d)) { lireDongle(u, d); return }
    x.enCours = true; x.texte = "Android te demande ton accord…"; rebuildKeepScroll()
    try { u.requestPermission(d, PendingIntent.getBroadcast(this, 1430, Intent("$packageName.DONGLE").setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)) } catch (e: Throwable) { Erreurs.noter(e); finirDongle("❌ Android refuse l'accès au dongle."); return }
    attendreAccord(u, d, 0) }
private fun MainActivity.attendreAccord(u: UsbManager, d: UsbDevice, n: Int) { main.postDelayed({ if (isDestroyed) TestDongle.enCours = false else if (u.hasPermission(d)) lireDongle(u, d) else if (n < 60) attendreAccord(u, d, n + 1) else finirDongle("❌ Pas d'accord donné. Touche encore le bouton, puis « OK ».") }, 500L) }
private fun MainActivity.finirDongle(t: String) { TestDongle.enCours = false; TestDongle.texte = t; noterJournal("Dongle", "test", t.lineSequence().first(), false); rebuildKeepScroll() }

private fun MainActivity.lireDongle(u: UsbManager, d: UsbDevice) { val x = TestDongle; x.enCours = true; x.texte = "Je lis le dongle…"; rebuildKeepScroll()
    Thread { val t = try { ficheDongle(u, d) } catch (e: Throwable) { Erreurs.noter(e); "❌ Lecture coupée. Débranche le dongle, rebranche-le et recommence." }; main.post { if (isDestroyed) x.enCours = false else finirDongle(t) } }.start() }

/** Uniquement des demandes de lecture (sens « vers le téléphone »). */
private fun ficheDongle(u: UsbManager, d: UsbDevice): String { val c = u.openDevice(d) ?: return "❌ Le dongle ne s'ouvre pas."; val sb = StringBuilder(); val tous = ArrayList<TestDongle.Message>(); var fabricant = false; var illisibles = 0; var envoi = 0; val ok = intArrayOf(0, 0); val tailles = TestDongle.tailles(c.rawDescriptors ?: ByteArray(0))
    try { sb.append("${h4(d.vendorId)}:${h4(d.productId)} ${d.productName ?: ""}, version ${d.version}\n")
        for (k in 0 until d.interfaceCount) { val f = d.getInterface(k)
            sb.append("Porte ${f.id} : type ${f.interfaceClass}/${f.interfaceSubclass}/${f.interfaceProtocol}, ").append((0 until f.endpointCount).joinToString { e -> f.getEndpoint(e).let { "${if (it.direction == UsbConstants.USB_DIR_IN) "reçoit" else "envoie"} ${it.maxPacketSize}" } }.ifEmpty { "aucun canal" }).append('\n')
            if (f.interfaceClass == UsbConstants.USB_CLASS_VENDOR_SPEC && (0 until f.endpointCount).any { f.getEndpoint(it).direction == UsbConstants.USB_DIR_OUT }) fabricant = true
            if (f.interfaceClass != UsbConstants.USB_CLASS_HID) continue
            if ((0 until f.endpointCount).any { f.getEndpoint(it).direction == UsbConstants.USB_DIR_OUT }) envoi++
            if (!c.claimInterface(f, true)) { illisibles++; sb.append("  occupée\n"); continue }
            try { val b = ByteArray(4096); var n = -1; val prevue = tailles[f.id] ?: 0
                // 14.4 : taille exacte d'abord, trois essais, puis la même lecture demandée au dongle entier
                for ((type, taille) in listOf(0x81 to prevue, 0x81 to prevue, 0x81 to 255, 0x80 to prevue, 0x81 to 4096)) { if (n > 0 || taille !in 1..4096) continue; n = c.controlTransfer(type, 0x06, 0x2200, f.id, b, taille, 1000); if (n <= 0) Thread.sleep(80) }
                // écoute : ce que la porte envoie d'elle-même
                (0 until f.endpointCount).map { f.getEndpoint(it) }.firstOrNull { it.direction == UsbConstants.USB_DIR_IN }?.let { e -> val r = ByteArray(e.maxPacketSize); val fin = System.currentTimeMillis() + 1500L; var recus = 0; val vus = LinkedHashMap<Int, String>()
                    while (System.currentTimeMillis() < fin && recus < 400) { val q = c.bulkTransfer(e, r, r.size, 200); if (q > 0) { recus++; if (vus.size < 4) vus.getOrPut(r[0].toInt() and 0xFF) { r.take(minOf(q, 16)).joinToString("") { "%02x".format(it) } } } }
                    sb.append("  description prévue : $prevue octets ; écoute : $recus messages").append(if (vus.isEmpty()) "" else ", " + vus.values.joinToString(" | ")).append('\n') }
                if (n <= 0) { illisibles++; sb.append("  illisible ($n)\n") } else { val brut = b.copyOf(n); val m = TestDongle.lire(brut); tous += m
                    sb.append(m.groupBy { Triple(it.sens, it.famille, it.numero) }.entries.joinToString("") { (q, v) -> "  ${listOf("reçoit", "envoie", "réglage")[q.first]} ${h4(q.second)} n° ${q.third} : ${v.sumOf { it.octets }} octets\n" }); sb.append("  ").append(brut.joinToString("") { "%02x".format(it) }).append('\n')
                    if (m.any { it.famille == TestDongle.PORTE && it.sens == 1 && it.numero == 0 }) { val bouts = (0 until f.endpointCount).map { f.getEndpoint(it) }; val e = bouts.firstOrNull { it.direction == UsbConstants.USB_DIR_IN }; val s = bouts.firstOrNull { it.direction == UsbConstants.USB_DIR_OUT }
                        if (e != null && s != null) for ((qui, numero, nom) in TestDongle.QUESTIONS) { val r = ByteArray(64); var g = 0; while (g++ < 5 && c.bulkTransfer(e, r, 64, 15) > 0) { }
                            val q = TestDongle.question(qui, numero); val parti = c.bulkTransfer(s, q, q.size, 500); var rep: String? = null; val fin = System.currentTimeMillis() + 700L
                            while (parti > 0 && rep == null && System.currentTimeMillis() < fin) { val k = c.bulkTransfer(e, r, 64, 200); if (TestDongle.estReponse(qui, r, k)) { rep = TestDongle.dire(numero, r, k); if (r[2].toInt() == 0) ok[if (qui == TestDongle.MANETTE) 1 else 0]++ } else if (k > 0) sb.append("  autre message : ").append(r.take(12).joinToString("") { "%02x".format(it) }).append('\n') }
                            sb.append("  ${if (qui == TestDongle.MANETTE) "manette" else "dongle"}, $nom : ${if (parti <= 0) "demande non partie" else rep ?: "pas de réponse"}\n") } } }
            } finally { c.releaseInterface(f) } }
    } finally { c.close() }
    return TestDongle.conclusion(tous, fabricant, illisibles, envoi, ok[0], ok[1]) + "\n\n" + sb.toString().trim() }

/** Dans Avancé. */
internal fun MainActivity.carteDongle(): View { val x = TestDongle; val v = arrayListOf<View>(title("🔌 Tester le dongle").apply { tag = "fixe" }, body("Mets la manette en sans fil, allume-la, puis branche le dongle au téléphone avec un adaptateur. Bouge un stick pendant la lecture. L'appli lit seulement : aucun réglage n'est modifié."))
    if (x.texte.isNotEmpty()) v.add(texte(x.texte.substringBefore("\n\n"), 15f, ACCENT))
    v.add(button(if (x.enCours) "Patiente…" else "Tester le dongle") { testerDongle() })
    if (!x.enCours && x.texte.contains("\n\n")) v.add(button("Copier le résultat") { try { (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Dongle", x.texte)); toast("Copié") } catch (_: Throwable) { toast("Copie impossible") } })
    return card(*v.toTypedArray()) }
