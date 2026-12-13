package server;

import dictionary.Dictionary;
import protocol.ProtocolHandler;
import protocol.Response;
import protocol.Status;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/**
 * Gère UN client, dans un thread du pool.
 *
 * Lit les requêtes ligne par ligne et confie chaque ligne à
 * ProtocolHandler.handle (partie de Saloua), qui l'analyse, interroge
 * le Dictionary partagé (partie d'Amel) et renvoie une Response.
 * La réponse est envoyée au client avec Response.toLine().
 *
 * Conformément à SPEC_PROTOCOLE.md :
 *  - aucun message d'accueil : le client parle en premier ;
 *  - une erreur 4xx ne ferme jamais la connexion ;
 *  - après 221 (BYE) le serveur ferme la connexion ;
 *  - après 60 s d'inactivité, fermeture sans message.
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

            String line;
            // Toujours tester null : null = le client s'est déconnecté.
            while (server.isRunning() && (line = in.readLine()) != null) {
                DictionaryServer.log("Client #" + id + " -> " + line);

                // handle() ne lève jamais d'exception : les erreurs deviennent 400/401/500.
                Response response = ProtocolHandler.handle(line, dictionary);
                String reply = response.toLine();
                out.println(reply);
                DictionaryServer.log("Client #" + id + " <- " + reply);

                if (response.getStatus() == Status.BYE) break;
            }
        } catch (SocketTimeoutException e) {
            // Délai d'inactivité dépassé : on ferme sans message (spec §5).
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
}
