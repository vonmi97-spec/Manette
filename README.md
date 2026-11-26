# Manette Config (Android)

Appli Android de réglage et de test pour manette SCUF / DualSense.

## Fonctions
- **Manette** : détection Bluetooth/USB, identifiant, batterie (Android 12+), test de vibration
- **Test** : visualisation en direct des sticks, gâchettes et boutons (brut vs réglé)
- **Sticks** : zone morte, sensibilité, 5 courbes de réponse, inversion de l'axe Y
- **Gâchettes** : préréglages par type de jeu, course complète / courte / instantanée, seuil, intensité de vibration
- **Palettes** : détection guidée des touches, fiche d'assignation P1–P4, SAX, G1–G2 + vérification de la touche envoyée
- **Profils** : plusieurs profils, préréglages (FPS, Battle Royale, Basket/Sport, Course, Combat), partage/import JSON

## Limite
Les réglages de sticks et de gâchettes s'appliquent au testeur et au profil de l'appli : ils ne
modifient pas la manette. Seule l'assignation des palettes et boutons peut être écrite dans la
mémoire d'une SCUF Omega (onglet SCUF ⚡, expérimental). Le reste (firmware, etc.) passe par
l'appli officielle.

## Signature fixe (pour mettre à jour sans désinstaller)
1. Crée la clé une seule fois (sur un ordinateur ou un Codespace) et garde-la en lieu sûr :
   `keytool -genkeypair -keystore manette.jks -alias manette -keyalg RSA -keysize 2048 -validity 10000`
   Choisis un mot de passe et ne mets jamais `manette.jks` dans le dépôt.
2. Convertis-la en texte : `base64 -w0 manette.jks` (macOS : `base64 -i manette.jks`).
3. Dans GitHub : **Settings → Secrets and variables → Actions**, ajoute
   `KEYSTORE_BASE64` (le texte obtenu) et `KEYSTORE_PASSWORD` (le mot de passe).
4. La première installation avec cette clé demande de désinstaller l'ancienne appli :
   partage d'abord tes profils (onglet Profils) pour les réimporter ensuite.

Sans ces secrets, l'APK est signé avec une clé debug temporaire.

## Obtenir l'APK
1. Envoie ce dossier dans un dépôt GitHub.
2. Onglet **Actions** → « Compiler l'APK » se lance tout seul (~5 min).
3. Ouvre l'exécution terminée → **Artifacts** → `ManetteConfig-APK` → décompresse et installe `ManetteConfig.apk`.
