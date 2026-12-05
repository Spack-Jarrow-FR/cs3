# Instructions pour tous les agents intervenant dans cs3

Ces règles s'appliquent à tout le dépôt. Lire aussi `docs/ADDING_PLUGINS.md` avant tout ajout ou mise à jour.

## Invariants

- Conserver les chemins `main/repo.json` et `main/plugins.json`. Ne pas renommer le dépôt, la branche publiée ni un `internalName` existant pendant un ajout.
- Un plugin = `plugins/<ID>/plugin.json`, `<ID>.cs3`, `README.md` et un projet source autonome dans `sources/<ID>/`. L'ID doit correspondre exactement au nom du dossier et au champ `name` du manifeste embarqué.
- `repository.json` décrit l'hébergement ; `plugin.json` décrit le plugin. `repo.json`, `plugins.json` et `SHA256SUMS.txt` sont générés : ne pas les éditer manuellement.
- Toute modification du binaire exige une version entière strictement supérieure dans le projet source, le manifeste compilé et `plugin.json`. Ne jamais corriger seulement le JSON ni réemballer le manifeste d'un ancien binaire pour simuler une compilation.
- Conserver tous les autres plugins, leurs sources, licences et entrées du catalogue. Pour désactiver un plugin, utiliser `status: 0` ; ne pas le supprimer silencieusement.
- Ne pas ajouter de copies de binaires ni d'archives sources à la racine. Les fichiers courants sont dans `plugins/<ID>/` et `sources/<ID>/` ; les anciennes versions restent dans l'historique Git.
- Ne jamais publier de secrets, identifiants de connexion, cookies, jetons ou logs personnels. Documenter la provenance et conserver les droits/licences des composants.

## Procédure obligatoire

1. Lire l'état actuel de `main`, `repository.json`, le catalogue et les notes du plugin. Respecter les modifications concurrentes ; travailler sur une branche dédiée et éviter tout push forcé.
2. Ajouter/modifier uniquement le dossier du plugin et son projet source, sans changer les dépendances des autres projets.
3. Compiler et effectuer les tests pertinents du projet source. Copier le véritable résultat `.cs3` dans le dossier canonique. Pour un binaire importé non recompilé, indiquer explicitement son origine et les limites de vérification.
4. Compléter `plugins/<ID>/README.md` : provenance, commandes de build, tests réellement exécutés, appareils testés, limites, état de la lecture Android TV. « Archive valide » ne signifie pas « lecture fonctionnelle ».
5. Régénérer le catalogue puis exécuter les contrôles :

   ```sh
   python3 scripts/repository.py
   python3 scripts/repository.py --check --base-ref origin/main
   python3 -m unittest discover -s tests -v
   ```

6. Examiner le diff : catalogue complet, URLs directes HTTPS, empreintes/taille issues du binaire, aucun fichier parasite, aucun changement d'un autre plugin. Suivre `docs/RELEASING.md`.
7. Sauvegarder systématiquement dans le dépôt GitHub privé `Spack-Jarrow-FR/cs3` chaque version livrée, y compris si elle est destinée au serveur Windows local. Intégrer les sources, le binaire compilé, les métadonnées et le catalogue dans un seul commit sur `main` via une PR. Vérifier le commit distant avec un accès authentifié. En cas de blocage GitHub, signaler que la sauvegarde reste en attente.

## Android TV 14

L'installation documentée passe par le dépôt dans Cloudstream. Ne pas présenter la copie locale dans `Cloudstream3/plugins/` comme correction universelle : elle a échoué sur un Chromecast Android TV 14 avec `Writable dex file … is not allowed`. Ne pas désactiver les protections Android pour contourner ce problème. Les autorisations de stockage et le chargement du code sont des problèmes distincts.

## Automatisation et limites

Le workflow `.github/workflows/repository.yml` vérifie le catalogue et ses tests. Il ne compile pas les projets Kotlin et ne teste pas de lecteur Android. Les contrôles de CI ne sont pas une protection de branche : ils n'empêchent pas un administrateur de pousser directement. Ne pas affirmer le contraire.

