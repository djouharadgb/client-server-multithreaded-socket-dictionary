## 1. Présentation

Cette partie du projet consiste à développer un serveur TCP multiclient
en Java permettant à plusieurs clients de consulter un dictionnaire
partagé (en lecture seule).

Le serveur reçoit les requêtes des clients, les confie au module
protocole (`ProtocolHandler`), qui interroge le dictionnaire et
construit la réponse selon le protocole DRP v1 (`protocol/SPEC_PROTOCOLE.md`).

L'architecture repose sur une approche multithreadée utilisant un pool
de threads (`ExecutorService`) afin de gérer plusieurs connexions
simultanément.

## 2. Architecture de la partie serveur

```text
src/
├── client/       (Sara)     Connection, DictionaryClient
├── dictionary/   (Amel)     Dictionary, DictionaryException, LookupResult, dictionnaire.txt
├── protocol/     (Saloua)   CommandType, Request, ProtocolParser, ProtocolHandler, Response, Status...
└── server/       (Djouhara) ServerConfig, DictionaryServer, ClientHandler
```

### 2.1. `ServerConfig.java`

| Paramètre | Valeur par défaut | Description |
|---|---|---|
| `DEFAULT_PORT` | `5000` | Port d'écoute du serveur |
| `DEFAULT_POOL_SIZE` | `10` | Nombre de threads du pool |
| `DEFAULT_DICTIONARY_FILE` | `src/dictionary/dictionnaire.txt` | Chemin du fichier du dictionnaire (relatif à la racine du projet) |
| `CLIENT_TIMEOUT_MS` | 60 secondes | Délai maximal d'inactivité d'un client (spec §5) |
| `SHUTDOWN_TIMEOUT_SECONDS` | 5 secondes | Délai d'attente lors de l'arrêt |

**Responsabilités :** définir les valeurs par défaut, valider le port,
la taille du pool et le fichier, lire les paramètres de la ligne de
commande (`fromArgs`), fournir des getters.

```bash
java -cp out server.DictionaryServer 6000 20 src/dictionary/dictionnaire.txt
```

### 2.2. `DictionaryServer.java`

**Responsabilités :** charger le dictionnaire au démarrage
(`new Dictionary(chemin)`, avec affichage des avertissements de
`getWarnings()`), créer un `ServerSocket`, attendre les connexions avec
`accept()`, attribuer un identifiant à chaque client, enregistrer les
connexions actives, soumettre un `ClientHandler` au pool, gérer l'arrêt
propre.

#### Gestion multithreadée

```java
Executors.newFixedThreadPool(config.getPoolSize(), new NamedThreadFactory());
```

Chaque connexion est confiée à un `ClientHandler` exécuté par un thread
disponible. Si tous les threads sont occupés, les nouvelles connexions
attendent dans la file du pool ; aucun code de réponse spécifique n'est
envoyé (spec §5).

#### Gestion des clients

Les sockets ouverts sont conservés dans `ConcurrentHashMap.newKeySet()`
et un `AtomicInteger` attribue les identifiants.

#### Arrêt propre

La méthode `stop()` : 1. arrête d'accepter de nouvelles connexions ;
2. ferme le `ServerSocket` ; 3. appelle `shutdown()` sur le pool ;
4. ferme les sockets clients actifs ; 5. attend la fin des threads
pendant cinq secondes ; 6. appelle `shutdownNow()` si nécessaire.
Un *shutdown hook* déclenche cet arrêt sur `Ctrl+C`.

### 2.3. `ClientHandler.java`

Chaque connexion possède son propre `ClientHandler` (`Runnable`),
exécuté par un thread du pool.

**Responsabilités :** ouvrir les flux en UTF-8, lire les requêtes ligne
par ligne, appeler `ProtocolHandler.handle(ligne, dictionnaire)`,
envoyer `response.toLine()`, fermer la connexion après `221 BYE`,
gérer les erreurs de communication et signaler la déconnexion.

```java
String ligne;
while (server.isRunning() && (ligne = in.readLine()) != null) {
    Response r = ProtocolHandler.handle(ligne, dictionary);
    out.println(r.toLine());
    if (r.getStatus() == Status.BYE) break;
}
```

Le serveur n'envoie **aucun message d'accueil** : le client parle en premier.

#### Commandes prises en charge (DRP v1)

| Commande | Réponse | Description |
|---|---|---|
| `LOOKUP <mot>` | `200` ou `404` | Définition du mot (insensible à la casse, aux accents et à `-`/espace) ; suggestions après une tabulation en cas de 404 |
| `SUGGEST <mot>` | `210` | Jusqu'à 3 mots proches |
| `HELP` | `211` | Liste des commandes |
| `PING` | `212 PONG` | Test de connexion |
| `QUIT` | `221 Au revoir` | Le serveur ferme ensuite la connexion |

#### Gestion des erreurs

- Ligne vide, trop longue, argument manquant ou en trop : `400`.
- Commande inconnue : `401`.
- Erreur interne : `500` (`ProtocolHandler` ne lève jamais d'exception).
- Une erreur 4xx **ne ferme pas** la connexion.
- Déconnexion brutale (`readLine()` renvoie `null`) : la connexion est libérée sans erreur.
- Inactivité de 60 s : fermeture **sans message**.

Le bloc `finally` garantit que le serveur est informé de la déconnexion.

## 3. Fonctionnement global

1. **Initialisation :** `main()` récupère la configuration avec `ServerConfig.fromArgs()`.
2. **Chargement :** `new Dictionary(fichier)` charge le dictionnaire une seule fois en mémoire.
3. **Démarrage :** `DictionaryServer` ouvre un `ServerSocket` sur le port configuré.
4. **Connexion :** `accept()` retourne un socket client.
5. **Attribution :** un `ClientHandler` est soumis au pool de threads.
6. **Traitement :** pour chaque ligne, `ProtocolHandler.handle()` analyse la requête (`ProtocolParser`), interroge `Dictionary.lookup()` et construit une `Response`.
7. **Réponse :** `Response.toLine()` produit la ligne envoyée au client.
8. **Déconnexion :** après `QUIT`, une déconnexion ou un délai d'inactivité, le socket est retiré des connexions actives.

## 4. Communication réseau

TCP, port par défaut `5000`, UTF-8, une requête = une ligne, une
réponse = une ligne au format `<code>[ <message>][<TAB><suggestions>]`.

```text
C: LOOKUP socket
S: 200 socket : Interface logicielle de communication entre une application et la couche transport...
C: LOOKUP protocol
S: 404 Aucune définition pour « protocol »<TAB>protocole
C: SUGGEST convolusion
S: 210<TAB>convolution
C: DANCE
S: 401 Commande inconnue : DANCE
C: QUIT
S: 221 Au revoir
```

## 5. Gestion de la concurrence

- Un pool de threads à taille fixe limite le nombre de clients servis en même temps.
- Chaque client est géré par un `ClientHandler` indépendant.
- Le même objet `Dictionary` est partagé entre les handlers. Il est
  *thread-safe* car il est en **lecture seule** : sa table est remplie
  dans le constructeur puis rendue non modifiable
  (`Collections.unmodifiableMap`), donc aucune synchronisation n'est nécessaire.
- L'ensemble des sockets actifs utilise une structure concurrente.
- `AtomicInteger` garantit des identifiants uniques.
- La variable `running` est `volatile`.

## 6. Dépendances avec les autres parties du projet

### Package `dictionary` (Amel)

| Classe / Méthode | Fonction |
|---|---|
| `new Dictionary(String chemin)` | Charge le dictionnaire (lève `DictionaryException`) |
| `lookup(String mot)` | Renvoie un `LookupResult` (OK, NOT_FOUND + suggestions, ERROR) |
| `size()` | Nombre de mots |
| `getWarnings()` | Lignes ignorées au chargement |
| `DictionaryException` | Erreur de chargement |

### Package `protocol` (Saloua)

| Classe / Méthode | Fonction |
|---|---|
| `ProtocolHandler.handle(String ligne, Dictionary d)` | Ligne reçue → `Response` |
| `Response.toLine()` | Réponse → ligne du protocole |
| `Response.getStatus()` / `Status.BYE` | Détecter la fin de session |

## 7. Compilation et exécution

À lancer depuis la racine du projet (dossier qui contient `src/`).

### Linux / macOS

```bash
mkdir -p out
javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp out server.DictionaryServer
java -cp out server.DictionaryServer 6000 20 src/dictionary/dictionnaire.txt
```

### Windows (PowerShell)

```powershell
mkdir out -Force
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse src -Filter *.java).FullName
java -cp out server.DictionaryServer
```

## 8. Tests manuels

```bash
java -cp out server.DictionaryServer
# dans un autre terminal
nc localhost 5000          # ou : telnet localhost 5000
```

```text
PING
LOOKUP socket
LOOKUP Client-Serveur
LOOKUP protocol
SUGGEST convolusion
DANCE
HELP
QUIT
```

Avec le client Java : `java -cp out client.DictionaryClient localhost 5000 socket protocol`.
Plusieurs clients peuvent être lancés en même temps dans plusieurs terminaux.

## 9. Organisation du code et bonnes pratiques

- **Séparation des responsabilités :** le serveur gère le réseau et les
  threads, le protocole gère l'analyse et les réponses, le dictionnaire
  gère les données.
- **Encapsulation**, **réutilisation des threads** (pool),
  **gestion des exceptions** par client, **try-with-resources**,
  **structures concurrentes** et **arrêt propre**.

## 10. Conclusion

La partie serveur fournit l'infrastructure réseau multithreadée qui
relie le client au dictionnaire en respectant le protocole DRP v1 :
plusieurs clients peuvent être servis en même temps, les erreurs d'un
client n'affectent pas les autres et l'arrêt se fait proprement.
