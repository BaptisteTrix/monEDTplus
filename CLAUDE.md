# CLAUDE.md — MonEDT+

Fichier lu automatiquement par Claude Code. Il résume la conversation qui a créé l'app, pour pouvoir la modifier depuis n'importe quel ordinateur ou n'importe quelle nouvelle conversation.

## Qui / comment travailler
- L'utilisateur (Baptiste, étudiant BUT Informatique, Université Toulouse Capitole) parle français : réponses, commentaires de code et messages de commit **en français**.
- Il teste l'app sur son téléphone et envoie des captures d'écran : l'interface doit rester **fidèle à son ancienne app « MonEDT 1.6 »** (dégradé de l'en-tête, bande LUN–DIM, cartes de cours, écran « Personnaliser », icône bordeaux avec calendrier).
- Valider chaque étape en **compilant** (`./gradlew assembleRelease`). Aucun émulateur n'est disponible : dire clairement ce qui n'a pas pu être testé sur téléphone.
- Demander la permission avant tout téléchargement, tout envoi sur GitHub, tout secret.

## Le projet
Application Android (Kotlin, Jetpack Compose, Material 3, minSdk 26) pour consulter l'emploi du temps **ADE** de l'IUT (`https://ade25-edt.ut-capitole.fr/portal/planning/calendar`).
Identifiant : `com.baptiste.monedt.plus` (s'installe à côté de l'ancienne MonEDT). Nom affiché : « MonEDT+ ».

Fonctions :
- **Mon EDT** : planning des groupes choisis (jour / semaine, glissement entre jours, cours en cours avec temps restant).
- **Salles** : salle libre ou occupée à une date et une heure, planning de chaque salle.
- **Salle info** : plage horaire → salles informatiques libres.
- **Profs** : emploi du temps des professeurs du BUT Informatique.
- **Personnaliser** (menu ⋮) : thème, couleurs, image de fond, vue à l'ouverture, week-end. **Mise à jour de l'application** : télécharge la dernière release GitHub.

## Fichiers (`app/src/main/java/com/baptiste/monedt/`)
- `Ade.kt` : WebView + appels à l'API ADE, arbre des ressources, événements, fusion des doublons (`merged()`).
- `Planning.kt` : vue unique de planning (`PlanningView`) réutilisée pour mon EDT, une salle ou un professeur ; pagers jour/semaine ; `DayStrip` (cercle blanc qui suit le doigt) ; cartes de cours.
- `Tools.kt` : écrans Salles, Salle info, Profs (`InfoData` reconstitue les profs).
- `Groups.kt` : choix des groupes suivis. `SettingsScreen.kt` : Personnaliser. `Theme.kt` : couleurs (12 couleurs, Framboise par défaut). `Prefs.kt` : réglages.
- `Updater.kt` / `UpdateDialog.kt` : mise à jour via les Releases GitHub. `MainActivity.kt` : racine + barre de sections.

## Comment ADE fonctionne (découvert en lisant le JS public du portail)
- Connexion CAS (`sso.ut-capitole.fr`) faite **par l'utilisateur** dans la WebView. L'app n'enregistre aucun mot de passe ni jeton.
- Une fois connecté : `POST /portal/RestApi/portal/ssologin` (cookies de session) → `data.authData.accessToken` à envoyer en `Authorization: Bearer`. Les appels sont faits **depuis la page** (`fetch`), jamais avec un jeton copié ailleurs.
- `GET .../projects/8/resourcestree` : arbre des ressources. **Seules les catégories `classroom` (salles) et `trainee` (groupes) existent** pour un étudiant ; pas `instructor`.
- `GET .../projects/8/resourcesEventsPortal/resources;ID1;ID2/startdate;MMJJAAAA/enddate;MMJJAAAA/level;=8/field;Nom;CODEZ_RESOURCE;OWNER;` → `data[{id, events[{date "jj/MM/aaaa", startHour "08:00+01:00", endHour, name, eventParticipants[{id,name,category}]}]}]`. Catégories des participants : `trainee`, `instructor`, `classroom`.
- Les **professeurs** sont donc reconstitués à partir des cours de tous les groupes du département « IUT Departement Informatique » (liste = profs des 4 prochaines semaines). Leur planning est filtré depuis ces cours.
- Les salles informatiques sont repérées par un nom de catégorie contenant « informatique » : à vérifier si l'onglet « Salle info » est vide.

## Compiler et publier
- Compiler : `./gradlew assembleRelease` (JDK 17, SDK Android 35). Sur le PC d'origine : JDK/Gradle/SDK dans `C:\Users\Utilizateur\android-build`.
- **Publication automatique** : chaque `git push` sur `main` lance `.github/workflows/build.yml` qui compile, signe et publie l'APK dans les Releases (`v<numéro de build>`). Le numéro de version = numéro de build GitHub (`VERSION_CODE`).
- **Signature** : clé `monedt-release.jks` stockée **uniquement** dans les secrets GitHub (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) et en copie privée sur le PC d'origine. **Ne jamais la committer.** Si elle est perdue, plus aucune mise à jour n'est possible. Garder le même `applicationId` et la même clé.
- La première installation depuis la CI exige de **désinstaller** les anciennes versions 2.x (signées avec une clé de debug).

## Pièges connus
- Windows : `mergeDexRelease` peut échouer (« fichier utilisé par un autre processus ») → `gradle --stop` puis relancer avec `--no-daemon`.
- Le premier build sans accès réseau échoue : le cache Gradle doit être chaud (`--offline` seulement après un premier build).
- Les couleurs et tailles de l'interface ont été calées sur des captures de l'ancienne app (taille d'une heure en vue semaine 56 dp, titre du mois qui rétrécit pour ne pas déborder, boutons date/heure qui se partagent la largeur).
- Navigation par pagers : le glissement est la **source de vérité** (`selected` suit `currentPage`) ; toute navigation (clic sur un jour, date, « Aujourd'hui », flèches) passe par `go()` qui fait défiler le pager. Ne pas réécrire `selected` directement, sinon le défilement se bloque à mi-chemin.

## Idées non faites
- Copier l'animation exacte de l'ancienne app (les deux vidéos fournies n'ont pas pu être lues).
- Mettre les autres écrans (Mes groupes, Salles, Profs) au même style de barre que « Personnaliser ».
