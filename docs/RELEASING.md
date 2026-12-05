# Publication et mises à jour

## Avant publication

- Partir de `main` à jour et utiliser une branche dédiée. Rebaser ou fusionner les ajouts concurrents avant la dernière génération du catalogue.
- Lire `AGENTS.md` et les notes du plugin. Conserver licences et attributions.
- Exécuter les tests pertinents du plugin et compiler si ses sources ont changé.
- Mettre à jour la version du manifeste compilé et `plugin.json` si le binaire change.
- Vérifier que les autres binaires sont inchangés et que toutes les entrées du catalogue sont conservées.
- Régénérer puis vérifier contre `origin/main` ; lancer les tests Python.
- Consigner dans le README du plugin ce qui a été testé et ce qui reste à confirmer.

## Commit cohérent

Livrer ensemble les sources, le binaire, les métadonnées, les notes et les trois fichiers générés. Sauvegarder chaque version livrée sur `main` via une PR, y compris les versions destinées au serveur Windows local. Ne pas effectuer plusieurs commits sur `main` qui exposeraient temporairement un catalogue pointant vers un fichier absent.

Le workflow `Repository checks` s'exécute sur les pushes et les PR. Son job de validation a seulement la permission `contents: read`. Il utilise le commit précédent pour un push et la base de la PR pour vérifier les versions et la conservation du catalogue. La CI ne configure pas de protection de branche et ne compile pas les plugins.

## Vérification après publication

1. Vérifier dans le dépôt privé, avec un accès authentifié, que `main` contient les sources, les métadonnées, le catalogue et le `.cs3` attendu.
2. Comparer l'empreinte et la taille du binaire distant à `fileHash` et `fileSize`.
3. Pour la TV, remplacer le `.cs3` sur le PC, puis actualiser le dépôt local dans Cloudstream. Tester l'installation et la lecture sur l'appareil cible si disponible.

## Revenir sur une régression

Conserver l'historique Git et ne pas forcer les références. Pour redistribuer un ancien code, le recompiler avec une nouvelle version supérieure : republier simplement l'ancien numéro ne constitue pas une mise à jour pour les appareils. Pour interrompre la distribution en attendant, utiliser `status: 0` et régénérer.

## Compatibilité historique

`repo.json` et `plugins.json` restent à la racine sur `main`. Ces chemins restent stables pour le catalogue versionné du dépôt privé. Les copies historiques `AnimeSama.cs3` et `AnimeSama-Sources.zip` ont été retirées de la racine lors du nettoyage ; l'historique Git conserve les anciennes versions. Le catalogue pointe vers le binaire canonique dans `plugins/AnimeSama/`. Toute autre migration d'URL doit prévoir une compatibilité explicite.
