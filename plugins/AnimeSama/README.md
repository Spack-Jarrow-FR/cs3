# Anime-Sama

- ID : `AnimeSama` ; version publiée : `1`.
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

## Vérifications et limites

- Réorganisation : le binaire a été conservé à l'identique, sans recompilation ni modification du code Kotlin.
- Intégrité ZIP, manifeste, signature d'en-tête DEX, taille et empreinte contrôlées par le générateur.
- Historique rapporté par l'utilisateur : installation locale et lecture fonctionnelles sur sa première TV après correction de l'autorisation de stockage.
- Sur le Chromecast Android TV 14 : échec confirmé de l'installation locale avec `Writable dex file … is not allowed`. Installation par dépôt et lecture sur ce Chromecast **à confirmer par l'utilisateur**.
- Les anciens résultats de compilation et de tests mentionnés dans l'archive sont historiques. Ils n'ont pas été réexécutés lors de cette réorganisation.
