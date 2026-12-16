package client;

import client.Connection.ClientException;
import client.Connection.Response;

/**
 * Public API of the client. The CLI (Nesrine) and the load tests (Assia) only use this class.
 *
 *   DictionaryClient client = new DictionaryClient("localhost", 5000);
 *   client.connect();
 *   Response r = client.lookup("socket");
 *   client.close();
 */
public class DictionaryClient implements AutoCloseable {

    private final Connection connection;

    public DictionaryClient(String host, int port) {
        this.connection = new Connection(host, port);
    }

    public void connect() throws ClientException {
        connection.connect();
    }

    public boolean isConnected() {
        return connection.isConnected();
    }

    /** Re-opens the connection (e.g. after "Connection lost"). */
    public void reconnect() throws ClientException {
        connection.connect();
    }

    public Response lookup(String word) throws ClientException {
        if (word == null || word.trim().isEmpty()) {
            throw new ClientException("Please enter a word.");
        }
        String clean = word.trim();
        if (clean.contains("\n") || clean.contains("\r") || clean.contains("\t")) {
            throw new ClientException("Invalid word: control characters are not allowed.");
        }
        return connection.request("LOOKUP " + clean);
    }

    /** SUGGEST <mot> : jusqu'à 3 mots proches (réponse 210). */
    public Response suggest(String word) throws ClientException {
        if (word == null || word.trim().isEmpty()) {
            throw new ClientException("Please enter a word.");
        }
        String clean = word.trim();
        if (clean.contains("\n") || clean.contains("\r") || clean.contains("\t")) {
            throw new ClientException("Invalid word: control characters are not allowed.");
        }
        return connection.request("SUGGEST " + clean);
    }

    /** PING : checks that the server is alive (response 212 PONG). Also resets the server idle timeout. */
    public Response ping() throws ClientException {
        return connection.request("PING");
    }

    @Override
    public void close() {
        connection.close();
    }

    // quick test
    /** Usage: java client.DictionaryClient [host] [port] [word...] */
    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 5000;
        String[] words = args.length > 2
                ? java.util.Arrays.copyOfRange(args, 2, args.length)
                : new String[] { "socket", "protocol", "" };

        try (DictionaryClient client = new DictionaryClient(host, port)) {
            client.connect();
            System.out.println("Connected to " + host + ":" + port);
            for (String w : words) {
                try {
                    System.out.println("lookup(\"" + w + "\") -> " + client.lookup(w));
                } catch (ClientException e) {
                    System.out.println("lookup(\"" + w + "\") failed: " + e.getMessage());
                    if (!client.isConnected()) break;
                }
            }
        } catch (ClientException e) {
            System.err.println("Error: " + e.getMessage());
        }
    }
}