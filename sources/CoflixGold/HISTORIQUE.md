# Coflix Gold pour Cloudstream

Extension indépendante pour `https://coflix.gold`, version 10, créée le 30 octobre 2026.

## Installation sur téléphone ou Android TV

1. Copier **uniquement `CoflixGold.cs3`** dans le stockage interne :
   **`Cloudstream3/plugins/CoflixGold.cs3`**.
   Créer les dossiers `Cloudstream3` puis `plugins` s'ils n'existent pas.
   Ce dossier se trouve à la racine du stockage interne, au même niveau que `Download`.
2. Autoriser Cloudstream à accéder aux fichiers si Android le demande.
3. Fermer complètement Cloudstream, puis le relancer.
4. Ouvrir les extensions locales pour vérifier la présence de **Coflix Gold**.
5. À l'accueil, ouvrir le sélecteur de source et choisir **Coflix Gold**.
   Activer le français dans les filtres de langues si nécessaire.

Sur une TV, transférer le fichier depuis le téléphone puis le placer dans le même dossier.
Le fichier `.cs3` reste tel quel : ne pas le décompresser et ne pas le renommer en `.zip`.
Les fichiers Kotlin et Python servent à la maintenance ; ils ne sont pas à copier sur la TV.

## Fonctionnalités

- Films, séries, animation, pagination et recherche.
- Affiches, synopsis, genres et année quand le site les fournit.
- Listes d'épisodes et numéros de saison, y compris les saisons présentées sur des fiches séparées.
- Lecture VF ou VOSTFR selon les versions disponibles sur le site.
- Lecture du flux HLS complet pour conserver les pistes audio disponibles.
- Recherche des liens sur plusieurs lecteurs ; extracteurs intégrés à Cloudstream en complément.

## Vérifications et limites

Compilé contre l'API Cloudstream 4.8.0, format Android DEX, minimum Android 5.
Vérifications au 30 octobre 2026 : catalogue de 28 films par page, page suivante,
recherche de Matrix, recherche avec accents, 31 épisodes d'une saison,
numérotation des saisons, analyse des quatre lecteurs d'un film, accès HTTP au
manifeste HLS, à une liste vidéo et au début d'un segment vidéo Vidzy.
Le paquet contient le manifeste de chargement et du véritable code DEX.

L'installation et la lecture dans l'application sur un téléphone ou une TV n'ont
pas pu être testées ici. Les tests réseau ne garantissent pas tous les titres.
Certains hébergeurs refusent les requêtes depuis cet environnement ; leur
fonctionnement dépend aussi des extracteurs de votre version de Cloudstream.
Un changement du site, de domaine ou de lecteur peut nécessiter une mise à jour.
Cette extension locale ne dispose pas de mises à jour automatiques.

Si l'extension n'apparaît pas, vérifier le dossier `Cloudstream3/plugins`,
l'autorisation d'accès aux fichiers et le redémarrage complet de l'application.
Si un titre ne fournit aucun lien, essayer un autre titre puis communiquer
le titre, la saison, l'épisode et le message affiché.

## Reconstruire l'extension

Prérequis : Python 3, JDK 17 ou plus récent et accès réseau à Maven Central,
Google Maven, JitPack et GitHub. Depuis ce dossier :

```bash
python3 build.py
python3 test.py
```

Le script télécharge les outils de compilation, vérifie leurs empreintes SHA-256,
compile les sources Kotlin puis génère `CoflixGold.cs3` avec D8.
Seul le code de cette extension est inclus dans le paquet final.
Les dépendances fournies par Cloudstream ne sont pas embarquées.
Le fichier `dependencies.lock.json` fixe les versions et les empreintes utilisées.
Le JAR de l'application provient de la publication `pre-release` et complète
l'API Android du greffon ; s'il est remplacé en amont, le script s'arrête pour
demander une vérification manuelle de cette dépendance.

Le dossier `tests` contient les vérifications du parseur et des données réduites
issues des pages consultées. Le test du lecteur utilise une source vidéo fictive
pour éviter de conserver un jeton de lecture temporaire. Les tests ne lancent
aucun script publicitaire.

Cloudstream et Coflix sont des projets tiers. Cette extension est indépendante.

## Correctifs de la version 2

- Même User-Agent lors de l’extraction et de la lecture, y compris pour les segments HLS.
- Vérification HTTP et de l’en-tête #EXTM3U avant de transmettre une source HLS.
- Type HLS explicite pour le lecteur Android TV.
- Regroupement par titre et affiche des versions de films présentes sur une même page ; conservation des liens VF/VOSTFR.
- Les homonymes ayant une affiche différente restent séparés. Un même film peut encore revenir sur des pages de catalogue différentes.

Sur trois films, le manifeste a été accepté avec le User-Agent de l’extraction et refusé avec un User-Agent ExoPlayer. Ce test réseau confirme le problème d’en-têtes ; une validation sur la TV reste nécessaire.

## Correctifs de la version 3

- Les fiches utilisent des URL HTTPS valides avec un fragment encodé pour conserver leurs versions, sans protocole interne coflix-variants dans le catalogue.
- Les miniatures TMDB de tailles différentes sont regroupées à partir de leur nom de fichier. Le regroupement reste limité aux films présents sur une même page ; les séries et saisons restent séparées.
- Configuration de requête Vidzy vérifiée avec le film Gintama : Yoshiwara en flammes.
- Une liste qui commence par #EXTM3U ne suffit plus : le premier enfant d’un master doit contenir de vrais segments #EXTINF. Les faux masters récursifs sont rejetés.
- Tests : aller-retour de deux adresses VF/VOSTFR dans une URL HTTPS, reconstruction du paquet, tests du parseur et téléchargement du début d’un segment MPEG-TS de Gintama.

Remplacer le fichier .cs3 dans Cloudstream3/plugins, forcer l’arrêt de Cloudstream, relancer puis rouvrir le film depuis le catalogue. Les anciennes fiches peuvent conserver leurs anciens liens dans le cache. La lecture complète sur Android TV reste à vérifier sur l’appareil.

## Version 4 : lecteurs dynamiques et catalogue

- Si les lecteurs HTTP ne fournissent aucun flux valide, ouverture séquentielle de lecteurs dans le composant WebView de Cloudstream pour exécuter leur JavaScript.
- Conservation des en-têtes de requête et des cookies du lecteur WebView. Le lecteur Vidzy attend une requête signée produite par son propre script.
- Vérification des listes HLS sur plusieurs niveaux et plusieurs renditions, avec rejet des boucles.
- Message précis si le site ne renvoie aucun lecteur ou si aucun flux valide n’est accessible sur l’appareil.
- Regroupement des variantes de films et de séries par titre normalisé, indépendant de l’affiche. Les numéros de saison et les années présentes dans le titre sont conservés. Des œuvres homonymes sans année peuvent être regroupées par erreur.
- Suppression des titres déjà affichés sur les pages précédentes de la même rubrique, pendant la session. Films et Animation restent des rubriques distinctes.
- Recherche des variantes supplémentaires lors de l’ouverture de la fiche, et regroupement des versions d’un même épisode.

Compilation, tests du parseur et intégrité du paquet vérifiés. Le fonctionnement du WebView et la lecture sur Google TV ne peuvent pas être testés dans l’environnement de compilation. Le recours WebView reste à valider sur la TV et peut prendre 30 secondes par lecteur essayé (jusqu’à trois). Si aucun flux n’est accessible, le message d’erreur le signale ; la lecture n’est pas garantie.

## Version 5 : diagnostic sur la TV

Cette version ajoute un diagnostic local pour identifier la cause du message générique « aucun lien trouvé ». Elle ne certifie pas que la lecture fonctionne sur la TV.

1. Remplacer CoflixGold.cs3 dans Cloudstream3/plugins et forcer l’arrêt de Cloudstream, puis relancer.
2. Ouvrir un film depuis le catalogue et attendre la fin de la tentative.
3. Aller dans la liste des extensions et ouvrir la roue dentée de Coflix Gold. La fenêtre doit afficher « Coflix Gold v5 — Diagnostic ».
4. Photographier le rapport. Faire défiler pour voir le bilan et les éventuelles erreurs en bas.

Le rapport distingue l’API des lecteurs, les hébergeurs, la validation HLS, la capture WebView, les délais et les erreurs de compatibilité. Il reste en mémoire pendant la session ; consulter le rapport avant de fermer Cloudstream ou de lancer une autre vidéo. Il ne contient ni cookies ni URL de lecture signées et n’est envoyé à aucun service.

La version 5 permet aussi aux extracteurs intégrés à Cloudstream d’être essayés après le rejet de tous les candidats statiques d’une page. Le catalogue conserve le regroupement de la version 4. Compilation, tests du parseur et intégrité DEX vérifiés ; interface du rapport et lecteur Android TV à valider sur l’appareil.

## Version 6 : prise en charge VOE vérifiée sur Mission Dino

Cas testé : « La Pat’ Patrouille : Le film mission Dino », fiches VF et VOSTFR. Les deux fiches renvoient les mêmes sept lecteurs constatés sur la TV.

L’extension suit maintenant les redirections JavaScript des pages de transition et décode les sources HLS VOE des pages portant ce nom. L’algorithme F7 est compatible avec celui de l’extracteur VOE de Cloudstream ; cette prise en charge tient compte des domaines de redirection non reconnus automatiquement.

Test réel réalisé : redirection kokoflix / osaka vers ashleyhardat, puis shanelocaldog ; décodage de la source HLS VOSTFR, récupération du manifeste et d’une liste de 484 segments, puis lecture de 1880 octets d’un segment MPEG-TS. Le parseur Kotlin a également été exécuté sur cette page réelle et a décodé la source HLS. Les URL signées temporaires ne sont pas incluses dans les fichiers livrés.

Les fiches du site étiquettent parfois à tort les liens VOSTFR comme VF : le nom de la source conserve désormais VOSTFR quand elle provient de cette fiche. Le lecteur VF alternatif testé est vide et le lecteur Dood affiche une vérification CAPTCHA. Le problème Vidzy sur la TV reste non résolu ; cette version apporte un autre lecteur, sans garantir le fonctionnement de tous les hébergeurs ni la VF.

Après installation, essayer le lecteur « VOE · VOSTFR » pour ce film. Lecture sur la TV à confirmer sur l’appareil. Le diagnostic est accessible via la roue dentée et porte le numéro v6.

## Version 7 : propagation du jeton de lecture Vidzy

Le JavaScript actuel du lecteur Vidzy ajoute le paramètre gk à chaque requête située sous /hls2/ ou /v/. L’ancienne extension capturait une URL portant ce jeton, mais les références relatives des listes HLS et les requêtes suivantes du lecteur natif pouvaient le perdre.

- Ajout du jeton existant lors de la validation des sous-listes HLS.
- Intercepteur vidéo Cloudstream pour transmettre ce même jeton aux sous-listes et segments du même serveur Vidzy. Les jetons déjà présents sont conservés ; aucun jeton n’est ajouté à un autre serveur ou aux chemins sans rapport avec la vidéo.
- Requête WebView autonome sans référent Coflix artificiel ; en-tête Origin du lecteur ajouté s’il manque dans la requête capturée.
- Diagnostic limité à la présence du jeton et des en-têtes, sans afficher leur contenu.

Compilation et tests de propagation, absence de fuite vers d’autres domaines, conservation des paramètres existants, regroupement du catalogue et parseur validés. La lecture Vidzy sur Google TV reste à valider : ce correctif ne prouve pas que la réponse initiale de 177 caractères a disparu. La prise en charge VOE de la version 6 est conservée.

Le test interactif dans le navigateur cloud a été bloqué par le contrôle automatique à cause d’une redirection publicitaire déclenchée au clic. Aucune autorisation de ce domaine publicitaire n’a été accordée ; l’analyse a continué sur le code du lecteur. Les recherches web n’ont pas renvoyé de résultats exploitables.

## Version 8 : comparaison Safari / WebView sur le même appareil

Le serveur 1 fonctionne sur iPhone dans Safari. Cette observation ne valide pas Android TV : la version 8 ajoute un test visible dans le WebView réel de la TV, au lieu de rejouer immédiatement la requête dans le client HTTP natif. Ce test ne garantit pas la résolution de la lecture.

Procédure :
1. Remplacer CoflixGold.cs3, forcer l’arrêt puis relancer Cloudstream.
2. Lancer Toy Story 5 une fois pour identifier ses lecteurs.
3. Ouvrir la roue dentée de Coflix Gold puis « Test Vidzy sur la TV ».
4. Le lecteur Vidzy s’affiche dans une fenêtre. Appuyer sur Lecture avec la télécommande si nécessaire.
5. Photographier le résultat et le texte affiché au-dessus du lecteur ; le résultat est aussi ajouté au diagnostic v8.

Le script du test utilise la session et le jeton produits par le lecteur lui-même. Il récupère la liste directement avec fetch dans WebView et rapporte le statut, sa longueur, les segments ou la boucle. Il ne collecte ni n’affiche la valeur des jetons ou cookies. Aucun pont JavaScript vers les fonctions natives de l’appareil n’est exposé. Les navigations principales hors des domaines Vidzy sont bloquées et les erreurs TLS ne sont pas ignorées. Le test reste distinct de la lecture native Cloudstream et est fermé via le bouton Fermer.

Vérifications : compilation Android, intégrité DEX, tests du parseur et tests JavaScript des trois scénarios (liste valide, boucle, erreur réseau). Pour ces derniers : node tests/BrowserTestChecks.cjs. Affichage et lecture sur Android TV à vérifier sur l’appareil. Les prises en charge existantes de VOE et le catalogue sont conservés.

## Version 9 : lecture native avec transport conservé dans WebView

Le diagnostic v8 de la TV montre une liste principale de 1523 caractères puis une liste vidéo de 124228 caractères contenant des segments. La version 9 conserve cette session WebView préparée et la fait servir les requêtes HLS du lecteur natif, sans les rejouer dans le client HTTP qui recevait la boucle. Le bon fonctionnement de bout en bout reste à vérifier sur la TV.

Procédure pour Toy Story 5 :
1. Remplacer le .cs3, forcer l’arrêt puis relancer Cloudstream.
2. Lancer le film une fois, puis ouvrir la roue dentée de Coflix Gold.
3. Choisir « Préparer Vidzy sur la TV ». Attendre « Session Vidzy prête ».
4. Appuyer sur « Utiliser ce lecteur ». La fenêtre WebView est masquée, sa session reste active.
5. Revenir au film et le relancer. La source s’appelle « Coflix Gold · Vidzy · session TV ».

Les listes, pistes audio et segments sont récupérés via fetch dans le même WebView. L’intercepteur vidéo Cloudstream transporte les réponses binaires avec leurs statuts et plages HTTP. Le transfert entre WebView et le code natif est découpé en blocs, limité à 32 Mio par réponse et sérialisé pour limiter la mémoire. Seul le serveur HTTPS de la liste validée est autorisé. Aucun pont JavaScript vers les fonctions natives de l’appareil n’est exposé. Les paramètres de lecture ne sont pas enregistrés dans les fichiers livrés ni affichés dans le diagnostic.

La session reste locale à cette instance de Cloudstream. Elle est fermée au déchargement de l’extension, après trois heures, lors de la préparation d’une autre session, ou via « Fermer la session Vidzy » dans les réglages. Après un arrêt complet de Cloudstream, il faut la préparer de nouveau. Ce mode vise la lecture sur la TV ; téléchargement et casting ne sont pas validés avec ce transport local.

Vérifications : compilation Android, intégrité DEX, tests du catalogue et des parseurs, scénarios JavaScript de validation HLS, transfert binaire sans altération sur 500013 octets, réponses HTTP 206 et Range, nettoyage des tampons et erreur réseau. Les tests JavaScript se lancent avec node tests/BrowserTestChecks.cjs et node tests/BrowserTransportChecks.cjs. L’ouverture et la lecture réelles par ExoPlayer sur la TV ne peuvent pas être testées dans cet environnement. VOE reste disponible comme auparavant.

## Version 10 : préparation Vidzy déterministe et adresses blob

L’erreur v9 observée est un échec de requête JavaScript (TypeError, HTTP 0), sans réponse lisible. Ce message seul ne prouve pas une cause CORS ou réseau.

- Choix déterministe de la page Vidzy avant les extractions concurrentes, avec priorité à vidzy.cc.
- Pour les pages embed des domaines connus vidzy.org / vidzy.live, préparation sur vidzy.cc en conservant exactement l’identifiant vidéo et les paramètres. Lors du contrôle de Toy Story 5, les deux alias renvoyaient 404 alors que les mêmes identifiants existaient sur vidzy.cc. L’identité de la variante d’origine reste conservée pour retrouver la session dans Cloudstream.
- Lecture de currentSource().src en priorité. Les adresses internes blob: ne sont jamais traitées comme des listes HLS ; la préparation attend une vraie URL HTTP(S) .m3u8. Une reproduction locale a confirmé qu’ajouter ?gk= à une adresse blob: valide provoque un TypeError. La capture TV ne permet pas d’affirmer que c’était sa cause exacte.
- Ajout au diagnostic des erreurs console CORS, réseau et contenu mixte, avec masquage complet des URL. Les protections CORS et TLS restent actives.

Procédure identique à la v9 : lancer Toy Story 5 une fois, roue dentée de l’extension, « Préparer Vidzy sur la TV », attendre « Session Vidzy prête », puis « Utiliser ce lecteur » et relancer le film. La fenêtre porte le numéro v10. Si la préparation échoue, revenir au diagnostic pour voir les éventuelles erreurs console.

Vérifications : compilation et intégrité DEX, tests du choix de domaine et de la conservation des identifiants, attente d’une URL HLS après une adresse blob:, masquage des paramètres privés, tests existants du catalogue, de la validation et du transport binaire WebView. Lecture de bout en bout sur Android TV toujours à confirmer sur l’appareil.

## v15 — choix explicite de version

Préférence mémorisée Automatique/VF/VOSTFR, filtrage strict et libellés de langue. Transport et préparation issus de la v14 conservés.

## v16 — priorités avec repli et informations du catalogue

Remplace les trois choix par VF prioritaire (défaut, y compris migration d’Automatique) et VOSTFR prioritaire. Essaie les lecteurs de la langue préférée avant l’autre langue, puis les langues inconnues, sans filtrer les variantes. Un échec d’extraction permet le repli ; une annulation reste une annulation. Une session d’une autre langue en cache ne précède pas la langue préférée.

Repères [VF], [VOSTFR] ou [VF · VOSTFR] dans les titres du catalogue, sur la base des langues déclarées sur la page. Récupération facultative du titre, du synopsis et de l’image propres à chaque épisode dans la liste du site. Les réponses Coflix examinées ne contiennent que les numéros ; aucun enrichissement externe ni contenu inventé.

Compilation et tests JVM/JavaScript réussis. Transport, sessions et préparation identiques à la v15 (hors numéro du titre manuel). Les changements d’interface restent à confirmer sur TV.

## v17 — badges natifs SUB et DUB

Remplace les marqueurs des titres par les statuts natifs Cloudstream : Dubbed pour VF, Subbed pour VOSTFR. Les deux statuts sont transmis si les deux langues sont connues. Utilise AnimeSearchResponse comme conteneur des badges avec un type explicite Movie ou TvSeries : les contenus conservent leur catégorie. Catalogue, recherche et recommandations partagent cette conversion. Préférences, repli et transport vidéo inchangés.
