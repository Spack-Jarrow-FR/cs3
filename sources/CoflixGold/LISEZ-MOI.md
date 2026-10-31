# Coflix Gold — version 18

Extension Cloudstream pour https://coflix.gold. Version du 31 octobre 2026.

## Installation

Dans Cloudstream, ajouter le dépôt `https://raw.githubusercontent.com/Spack-Jarrow-FR/cs3/main/repo.json`, puis installer **Coflix Gold** depuis ce dépôt. Recharger le catalogue après installation.

Cette version publiée utilise l’identifiant interne `CoflixGold` ; les archives d’essai utilisaient `Coflix Gold`. Si l’ancienne installation manuelle est encore présente, la désinstaller avant de garder uniquement la version du dépôt pour éviter deux sources identiques. Les préférences mémorisées dans Cloudstream sont conservées tant que les données de l’application ne sont pas effacées.

L’installation par dépôt n’a pas encore été testée sur la TV. L’installation locale d’un fichier CS3 peut échouer sur Android TV 14 avec « Writable dex file … is not allowed » ; elle n’est pas la procédure recommandée ici.

## Priorité VF / VOSTFR

Dans Cloudstream : **Extensions → Coflix Gold → roue dentée → Version**.

Deux choix sont disponibles :

- **VF prioritaire** : essaie les lecteurs VF, FRENCH ou TRUEFRENCH ; si aucun lien exploitable n’est récupéré, essaie la VOSTFR.
- **VOSTFR prioritaire** : essaie la VOSTFR ; si aucun lien exploitable n’est récupéré, essaie la VF.

Les lecteurs sans langue précisée sont essayés en dernier. Le choix est mémorisé pour les films et les épisodes. Par défaut, VF prioritaire est sélectionné. L’ancien réglage Automatique devient VF prioritaire ; les anciens réglages VF et VOSTFR deviennent les priorités correspondantes.

Un lecteur déjà préparé dans l’autre langue ne passe pas avant les lecteurs de la langue préférée. Une annulation interrompt le chargement, sans lancer l’autre langue. Le choix intervient au prochain chargement de liens ; il ne modifie pas les liens déjà en cache ni une lecture en cours. Le nom des sources indique la version déclarée par le site.

Le repli évite un échec lié au seul filtre de langue. Il intervient pendant la recherche des liens, et ne change pas automatiquement de version après un problème au milieu d’une vidéo. Si tous les hébergeurs échouent, la lecture peut encore échouer. La sélection ne modifie ni les pistes audio ni les sous-titres à l’intérieur d’un flux.

## Badges du catalogue

Les badges natifs Cloudstream remplacent les repères ajoutés aux titres :

- **DUB** : VF (y compris FRENCH et TRUEFRENCH).
- **SUB** : VOSTFR.
- Les deux statuts sont renseignés quand les deux versions sont signalées.

Les titres retrouvent leur texte d’origine. Les badges sont renseignés dans le catalogue, la recherche et les recommandations. Leur présentation exacte dépend de l’interface et des réglages Cloudstream. Le type film ou série est conservé.

Ils reposent sur les suffixes des fiches et les étiquettes de langue du catalogue Coflix. Les variantes regroupées sur la page contribuent aux mêmes badges. Une langue non mentionnée peut exister ailleurs dans le catalogue ; les badges ne constituent pas une vérification de tous les hébergeurs ni de toutes les pages du site. Aucune requête supplémentaire par affiche n’est nécessaire. Une langue inconnue ou une simple mention MULTI n’est pas transformée en VF/VOSTFR.

## Informations des épisodes

L’extension transmet maintenant à Cloudstream le **titre**, le **synopsis** et l’**image propres à l’épisode**, lorsque ces champs sont présents dans son entrée de la liste Coflix. Les informations disponibles dans les variantes regroupées peuvent compléter la même entrée.

Les réponses Coflix enregistrées et examinées pour cette extension ne contiennent actuellement que « Episode N », sans synopsis ni image d’épisode. Ces séries conservent donc cet affichage. L’extension ne substitue pas le synopsis ou l’affiche de la saison et n’interroge pas de service externe de métadonnées. L’affichage exact des champs fournis dépend de l’interface Cloudstream sur l’appareil.

## Lecture

Ouvrir le film ou l’épisode et appuyer sur **Lecture**. La session Vidzy est réutilisée lorsqu’elle correspond au lecteur choisi ; sinon, elle est préparée automatiquement dans une fenêtre transparente, sans panneau violet ni prise de focus. La préparation peut prendre quelques secondes ; essayer plusieurs versions peut allonger cette attente.

Le transport vidéo et les sessions restent ceux validés en v14/v15 : les listes et segments passent par la session WebView active, les transferts audio/vidéo peuvent se faire simultanément et la préparation d’un épisode suivant ne ferme pas la session en cours.

Quatre sessions au maximum sont conservées. À cette limite, seule une session inutilisée depuis au moins cinq minutes peut être remplacée. Après trois heures, l’expiration attend également cinq minutes sans utilisation. L’annulation d’une préparation ferme uniquement sa propre session. Le déchargement de l’extension ou la fermeture explicite des sessions les ferme toutes. Après un arrêt complet de Cloudstream, la préparation est refaite automatiquement au lancement suivant. TLS et CORS restent actifs.

Le transport Vidzy vise la lecture locale sur TV ; téléchargement et casting ne sont pas validés pour ce mode.

## Diagnostic

La roue dentée conserve **Diagnostic et outils de lecture**, avec la préparation manuelle de secours. Le diagnostic indique **v18**, la priorité et la version essayée, puis les étapes d’extraction et de transfert. Les URL signées et les cookies sont masqués.

En cas de blocage, laisser passer le délai de requête et photographier les dernières lignes. L’avertissement CORS de l’image interne android-webview-video-poster est filtré ; les autres erreurs réseau sont conservées.

## Vérifications

- Compilation Kotlin et DEX, manifeste v18 et archive vérifiés.
- Tests : VF par défaut, migration des anciens réglages, langue préférée absente ou inexploitable, repli dans les deux sens, priorité respectée, langue inconnue, absence totale de liens et annulation sans lancement de secours.
- Tests : regroupement des langues du catalogue, métadonnées d’épisodes présentes ou absentes, URL d’image relative et absence de contamination entre épisodes.
- Tests existants : catalogue, pagination, recherche, saisons, extraction, préparation automatique, sessions indépendantes, préchargement, expiration et annulation.
- Tests JavaScript : 32 segments binaires, transferts simultanés, réponse 206/Range, annulation, nettoyage et erreurs réseau.
- Comparaison à la v15 : CoflixBrowserSession, CoflixSessionStore et CoflixPreparation sont identiques ; CoflixWebTest diffère uniquement par le numéro de version du titre de diagnostic manuel.

La lecture prolongée et l’enchaînement avaient été confirmés sur TV en v13, puis la fenêtre transparente en v14. L’utilisateur a confirmé les badges natifs de la v17 sur sa TV (« c’est top »). La v18 conserve ce code et adapte uniquement le manifeste, le numéro de version et le chemin de sortie du build pour le dépôt. Installation par dépôt et lecture de ce binaire v18 restent à confirmer sur l’appareil.

## Reconstruire

Prérequis : Python 3, JDK 17+ et accès aux dépôts des dépendances verrouillées.

```bash
python3 build.py
python3 test.py
node tests/BrowserTestChecks.cjs
node tests/BrowserTransportChecks.cjs
```

Le script vérifie les empreintes de dependencies.lock.json avant compilation et génération DEX. Seul le code de l’extension est embarqué. Les fichiers Kotlin et Python ne sont pas à copier sur la TV.

Le build écrit `.build/CoflixGold.cs3`. Après les tests, depuis la racine du dépôt, copier ce résultat vers `plugins/CoflixGold/CoflixGold.cs3`, puis suivre `docs/ADDING_PLUGINS.md` et `docs/RELEASING.md`. Les caches de compilation et dépendances ne sont pas versionnés.

L’historique précédent est conservé dans HISTORIQUE.md. Cloudstream et Coflix sont des projets tiers ; cette extension est indépendante.
