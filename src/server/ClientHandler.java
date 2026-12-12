package server;

import dictionary.Dictionary;
import protocol.Command;
import protocol.CommandParser;
import protocol.Response;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/**
 * Gère UN client, dans un thread du pool.
 *
 * Lit les requêtes ligne par ligne, les fait analyser par CommandParser
 * (partie de Saloua), exécute la commande sur le Dictionary partagé
 * (partie d'Amel) et renvoie une Response au client.
 *
 * Toute erreur est attrapée ici : un client qui plante ou envoie
 * n'importe quoi n'affecte ni le serveur ni les autres clients.
 */
public class ClientHandler implements Runnable {

    private final int id;
    private final Socket socket;
    private final Dictionary dictionary;
    private final DictionaryServer server;

    public ClientHandler(int id, Socket socket, Dictionary dictionary, DictionaryServer server) {
        this.id = id;
        this.socket = socket;
        this.dictionary = dictionary;
        this.server = server;
    }

    @Override
    public void run() {
        try (Socket s = socket;
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(
                     new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true)) {

            s.setSoTimeout(ServerConfig.CLIENT_TIMEOUT_MS);
            out.println(Response.ok("Bienvenue sur le serveur de dictionnaire. Tapez HELP.").toProtocolString());

            String line;
            while (server.isRunning() && (line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                DictionaryServer.log("Client #" + id + " -> " + line);

                Response response;
                boolean quit = false;
                try {
                    Command command = CommandParser.parseCommand(line);
                    String[] args = CommandParser.parseArgs(line);
                    quit = (command == Command.QUIT);
                    response = execute(command, args);
                } catch (IllegalArgumentException e) {
                    // commande inconnue ou arguments manquants
                    response = Response.error(e.getMessage());
                } catch (RuntimeException e) {
                    // bug inattendu : on répond une erreur mais on garde la connexion
                    response = Response.error("Erreur interne du serveur");
                    DictionaryServer.log("Client #" + id + " : erreur inattendue " + e);
                }

                out.println(response.toProtocolString());
                if (quit) break;
            }
        } catch (SocketTimeoutException e) {
            DictionaryServer.log("Client #" + id + " inactif trop longtemps, déconnexion");
        } catch (IOException e) {
            // client parti brutalement ou serveur en cours d'arrêt
            if (server.isRunning()) {
                DictionaryServer.log("Client #" + id + " : connexion perdue (" + e.getMessage() + ")");
            }
        } finally {
            server.clientDisconnected(id, socket);
        }
    }

    /** Exécute une commande déjà analysée sur le dictionnaire partagé. */
    private Response execute(Command command, String[] args) {
        switch (command) {
            case GET: {
                requireArgs(args, 1, "GET <mot>");
                String definition = dictionary.lookup(args[0]);
                return definition != null
                        ? Response.ok(args[0] + " : " + definition)
                        : Response.error("Mot introuvable : " + args[0]);
            }
            case ADD: {
                requireArgs(args, 2, "ADD <mot> <définition>");
                return dictionary.add(args[0], args[1])
                        ? Response.ok("Mot ajouté : " + args[0])
                        : Response.error("Le mot existe déjà : " + args[0]);
            }
            case DELETE: {
                requireArgs(args, 1, "DELETE <mot>");
                return dictionary.remove(args[0])
                        ? Response.ok("Mot supprimé : " + args[0])
                        : Response.error("Mot introuvable : " + args[0]);
            }
            case HELP:
                return Response.ok("Commandes : GET <mot> | ADD <mot> <définition> | DELETE <mot> | HELP | QUIT");
            case QUIT:
                return Response.ok("Au revoir");
            default:
                return Response.error("Commande non gérée : " + command);
        }
    }

    private static void requireArgs(String[] args, int count, String usage) {
        if (args.length < count) {
            throw new IllegalArgumentException("Usage : " + usage);
        }
    }
}
