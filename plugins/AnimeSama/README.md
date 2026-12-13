# Anime-Sama

- ID : `AnimeSama` ; version courante : `4`.
- Provenance : fichier et sources de l'archive `AnimeSama-Cloudstream.zip` fournie par l'utilisateur dans cette conversation. Attribution conservée : `AnimeSamaCommunity`.
- Sources courantes : `sources/AnimeSama/` ; licence conservée dans ce projet source.
- SHA-256 du binaire original : `32eef0dceaf5c544842a9068746b98993e41c3cb84d1980e99fadd5b1644b74f`.

## Compilation

Avec JDK 17 et Android SDK 35, depuis `sources/AnimeSama/` :

```sh
chmod +x gradlew
./gradlew :AnimeSama:testDebugUnitTest :AnimeSama:make --no-daemon
```

Consulter `docs/ADDING_PLUGINS.md` pour la copie du résultat, la version et la génération du catalogue. Le projet original dépend de l'API Cloudstream `pre-release` ; le build n'est pas entièrement figé.

## Version 2

- Lit les listes incluses dans les pages de saison et récupère les lecteurs de l'épisode choisi. Le format historique `episodes.js` reste pris en charge.
- Binaire compilé avec Kotlin 2.1.0 et D8 8.7.18 avec l'API Cloudstream pre-release. Sept tests JUnit ont réussi.
- Sur les pages de la première saga de One Piece, le code détecte 61 épisodes en VF et 61 en VOSTFR. Le site renvoie un lecteur pour le premier épisode VOSTFR.
- Le serveur Windows propose le binaire v2 en remplacement de la v1. Installation et lecture de la v2 sur Chromecast à confirmer.

## Version 3

- Analyse chaque script de fiche indépendamment. Une chaîne ou une expression mal interprétée dans un autre script ne peut plus masquer tous les appels de déclaration de saisons suivants.
- Compilation Kotlin 2.1.0 et D8 8.7.18 avec l’API Cloudstream pre-release. Huit tests JUnit passent.
- Vérification sur les fiches du 6 décembre 2026 : Ao Ashi (2 entrées), Blue Lock (3), Naruto (4), Haikyu (5) et One Piece (27).
- Installation et lecture de la v3 sur Chromecast à confirmer.

## Version 4

- Le domaine par défaut est `https://anime-sama.tv`. La roue des réglages de la source Anime-Sama ouvre **Adresse du site**. Saisir le domaine, avec ou sans `https://`, puis choisir **Enregistrer**. **Par défaut** restaure l'adresse livrée avec le plugin.
- Le réglage est conservé sur l'appareil. Les liens de catalogue et d'épisode enregistrés utilisent l'adresse choisie en conservant leur chemin.
- Compilation Kotlin 2.1.0 et D8 8.7.18 avec l'API Cloudstream pre-release. Dix tests JUnit passent. Les fiches Ao Ashi et One Piece répondent sur le nouveau domaine.
- L'accès au réglage et la lecture sur Chromecast restent à vérifier.
