package com.vonmi.manetteconfig

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.view.View
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

/*
 * 5.10 : la photo du jeu. La PS5 ne donne pas la sauvegarde : le joueur partage une capture (ou une photo de la télé) de la page des quêtes, l'appli lit le texte sur le téléphone et se situe dans l'histoire.
 * L'image n'est jamais envoyée : lecture ML Kit incluse dans l'appli, envoi de statistiques retiré du manifeste, copie effacée juste après. L'appli propose, le joueur confirme.
 * Ordre des quêtes de Dragon Age relevé le 23/12/2026 (game-maps.com pour les chapitres, dragonageunivers.fr pour les noms français).
 */
internal class LigneLue(val texte: String, val x: Int = 0, val y: Int = 0, val h: Int = 0, val w: Int = 0, val largeur: Int = 0, val hauteur: Int = 0)
/** Une quête principale : ses noms (français, anglais) et le chapitre où elle se joue. */
internal class QuetePhoto(val chapitre: Int, val fr: String, val en: String)
/** Une quête annexe reconnue, et le trophée à regarder. */
internal class AnnexePhoto(val fr: String, val en: String, val trophee: String)
internal class GuidePhoto(val quetes: List<QuetePhoto>, val actes: List<Triple<String, String, String>>, val annexes: List<AnnexePhoto>)
/** Ce que la photo a donné. [quete] null : pas de quête principale reconnue. */
internal class LecturePhoto(val jeu: String?, val quete: QuetePhoto?, val acte: String?, val annexes: List<AnnexePhoto>, val niveau: Int?, val temps: String?, val secondaires: List<Quete> = emptyList(), val finies: List<Quete> = emptyList())

private fun q(c: Int, vararg n: Pair<String, String>) = n.map { QuetePhoto(c, it.first, it.second) }

internal object PhotoJeu {
    val GUIDES: Map<String, GuidePhoto> = mapOf("dav" to GuidePhoto(
        q(1, "La fin du début" to "The End of the Beginning", "Les ombres de l'ancienne Arlathann" to "Shadows of Ancient Arlathan") + q(2, "À la merci de l'entropie" to "In Entropy's Grasp", "La traversée des ombres" to "Shadows Crossing") + q(3, "La lame qui chante" to "The Singing Blade") +
            q(4, "L'adversaire de mon adversaire" to "The Enemy of my Enemy", "À la Croisée des chemins" to "Into the Crossroads", "Le laboratoire souterrain" to "The Labs Below", "Une mer de sang" to "Sea of Blood", "Enquête sur une relique de contrebande" to "The Smuggled Relic Case") +
            q(5, "Sentiers tortueux" to "Winding Ways", "Les ombres de Minrathie" to "Shadows of Minrathous") + q(6, "L'appel du loup" to "The Wolf's Call", "Préserve la paix" to "In Peace, Vigilance", "Le meilleur ami des Gardes" to "A Warden's Best Friend", "Sur les ailes de l'Enclin" to "On Blighted Wings", "Sur des ailes mortelles" to "On Deadly Wings") +
            q(7, "La Garde du Voile au complet" to "Completing the Veilguard", "Là où les morts doivent aller" to "Where the Dead Must Go", "La pourfendeuse de dragons" to "The Dragon Slayer") + q(8, "L'Enclin et ses nuances" to "Shades of Blight", "Un nouveau danger" to "Something Wrong", "Un vent mauvais" to "A Change on the Wind", "Le siège de Weisshaupt" to "The Siege of Weisshaupt") +
            q(9, "Après la tempête" to "After the Storm", "Le Chaudron" to "The Cauldron", "Une chance de gagner" to "A Fighting Chance", "Le feu et la glace" to "Fire and Ice") + q(10, "Une visite indésirable" to "Unwanted Guests", "De sinistres liens" to "Grim Bonds", "Le sang d'Arlathann" to "Blood of Arlathan") +
            q(11, "Les conseils du Loup" to "The Words of the Wolf", "Héritages et légendes" to "Legacies and Legends", "Pour l'amour de Treviso" to "For the Love of Treviso", "L'union fait la force" to "To Act As One", "L'éclipse" to "When Plans Align") +
            q(12, "Un soleil obscurci" to "The Shadowed Sun", "L'île des dieux" to "Isle of the Gods", "Une cage pour des dieux" to "A Cage for Gods") + q(13, "Le Dragon et le Loup Implacable" to "The Dragon and the Dread Wolf", "Quitte ou double" to "The Last Gambit", "Un dernier souffle" to "One Last Breath") + q(14, "L'ascension du Loup Implacable" to "The Dread Wolf Rises"),
        listOf(Triple("Signes et présages", "Signs and Portents", "acte 1, chapitres 1 à 8"), Triple("Le prix du passé", "The Price of the Past", "acte 2, chapitres 9 à 12")),
        listOf(AnnexePhoto("Les regrets du loup implacable", "Regrets of the Dread Wolf", "Clear Minds and Open Hearts"))))

    private fun n(s: String) = CorrespondanceJeu.normaliser(s)
    /** Nombre de lettres à changer pour passer de l'un à l'autre. */
    fun ecart(a: String, b: String): Int { var p = IntArray(b.length + 1) { it }; for (i in 1..a.length) { val c = IntArray(b.length + 1); c[0] = i; for (j in 1..b.length) c[j] = minOf(p[j] + 1, c[j - 1] + 1, p[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1); p = c }; return p[b.length] }
    /** La ligne est ce nom, à quelques lettres mal lues près ; une phrase qui le cite ne compte pas (fonction pure, testée). */
    fun estNom(ligne: String, nom: String): Boolean { val l = n(ligne); val m = n(nom); if (l.isEmpty()) return false; if (" $m " in " $l ") return m.length * 10 >= l.length * 6
        return kotlin.math.abs(l.length - m.length) <= m.length / 6 && ecart(l, m) <= m.length / 6 }
    /** Lignes côte à côte réunies : « Niveau » et « 43 » sont lus séparément (fonction pure, testée). */
    fun rangees(l: List<LigneLue>): List<String> { val r = ArrayList<ArrayList<LigneLue>>()
        for (x in l.sortedBy { it.y }) { val g = r.lastOrNull(); if (g != null && kotlin.math.abs(g.last().y - x.y) * 10 < maxOf(g.last().h, x.h, 1) * 6) g.add(x) else r.add(arrayListOf(x)) }
        return r.map { g -> g.sortedBy { it.x }.joinToString(" ") { it.texte } } }
    /** Où en est la partie, d'après les lignes lues (fonction pure, testée). Plusieurs quêtes principales : la plus avancée. */
    fun lire(l: List<LigneLue>, listes: Map<String, List<Quete>> = emptyMap(), connu: String? = null): LecturePhoto {
        val t = l.map { it.texte }; val deux = t.zipWithNext { a, b -> "$a $b" }; val tout = t + deux; fun vu(vararg noms: String) = tout.any { x -> noms.any { estNom(x, it) } }
        val r = rangees(l).map { n(it) }; val niveau = r.firstNotNullOfOrNull { Regex("\\bniveau (\\d{1,2})\\b").find(it)?.groupValues?.get(1)?.toIntOrNull() }; val temps = r.firstNotNullOfOrNull { Regex("temps de jeu (\\d+) ?h (\\d+)").find(it)?.let { m -> "${m.groupValues[1]} h ${m.groupValues[2]}" } }
        val finie = pageFinie(t)
        for ((j, g) in if (connu == null) GUIDES else GUIDES.filterKeys { it == connu }) { val quete = g.quetes.lastOrNull { vu(it.fr, it.en) }; val acte = g.actes.lastOrNull { vu(it.first, it.second) }?.third; val annexes = g.annexes.filter { vu(it.fr, it.en) }
            if (!finie && (quete != null || acte != null || annexes.isNotEmpty())) return LecturePhoto(j, quete, acte, annexes, niveau, temps, Quetes.surPhoto(listes[j].orEmpty(), t)) }
        // 5.16 : seulement des quêtes secondaires (onglet des quêtes finies). Deux noms au moins, pour ne pas confondre avec un menu.
        listes.mapValues { Quetes.surPhoto(it.value, t) }.maxByOrNull { it.value.size }?.takeIf { it.value.size >= (if (finie || connu != null) 1 else 2) }?.let { return LecturePhoto(it.key, null, null, emptyList(), niveau, temps, if (finie) emptyList() else it.value, if (finie) it.value else emptyList()) }
        return LecturePhoto(null, null, null, emptyList(), niveau, temps)
    }
    private val PAGE_FINIE = Regex("(quetes? |recits? |missions? |contrats? )?(terminee?s?|achevee?s?|accomplie?s?|finie?s?|completee?s?|completed|finished)( quests?| \\d+)*")
    /** Cette page est-elle celle des quêtes finies ? Son titre le dit (fonction pure, testée). */
    fun pageFinie(lignes: List<String>): Boolean = lignes.any { PAGE_FINIE.matches(n(it)) }
    /** Plusieurs photos : une seule réponse (fonction pure, testée). Une quête vue « en cours » sur une photo n'est pas comptée finie. */
    fun reunir(l: List<LecturePhoto>): LecturePhoto { val jeu = l.mapNotNull { it.jeu }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key; val m = l.filter { it.jeu == jeu }; val finies = m.flatMap { it.finies }.distinctBy { it.cle }
        return LecturePhoto(jeu, m.mapNotNull { it.quete }.maxByOrNull { it.chapitre }, m.firstNotNullOfOrNull { it.acte }, m.flatMap { it.annexes }.distinctBy { it.fr }.filter { a -> finies.none { it.en == a.en } }, l.firstNotNullOfOrNull { it.niveau }, l.firstNotNullOfOrNull { it.temps }, m.flatMap { it.secondaires }.distinctBy { it.cle }.filter { q -> finies.none { it.cle == q.cle } }, finies) }
    /** Instants à regarder dans une vidéo de [duree] ms (fonction pure, testée). */
    fun instants(duree: Long): List<Long> { val pas = maxOf(600L, duree / 120 + 1); return (0 until duree step pas).toList() }
    /** Dernière lecture, montrée en haut des trophées jusqu'à la réponse. */
    var lecture: LecturePhoto? = null; var message = ""
}

internal const val DEMANDE_PHOTO_JEU = 4818
private const val EXTRA_PHOTO = "photoJeu"
private const val TAILLE_MAX = 600_000_000L   // une vidéo de quelques minutes
private const val PHOTOS_MAX = 20
private fun Context.copiePhoto(i: Int) = File(cacheDir, "photo_jeu$i")
/** Copie les images choisies ; rend combien ont pu l'être. */
private fun Context.copierPhotos(l: List<Uri>): Int { for (i in 0 until PHOTOS_MAX) copiePhoto(i).delete(); var n = 0
    for (u in l.take(PHOTOS_MAX)) { val f = copiePhoto(n); try { var total = 0L; contentResolver.openInputStream(u)!!.use { e -> f.outputStream().use { s -> val b = ByteArray(65536); while (true) { val k = e.read(b); if (k < 0) break; total += k; if (total > TAILLE_MAX) throw java.io.IOException("trop grande"); s.write(b, 0, k) } } }; if (total > 0) n++ else f.delete() } catch (_: Throwable) { f.delete() } }; return n }

/** Reçoit une image partagée, la copie, puis rouvre l'écran principal déjà en marche : jamais deux liaisons avec la manette. */
class RecevoirImage : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION") val l = (if (intent?.action == Intent.ACTION_SEND) listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)) else if (intent?.action == Intent.ACTION_SEND_MULTIPLE) intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty() else emptyList()).filter { it.scheme == "content" }
        if (l.isEmpty()) { finish(); return }
        Thread { val n = copierPhotos(l); runOnUiThread { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(EXTRA_PHOTO, n)); finish() } }.start()
    }
}

internal fun MainActivity.photoDemandeeDepuis(i: Intent?) { if (i == null || !i.hasExtra(EXTRA_PHOTO)) return; val n = i.getIntExtra(EXTRA_PHOTO, 0); i.removeExtra(EXTRA_PHOTO); if (n > 0) lirePhotosJeu(n) else direPhoto("Je n'ai pas pu ouvrir cette image. Enregistre-la dans la galerie, puis choisis-la ici.") }
internal fun MainActivity.choisirPhotoJeu() { try { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"; putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*")); putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true) }, DEMANDE_PHOTO_JEU) } catch (_: Throwable) { toast("Impossible d'ouvrir les images") } }
internal fun MainActivity.photosJeuDepuis(d: Intent) { val c = d.clipData; val l = if (c != null && c.itemCount > 0) (0 until c.itemCount).mapNotNull { c.getItemAt(it).uri } else listOfNotNull(d.data); if (l.isEmpty()) return; Thread { val n = copierPhotos(l); main.post { if (n > 0) lirePhotosJeu(n) else direPhoto("Je n'ai pas pu ouvrir cette image.") } }.start() }
private fun MainActivity.direPhoto(s: String) { PhotoJeu.lecture = null; PhotoJeu.message = s; montrerPhoto() }
private fun MainActivity.montrerPhoto() { Trophees.ouvert = null; PhotoJeu.lecture?.jeu?.let { Trophees.jeu = it }; showTab(ONGLET_TROPHEES) }

private fun MainActivity.lirePhotosJeu(nombre: Int) {
    direPhoto(if (nombre == 1) "Je lis…" else "Je lis tes $nombre fichiers…"); val listes = Quetes.JEUX.associateWith { Quetes.de(this, it) }; val lecteur = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS); val lues = ArrayList<LecturePhoto>(); var lignesLues = 0
    fun fini() { lecteur.close(); if (lues.isEmpty()) { direPhoto("Je n'ai pas pu lire. Réessaie avec une photo ou une vidéo plus nette."); return }; val r = PhotoJeu.reunir(lues); val g = r.jeu
        if (g != null && r.finies.isNotEmpty()) cocherQuetes(g, r.finies, true)   // le titre de la page dit qu'elles sont finies
        if (g != null && r.quete != null) noterEnCours(g, r.secondaires)   // 5.20 : ce journal montre ce qui est encore ouvert
        noterJournal("Photo du jeu", "$nombre photo${if (nombre > 1) "s" else ""}, $lignesLues lignes lues", (r.quete?.let { "${r.jeu}, chapitre ${it.chapitre}" } ?: r.acte ?: "pas de quête principale") + ", ${r.finies.size} finies, ${r.secondaires.size} vues", false); PhotoJeu.message = ""; PhotoJeu.lecture = r; montrerPhoto() }
    Thread {
        for (i in 0 until nombre) { val f = copiePhoto(i); try { lireFichierJeu(f, lecteur, { a, b -> main.post { PhotoJeu.message = "Je regarde la vidéo : $a sur $b…"; if (currentTab == ONGLET_TROPHEES) rebuildKeepScroll() } }) { lignes -> lignesLues += lignes.size; lues.add(PhotoJeu.lire(lignes, listes)) } } catch (_: Throwable) { } finally { f.delete() } }
        main.post { fini() }
    }.start()
}
/** Lit une image ou une vidéo, tout de suite (hors du fil de l'interface). [lire] est appelé pour chaque image. */
internal fun lireFichierJeu(f: File, lecteur: TextRecognizer, avance: (Int, Int) -> Unit, lire: (List<LigneLue>) -> Unit) {
    fun image(b: Bitmap, sens: Int) { val t = Tasks.await(lecteur.process(InputImage.fromBitmap(b, sens))); lire(t.textBlocks.flatMap { it.lines }.map { l -> val r = l.boundingBox; LigneLue(l.text, r?.left ?: 0, r?.centerY() ?: 0, r?.height() ?: 0, r?.width() ?: 0, if (sens % 180 == 0) b.width else b.height, if (sens % 180 == 0) b.height else b.width) }) }
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
    if (o.outWidth <= 0) { lireVideo(f, avance) { image(it, 0) }; return }
    var e = 1; while (maxOf(o.outWidth, o.outHeight) / (e * 2) >= 2000) e *= 2
    val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = e }) ?: throw java.io.IOException("image illisible")
    image(b, try { when (ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180; 6 -> 90; 8 -> 270; else -> 0 } } catch (_: Throwable) { 0 })
}
/** 5.20 : une vidéo où la liste défile. Une image toutes les 0,6 s environ, 120 au plus : une ligne floue est relue sur les images d'après. */
private fun lireVideo(f: File, avance: (Int, Int) -> Unit, lire: (Bitmap) -> Unit) { val r = MediaMetadataRetriever(); try { r.setDataSource(f.path)
    val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: throw java.io.IOException("vidéo illisible"); val l = PhotoJeu.instants(d)
    for ((k, t) in l.withIndex()) { if (k % 10 == 0) avance(k + 1, l.size); val b = r.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST) ?: continue; val m = maxOf(b.width, b.height); val p = if (m > 1920) Bitmap.createScaledBitmap(b, b.width * 1920 / m, b.height * 1920 / m, true) else b; try { lire(p) } catch (_: Throwable) { }; if (p !== b) p.recycle(); b.recycle() }
} finally { try { r.release() } catch (_: Throwable) { } } }

/** Le résultat, en haut des trophées. Rien ne change avant la réponse du joueur. */
internal fun MainActivity.cartePhoto(): View? {
    val r = PhotoJeu.lecture; if (r == null) { val m = PhotoJeu.message; if (m.isEmpty()) return null; return card(title("📷 La photo du jeu").apply { tag = "fixe" }, texte(m, 16f, ACCENT, true), button("Fermer") { PhotoJeu.message = ""; rebuildKeepScroll() }) }
    val v = arrayListOf<View>(title("📷 Ce que j'ai lu").apply { tag = "fixe" }); val g = JEUX_REGLAGE.firstOrNull { it.id == r.jeu }; fun fermer() { PhotoJeu.lecture = null; rebuildKeepScroll() }
    if (g != null) v.add(texte("${g.emoji} ${g.nom}", 16f, TEXT, true)); listOfNotNull(r.niveau?.let { "Niveau $it" }, r.temps?.let { "$it de jeu" }).takeIf { it.isNotEmpty() }?.let { v.add(label(it.joinToString(" · "))) }
    if (g != null && r.quete != null) { v.add(texte("Chapitre ${r.quete.chapitre} : « ${r.quete.fr} »", 19f, ACCENT, true)); v.add(body("C'est bien la quête principale où tu en es ?")); v.add(button("Oui, c'est ici") { garderPosition(g.id, tropheesDe(g.id), r.quete.chapitre - 1); fermer(); toast("C'est noté") }) }
    else if (r.finies.isEmpty()) v.add(body(if (g != null && r.acte != null) "Tu es dans l'${r.acte}, mais je ne vois pas la quête. Ouvre le journal des quêtes pour que son nom soit visible." else if (g != null) if (r.secondaires.isNotEmpty()) "Pas de quête principale sur cette photo." else "Je ne vois pas la quête principale. Ouvre le journal des quêtes pour que son nom soit visible." else "Je ne reconnais aucune quête. Je situe l'histoire dans Dragon Age: The Veilguard, et je reconnais les quêtes secondaires dont j'ai le nom français. Une photo de face et sans reflet aide beaucoup.").apply { maxLines = 8 })
    if (g != null) for (a in r.annexes) tropheesDe(g.id).firstOrNull { CorrespondanceJeu.normaliser(it.nomEn.ifEmpty { it.nom }) == CorrespondanceJeu.normaliser(a.trophee) }?.let { t -> v.add(label("Quête en cours : « ${a.fr} »")); if (t.acquis) v.add(body("Tu as déjà son trophée.")) else v.add(button("🗺️ Voir l'itinéraire du trophée") { ouvrirTrophee(t) }) }
    if (g != null && r.finies.isNotEmpty()) { val s = r.finies; v.add(texte("✨ ${s.size} quête${if (s.size > 1) "s finies, cochées" else " finie, cochée"}", 17f, CouleursSections.JEUX, true)); v.add(texte(s.joinToString("\n") { "☑  ${it.nom}" }, 15f, TEXT)); v.add(button("Annuler : elles ne sont pas finies") { cocherQuetes(g.id, s, false); fermer(); toast("Décochées") }); if (r.secondaires.isEmpty()) v.add(button("📜 Toutes les quêtes") { fermer(); ouvrirQuetes(g.id) }) }
    if (g != null && r.secondaires.isNotEmpty()) { val s = r.secondaires; val f = quetesFaites(g.id); v.add(label("${s.size} quête${if (s.size > 1) "s" else ""} secondaire${if (s.size > 1) "s" else ""} sur la photo")); v.add(texte(s.joinToString("\n") { (if (it.cle in f) "☑  " else "☐  ") + it.nom }, 15f, TEXT))
        if (s.any { it.cle !in f }) v.add(button("Elles sont finies : les cocher") { cocherQuetes(g.id, s, true); toast("Cochées"); rebuildKeepScroll() }); v.add(button("📜 Toutes les quêtes") { fermer(); ouvrirQuetes(g.id) }) }
    if (g != null && r.quete != null) v.add(button("Non, je suis ailleurs") { PhotoJeu.lecture = null; choisirPosition(g) }); v.add(button("D'autres photos") { choisirPhotoJeu() }); v.add(button("Fermer") { fermer() })
    return card(*v.toTypedArray())
}
