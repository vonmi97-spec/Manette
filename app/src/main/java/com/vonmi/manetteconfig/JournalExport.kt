package com.vonmi.manetteconfig

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent

/*
 * Export du journal (3.481) : après un match, tout ce qui s'est passé part en texte (partage ou copie) pour l'analyser et ajuster seuils et courbes.
 * Le journal à l'écran garde les 30 derniers changements ; le journal d'export en garde JOURNAL_EXPORT_MAX, à l'heure près à la milliseconde.
 */
internal class EntreeExport(val ms: Long, val profil: Int, val element: String, val raison: String, val cible: String, val ecrit: Boolean)
internal val journalExport = ArrayDeque<EntreeExport>()
internal const val JOURNAL_EXPORT_MAX = 30000   // 3.522 : longues sessions (3000 avant)

internal fun noterExport(ms: Long, profil: Int, element: String, raison: String, cible: String, ecrit: Boolean) {
    journalExport.addLast(EntreeExport(ms, profil, element, raison, cible, ecrit))
    while (journalExport.size > JOURNAL_EXPORT_MAX) journalExport.removeFirst()
}

private fun heureMs(ms: Long): String = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.FRANCE).format(java.util.Date(ms))

/** Une ligne du journal exporté (fonction pure, testée). */
internal fun ligneExport(e: EntreeExport): String =
    "${heureMs(e.ms)} | P${e.profil + 1} | ${e.element} | ${e.raison} | ${e.cible} | ${if (e.ecrit) "écrit" else "rien écrit"}"

private val REGLE_VALEUR = Regex("^[a-z0-9]+:[a-z_]")
private val REGLE_CLE = Regex("^(s[A-Z][A-Za-z0-9]*|g[A-Z][A-Za-z0-9]*|tient|relache)_(\\d+)(_\\d+)*$")

/** Règles d'un profil : clés des changements automatiques (sticks, gâchettes) qui visent un réglage. Le profil est toujours le premier nombre de la clé. */
internal fun reglesDuProfil(toutes: Map<String, *>, pr: Int): List<String> =
    toutes.entries.filter { (k, v) ->
        val m = REGLE_CLE.matchEntire(k)
        v is String && REGLE_VALEUR.containsMatchIn(v) && m != null && m.groupValues[2] == pr.toString()
    }.map { "${it.key} = ${it.value}" }.sorted()

internal fun MainActivity.texteExportJournal(): String {
    val prefs = getSharedPreferences("etat", Context.MODE_PRIVATE)
    val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Throwable) { "?" }
    val sb = StringBuilder()
    sb.append("=== Journal Manette Config $version ===\n")
    sb.append("Exporté le ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.FRANCE).format(java.util.Date())}\n")
    sb.append("Profil actif sur la manette : ${scufProfile + 1}\n")
    sb.append("\n--- Jeu et pack par profil ---\n")
    for (pr in 0..2) {
        val jeux = JEUX_REGLAGE.filter { jeuReglageActif(it, pr) }
        val txt = if (jeux.isEmpty()) "aucun jeu" else jeux.joinToString(", ") { g ->
            val choix = prefs.getString("packJeu_${pr}_${g.id}", null)
            val id = packRetenu(choix, packParDefaut(pr, g.id), PACKS_JEU.filter { it.jeu == g.id }.map { it.id })
            "${g.nom} — pack ${PACKS_JEU.firstOrNull { it.jeu == g.id && it.id == id }?.nom ?: id ?: "?"}"
        }
        sb.append("Profil ${pr + 1} : $txt\n")
    }
    sb.append("\n--- Réglages des changements automatiques ---\n")
    sb.append("Vitesse ${prefs.getInt("vitesseAuto", 3)}, lissage ${prefs.getInt("lissageAuto", 0)}, coup rapide calibré : ${if (prefs.getBoolean("coupCalibre", false)) "oui" else "non"}\n")
    for (i in TEMPO_COUP.indices) sb.append("${TEMPO_COUP[i].nom} : ${tempoCoup(i)} ${TEMPO_COUP[i].unite}\n")
    for (i in SEUILS_REGLES.indices) sb.append("${SEUILS_REGLES[i].nom} : ${seuilRegle(i)} ${SEUILS_REGLES[i].unite}\n")
    for (pr in 0..2) {
        sb.append("\n--- Règles du profil ${pr + 1} ---\n")
        val regles = reglesDuProfil(prefs.all, pr)
        sb.append(if (regles.isEmpty()) "aucune\n" else regles.joinToString("\n", postfix = "\n"))
    }
    sb.append("\n--- Liaison Bluetooth (temps d'écriture) ---\n").append(texteMesuresLiaison(scuf.tramesRapide, scuf.msRapide, scuf.tramesEquilibre, scuf.msEquilibre)).append('\n')
    sb.append(texteLiaisonPlus()).append('\n')
    getSharedPreferences("etat", android.content.Context.MODE_PRIVATE).getString("bancTexte", null)?.let { sb.append(it).append('\n') }
    sb.append(comparaisonJournal()).append('\n')
    sb.append("Visées depuis l'ouverture : ${(ViseeSeule.totaux.keys + ViseeSeule.mesures.keys).joinToString(", ") { j -> val a = ViseeSeule.totaux[j]; val m = ViseeSeule.mesures[j]; "$j ${(a?.get(0) ?: 0) + (m?.depasses ?: 0)} dépassées, ${(a?.get(1) ?: 0) + (m?.courts ?: 0)} trop courtes" }.ifEmpty { "aucune" }}\nEffet gyroscope dans le stick : ${if (!EffetGyro.actif) "éteint" else if (EffetGyro.adapte) "adapté à la poussée" else "rapide partout"}, ${EffetGyro.poses} poses, ${EffetGyro.relances} relances dans le même sens, ${EffetGyro.freins} freins, ${EffetGyro.toupies} ralentis, ${EffetGyro.arcs} arcs bandés, R2 a tenu l'arc ${ArcTenu.poses} fois${FreinAppris.moments.keys.sorted().joinToString("") { ", $it à ${FreinAppris.texte(it)}" }}, ${EffetGyro.reprises} visées reprises de mémoire · gauche et droite : ${FreinAppris.ecarts.keys.sorted().joinToString(", ") { "$it, ${FreinAppris.texteCotes(it)}" }.ifEmpty { "même frein" }}${FreinAppris.comptes.entries.joinToString("") { " · $it".replace(it.value.toString(), it.value.joinToString("/")) }} · deux temps (stick gauche ; les deux dans 2K26 et FC 24) : ${if (PoseSport.actif) "allumé" else "éteint"}, ${PoseSport.poses} poses\n")
    sb.append("Vitesses choisies (sur 10) : ${JEUX_REGLAGE.mapNotNull { g -> (0..3).map { Vitesses.numero(Vitesses.de(g.id, it)) }.takeIf { l -> l.any { it != 7 } }?.let { l -> "${g.id} gauche ${l[0]}, L2 ${l[1]}, R2 ${l[2]}, droit ${l[3]}" } }.joinToString(" · ").ifEmpty { "toutes normales" }}\n")   // 22.7
    sb.append("Score des vitesses de visée : ${journalScores()}\n")   // 22.8
    sb.append("Demi-course : ${DemiCourse.allumees.sorted().joinToString(", ") { it.removePrefix("demiCourse_").replace("_0", " L2").replace("_1", " R2").replace("_2", " stick gauche").replace("_3", " stick droit") }.ifEmpty { "éteinte" }}\n")   // 22.9
    sb.append("Vitesse du tir 2K26 : ${titreVitesseTir()}\n")   // 23.4
    sb.append("Déclic du lâcher : ${DeclicLacher.niveaux.entries.sortedBy { it.key }.joinToString(", ") { "${it.key} ${it.value + 1}" }.ifEmpty { "1 partout" }}\n")   // 23.5
    sb.append("Accélération (0 L2, 1 R2, 2 gauche, 3 droit) : ${Acceleration.niveaux.entries.sortedBy { it.key }.joinToString(", ") { "${it.key.removePrefix("accel_")} ${it.value + 1}" }.ifEmpty { "éteinte" }}\n")   // 23.7
    sb.append("Visée ralentie : ${ViseeLente.niveaux.entries.sortedBy { it.key }.joinToString(", ") { "${it.key} ${ViseeLente.PARTS[it.value]} %" }.ifEmpty { "non" }}\n")   // 24.4
    sb.append("Caméra seule sans la gâchette de visée : ${if (CameraSeule.actif(getSharedPreferences("etat", android.content.Context.MODE_PRIVATE), scufProfile, 1)) "oui" else "pas dans ce jeu"}\n")   // 24.5
    sb.append("Réglage en une touche : ${JEUX_REGLAGE.mapNotNull { g -> reglageChoisi(g.id)?.let { "${g.id} ${TroisReglages.NOMS[it]}${if (TroisReglages.enPlace(g.id) != it) " affiné" else ""}" } }.joinToString(", ").ifEmpty { "aucun, ses réglages à lui" }}\n")   // 24.6
    sb.append("Nuance des techniques en demi-course : oui, un cran au plus\n")   // 25.0
    sb.append("Déclic seul : ${if (DeclicSeul.actif) "allumé" else "éteint"}, en place dans ${JEUX_REGLAGE.filter { DeclicSeul.stick(it.id, 0) || DeclicSeul.stick(it.id, 1) }.joinToString(", ") { it.id }.ifEmpty { "aucun jeu" }}\n")   // 25.1
    sb.append("Réglages en une touche : ${if (getSharedPreferences("etat", android.content.Context.MODE_PRIVATE).getBoolean(TroisReglages.ANNEAU, false)) "version anneau" else "sans anneau"}\n")   // 27.2
    sb.append("Tir avec l'anneau, 2K26 : ${if (TirAnneau.cran == 0) "sans anneau" else "palier ${TirAnneau.cran} sur 10"}, toute la force à ${Math.round(TirAnneau.plein * 100)} % · ${TirAnneau.bilan(TirAnneau.tirs)?.let { b -> "${b.n} tirs · " + TirAnneau.texte(b).replace("\n", " · ") } ?: "${TirAnneau.tirs.size} tirs"}\n")   // 27.0
    sb.append("Anneau du stick gauche : ${if (AnneauGauche.niveau == 0) "aucun" else "le stick s'arrête vers ${AnneauGauche.niveau} %"}\n")   // 26.6
    sb.append("Arrêt net tout seul : ${ArretAuto.comptes.entries.sortedBy { it.key }.joinToString(", ") { (j, c) -> "$j cran ${c.cran + 1}, ${c.n} tenues, coupées en trop ${c.coupes.drop(1).joinToString("/")}" }.ifEmpty { "pas encore de mesure" }}\n")   // 25.4
    sb.append("Départ ferme : ${DepartFerme.niveaux.entries.sortedBy { it.key }.joinToString(", ") { "${it.key.removePrefix("departFerme_")} ${it.value}" }.ifEmpty { "non" }}\n")   // 24.9
    sb.append("Dureté du gyroscope : ${GyroDur.JEUX.sorted().joinToString(", ") { "$it ${GyroDur.de(it) + 1} ${GyroDur.OU[GyroDur.ou(it)]}" }}\n")   // 24.8
    sb.append("Slow motion : ${SlowMotion.MODES[SlowMotion.mode]}, ${SlowMotion.NOMS[SlowMotion.force]}, ${SlowMotion.fois} fois\n")   // 24.3
    sb.append("Déclic de visée : ${TripleCamera.VISEE.keys.filter { DeclicVisee.possible(it) }.joinToString(", ") { "$it ${DeclicVisee.de(it) + 1}" }}\n")   // 24.2
    sb.append("Déclic : ${Declic.niveaux.entries.sortedBy { it.key }.joinToString(", ") { "${it.key} ${it.value + 1}" }.ifEmpty { "1 partout" }}\n")   // 23.3
    sb.append("Batterie du téléphone : ${batteriePartie.texte()}\n")   // 22.4
    sb.append("Filet des courbes : ${FiletCourbes.lectures} relues après un effet, ${FiletCourbes.reparees} remises en place\n")   // 21.9
    sb.append("Tir sans secousse : ${journalSansSecousse()}\n")   // 21.7
    sb.append("Visée avec le gyroscope : ${ViseeGyro.actifs.joinToString(", ") { j -> "$j (cran ${ViseeSeule.texte(j, ViseeSeule.cran(j))})" }.ifEmpty { "éteinte" }}\n")
    sb.append("Touches gardées après le lâcher de L2 et R2 : ${LacherTranquille.attentes} fois\n")
    sb.append("Écritures refusées par le Bluetooth : ${scuf.ecrituresRefaites} refaites, ${scuf.ecrituresAbandonnees} abandonnées · retours de profil perdus : $retoursPerdus · liaison coupée ${scuf.coupures} fois${if (scuf.retourMs > 0L) ", revenue en ${scuf.retourMs} ms au plus" else ""} · retrouvée par la veilleuse ${scuf.veilleuses} fois\n")
    sb.append(texteBoutonsBruts()).append('\n')   // 3.527
    sb.append("\nCourse de L2 : ${courseGachettes(0)} %, de R2 : ${courseGachettes(1)} %, du stick gauche : ${courseStick(0)} %, du stick droit : ${courseStick(1)} % · préréglages en degrés : ${DegresFoot.JEUX.joinToString(", ") { j -> "$j ${degresJeu(j, 0)?.id ?: "aucun"}/${degresJeu(j, 1)?.id ?: "aucun"}" }} · ${titreSymbiose()} · angles L2 : ${resumeAnglesG(0)} · R2 : ${resumeAnglesG(1)} · angles gauche : ${resumeAngles(0)} · droit : ${resumeAngles(1)} · interrupteur au dos : L2 ${texteInterrupteur(0)}, R2 ${texteInterrupteur(1)}\n"); sb.append(texteReperes()).append("\n").append(textePouce()).append("\n").append(texteCentre()).append("\nHauteur des sticks : ").append(detailHauteurs()).append("\nFermeté : ").append((detailFermeteSticks() + "\n" + detailFermeteG() + "\n" + detailRebondG())).append(", zones fixes ${AntiRebond.zone(0)} et ${AntiRebond.zone(1)} % · remontées de gâchette ignorées : L2 ${RebondG.filtres[0].ignores}, R2 ${RebondG.filtres[1].ignores}\n"); sb.append("\n--- L2 et R2 changent des touches ---\n").append(texteTouchesL2()).append("\n\n--- Erreurs rattrapées ---\n").append(Erreurs.texte()).append('\n')   // 5.52
    sb.append("Lâcher : stick gauche ${LacherLourd.NOMS[LacherLourd.niveau]}${if (Centrifuge.actif) " + force centrifuge (${Centrifuge.virages} virages)" else ""}, stick droit ${LacherLourd.NOMS[LacherLourd.droit]} (2K26 : ${LacherLourd.NOMS[LacherLourd.nba]}), R2 ${LacherLourd.NOMS[LacherLourd.r2]}, L2 ${if (LacherL2.actif) "lourd (posé ${LacherL2.poses} fois)" else "comme maintenant"}\n")   // 17.8, 17.9
    sb.append("L2 et R2 en un seul changement : ${detailPalettesPretes()} · quitté pendant la tenue ${PalettesPretes.quittees} fois, refus ${PalettesPretes.refus}, à remettre : ${PalettesPretes.ecrire(PalettesPretes.note).ifEmpty { "rien" }}\n")   // 18.1
    sb.append("SGL : ${detailSgl().substringBefore(" :").lowercase()}\n")   // 18.0
    sb.append("Préréglages : nouveaux dans ${PresetsNeufs.jeux.joinToString(", ").ifEmpty { "aucun jeu" }}\n")   // 17.6
    sb.append("Amplitude : ${detailAmplitude()} · sticks ${detailAmplitudeS().replace("\n", ", ").lowercase()}\n")   // 17.5
    sb.append("Deux étages : ${detailDeuxEtages()}\n")   // 17.3
    if (TestTouches.compteur.total > 0) sb.append("\n--- Test des touches ---\n").append(TestTouches.compteur.texte()).append("\n")   // 17.1
    if (TestDongle.texte.isNotEmpty()) sb.append("\n--- Test du dongle ---\n").append(TestDongle.texte).append("\n")   // 14.3
    sb.append("Aide pendant le jeu : ${if (SansAide.actif) "éteinte, rien ne s'écrit tout seul" else "allumée"}\n")   // 27.3
    sb.append("Réglage en ligne : ${if (EnLigne.actif) EnLigne.NOMS[EnLigne.version].lowercase() else "non"}\n")   // 13.5
    sb.append("Latitude des sticks : gauche ${Latitude.NOMS[Latitude.niveaux.get(0)]}, droit ${Latitude.NOMS[Latitude.niveaux.get(1)]}\n")   // 13.4
    sb.append("Visée du stick droit : ${(if (Visee.precise) "précise, crans " + ViseeSeule.signature().ifEmpty { "de départ" } + ViseeSeule.mesures.entries.joinToString("") { (j, m) -> " · $j : ${m.depasses} dépassées, ${m.courts} trop courtes" } else Visee.nom(Visee.niveaux))}${Visee.mesure()?.let { " · $it" } ?: ""}\n")   // 15.4
    sb.append("Visée pendant le tir : ${ViseeTir.NOMS[ViseeTir.crans]}, posée ${ViseeTir.fois} fois\n")   // 15.8
    sb.append("Volant à part : ${VolantAPart.NOMS[VolantAPart.niveau]}, posé ${VolantAPart.fois} fois · tir à part ${TirAPart.NOMS_GACHETTES[TirAPart.gachettes]}\n")   // 15.9
    sb.append("Dribbles : ${if (DribbleDeux.actif) "en deux temps" else "comme avant"}\n")   // 16.5
    sb.append("Tir à part : ${TirAPart.NOMS[TirAPart.niveau]}${TirAPart.mesure()?.let { " · $it" } ?: ""}\n")   // 15.7
    sb.append("Altitude des sticks : gauche ${Altitude.NOMS[Altitude.niveaux.get(0)]}, droit ${Altitude.NOMS[Altitude.niveaux.get(1)]}\n")   // 14.8
    sb.append("Longitude des sticks : gauche ${Longitude.NOMS[Longitude.niveaux.get(0)]}, droit ${Longitude.NOMS[Longitude.niveaux.get(1)]}\n")   // 14.7
    sb.append("Réglages en attente de la manette : ${Attente.resume(Attente.notes) { it }.ifEmpty { listOf("aucun") }.joinToString(", ")}\n")   // 13.2
    sb.append("Mode prudent : ${if (modePrudent()) "actif (nouveautés depuis la 3.513 coupées)" else "non"}\n")
    sb.append("\n--- Coup d'avance (enchaînements) ---\n").append(texteCoupDAvance()).append('\n')   // 3.535
    sb.append("\n").append(texteEnregistrementActuel()).append('\n')   // 3.540
    // 3.566 : ces bilans n'étaient affichés qu'à l'écran
    sb.append("\n--- IA ---\n").append(TempsBascule.texte()).append("\nTirs reconnus juste après un dribble : ${ApresDribble.tirs}\n").append(texteFeinte()).append('\n').append(texteIaFigee())   // 3.631
        .append('\n')
    sb.append(texteCorrection()).append('\n').append(texteTirPrioritaire()).append('\n').append(texteGachettes572()).append('\n')
    if (Livre.actif) sb.append("\n--- Livre des techniques ---\n").append(Livre.ecrire(comptesLivre())).append("\nGestes étouffés par la courbe : ${Livre.etouffes}, sortie lue : ${Livre.sortieLue}\n").append(texteAnnonces()).append("\n")   // 5.0
    testAveugle()?.let { sb.append("Test à l'aveugle : ").append(if (it.fini) resultatAveugle(it) else "manche ${it.notes.size + 1} sur ${it.ordre.length}").append("\n") }
    if (DepartOr.lances > 0) sb.append("\nCourbe d'or : ${DepartOr.lances} départs rapides lancés\n")   // 4.8
    sb.append("\n--- Coach de tir ---\n").append(texteCoach()).append('\n')
    sb.append("\n--- Évolution du pack ---\n").append(texteEvolution()).append('\n').append(texteMatchs()).append('\n')   // 3.547
    sb.append("\n--- Bilan de session (propositions : rien n'est appliqué) ---\n").append(texteBilans()).append('\n')   // 3.539
    sb.append("\n--- Carte de vos positions (courbes sur mesure) ---\n").append(texteCartes()).append('\n')   // 3.537
    sb.append("\n--- Tranches de 15 minutes (pack, mode, gestes, écritures) ---\n").append(texteTranches()).append('\n')
    sb.append("\n--- Coup anticipé (bilan par jeu) ---\n").append(bilanAnticipationTexte()).append('\n')
    sb.append("\n--- Statistiques (total, dernière minute) ---\n")
    val tri = statsTotal.entries.sortedByDescending { it.value }
    sb.append(if (tri.isEmpty()) "aucune\n" else tri.joinToString("\n", postfix = "\n") { (cle, n) -> "$cle : $n, ${parMinute(cle)}/min" })
    sb.append("\n--- Journal (${journalExport.size} lignes, du plus ancien au plus récent) ---\n")
    sb.append("heure | profil | élément | règle | réglage visé | résultat\n")
    for (e in journalExport) sb.append(ligneExport(e)).append('\n')
    return sb.toString()
}

internal fun MainActivity.partagerJournal() {
    val texte = texteExportJournal()
    try {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Journal Manette Config")
            putExtra(Intent.EXTRA_TEXT, texte)
        }
        startActivity(Intent.createChooser(i, "Envoyer le journal"))
    } catch (_: Throwable) { copierJournal() }
}

internal fun MainActivity.copierJournal() {
    try {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Journal Manette Config", texteExportJournal()))
        toast("Journal copié : colle-le dans la conversation")
    } catch (_: Throwable) { toast("Copie impossible") }
}


/*
 * 3.483 : le journal s'enregistre en fichier texte (le copier-coller coupait vers 200 lignes). Android demande où l'enregistrer, puis propose de l'envoyer.
 */
internal const val DEMANDE_FICHIER_JOURNAL = 4811

internal fun nomFichierJournal(ms: Long): String =
    "journal-manette-" + java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.FRANCE).format(java.util.Date(ms)) + ".txt"

internal fun MainActivity.enregistrerJournal() {
    try {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/plain"
            putExtra(Intent.EXTRA_TITLE, nomFichierJournal(System.currentTimeMillis()))
        }
        startActivityForResult(i, DEMANDE_FICHIER_JOURNAL)
    } catch (_: Throwable) { partagerJournal() }
}

internal fun MainActivity.journalEnregistreDans(uri: android.net.Uri) {
    try {
        contentResolver.openOutputStream(uri)?.use { it.write(texteExportJournal().toByteArray(Charsets.UTF_8)) } ?: throw IllegalStateException()
        toast("Journal enregistré")
        val envoi = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(envoi, "Envoyer le fichier du journal"))
    } catch (_: Throwable) { toast("Enregistrement impossible : utilise « Envoyer le journal »") }
}


/** 3.498 : temps moyen d'un envoi à la manette, lien rapide et lien équilibré (fonction pure, testée). */
internal fun texteMesuresLiaison(nR: Int, msR: Long, nE: Int, msE: Long): String {
    if (nR + nE == 0) return "aucun envoi mesuré"
    fun ligne(nom: String, n: Int, ms: Long) = if (n == 0) "$nom : aucun envoi" else "$nom : $n envois, ${ms / n} ms en moyenne"
    return ligne("Lien rapide", nR, msR) + "\n" + ligne("Lien équilibré", nE, msE)
}
