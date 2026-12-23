# Manette Config (Android)

Appli Android de réglage et de test pour manette SCUF / DualSense.

## Fonctions
- **Manette** : détection Bluetooth/USB, identifiant, batterie (Android 12+), test de vibration
- **Test** : visualisation en direct des sticks, gâchettes et boutons (brut vs réglé)
- **Sticks** : zone morte, sensibilité, 28 courbes de réponse, inversion de l'axe Y
- **Gâchettes** : course complète / courte / instantanée, seuil, intensité de vibration
- **Palettes** : fiche d'assignation P1–P4, SAX, G1–G2 + vérification de la touche envoyée
- **Profils** : plusieurs profils, préréglages (FPS, Battle Royale, Basket/Sport, Course, Combat), partage/import JSON

## Limite
Android n'expose que les données standard d'une manette. Les réglages stockés dans la manette
(assignation des palettes, profils internes, firmware) utilisent le protocole propriétaire du
fabricant : ils se programment sur la manette ou via l'appli officielle.

## Obtenir l'APK
Onglet **Actions** → « Compiler l'APK » se lance à chaque envoi. Ouvre l'exécution terminée → **Artifacts** → `ManetteConfig-APK`.

## Voix
Les phrases enregistrées (`app/src/main/assets/voix`) sont une voix de synthèse : modèle Kokoro-82M (Apache 2.0), voix ff_siwis, corpus SIWIS (CC BY 4.0).
