# Partie serveur (Djouhara)

## Fichiers

```
src/server/ServerConfig.java      port, taille du pool, fichier dictionnaire (avec valeurs par défaut)
src/server/DictionaryServer.java  main + ServerSocket + pool de threads + arrêt propre
src/server/ClientHandler.java     Runnable : gère un client dans un thread du pool
stubs/                            STUBS TEMPORAIRES de dictionary/ et protocol/ pour tester seule
```

Dans le dépôt, copier `src/server/` dans `src/server/`. Les stubs ne vont PAS dans le dépôt :
ils servent seulement tant que les parties d'Amel et Saloua ne sont pas prêtes.

## Ce que le serveur attend des autres parties

À vérifier avec l'équipe (si les noms diffèrent, il suffit d'adapter ClientHandler / DictionaryServer).

**Amel, package `dictionary`**
- `Dictionary` : `String lookup(String word)` (null si absent), `boolean add(String word, String def)` (false si déjà présent), `boolean remove(String word)` (false si absent), `int size()`. **Doit être thread-safe** (ConcurrentHashMap ou méthodes synchronized), car tous les threads partagent le même objet.
- `DictionaryLoader` : `static Dictionary load(String path) throws DictionaryException`
- `DictionaryException extends Exception`

**Saloua, package `protocol`**
- `enum Command { GET, ADD, DELETE, HELP, QUIT }`
- `CommandParser` : `static Command parseCommand(String line)` (lève IllegalArgumentException si inconnue), `static String[] parseArgs(String line)` (ex. `ADD chat petit animal` donne `["chat", "petit animal"]`)
- `Response` : `static Response ok(String msg)`, `static Response error(String msg)`, `String toProtocolString()` (une ligne : `OK ...` ou `ERROR ...`)

**Sara (client) / Assia (tests)** : connexion TCP sur le port 5000, une requête par ligne, une réponse par ligne, encodage UTF-8. Le serveur envoie d'abord une ligne de bienvenue.

## Compiler et lancer

Depuis la racine du projet (là où il y a `src/` et `data/`).

Linux / macOS :
```bash
mkdir -p out
javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp out server.DictionaryServer              # port 5000, 10 threads, data/dictionary.txt
java -cp out server.DictionaryServer 6000 20      # port 6000, 20 threads
```

Windows (PowerShell) :
```powershell
mkdir out -Force
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse src -Filter *.java).FullName
java -cp out server.DictionaryServer
```

Windows (cmd) :
```cmd
mkdir out
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -d out @sources.txt
java -cp out server.DictionaryServer
```

Accents dans la console Windows : lancer `chcp 65001` avant, ou ajouter `-Dstdout.encoding=UTF-8` à `java`.

Tester seule avec les stubs : copier `stubs/src/*` dans `src/` et `stubs/data/` à la racine, puis compiler comme ci-dessus.
Tester à la main : `telnet localhost 5000` ou `nc localhost 5000`, puis taper `GET chat`, `ADD chien animal fidèle`, `QUIT`.

Arrêt : Ctrl+C (arrêt propre).

## Comment ça marche (pour la présentation)

1. **Démarrage.** `main` lit la config, charge le dictionnaire une seule fois en mémoire, crée le serveur.
2. **ServerSocket.** Le serveur écoute sur le port. `accept()` bloque jusqu'à ce qu'un client se connecte et renvoie un `Socket` pour ce client.
3. **Pool de threads.** Au lieu de créer un nouveau thread par client (coûteux, et sans limite), on utilise `Executors.newFixedThreadPool(N)` : N threads réutilisables (`worker-1`, `worker-2`...). Chaque connexion devient une tâche `ClientHandler` donnée au pool. Le thread principal retourne immédiatement à `accept()`, donc plusieurs clients sont servis en parallèle. S'il y a plus de N clients, les suivants attendent dans la file du pool.
4. **ClientHandler.** Dans son thread : lit une ligne, la fait analyser par `CommandParser`, exécute la commande sur le dictionnaire partagé, renvoie une `Response`, jusqu'à `QUIT` ou la déconnexion.
5. **Gestion d'erreurs par client.** Commande inconnue ou arguments manquants : réponse `ERROR` et la connexion continue. Client qui coupe brutalement : l'exception est attrapée, seul ce client est concerné. Client inactif 5 min : déconnecté pour libérer son thread. Le `finally` ferme toujours le socket.
6. **Concurrence.** Un seul objet `Dictionary` est partagé par tous les threads, donc il doit être thread-safe (ConcurrentHashMap). La liste des clients connectés utilise aussi une collection concurrente.
7. **Arrêt propre (Ctrl+C).** Un *shutdown hook* appelle `stop()` : ferme le `ServerSocket` (plus de nouveaux clients), `pool.shutdown()`, ferme les sockets des clients, attend 5 s que les threads terminent, puis `shutdownNow()` si besoin.

Test effectué : 20 clients simultanés avec un pool de 4 threads, 6 commandes chacun (GET, ADD, commande invalide, QUIT...) : toutes les réponses correctes, les 4 workers utilisés, arrêt propre même avec un client encore connecté.
