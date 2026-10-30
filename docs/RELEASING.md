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

Livrer ensemble les sources, le binaire, les métadonnées, les notes et les trois fichiers générés. Une PR est la voie habituelle ; une publication directe doit correspondre à la demande de l'utilisateur. Ne pas effectuer plusieurs commits sur `main` qui exposeraient temporairement un catalogue pointant vers un fichier absent.

Le workflow `Repository checks` s'exécute sur les pushes et les PR. Son job de validation a seulement la permission `contents: read`. Il utilise le commit précédent pour un push et la base de la PR pour vérifier les versions et la conservation du catalogue. La CI ne configure pas de protection de branche et ne compile pas les plugins.

## Vérification après publication

1. Ouvrir l'URL publique stable : `https://raw.githubusercontent.com/Spack-Jarrow-FR/cs3/main/repo.json`.
2. Ouvrir l'URL `pluginLists` puis celle du `.cs3`. Vérifier que les réponses publiques ne demandent pas de connexion et que le binaire téléchargé correspond à `fileHash` et `fileSize`.
3. Actualiser le dépôt dans Cloudstream. Installer l'extension, sélectionner la source et tester la lecture sur l'appareil cible.
4. Si l'appareil n'est pas disponible, indiquer « catalogue publié, installation et lecture non vérifiées ».

## Revenir sur une régression

Conserver l'historique Git et ne pas forcer les références. Pour redistribuer un ancien code, le recompiler avec une nouvelle version supérieure : republier simplement l'ancien numéro ne constitue pas une mise à jour pour les appareils. Pour interrompre la distribution en attendant, utiliser `status: 0` et régénérer.

## Compatibilité historique

`repo.json` et `plugins.json` restent à la racine sur `main`. Ce sont les adresses d'installation stables. Les copies historiques `AnimeSama.cs3` et `AnimeSama-Sources.zip` ont été retirées de la racine lors du nettoyage ; l'historique Git conserve les anciennes versions. Le catalogue pointe vers le binaire canonique dans `plugins/AnimeSama/`. Toute autre migration d'URL doit prévoir une compatibilité explicite.
