# Tests : Dictionnaire à distance

Tout ce qui concerne les tests est dans ce dossier `tests/`. Une seule correction a été faite dans `src/`, suite au test R7 (voir §5, constat 1).

## 1. Lancer les tests

Prérequis : un **JDK** (Java 11 ou plus, `javac` dans le PATH). Les scripts compilent tout, lancent le **vrai serveur** dans un processus séparé, exécutent les tests, puis l'arrêtent.

| Système | Commande (depuis n'importe quel dossier) |
|---|---|
| Linux / macOS | `bash tests/run_linux.sh` |
| Windows (cmd ou PowerShell) | `tests\run_windows.bat` |

Ajouter `--full` pour inclure le test d'inactivité de 60 s (R8, ~1 min de plus).

Chaque exécution écrit ses journaux dans **`tests/results/`** (un fichier par test, avec le nom du système et l'heure) : ils servent de preuve pour le rapport. Les classes compilées vont dans `tests/out/` (ignoré par Git).

### Lancer à la main (pour les captures d'écran)

Après une première exécution d'un script (qui a compilé dans `tests/out`) :

```
# terminal 1 : le serveur
java -Dfile.encoding=UTF-8 -cp tests/out server.DictionaryServer 5000 10

# terminal 2 : 20 clients contre ce serveur
java -Dfile.encoding=UTF-8 -cp tests/out LoadTest --no-spawn
```

La console du serveur montre alors une ligne `Client #n connecté` par client, avec le nombre de connexions ouvertes.

## 2. Les fichiers

| Fichier | Rôle |
|---|---|
| `EdgeCaseTests.java` | 37 tests automatiques (cas limites et erreurs), voir §3 |
| `LoadTest.java` | N clients en parallèle ; compare chaque réponse à la réponse attendue, mesure latence et débit, vérifie le journal du serveur, voir §4 |
| `ServerProcess.java`, `RawClient.java`, `TestLog.java` | Outils : lancer/arrêter le serveur, client TCP « brut » (envoie n'importe quels octets), journal console + fichier |
| `run_linux.sh`, `run_windows.bat` | Compilent et lancent toute la batterie |

## 3. Catalogue des cas limites (`EdgeCaseTests`)

Colonne Linux : exécution complète (`bash tests/run_linux.sh --full`) du 15/12/2026 sous Fedora Linux, OpenJDK 25 : **37 / 37 réussis**, journal dans `tests/results/`. Cocher la colonne Windows après une exécution de `tests\run_windows.bat --full`.

### F : fichier dictionnaire (démarrage du serveur)

| ID | Scénario | Résultat attendu | Linux | Windows |
|---|---|---|:-:|:-:|
| F1 | Fichier absent | Arrêt avec le message « Fichier introuvable », code de sortie 1, aucune trace d'exception | ✔ | ☐ |
| F2 | Fichier vide (`test_vide.txt`) | Arrêt : « vide ou illisible » | ✔ | ☐ |
| F3 | Que des commentaires (`test_commentaires_seuls.txt`) | Arrêt : « vide ou illisible » | ✔ | ☐ |
| F4 | Fichier en ANSI/Latin-1 (`test_ansi.txt`) | Arrêt : « Encodage invalide (UTF-8 attendu) » | ✔ | ☐ |
| F5 | Le chemin donné est un dossier | Arrêt : « Ce chemin est un dossier » | ✔ | ☐ |
| F6 | Lignes mal formées (`test_mal_forme.txt`) | Serveur démarre, 3 avertissements, la ligne valide reste consultable | ✔ | ☐ |
| F7 | Doublon `socket` / `SOCKET` (`test_doublon.txt`) | Avertissement « doublon », la 1re définition est gardée | ✔ | ☐ |
| F8 | Arguments invalides (`abc`, port 70000, port 0, pool 0, pool `x`) | « Erreur de configuration » + usage, code 1 | ✔ | ☐ |
| F9 | Dictionnaire réel | Au moins 400 mots chargés (414), aucun avertissement | ✔ | ☐ |

### R : réseau

| ID | Scénario | Résultat attendu | Linux | Windows |
|---|---|---|:-:|:-:|
| R1 | Port déjà utilisé (`BindException`) | 2ᵉ serveur : « Impossible de démarrer le serveur sur le port… », code 1 ; le 1er continue de répondre | ✔ | ☐ |
| R2 | Client sans serveur (connexion refusée) | `ClientException` « Server unreachable… (is the server started?) » ; `lookup()` sans connexion → « Not connected » | ✔ | ☐ |
| R3 | Nom d'hôte inconnu | `ClientException` « Unknown host », sans blocage | ✔ | ☐ |
| R4 | Clients qui disparaissent : RST, requête sans lire la réponse, ligne coupée sans `\n`, connexion vide | Le serveur reste en vie et répond à un nouveau client, aucune trace d'exception | ✔ | ☐ |
| R5 | Arrêt du serveur avec 3 clients connectés, puis redémarrage | Les clients voient la fermeture (pas de blocage), message « Server closed the connection » / « Connection lost », `reconnect()` fonctionne après redémarrage | ✔ | ☐ |
| R6 | Serveur qui ne répond pas | Le client abandonne après ~5 s : « Server did not answer in time » | ✔ | ☐ |
| R7 | Réponse **tardive** après un timeout, puis nouvelle requête | Le client ferme la connexion après le timeout ; la nouvelle requête ne reçoit jamais l'ancienne réponse (voir §5, constat 1) | ✔ | ☐ |
| R8 (`--full`) | Client inactif | Le serveur ferme la connexion vers 60 s, sans message, et le serveur reste disponible | ✔ | ☐ |

### P : protocole et saisies

| ID | Scénario | Résultat attendu | Linux | Windows |
|---|---|---|:-:|:-:|
| P1 | Ligne vide / espaces seuls | `400 Commande vide`, connexion conservée | ✔ | ☐ |
| P2 | Saisie vide, tabulation ou retour à la ligne côté client | Refusée localement (« Please enter a word. » / « control characters »), rien n'est envoyé | ✔ | ☐ |
| P3 | `LOOKUP` sans mot ; `HELP extra`, `PING x`, `QUIT now` | `400` (argument requis / non accepté) | ✔ | ☐ |
| P4 | Commande inconnue (`DANCE now`, `GET / HTTP/1.1`) | `401`, connexion conservée | ✔ | ☐ |
| P5 | Mot de 100 puis 101 caractères | 100 → `404` (cherché normalement) ; 101 → `400 Mot trop long` | ✔ | ☐ |
| P6 | Ligne de 512 puis 513 caractères | 512 → traitée (`Mot trop long`) ; 513 → `400 Ligne trop longue` | ✔ | ☐ |
| P7 | Ligne de 2 000 000 de caractères | `400 Ligne trop longue`, le serveur survit | ✔ | ☐ |
| P8 | Caractères de contrôle (tab, NUL, séquence ANSI `ESC[31m`) | `400 Caractères de contrôle interdits` | ✔ | ☐ |
| P9 | `socket`, `SOCKET`, `SoCkEt`, `lookup socket`, `ping` | Mêmes réponses (casse ignorée) | ✔ | ☐ |
| P10 | `reseau informatique`, `RÉSEAU INFORMATIQUE`, `client serveur`, `pair a pair`, apostrophe typographique `’` | Trouvés ; la définition est renvoyée avec ses accents d'origine | ✔ | ☐ |
| P11 | Espaces en début, en fin et entre les mots | Ignorés | ✔ | ☐ |
| P12 | Mot inconnu (`protocol`, `blockchain`, `xyzxyz`) | `404` ; `protocole` suggéré pour `protocol` | ✔ | ☐ |
| P13 | `SUGGEST protocl`, `SUGGEST socket` | `210` + liste de mots proches | ✔ | ☐ |
| P14 | `HELP`, `PING` | `211`, `212 PONG` | ✔ | ☐ |
| P15 | `QUIT` | `221`, puis le serveur ferme la connexion | ✔ | ☐ |
| P16 | Arabe, japonais, emoji ; définition accentuée | `404` sans plantage, mot renvoyé intact ; aucun « Ã » ni « � » dans les définitions | ✔ | ☐ |
| P17 | Octets UTF-8 invalides (`0xFF 0xFE`) | Réponse valide (`404`), pas de plantage | ✔ | ☐ |
| P18 | Fins de ligne Windows `\r\n` | Acceptées | ✔ | ☐ |
| P19 | 4 requêtes envoyées en un seul paquet | 4 réponses dans le bon ordre | ✔ | ☐ |
| P20 | Vocabulaire général : `algorithme`, `RÉCURSIVITÉ`, `compilateur`, `table de hachage` ; homonymes `noyau` / `noyau du système` ; `SUGGEST compil` | `200` pour chaque mot, définitions différentes pour les deux « noyau », `compilateur` suggéré | ✔ | ☐ |

## 4. Tests de charge (`LoadTest`)

Chaque client est un thread avec son propre `DictionaryClient` ; tous partent en même temps. Le mélange de requêtes : `LOOKUP` de mots connus (casse variée), `LOOKUP` de mots inconnus, `SUGGEST`. **Chaque réponse est comparée à celle calculée localement par la classe `Dictionary`** : on vérifie que personne ne reçoit la réponse d'un autre.

| # | Commande | Ce qu'on vérifie |
|---|---|---|
| L1 | `LoadTest --clients 20 --requests 50 --pool 10` | 20 clients × 50 requêtes : 0 échec, 0 réponse fausse, 21 connexions / 21 déconnexions, aucune erreur dans le journal serveur, arrêt propre |
| L2 | `LoadTest --clients 100 --requests 20 --pool 10` | Montée en charge : 100 clients, même vérifications |
| L3 | `LoadTest --clients 20 --requests 10 --hold 7 --pool 20` | 20 clients **connectés en même temps** (chacun reste 7 s) avec un pool de 20 : les 20 sont servis |
| L4 | `LoadTest --clients 20 --requests 10 --hold 7 --pool 10 --expect 10` | Même scénario avec le pool par défaut (10) : **10 clients servis, 10 en timeout** (voir §5, constat 2) |

Résultats sous Linux (15/12/2026, pool indiqué, 414 mots) :

| # | Clients servis | Requêtes (échecs / fausses) | Débit | Latence médiane / p95 | Résultat |
|---|---|---|---|---|:-:|
| L1 | 20 / 20 | 1 000 (0 / 0) | 3 801 req/s | 0,56 / 1,88 ms | ✔ |
| L2 | 100 / 100 | 2 000 (0 / 0) | 1 828 req/s | 0,40 / 5,05 ms | ✔ |
| L3 | 20 / 20 (20 threads utilisés) | 200 (0 / 0) | — | 2,09 / 140 ms | ✔ |
| L4 | 10 / 20 attendus et obtenus (10 threads) | 100 (10 timeouts / 0) | — | 0,96 / 58 ms | ✔ |

Options : `--no-spawn` (utiliser un serveur déjà lancé, `--host`/`--port`), `--clients`, `--requests`, `--pool`, `--hold`, `--expect`.

## 5. Constats à mentionner dans le rapport

Observés en exécutant la batterie sous Linux.

1. **R7 : désynchronisation du client après un timeout (corrigé).**
   Quand le serveur mettait plus de 5 s à répondre, `readLine()` levait « Server did not answer in time » mais la connexion restait ouverte. Si la réponse arrivait plus tard, elle était lue comme réponse à la requête **suivante** : le client affichait la définition d'un autre mot. Correction appliquée dans `src/client/Connection.java` : `readLine()` appelle `cleanup()` dans le `catch (SocketTimeoutException e)` avant de lever l'exception. Le client est donc déconnecté après un timeout ; le terminal et l'application Swing se reconnectent seuls et rejouent la requête. R7 vérifie maintenant aussi que `isConnected()` vaut `false` après le timeout.

2. **Capacité = taille du pool de threads.** Avec le pool par défaut (10), le serveur n'a que 10 threads de service : si 20 clients restent connectés en même temps, seuls 10 sont servis ; les 10 autres attendent dans la file et expirent côté client (L4). C'est le comportement prévu : `Executors.newFixedThreadPool` garde les clients en trop dans une file d'attente non bornée, et un thread reste attaché à un client pendant toute sa session. La taille du pool se règle au lancement (`DictionaryServer 5000 50`, voir `docs/HOW_TO_RUN.md`). Quand les clients se déconnectent vite (L1, L2), tous sont servis : 100 clients passent sans erreur avec 10 threads. Améliorations possibles : pool plus grand ou `CachedThreadPool`, ou file bornée avec réponse `500`.

3. **Journal du serveur et lignes énormes.** `ClientHandler` écrit la ligne reçue **en entier** dans le journal avant de la vérifier : une requête de 300 000 caractères produit une ligne de journal de 300 000 caractères (P7). De plus `readLine()` n'a pas de limite de taille, donc une ligne démesurée est entièrement lue en mémoire avant d'être refusée (non testé jusqu'à saturation de la mémoire). Amélioration possible : tronquer l'affichage dans le journal.

4. **Fichier vide dans le projet** : `data/dictionary.txt` (0 octet, ne pas le passer au serveur ; le vrai dictionnaire est `src/dictionary/dictionnaire.txt`).

## 6. Correspondance avec la liste « À vérifier avant la remise »

| Point à vérifier | Où le montrer |
|---|---|
| Le serveur démarre correctement | F9, console du serveur au lancement (`Serveur démarré…`) |
| Le client se connecte au serveur | R2 (échec propre), P1–P3 (échanges), L1 (20 connexions) |
| Les échanges de données fonctionnent | P9–P13, P16, P20, L1–L3 |
| Les erreurs principales sont prises en charge | F1–F8, R1–R7, P1–P8 |
| Les tests et leurs résultats sont présentés | Fichiers de `tests/results/` + tableaux §3 et §4 complétés |
| Les captures du code et de l'exécution | Une capture par script (Linux et Windows) + une du code de `LoadTest.java` et d'un test d'`EdgeCaseTests.java` |
