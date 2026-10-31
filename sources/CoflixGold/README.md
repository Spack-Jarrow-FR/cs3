# Sources de Coflix Gold

Projet autonome Python + compilateur Kotlin + D8, sans Gradle partagé.

Depuis ce dossier, avec Python 3, JDK 17+ et Node.js pour les tests JavaScript :

```sh
python3 build.py
python3 test.py
node tests/BrowserTestChecks.cjs
node tests/BrowserTransportChecks.cjs
```

Le binaire est produit dans `.build/CoflixGold.cs3`. Les dépendances téléchargées dans `.tools/` sont vérifiées contre `dependencies.lock.json`. Ce cache n’est pas distribué ; les licences des dépendances restent celles de leurs éditeurs. Les dépendances ne sont pas embarquées dans le CS3.

Pour publier, copier le résultat dans `plugins/CoflixGold/CoflixGold.cs3` depuis la racine du dépôt, puis suivre les procédures du dépôt. Le manifeste porte l’identifiant `CoflixGold`, version 18 ; le nom de la source affiché dans Cloudstream reste « Coflix Gold ».

Voir [LISEZ-MOI.md](LISEZ-MOI.md) pour les fonctionnalités et limites, [LICENSE](LICENSE) pour les conditions du code de l’extension et [PROVENANCE.md](PROVENANCE.md) pour son origine et ses dépendances.
