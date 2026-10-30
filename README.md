# cs3 — Anime-Sama pour Cloudstream

Dépôt personnel contenant l'extension Anime-Sama (VF / VOSTFR), version 1.

## Installation

Dans **Cloudstream → Paramètres → Extensions → Ajouter un dépôt**, saisis :

```text
https://raw.githubusercontent.com/Spack-Jarrow-FR/cs3/main/repo.json
```

Ouvre ensuite le dépôt **Anime-Sama — dépôt personnel** et télécharge **Anime-Sama**, puis sélectionne cette source depuis l'accueil.

L'installation par dépôt utilise le stockage privé de l'application. Elle vise à éviter l'erreur Android TV 14 « Writable dex file … is not allowed » rencontrée avec l'installation locale. Le test sur le Chromecast reste à effectuer.

Après confirmation du fonctionnement, déplace l'ancienne copie `AnimeSama.cs3` hors de `Cloudstream3/plugins/` pour éviter le doublon. Ne supprime pas les autres extensions.

## Fichiers

- `AnimeSama.cs3` : binaire original fourni, version 1, 29 968 octets.
- `repo.json` / `plugins.json` : métadonnées d'installation, liens directs et empreinte SHA-256.
- `AnimeSama-Sources.zip` : archive d'origine avec les sources Kotlin, tests et compilation GitHub Actions.

Le plugin n'a pas été recompilé ni modifié pour cette publication. La disponibilité du dépôt ne garantit pas celle des hébergeurs vidéo.
