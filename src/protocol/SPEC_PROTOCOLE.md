# Spécification du protocole — Dictionnaire à distance (DRP v1)

Responsable : Saloua  |  Projet : Mini-projet TP Programmation réseau

## 1. Principes généraux
- Transport : **TCP**. Le serveur écoute sur un port configurable (ex. 5000).
- Protocole **textuel, orienté ligne**, une requête = une ligne, une réponse = **une seule ligne**.
- Fin de ligne : `\n` (le `\r` éventuel est ignoré).
- Encodage : **UTF-8 obligatoire** des deux côtés (accents du dictionnaire).
  Java : `new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)` et
  `new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)`.
- Mode **requête / réponse** : le client envoie une commande, attend la réponse, puis peut en envoyer une autre sur la même connexion.
- Longueur maximale d'une requête : **512 caractères** (un mot : 100 caractères max, règle du dictionnaire).
- Le serveur n'envoie **aucun message d'accueil** : le client parle en premier.

## 2. Commandes (client → serveur)
La commande est insensible à la casse ; les espaces en trop sont ignorés. Seul l'espace sépare la commande de l'argument (la tabulation est interdite).

| Commande | Argument | Description |
|---|---|---|
| `LOOKUP <mot>` | obligatoire | Cherche la définition du mot (insensible à la casse, aux accents et à `-`/espace) |
| `SUGGEST <mot>` | obligatoire | Renvoie jusqu'à 3 mots proches (distance de Levenshtein) |
| `HELP` | aucun | Liste des commandes |
| `PING` | aucun | Test de connexion |
| `QUIT` | aucun | Ferme proprement la session |

Le mot peut contenir des espaces : `LOOKUP réseau informatique`.

## 3. Réponses (serveur → client)
Format : `<code>[ <message>][<TAB><suggestions>]`

| Code | Nom | Signification | Exemple |
|---|---|---|---|
| 200 | OK | Définition trouvée | `200 socket : Interface logicielle de communication...` |
| 210 | SUGGESTIONS | Liste de mots (après une tabulation, séparés par `,`). **`210` seul = aucune suggestion.** | `210<TAB>protocole,TCP` |
| 211 | HELP | Aide | `211 LOOKUP <mot> \| SUGGEST <mot> \| HELP \| PING \| QUIT` |
| 212 | PONG | Réponse à PING | `212 PONG` |
| 221 | BYE | Réponse à QUIT, puis le serveur ferme | `221 Au revoir` |
| 400 | BAD_REQUEST | Requête mal formée (vide, argument manquant ou en trop, trop long) | `400 LOOKUP necessite un argument` |
| 401 | UNKNOWN_COMMAND | Commande inconnue | `401 Commande inconnue : DANCE` |
| 404 | NOT_FOUND | Mot absent ; suggestions éventuelles après la tabulation | `404 Aucune définition pour « protocol »<TAB>protocole` |
| 500 | SERVER_ERROR | Erreur interne du serveur | `500 Erreur interne` |

Règles d'échappement dans le message : `\n` (retour à la ligne) → `\\n`, `\` → `\\`.
Dans les suggestions : `,` → `\,`.

## 4. Exemple de session
```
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

## 5. Gestion des erreurs et cas limites
- Ligne vide, trop longue ou contenant un caractère de contrôle (tabulation comprise, `\r` final excepté) → `400`.
- Le serveur **ne ferme jamais** la connexion sur une erreur 4xx : le client peut continuer.
- Fermeture brutale du client (EOF / `null` au `readLine`) : le serveur libère la connexion sans erreur.
- Délai d'inactivité conseillé : `socket.setSoTimeout(...)` côté serveur (ex. 60 s). À l'expiration, le serveur **ferme la connexion sans message** ; le client doit gérer cette fermeture (`readLine()` renvoie `null` ou lève une exception).
- Pool de threads saturé : les nouvelles connexions attendent qu'un thread se libère (file d'attente du `ServerSocket`) ; aucun code de réponse spécifique.

## 6. Intégration dans le code
- `ProtocolParser.parse(ligne)` : texte → `Request` (lève `ProtocolException`).
- `ProtocolHandler.handle(ligne, dictionnaire)` : ligne reçue → `Response` (utilise `Dictionary.lookup`).
- `Response.toLine()` côté serveur / `Response.fromLine(ligne)` côté client.
- Serveur (Djouhara) — **toujours tester `null`** (client déconnecté), sinon le thread boucle sans fin :
  ```java
  String ligne;
  while ((ligne = in.readLine()) != null) {
      Response r = ProtocolHandler.handle(ligne, dict);
      out.println(r.toLine());
      if (r.getStatus() == Status.BYE) break;
  }
  ```
- Client (Sara) : `Response r = Response.fromLine(in.readLine());` puis affichage selon `r.getStatus()`.
