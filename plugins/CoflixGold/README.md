# Coflix Gold

- Identifiant : `CoflixGold` ; version publiée : **18** ; nom affiché : **Coflix Gold**.
- Provenance : extension créée pour Spack-Jarrow-FR avec l’assistance de ChatGPT dans cette conversation ; intégration basée sur la v17 validée par l’utilisateur. Code et historique dans `sources/CoflixGold/`, licence MIT et provenance détaillée dans ce projet.
- La v18 est une véritable recompilation : identifiant du manifeste aligné sur le dossier du dépôt, numéro de version augmenté et sortie du build déplacée dans `.build/`. Le mécanisme de lecture reste celui de la v17.
- SHA-256 du résultat compilé : `132f3772c91de8a2e0c965837a03f0359a38a84ba48407785a772bd54dc5eb8f`.

## Fonctionnalités

Films, séries et animation du catalogue Coflix, recherche, regroupement VF/VOSTFR, deux priorités avec repli automatique (VF par défaut), badges natifs DUB=VF et SUB=VOSTFR, et préparation transparente de la session Vidzy. Les métadonnées propres aux épisodes sont transmises quand elles sont fournies par le site ; les réponses examinées ne contiennent généralement que leur numéro.

## Installation

Installer **Coflix Gold** depuis le dépôt cs3 dans Cloudstream. Adresse stable :

```text
https://raw.githubusercontent.com/Spack-Jarrow-FR/cs3/main/repo.json
```

Les anciennes archives d’essai utilisaient l’identifiant interne `Coflix Gold` (avec espace). Désinstaller cette ancienne copie si deux sources apparaissent et garder celle installée depuis le dépôt. Il ne s’agit pas d’un changement d’un identifiant déjà publié dans cs3 : c’est sa première entrée dans ce catalogue.

## Compilation et tests exécutés le 31 octobre 2026

Depuis `sources/CoflixGold/`, avec Python 3, JDK 17+ et Node.js :

```sh
python3 build.py
python3 test.py
node tests/BrowserTestChecks.cjs
node tests/BrowserTransportChecks.cjs
```

Résultats : compilation Kotlin et D8 réussie ; tests JVM du catalogue, recherche, épisodes, langues, repli, annulation, préparation et sessions indépendantes réussis ; tests JavaScript du transport binaire et de 32 segments simultanés, Range/206, annulation et erreurs réussis. Le build vérifie les dépendances contre `dependencies.lock.json`. Aucun nouveau téléchargement ni changement de dépendance n’a été nécessaire pour ce build.

Le résultat est `.build/CoflixGold.cs3`. Depuis la racine du dépôt, copier ce résultat vers `plugins/CoflixGold/CoflixGold.cs3` et suivre `docs/ADDING_PLUGINS.md` pour régénérer et vérifier le catalogue. Les contrôles de publication et les tests Python du dépôt ont été exécutés séparément.

## Appareils, lecture et limites

- Historique utilisateur : la v13 a permis la fin d’un épisode puis l’épisode suivant sur sa Google TV sans incident ; la préparation transparente v14 a ensuite été validée. La v17 et ses badges natifs ont été confirmés (« c’est top »).
- La v18 n’a pas été installée ni lue sur un appareil depuis cet environnement. Les tests automatiques ne valident pas une lecture prolongée sur TV.
- Installation par dépôt et lecture de la v18 sur la TV de l’utilisateur : **à confirmer**. Le modèle exact et la version Android de cette TV ne sont pas établis par ces essais.
- Ne pas généraliser la copie locale du CS3 comme solution pour Android TV 14 : le dépôt a déjà documenté un échec `Writable dex file … is not allowed` avec un autre essai d’installation locale.
- Casting et téléchargement ne sont pas validés pour le transport Vidzy. Les hébergeurs restent dépendants du site et du réseau. Les badges ne recensent que les versions signalées dans les pages de catalogue examinées.
- Avant cet ajout, les liens publics raw `repo.json` et `plugins.json` renvoyaient HTTP 404 depuis cet environnement, malgré l’accès authentifié au dépôt public. La publication dans GitHub doit être distinguée de l’accessibilité anonyme requise par Cloudstream. Ce point doit être revérifié après publication.

Les diagnostics restent locaux et masquent les cookies et les adresses signées. Aucun journal personnel ni jeton de session n’est versionné.
