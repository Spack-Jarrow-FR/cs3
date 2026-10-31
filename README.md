# cs3 — dépôt de plugins Cloudstream

Dépôt personnel organisé pour distribuer plusieurs extensions. Le catalogue contient **Anime-Sama** et **Coflix Gold** (VF / VOSTFR).

## Installer dans Cloudstream

Dans **Paramètres → Extensions → Ajouter un dépôt**, saisis :

```text
https://raw.githubusercontent.com/Spack-Jarrow-FR/cs3/main/repo.json
```

Ouvre ensuite le dépôt **cs3 — extensions Cloudstream**, télécharge le plugin et sélectionne-le depuis l'accueil. Le lien d'installation existant est conservé.

L'installation par dépôt vise à éviter l'erreur de chargement des fichiers locaux rencontrée sur un Chromecast Android TV 14. Son fonctionnement sur cet appareil reste à confirmer. Les vérifications du catalogue ne constituent pas un test de lecture vidéo.

## Organisation

| Emplacement | Rôle |
| --- | --- |
| `AGENTS.md` | Règles obligatoires pour les agents |
| `plugins/<ID>/` | Binaire publié, métadonnées et notes de validation du plugin |
| `sources/<ID>/` | Projet source autonome, tests et licence du plugin |
| `templates/plugin.json.example` | Point de départ pour les métadonnées |
| `repository.json` | Configuration stable du dépôt |
| `scripts/repository.py` | Génération et validation du catalogue |
| `tests/` | Tests des contrôles de publication |
| `docs/ADDING_PLUGINS.md` | Ajout et mise à jour d'une extension |
| `docs/RELEASING.md` | Vérifications et publication |
| `repo.json`, `plugins.json`, `SHA256SUMS.txt` | Fichiers générés et versionnés |

Chaque projet source garde son propre système de compilation et ses dépendances pour limiter les effets d'un ajout sur les autres plugins. Le catalogue est généré sans dépendance Python externe et trié par dossier de plugin.

## Contribuer

Lire **[AGENTS.md](AGENTS.md)** puis **[la procédure d'ajout](docs/ADDING_PLUGINS.md)**. Toute modification du binaire nécessite une nouvelle version compilée. Tous les plugins vont uniquement dans `plugins/<ID>/`.

```sh
python3 scripts/repository.py
python3 scripts/repository.py --check --base-ref origin/main
python3 -m unittest discover -s tests -v
```

La CI applique les mêmes contrôles structurels sur les propositions et les publications. Les tests de build et de lecture propres aux plugins doivent être consignés séparément.

## Sources et historique

Les sources de Coflix Gold sont dans `sources/CoflixGold/`, et son binaire publié dans `plugins/CoflixGold/CoflixGold.cs3`. Sa compilation autonome utilise Python, Kotlin et D8.

Les sources courantes d'Anime-Sama sont dans `sources/AnimeSama/`, et son unique binaire publié dans `plugins/AnimeSama/AnimeSama.cs3`. Les anciens fichiers racine ont été retirés ; ils restent récupérables dans l'historique Git. Les adresses d'installation `repo.json` et `plugins.json` sont conservées.
