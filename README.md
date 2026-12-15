# MonEDT+

Application Android (Kotlin / Jetpack Compose) pour consulter l'emploi du temps ADE de l'IUT (Université Toulouse Capitole) :
mon planning, salles libres, salle informatique libre sur une plage horaire, emplois du temps des professeurs du BUT Informatique.

## Fonctionnement
- L'utilisateur se connecte lui-même à ADE dans une WebView ; l'app interroge ensuite l'API du portail avec sa session.
  Aucun mot de passe ni jeton n'est stocké.
- Le menu ⋮ propose « Mise à jour de l'application » : elle télécharge la dernière release de ce dépôt.

## Compilation
Chaque envoi sur `main` déclenche GitHub Actions (`.github/workflows/build.yml`) qui compile, signe et publie l'APK dans les Releases.
Secrets requis dans le dépôt : `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

Compilation locale : `./gradlew assembleRelease` (JDK 17 et SDK Android requis).
