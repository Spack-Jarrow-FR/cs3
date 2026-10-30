# Ajouter ou mettre à jour un plugin

## 1. Préparer

Lire `AGENTS.md`. Récupérer l'état actuel de `main`, puis créer une branche dédiée. Ne pas remplacer le catalogue entier par la seule nouvelle extension.

Choisir un ID stable de 1 à 64 caractères : lettre initiale, puis lettres ASCII, chiffres ou `_`. L'unicité est vérifiée sans tenir compte de la casse. Utiliser cet ID dans le nom du module compilé, le manifeste CS3 (`name`), le dossier et `internalName`.

## 2. Ajouter les quatre éléments nécessaires

- `sources/<ID>/` : projet source autonome compilable, commandes de build, dépendances et licence.
- `plugins/<ID>/<ID>.cs3` : véritable résultat compilé, sans le renommer en `.zip` ni l'extraire.
- `plugins/<ID>/plugin.json` : copier `templates/plugin.json.example` et renseigner tous les champs.
- `plugins/<ID>/README.md` : provenance, compilation, vérifications, limites et appareils réellement testés.

Le projet source peut être organisé différemment selon le plugin, mais son build doit être reproductible et documenté. Ne pas créer un nouveau wrapper ou une configuration Gradle à la racine du dépôt. Ne pas exécuter automatiquement du code importé avant de l'avoir examiné.

## 3. Métadonnées

| Champ | Contrainte |
| --- | --- |
| `internalName` | ID stable, identique au manifeste et au dossier |
| `name` | Nom affiché, non vide |
| `version` | Entier positif égal au manifeste compilé |
| `authors` | Liste non vide ; conserver l'attribution réelle |
| `description` | Description textuelle du plugin |
| `language` | Code tel que `fr`, `en`, `pt-BR` |
| `tvTypes` | Types Cloudstream reconnus ; voir `TYPES` dans le générateur |
| `status` | `0` désactivé, `1` disponible, `2` lent, `3` bêta uniquement |
| `sourceDirectory` | Exactement `sources/<ID>` |

La taille, l'empreinte SHA-256, l'URL directe du binaire et `apiVersion` sont générés. Ne pas les recopier manuellement dans `plugin.json`. Ne pas ajouter d'URL temporaire, signée, de page GitHub `/blob/` ou de téléchargement nécessitant une connexion.

## 4. Compiler et vérifier

Pour Anime-Sama, depuis `sources/AnimeSama/`, avec JDK 17 et Android SDK 35 :

```sh
chmod +x gradlew
./gradlew :AnimeSama:testDebugUnitTest :AnimeSama:make --no-daemon
```

Examiner le fichier `.cs3` réellement produit dans `AnimeSama/build/`, puis le copier vers `plugins/AnimeSama/AnimeSama.cs3`. Les dépendances du projet d'origine incluent une API `pre-release` : ce n'est pas un build entièrement figé. Consigner tout changement de dépendance.

Pour une mise à jour, augmenter la version dans le projet source **avant** de compiler, puis dans `plugin.json`. Une modification d'un seul octet du binaire sans augmentation de version est refusée par la comparaison au catalogue de référence. La version du manifeste n'est jamais modifiée à la main dans un ancien `.cs3`.

Si le plugin possède un alias dans `repository.json`, synchroniser ce seul alias avec son binaire canonique. Aucun alias racine n'est nécessaire pour un nouveau plugin.

Depuis la racine du dépôt :

```sh
python3 scripts/repository.py
python3 scripts/repository.py --check --base-ref origin/main
python3 -m unittest discover -s tests -v
```

Le générateur exige une archive ZIP valide, un manifeste cohérent et `classes.dex`. Il vérifie aussi les identifiants, les types, les notes et sources présentes, les empreintes, les fichiers générés et la conservation des plugins de référence. Il ne vérifie ni la présence effective de la classe d'entrée dans le DEX, ni la compatibilité de toutes les API, ni le fonctionnement réseau des lecteurs.

## 5. Documenter puis publier

Utiliser `docs/RELEASING.md`. Conserver dans les notes la distinction entre compilation, contrôles structurels, installation dans Cloudstream et lecture effective. Ne pas attribuer un succès Android TV à un test Python.

Pour retirer temporairement une source cassée : définir `status: 0`, régénérer et documenter. Un véritable retrait du catalogue nécessite une décision explicite distincte, car le contrôle de conservation le refuse.
