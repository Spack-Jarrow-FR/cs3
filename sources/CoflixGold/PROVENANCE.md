# Provenance

Extension indépendante créée pour Spack-Jarrow-FR avec l’assistance de ChatGPT dans cette conversation, du 30 au 31 octobre 2026. Première intégration au dépôt à partir de la version 17 confirmée par l’utilisateur, recompilée en version 18 pour aligner l’identifiant interne sur les règles de cs3.

Le code propre à cette extension est distribué sous la licence MIT de ce dossier. Il ne fait pas partie du projet officiel Cloudstream ni du site Coflix.

Références techniques :

- API et interfaces Cloudstream : https://github.com/recloudstream/cloudstream (licence et conditions du projet d’origine).
- Structure des pages et réponses Coflix : https://coflix.gold/ ; extraction des métadonnées et lecteurs proposés par le site.
- Le décodage VOE et le transport Vidzy ont été développés à partir de l’observation des pages et scripts des lecteurs ; aucune bibliothèque d’un autre plugin n’est intégrée au CS3.
- Les dépendances Kotlin, Android, D8/R8, NiceHttp, Jsoup, JSON, Jackson, OkHttp et coroutines sont recensées avec leurs URL et empreintes dans dependencies.lock.json. Elles servent à la compilation et aux tests ; leurs licences restent celles de leurs auteurs et leurs binaires ne sont pas ajoutés au dépôt.

Les fichiers sous tests/fixtures sont des extraits de catalogue et de réponses d’épisodes conservés pour les régressions, avec un lecteur vidéo synthétique. Ils ne contiennent pas de cookies, de jetons de session ou de journaux personnels. Les tests du transport emploient des données synthétiques.

Le journal de développement est HISTORIQUE.md. Les succès de lecture rapportés concernent les essais de l’utilisateur, distincts des tests automatiques.
