# Partie serveur : serveur de dictionnaire TCP multithreadé

**Responsable :** Djouhara
**Projet :** Mini-projet TP Programmation réseau, dictionnaire à distance (protocole DRP v1)
**Fichiers :** `src/server/ServerConfig.java`, `src/server/DictionaryServer.java`, `src/server/ClientHandler.java`

---

## 1. Rôle de la partie serveur

Le serveur est le point central de l'application. Il :

1. charge le dictionnaire en mémoire une seule fois, au démarrage ;
2. écoute les connexions TCP sur un port configurable (5000 par défaut) ;
3. sert **plusieurs clients en même temps** grâce à un pool de threads ;
4. pour chaque client, lit les requêtes ligne par ligne et renvoie une réponse conforme au protocole DRP v1 ;
5. isole les erreurs : un client qui plante, se déconnecte brutalement ou envoie n'importe quoi n'affecte ni le serveur ni les autres clients ;
6. s'arrête proprement (Ctrl+C) en libérant toutes les ressources.

Le serveur ne contient **aucune logique métier** : l'analyse des commandes et la construction des réponses sont faites par le module protocole (Saloua), et la recherche des mots par le module dictionnaire (Amel). Le serveur s'occupe uniquement du **réseau**, des **threads** et du **cycle de vie des connexions**.

---

## 2. Place du serveur dans l'architecture du projet

```text
src/
├── client/       Sara      Connection, DictionaryClient        → côté client
├── dictionary/   Amel      Dictionary, LookupResult, ...        → données
├── protocol/     Saloua    ProtocolHandler, Response, Status... → format des échanges
└── server/       Djouhara  ServerConfig, DictionaryServer, ClientHandler → réseau + threads
```

```text
 Client (Sara)                Serveur (Djouhara)                     Protocole (Saloua)        Dictionnaire (Amel)
 ─────────────                ─────────────────────                  ──────────────────        ───────────────────
 "LOOKUP socket\n"  ──TCP──▶  ClientHandler.readLine()
                              ProtocolHandler.handle(ligne, dict) ─▶ ProtocolParser.parse()
                                                                     dict.lookup("socket") ──▶ LookupResult.ok(...)
                              Response r  ◀────────────────────────  Response.ok(mot, def)
 "200 socket : ..." ◀──TCP──  out.println(r.toLine())
```

Cette séparation suit le principe de **séparation des responsabilités** : chaque membre peut faire évoluer sa partie sans toucher aux autres, tant que l'interface (`ProtocolHandler.handle`, `Response.toLine`, `new Dictionary(...)`) reste la même.

---

## 3. Les trois classes du serveur

### 3.1. `ServerConfig` : la configuration

Classe immuable (attributs `final`) qui regroupe tous les paramètres du serveur.

| Paramètre | Valeur par défaut | Rôle |
|---|---|---|
| `DEFAULT_PORT` | `5000` | Port d'écoute TCP |
| `DEFAULT_POOL_SIZE` | `10` | Nombre de threads du pool, donc nombre maximal de clients servis **simultanément** |
| `DEFAULT_DICTIONARY_FILE` | `src/dictionary/dictionnaire.txt` | Chemin du fichier du dictionnaire |
| `CLIENT_TIMEOUT_MS` | `60 000` ms (60 s) | Un client inactif plus longtemps est déconnecté (spec §5) |
| `SHUTDOWN_TIMEOUT_SECONDS` | `5` s | Temps laissé aux clients en cours lors de l'arrêt |

- `fromArgs(String[] args)` lit les paramètres optionnels de la ligne de commande : `[port] [poolSize] [fichierDictionnaire]`.
- Le constructeur **valide** les valeurs : port entre 1 et 65535, pool ≥ 1, fichier non vide. Une valeur invalide lève `IllegalArgumentException` et le serveur affiche l'usage puis s'arrête, au lieu de démarrer dans un état incohérent.

### 3.2. `DictionaryServer` : le serveur principal

C'est la classe qui contient `main()`. Elle gère l'écoute réseau et la distribution des clients aux threads.

**Démarrage (`main`)**
1. Lecture de la configuration (`ServerConfig.fromArgs`).
2. Chargement du dictionnaire : `new Dictionary(chemin)`. En cas d'échec (fichier absent, vide, mauvais encodage), `DictionaryException` est attrapée et le serveur s'arrête avec un message clair. Les lignes ignorées du fichier (`getWarnings()`) sont affichées comme avertissements.
3. Enregistrement d'un **shutdown hook** qui appelle `stop()` sur Ctrl+C.
4. Appel de `start()`.

**Boucle d'acceptation (`start`)**
```java
serverSocket = new ServerSocket(config.getPort());
while (running) {
    Socket client = serverSocket.accept();      // bloque jusqu'à une connexion
    int id = clientCounter.incrementAndGet();   // identifiant unique
    activeClients.add(client);                  // mémorisé pour l'arrêt
    pool.execute(new ClientHandler(id, client, dictionary, this));
}
```
Le thread principal ne fait **que** accepter des connexions. Dès qu'un client arrive, son traitement est confié au pool et le thread principal retourne immédiatement à `accept()`. Un client lent ne bloque donc jamais l'arrivée des suivants.

Une erreur sur `accept()` est journalisée, puis la boucle continue : une connexion ratée n'arrête pas le serveur.

**Pool de threads**
```java
Executors.newFixedThreadPool(config.getPoolSize(), new NamedThreadFactory());
```
- Taille fixe : au plus `poolSize` clients sont traités en parallèle. Cela protège la machine (pas de création illimitée de threads si 1000 clients arrivent).
- Les threads sont **réutilisés** d'un client à l'autre : on évite le coût de création d'un thread par connexion.
- Si tous les threads sont occupés, les nouveaux clients sont acceptés mais leur tâche attend dans la file du pool. Ils seront servis dès qu'un thread se libère. Aucun code de réponse spécifique n'est envoyé (spec §5).
- `NamedThreadFactory` nomme les threads `worker-1`, `worker-2`... Les journaux montrent ainsi clairement quel thread sert quel client, ce qui est utile pour démontrer le parallélisme.

**Arrêt propre (`stop`)**
1. `running = false` : la boucle d'acceptation s'arrête.
2. Fermeture du `ServerSocket` : cela débloque `accept()`, qui lève une `SocketException` attendue et ignorée.
3. `pool.shutdown()` : plus aucune nouvelle tâche n'est acceptée.
4. Fermeture de tous les sockets clients actifs : cela débloque les `readLine()` en cours.
5. Attente de la fin des threads pendant `SHUTDOWN_TIMEOUT_SECONDS`, puis `shutdownNow()` si nécessaire.
6. Affichage du nombre total de clients servis.

`stop()` est `synchronized` et vérifie `running`, donc un double appel est sans effet.

### 3.3. `ClientHandler` : le traitement d'un client

Chaque connexion a son propre `ClientHandler` (`implements Runnable`), exécuté par un thread du pool.

```java
try (Socket s = socket;
     BufferedReader in  = new BufferedReader(new InputStreamReader(s.getInputStream(),  UTF_8));
     PrintWriter    out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), UTF_8), true)) {

    s.setSoTimeout(ServerConfig.CLIENT_TIMEOUT_MS);

    String line;
    while (server.isRunning() && (line = in.readLine()) != null) {
        Response response = ProtocolHandler.handle(line, dictionary);
        out.println(response.toLine());
        if (response.getStatus() == Status.BYE) break;
    }
} catch (SocketTimeoutException e) { ... inactivité ... }
  catch (IOException e)            { ... connexion perdue ... }
  finally { server.clientDisconnected(id, socket); }
```

Points importants :
- **UTF-8 explicite** des deux côtés : les accents du dictionnaire (« réseau », « transparence d'accès ») sont transmis correctement, quel que soit le système (Windows, Linux).
- **`readLine() == null`** signifie que le client a fermé la connexion. Ce test est indispensable : sans lui, le thread bouclerait à l'infini.
- **Aucun message d'accueil** : conformément à la spec, le client parle en premier.
- **Une requête = une ligne, une réponse = une ligne.** `PrintWriter` en mode *autoflush* envoie la réponse immédiatement.
- **`QUIT`** : `ProtocolHandler` renvoie `221 Au revoir`, le handler envoie la réponse puis sort de la boucle, et la connexion est fermée.
- **Erreurs 4xx** (commande inconnue, argument manquant, ligne vide...) : la réponse d'erreur est envoyée mais la connexion **reste ouverte**, et le client peut continuer.
- **`try-with-resources`** : socket et flux sont fermés automatiquement dans tous les cas.
- **`finally`** : le serveur est toujours prévenu de la déconnexion (retrait de `activeClients` et log), même après une erreur.

---

## 4. Protocole utilisé (DRP v1, rappel)

Le serveur applique le protocole défini par Saloua (`protocol/SPEC_PROTOCOLE.md`).
Format des réponses : `<code>[ <message>][<TAB><suggestions>]`

| Requête | Réponse | Signification |
|---|---|---|
| `LOOKUP socket` | `200 socket : Interface logicielle...` | Mot trouvé |
| `LOOKUP protocol` | `404 Aucune définition pour « protocol »<TAB>protocole` | Mot absent, avec suggestions |
| `SUGGEST convolusion` | `210<TAB>convolution` | Mots proches (3 max) |
| `HELP` | `211 LOOKUP <mot> \| SUGGEST <mot> \| HELP \| PING \| QUIT` | Aide |
| `PING` | `212 PONG` | Test de connexion |
| `QUIT` | `221 Au revoir` | Fin de session, puis fermeture |
| ligne vide, argument manquant ou en trop | `400 ...` | Requête mal formée |
| `DANCE` | `401 Commande inconnue : DANCE` | Commande inconnue |
| erreur interne | `500 Erreur interne` | Problème côté serveur |

La recherche est insensible à la casse, aux accents et aux tirets : `LOOKUP Client-Serveur`, `lookup client serveur` et `LOOKUP CLIENT-SERVEUR` donnent tous la même définition.

---

## 5. Gestion de la concurrence

| Ressource partagée | Solution | Justification |
|---|---|---|
| `Dictionary` (partagé par tous les handlers) | Aucun verrou nécessaire | Le dictionnaire est **en lecture seule** : il est rempli dans le constructeur puis enveloppé dans `Collections.unmodifiableMap`. Plusieurs threads peuvent lire en même temps sans risque, et il n'y a pas de verrou qui ralentirait les clients. |
| Ensemble des sockets actifs | `ConcurrentHashMap.newKeySet()` | Ajouts (thread principal) et retraits (threads du pool) simultanés |
| Compteur de clients | `AtomicInteger` | Incrément atomique, identifiants uniques |
| Indicateur `running` | `volatile` | Le changement fait par `stop()` est immédiatement visible par tous les threads |
| `stop()` | `synchronized` | Évite deux arrêts simultanés (Ctrl+C pendant un arrêt) |

Chaque `ClientHandler` a ses propres flux et son propre socket : il n'y a rien à partager entre clients en dehors des éléments ci-dessus.

---

## 6. Robustesse et gestion des erreurs

| Situation | Comportement du serveur |
|---|---|
| Fichier du dictionnaire absent, vide ou mal encodé | Message d'erreur clair, le serveur ne démarre pas |
| Lignes mal formées dans le dictionnaire | Ignorées, affichées en avertissement, le serveur démarre |
| Port invalide ou déjà utilisé | Message d'erreur et arrêt |
| Requête invalide (400/401) | Réponse d'erreur, connexion **maintenue** |
| Exception inattendue pendant le traitement | `ProtocolHandler` la convertit en `500`, le thread continue |
| Client fermé brutalement | `readLine()` renvoie `null` ou lève `IOException` : connexion libérée sans erreur |
| Client inactif pendant 60 s | `SocketTimeoutException` : fermeture **sans message**, le thread est libéré pour un autre client |
| Plus de clients que de threads | Les clients en trop attendent qu'un thread se libère |
| Ctrl+C | Arrêt propre en 6 étapes (section 3.2) |

Le timeout d'inactivité est important avec un pool de taille fixe : sans lui, 10 clients qui restent connectés sans rien faire bloqueraient tous les threads, et le serveur ne servirait plus personne.

---

## 7. Compilation et exécution

À lancer depuis la racine du projet (le dossier qui contient `src/`).

**Windows (PowerShell)**
```powershell
javac -encoding UTF-8 -d bin (Get-ChildItem -Recurse src -Filter *.java).FullName
java -cp bin server.DictionaryServer
```

**Linux / macOS**
```bash
javac -encoding UTF-8 -d bin $(find src -name "*.java")
java -cp bin server.DictionaryServer
```

**Avec des paramètres** (port, taille du pool, fichier) :
```bash
java -cp bin server.DictionaryServer 6000 20 src/dictionary/dictionnaire.txt
```

Sortie attendue :
```text
[main] Dictionnaire chargé : 258 mots
[main] Serveur démarré (port=5000, pool=10 threads, dictionnaire=src/dictionary/dictionnaire.txt)
[main] En attente de clients... (Ctrl+C pour arrêter)
```

---

## 8. Tests réalisés

### 8.1. Avec le client Java (partie de Sara)
```powershell
java -cp bin client.DictionaryClient localhost 5000 socket protocol TCP
```
```text
lookup("socket")   -> OK: socket : Interface logicielle de communication ...
lookup("protocol") -> NOT_FOUND: Aucune définition pour « protocol » [protocole]
lookup("TCP")      -> OK: TCP : Protocole de transport orienté connexion ...
```

### 8.2. Commandes tapées à la main (telnet / netcat)
```text
C: PING                      S: 212 PONG
C: lookup  Client-Serveur    S: 200 client-serveur : Architecture où le client demande un service ...
C: SUGGEST convolusion       S: 210<TAB>convolution
C: DANCE                     S: 401 Commande inconnue : DANCE
C: (ligne vide)              S: 400 Commande vide
C: HELP x                    S: 400 HELP n'accepte pas d'argument
C: QUIT                      S: 221 Au revoir   (puis fermeture)
```

### 8.3. Plusieurs clients simultanés
Trois clients lancés en même temps, chacun servi par un thread différent :
```text
[main]     Client #3 connecté depuis /127.0.0.1:46676 (1 connecté(s))
[main]     Client #4 connecté depuis /127.0.0.1:46690 (2 connecté(s))
[worker-3] Client #3 -> LOOKUP tcp
[main]     Client #5 connecté depuis /127.0.0.1:46704 (3 connecté(s))
[worker-4] Client #4 -> LOOKUP tcp
[worker-5] Client #5 -> LOOKUP tcp
...
[worker-5] Client #5 déconnecté (0 connecté(s))
```
On voit que les requêtes des trois clients sont **entrelacées** : elles sont bien traitées en parallèle par `worker-3`, `worker-4` et `worker-5`.

### 8.4. Récapitulatif

| Test | Résultat attendu | Résultat |
|---|---|---|
| Recherche d'un mot existant | `200` + définition | OK |
| Casse, accents, tirets différents | même définition | OK |
| Mot absent | `404` + suggestions | OK |
| `SUGGEST` | `210` + liste | OK |
| `HELP`, `PING` | `211`, `212` | OK |
| Commande inconnue | `401`, connexion maintenue | OK |
| Ligne vide / argument en trop | `400`, connexion maintenue | OK |
| `QUIT` | `221` puis fermeture | OK |
| 3 clients simultanés | traités par 3 threads différents | OK |
| Fermeture brutale du client (fermer le terminal client) | serveur stable, client retiré | à vérifier |
| Ctrl+C sur le serveur | arrêt propre, « Serveur arrêté » | à vérifier |

---

## 9. Choix de conception

- **Pool de threads plutôt qu'un thread par client** : le nombre de threads est borné, ce qui protège la mémoire et le processeur, et les threads sont réutilisés.
- **Thread principal dédié à `accept()`** : le serveur reste toujours disponible pour de nouvelles connexions.
- **Délégation au module protocole** : le serveur ne connaît pas le détail des commandes. Ajouter une commande ne demande de modifier que `protocol/`, pas le serveur.
- **Dictionnaire chargé une fois et partagé en lecture seule** : chargement rapide au démarrage, recherches sans verrou, aucun risque d'incohérence entre threads.
- **Configuration centralisée** dans `ServerConfig` : aucune valeur « magique » dispersée dans le code.
- **Journalisation avec le nom du thread** : permet de suivre chaque client et de démontrer le parallélisme.

---

## 10. Limites et améliorations possibles

- Le dictionnaire est en lecture seule : ajouter ou supprimer des mots nécessiterait des commandes supplémentaires et une structure thread-safe (`ConcurrentHashMap` ou verrou lecture/écriture).
- La file d'attente du pool n'est pas bornée : en cas de très forte charge, on pourrait limiter la file et répondre `500` aux clients en trop.
- Les journaux s'affichent dans la console : on pourrait les écrire dans un fichier (`java.util.logging`).
- Les échanges ne sont pas chiffrés : on pourrait utiliser `SSLServerSocket` (TLS).

---

## 11. Conclusion

La partie serveur fournit une infrastructure réseau **multithreadée, robuste et conforme au protocole DRP v1**. Elle relie le client au dictionnaire, sert plusieurs clients en parallèle grâce à un pool de threads, isole les erreurs de chaque client, libère les connexions inactives et s'arrête proprement. Sa conception modulaire lui permet de s'intégrer simplement avec les parties dictionnaire, protocole et client développées par les autres membres de l'équipe.
