## 1. Présentation

Cette partie du projet consiste à développer un serveur TCP multiclient
en Java permettant à plusieurs clients de consulter et de modifier un
dictionnaire partagé.

Le serveur reçoit les requêtes des clients, interprète les commandes
envoyées, exécute les opérations correspondantes sur le dictionnaire et
retourne une réponse selon le protocole de communication défini.

L'architecture repose sur une approche multithreadée utilisant un pool
de threads (`ExecutorService`) afin de gérer plusieurs connexions
simultanément.

## 2. Architecture de la partie serveur

La partie serveur est organisée autour de trois classes principales :

``` text
src/
└── server/
    ├── ServerConfig.java
    ├── DictionaryServer.java
    └── ClientHandler.java
```

### 2.1. `ServerConfig.java`

Cette classe centralise la configuration du serveur.

  ----------------------------------------------------------------------------
  Paramètre                    Valeur par défaut       Description
  ---------------------------- ----------------------- -----------------------
  `DEFAULT_PORT`               `5000`                  Port d'écoute du
                                                       serveur

  `DEFAULT_POOL_SIZE`          `10`                    Nombre de threads du
                                                       pool

  `DEFAULT_DICTIONARY_FILE`    `data/dictionary.txt`   Chemin du fichier du
                                                       dictionnaire

  `CLIENT_TIMEOUT_MS`          5 minutes               Délai maximal
                                                       d'inactivité d'un
                                                       client

  `SHUTDOWN_TIMEOUT_SECONDS`   5 secondes              Délai d'attente lors de
                                                       l'arrêt
  ----------------------------------------------------------------------------

**Responsabilités :** - Définir les valeurs de configuration par
défaut. - Valider le numéro de port et la taille du pool. - Récupérer
les paramètres fournis en ligne de commande. - Fournir des getters pour
accéder aux paramètres.

La méthode `fromArgs(String[] args)` construit une configuration à
partir des arguments du programme.

Exemple :

``` bash
java -cp out server.DictionaryServer 6000 20 data/dictionary.txt
```

### 2.2. `DictionaryServer.java`

Cette classe représente le serveur principal. Elle assure la gestion des
connexions réseau et l'exécution des tâches dans le pool de threads.

**Responsabilités :** - Charger le dictionnaire au démarrage. - Créer un
`ServerSocket` sur le port configuré. - Attendre les connexions
entrantes avec `accept()`. - Attribuer un identifiant à chaque client. -
Enregistrer les connexions actives. - Créer un `ClientHandler` pour
chaque client. - Soumettre les tâches au pool de threads. - Gérer
l'arrêt propre du serveur.

#### Gestion multithreadée

Le serveur utilise :

``` java
Executors.newFixedThreadPool(
    config.getPoolSize(),
    new NamedThreadFactory()
);
```

Cette méthode crée un pool de threads de taille fixe.

Chaque nouvelle connexion est représentée par un objet `Socket`, puis
confiée à un `ClientHandler` exécuté par un thread disponible.

Si tous les threads sont occupés, les nouvelles tâches attendent dans la
file d'attente du pool. Le thread principal peut ainsi continuer à
accepter de nouvelles connexions.

#### Gestion des clients

Les sockets des clients connectés sont conservés dans un ensemble
concurrent :

``` java
private final Set<Socket> activeClients =
        ConcurrentHashMap.newKeySet();
```

Un compteur `AtomicInteger` permet d'attribuer des identifiants aux
connexions.

#### Arrêt propre

La méthode `stop()` assure : 1. L'arrêt de l'acceptation de nouvelles
connexions. 2. La fermeture du `ServerSocket`. 3. L'arrêt progressif du
pool avec `shutdown()`. 4. La fermeture des sockets clients actifs. 5.
L'attente de la terminaison des threads pendant cinq secondes. 6.
L'appel à `shutdownNow()` si nécessaire.

Un *Shutdown Hook* permet de déclencher cet arrêt lors de l'interruption
normale du programme, notamment avec `Ctrl+C`.

### 2.3. `ClientHandler.java`

Cette classe implémente l'interface `Runnable` et représente une tâche
chargée de gérer un client connecté.

Chaque connexion possède son propre `ClientHandler`, exécuté par un
thread du pool.

**Responsabilités :** - Gérer les flux d'entrée et de sortie du
socket. - Envoyer un message de bienvenue au client. - Lire les requêtes
ligne par ligne. - Analyser les commandes avec `CommandParser`. -
Exécuter les opérations sur le dictionnaire partagé. - Construire les
réponses avec la classe `Response`. - Gérer les erreurs de communication
et de traitement. - Fermer les ressources et signaler la déconnexion du
client.

#### Commandes prises en charge

  Commande   Syntaxe                    Description
  ---------- -------------------------- -----------------------------------
  `GET`      `GET <mot>`                Recherche la définition d'un mot
  `ADD`      `ADD <mot> <définition>`   Ajoute un nouveau mot
  `DELETE`   `DELETE <mot>`             Supprime un mot
  `HELP`     `HELP`                     Affiche les commandes disponibles
  `QUIT`     `QUIT`                     Termine la connexion du client

La méthode `execute(Command command, String[] args)` utilise une
structure `switch` pour sélectionner l'opération correspondante.

La méthode `requireArgs()` vérifie que le nombre minimum d'arguments
requis est fourni.

#### Gestion des erreurs

Les erreurs sont gérées individuellement pour chaque client : - Commande
inconnue ou arguments manquants : réponse `ERROR`. - Erreur interne
pendant l'exécution : réponse d'erreur générique. - Déconnexion
inattendue : fermeture de la connexion concernée. - Inactivité pendant
cinq minutes : déconnexion automatique.

Le bloc `finally` garantit que le serveur est informé de la déconnexion
du client.

## 3. Architecture globale et fonctionnement

Le fonctionnement du serveur suit les étapes suivantes :

1.  **Initialisation :** la méthode `main()` récupère la configuration
    avec `ServerConfig.fromArgs()`.
2.  **Chargement :** `DictionaryLoader.load()` charge le dictionnaire
    une seule fois en mémoire.
3.  **Démarrage :** `DictionaryServer` ouvre un `ServerSocket` sur le
    port configuré.
4.  **Connexion :** `accept()` attend une connexion entrante et retourne
    un socket client.
5.  **Attribution :** un `ClientHandler` est créé et soumis au pool de
    threads.
6.  **Communication :** le handler reçoit les commandes du client.
7.  **Analyse :** `CommandParser` identifie la commande et ses
    arguments.
8.  **Exécution :** les opérations sont effectuées sur l'objet
    `Dictionary` partagé.
9.  **Réponse :** `Response` construit une réponse au format du
    protocole.
10. **Déconnexion :** le client est déconnecté et son socket est retiré
    de l'ensemble des connexions actives.

## 4. Communication réseau

La communication entre le client et le serveur repose sur le protocole
TCP.

Caractéristiques : - **Protocole réseau :** TCP. - **Port par défaut :**
`5000`. - **Encodage :** UTF-8. - **Format :** une requête par ligne et
une réponse par ligne. - **Message initial :** le serveur envoie une
ligne de bienvenue après la connexion.

Les flux `BufferedReader` et `PrintWriter` permettent respectivement de
recevoir et d'envoyer les messages textuels.

Exemple d'échange :

``` text
Client  -> GET chat
Server  -> OK chat : petit animal domestique

Client  -> ADD chien animal fidèle
Server  -> OK Mot ajouté : chien

Client  -> DELETE chien
Server  -> OK Mot supprimé : chien

Client  -> QUIT
Server  -> OK Au revoir
```

## 5. Gestion de la concurrence

Plusieurs clients peuvent se connecter simultanément au serveur.

Pour assurer le bon fonctionnement de cette architecture :

-   Un pool de threads à taille fixe limite le nombre de tâches
    exécutées simultanément.
-   Chaque client est géré par un `ClientHandler` indépendant.
-   Le même objet `Dictionary` est partagé entre les différents
    handlers.
-   L'implémentation de `Dictionary` doit être *thread-safe*, par
    exemple avec `ConcurrentHashMap` ou des méthodes synchronisées.
-   L'ensemble des sockets actifs utilise une structure concurrente.
-   `AtomicInteger` garantit l'attribution correcte des identifiants des
    clients.
-   La variable `running` utilise `volatile` pour garantir la visibilité
    de son état entre les threads.

## 6. Dépendances avec les autres parties du projet

La partie serveur utilise les classes développées dans les packages
`dictionary` et `protocol`.

### Package `dictionary`

  --------------------------------------------------------------------------
  Classe / Méthode                       Fonction
  -------------------------------------- -----------------------------------
  `Dictionary`                           Représente le dictionnaire partagé

  `lookup(String word)`                  Recherche une définition

  `add(String word, String def)`         Ajoute un mot

  `remove(String word)`                  Supprime un mot

  `size()`                               Retourne le nombre de mots

  `DictionaryLoader.load(String path)`   Charge le dictionnaire depuis un
                                         fichier

  `DictionaryException`                  Représente une erreur de chargement
  --------------------------------------------------------------------------

### Package `protocol`

  -------------------------------------------------------------------------------
  Classe / Méthode                            Fonction
  ------------------------------------------- -----------------------------------
  `Command`                                   Énumération des commandes
                                              disponibles

  `CommandParser.parseCommand(String line)`   Analyse le nom de la commande

  `CommandParser.parseArgs(String line)`      Extrait les arguments

  `Response.ok(String msg)`                   Construit une réponse positive

  `Response.error(String msg)`                Construit une réponse négative

  `toProtocolString()`                        Convertit la réponse au format
                                              textuel du protocole
  -------------------------------------------------------------------------------

## 7. Compilation et exécution

La compilation doit être effectuée depuis la racine du projet, contenant
les dossiers `src/` et `data/`.

### Linux / macOS

Créer le dossier de compilation :

``` bash
mkdir -p out
```

Compiler les fichiers Java :

``` bash
javac -encoding UTF-8 -d out $(find src -name "*.java")
```

Lancer le serveur avec les paramètres par défaut :

``` bash
java -cp out server.DictionaryServer
```

Lancer avec une configuration personnalisée :

``` bash
java -cp out server.DictionaryServer 6000 20 data/dictionary.txt
```

### Windows (PowerShell)

Créer le dossier de compilation :

``` powershell
mkdir out -Force
```

Compiler :

``` powershell
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse src -Filter *.java).FullName
```

Lancer :

``` powershell
java -cp out server.DictionaryServer
```

## 8. Tests manuels

Le serveur peut être testé avec `telnet` ou `netcat`.

Lancer le serveur :

``` bash
java -cp out server.DictionaryServer
```

Dans un autre terminal :

``` bash
telnet localhost 5000
```

Ou :

``` bash
nc localhost 5000
```

Tester les différentes commandes :

``` text
GET chat
ADD chien animal fidèle
GET chien
DELETE chien
HELP
QUIT
```

Il est également possible de tester plusieurs connexions simultanément
en ouvrant plusieurs terminaux clients.

## 9. Organisation du code et bonnes pratiques

La conception de cette partie serveur repose sur plusieurs principes :

-   **Séparation des responsabilités :** la configuration, la gestion
    des connexions et le traitement des clients sont séparés dans trois
    classes.
-   **Encapsulation :** les attributs sont privés et accessibles via des
    méthodes dédiées lorsque nécessaire.
-   **Réutilisation des threads :** le pool évite la création
    systématique de nouveaux threads pour chaque connexion.
-   **Gestion des exceptions :** les erreurs d'un client ne doivent pas
    interrompre le fonctionnement des autres clients.
-   **Gestion des ressources :** le `try-with-resources` assure la
    fermeture automatique des flux et sockets.
-   **Concurrence :** les structures partagées doivent être adaptées à
    un environnement multithreadé.
-   **Arrêt propre :** le serveur ferme progressivement ses connexions
    et ses ressources.

## 10. Conclusion

La partie serveur fournit l'infrastructure nécessaire au fonctionnement
d'un dictionnaire accessible simultanément par plusieurs clients.

Grâce à l'utilisation de TCP, d'un pool de threads et d'une architecture
séparant les responsabilités, le serveur peut traiter plusieurs
connexions, exécuter les commandes du dictionnaire, gérer les erreurs et
assurer un arrêt propre.

Cette architecture facilite également l'intégration avec les parties
dictionnaire, protocole, client et tests développées par les autres
membres de l'équipe.
