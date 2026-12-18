package com.vonmi.manetteconfig

import android.app.AlertDialog
import android.view.View
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

// Essai : la PS5 répond à un message de découverte sur le réseau local ; on regarde si sa réponse nomme le jeu en cours. Lecture seule : rien n'est écrit dans la manette.

/**
 * Découverte de la console sur le réseau local (protocole « DDP » de Remote Play). La PS5 écoute sur le port UDP 9302 et répond à celui d'où vient la demande ;
 * la réponse est un texte « HTTP/1.1 200 Ok » suivi de lignes « clé:valeur » (nom de la console et, si un jeu tourne, son nom). Fonctions pures, sans Android : elles servent aux tests.
 */
object DetectionJeu {
    const val PORT_PS5 = 9302
    const val PORT_LOCAL = 9303

    /** Demande de recherche d'une PS5 (version 00030010 du protocole). */
    const val RECHERCHE = "SRCH * HTTP/1.1\ndevice-discovery-protocol-version:00030010\n"

    /** Lignes « clé:valeur » d'une réponse (clés en minuscules) ; null si ce n'est pas une réponse HTTP. */
    fun champs(reponse: String): Map<String, String>? {
        val lignes = reponse.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (lignes.isEmpty() || !lignes[0].startsWith("HTTP/")) return null
        val c = LinkedHashMap<String, String>()
        for (l in lignes.drop(1)) {
            val i = l.indexOf(':')
            if (i > 0) c[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
        }
        return c
    }

    /** Code de la première ligne (200 console allumée, 620 en veille), ou null. */
    fun code(reponse: String): Int? =
        reponse.trim().lineSequence().firstOrNull()?.trim()?.split(" ")?.getOrNull(1)?.toIntOrNull()

    /** Nom du jeu en cours d'après la réponse, null si aucun jeu n'est indiqué ou si la réponse n'est pas lisible. */
    fun jeu(reponse: String): String? = champs(reponse)?.get("running-app-name")?.takeIf { it.isNotEmpty() }

    /** Résumé lisible d'une réponse : console, état et jeu. */
    fun resume(reponse: String): String {
        val c = champs(reponse) ?: return "réponse illisible"
        val etat = when (code(reponse)) { 200 -> "allumée"; 620 -> "en veille"; null -> "inconnu"; else -> "code ${code(reponse)}" }
        val titre = c["running-app-titleid"]?.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
        return "Console : ${c["host-name"] ?: "?"} (${c["host-type"] ?: "?"})\nÉtat : $etat\nJeu : ${jeu(reponse)?.let { it + titre } ?: "aucun jeu indiqué"}"
    }

    /** Adresses de diffusion de chaque réseau actif du téléphone, plus la diffusion générale. */
    private fun diffusions(): List<InetAddress> {
        val liste = ArrayList<InetAddress>()
        try {
            for (ni in NetworkInterface.getNetworkInterfaces().toList()) {
                if (!ni.isUp || ni.isLoopback) continue
                for (ia in ni.interfaceAddresses) ia.broadcast?.let { if (it is Inet4Address && it !in liste) liste.add(it) }
            }
        } catch (e: Exception) { /* on garde la diffusion générale */ }
        liste.add(InetAddress.getByName("255.255.255.255"))
        return liste
    }

    /** Envoie la recherche et rend les réponses reçues pendant [dureeMs] : (adresse de la console, texte brut). Bloquant : à appeler hors du fil de l'interface. */
    fun interroger(dureeMs: Int = 3000): List<Pair<String, String>> {
        val reponses = ArrayList<Pair<String, String>>()
        val socket = try { DatagramSocket(PORT_LOCAL) } catch (e: Exception) { DatagramSocket() }
        socket.use { s ->
            s.broadcast = true
            s.soTimeout = 400
            val msg = RECHERCHE.toByteArray(Charsets.US_ASCII)
            val cibles = diffusions()
            fun envoyer() { for (a in cibles) try { s.send(DatagramPacket(msg, msg.size, a, PORT_PS5)) } catch (e: Exception) { /* réseau sans cette diffusion */ } }
            val debut = System.currentTimeMillis()
            envoyer()
            var renvoye = false
            val buf = ByteArray(4096)
            while (System.currentTimeMillis() - debut < dureeMs) {
                // Un paquet UDP peut se perdre : la recherche repart une fois après 1,5 s
                if (!renvoye && System.currentTimeMillis() - debut > 1500) { renvoye = true; envoyer() }
                val p = DatagramPacket(buf, buf.size)
                try { s.receive(p) } catch (e: SocketTimeoutException) { continue }
                val texte = String(p.data, 0, p.length, Charsets.UTF_8)
                val adr = p.address.hostAddress ?: "?"
                if (texte.startsWith("HTTP/") && reponses.none { it.first == adr && it.second == texte }) reponses.add(adr to texte)
            }
        }
        return reponses
    }
}

/** Carte de l'onglet Préréglages : bouton d'essai qui affiche ce que la PS5 répond à la recherche. */
internal fun MainActivity.detectionJeuCard(): View = card(
    title("📡 Détection du jeu (essai)"),
    body("Pour savoir si l'appli pourra voir le jeu lancé sur la PS5 : un message de recherche est envoyé sur ton réseau (téléphone et PS5 sur la même box) et la réponse s'affiche. Lecture seule, rien n'est écrit dans la manette."),
    button("Interroger la PS5") { interrogerPs5() }
)

private fun MainActivity.interrogerPs5() {
    toast("Recherche de la PS5 (3 s)…")
    Thread {
        var erreur: String? = null
        val reponses = try { DetectionJeu.interroger() } catch (e: Exception) { erreur = e.javaClass.simpleName + (e.message?.let { " : $it" } ?: ""); emptyList<Pair<String, String>>() }
        val texte = when {
            erreur != null -> "Recherche impossible ($erreur)."
            reponses.isEmpty() -> "Aucune réponse en 3 s. Vérifie que la PS5 est allumée (ou en veille avec « Reprise rapide » activée), que le téléphone est sur le même Wi-Fi que la box, et que « Activer la connexion à distance » est réglé sur la PS5."
            else -> reponses.joinToString("\n\n") { (adr, brut) -> "$adr\n${DetectionJeu.resume(brut)}\n\nRéponse brute :\n${brut.trim().take(700)}" }
        }
        runOnUiThread {
            AlertDialog.Builder(this).setTitle("Réponse de la PS5").setMessage(texte).setPositiveButton("OK", null).show()
        }
    }.start()
}
