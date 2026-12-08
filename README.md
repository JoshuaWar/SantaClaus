# 🎅 Application « Père Noël » pour Android

Un Père Noël animé qui parle, raconte des blagues, discute avec l'enfant et se met à jour tout seul.

## Ce que fait l'application

- **Visage animé** : il cligne des yeux, regarde autour de lui, bouge la bouche et la moustache quand il parle, et la neige tombe.
- **Touche le visage** : il dit une phrase festive au hasard (blagues, petites histoires, compte à rebours avant Noël, phrases ajoutées par les parents).
- **Micro ou clavier** : l'enfant lui parle et il répond grâce à une IA (Claude d'Anthropic ou ChatGPT d'OpenAI). Des règles strictes l'empêchent d'aborder les sujets délicats : il renvoie gentiment vers un adulte et revient à la magie de Noël.
- **Réglages** (roue dentée en haut à droite) : prénom, âge, informations et consignes pour le Père Noël, phrases personnalisées, clé d'IA, choix de la voix, grave/aigu, vitesse.
- **Mise à jour automatique** : à chaque ouverture, l'application regarde sur GitHub s'il existe une version plus récente, la télécharge et lance l'installation.

## Installation (environ 10 minutes, une seule fois)

### 1. Mettre le projet sur GitHub
1. Créez un compte gratuit sur <https://github.com> si besoin.
2. Cliquez **New repository**, nommez-le par exemple `PereNoel`, choisissez **Public** (obligatoire pour que le téléphone puisse télécharger les mises à jour), puis **Create repository**.
3. Cliquez **uploading an existing file**, glissez-déposez **tout le contenu** du dossier `PereNoel` (y compris le dossier `.github`), puis **Commit changes**.
   - Astuce : sur Mac et Windows, le dossier `.github` peut être masqué. Si vous ne le voyez pas, créez le fichier à la main sur GitHub : **Add file → Create new file**, nommez-le `.github/workflows/build.yml` et collez-y le contenu du fichier fourni.

### 2. Laisser GitHub fabriquer l'application
1. Ouvrez l'onglet **Actions** du dépôt : la construction démarre toute seule (environ 5 minutes).
2. Quand elle est verte ✅, allez dans **Releases** (colonne de droite de la page du dépôt) : vous y trouvez `PereNoel.apk`.

### 3. Installer sur le téléphone Android
1. Sur le téléphone, ouvrez la page **Releases** du dépôt et téléchargez `PereNoel.apk`.
2. Ouvrez le fichier. Android demande d'autoriser l'installation depuis le navigateur : acceptez.
3. Lancez **Père Noël** 🎅.

### 4. Activer la conversation (facultatif mais recommandé)
1. Créez une clé d'API :
   - Anthropic (Claude) : <https://console.anthropic.com> → *API Keys*
   - ou OpenAI (ChatGPT) : <https://platform.openai.com/api-keys>
2. Dans l'application : roue dentée → *Conversation* → choisissez le fournisseur et collez la clé.

La clé reste uniquement sur le téléphone. Les conversations sont facturées par le fournisseur (en général quelques centimes pour une longue discussion). Pensez à fixer une limite de dépense dans votre compte.

Sans clé, le Père Noël fonctionne quand même : il dit ses phrases festives.

## Mettre à jour l'application

Chaque modification envoyée sur GitHub (branche `main`) crée automatiquement une nouvelle version (1.0.2, 1.0.3…).
À la prochaine ouverture, l'application la télécharge et Android affiche **Mettre à jour ?** : il suffit d'accepter.
La première fois, Android demande d'autoriser **« Installer des applications inconnues »** pour le Père Noël : l'application ouvre directement le bon réglage.

Vous pouvez aussi forcer la vérification : Réglages → *Mises à jour* → **Vérifier maintenant**.

## Voix réaliste (facultatif)
Dans Réglages → *Voix réaliste (IA)* :
- **ElevenLabs (recommandé)** : créez un compte sur <https://elevenlabs.io> (il existe une petite offre gratuite), copiez votre clé (profil → *API Keys*), collez-la, puis touchez **Charger mes voix** pour choisir une voix d'homme âgé et chaleureuse. Par défaut : « George ».
- **OpenAI** : utilise la même clé que la conversation si vous avez choisi OpenAI. Attention, OpenAI arrête ce service le 6 janvier 2027.
- Les phrases déjà prononcées sont gardées sur le téléphone : elles ne sont payées qu'une fois.
- Si la voix réaliste ne répond pas (pas d'Internet, crédit épuisé…), la voix du téléphone prend automatiquement le relais.

## Conseils
- **Voix du téléphone** : dans les réglages, testez les voix françaises du téléphone et baissez « Grave ↔ aigu » pour une voix de Père Noël plus grave. Si aucune voix n'est proposée, installez « Services vocaux Google » depuis le Play Store.
- **Consignes** : exemples utiles : « Félicite-la pour sa dent tombée », « Rappelle-lui gentiment de ranger sa chambre », « Ne parle pas de la neige, il n'y en a pas chez nous ».

## Pour les développeurs
- Projet Android en Kotlin, sans bibliothèque externe (Android 8.0 minimum).
- Compilation : `gradle assembleRelease` (Gradle 8.9, JDK 17) ou ouvrir le dossier dans Android Studio.
- La clé de signature `app/perenoel.keystore` est incluse pour que toutes les versions aient la même signature (sans elle, Android refuse les mises à jour). Ne la changez pas après la première installation.
