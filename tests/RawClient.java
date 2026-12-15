import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/**
 * Client TCP "brut" pour les tests : il envoie exactement les octets voulus
 * (ligne vide, caracteres de controle, UTF-8 invalide, ligne geante, coupure brutale...),
 * ce que DictionaryClient refuse volontairement de faire.
 */
public class RawClient implements Closeable {

    private final Socket socket;
    private final BufferedReader in;
    private final OutputStream out;

    public RawClient(String host, int port, int timeoutMs) throws IOException {
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 3000);
        socket.setSoTimeout(timeoutMs);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = socket.getOutputStream();
    }

    /** Envoie une ligne (UTF-8) terminee par \n. */
    public void send(String line) throws IOException {
        sendBytes((line + "\n").getBytes(StandardCharsets.UTF_8));
    }

    public void sendBytes(byte[] data) throws IOException {
        out.write(data);
        out.flush();
    }

    /** Lit une ligne de reponse ; null = le serveur a ferme la connexion. */
    public String readLine() throws IOException {
        return in.readLine();
    }

    public void setTimeout(int ms) throws IOException {
        socket.setSoTimeout(ms);
    }

    /** Coupure brutale : envoie un RST au lieu d'un arret poli (FIN). */
    public void abort() {
        try {
            socket.setSoLinger(true, 0);
            socket.close();
        } catch (IOException ignored) { }
    }

    /**
     * Attend au plus ms millisecondes et decrit comment le flux se termine :
     * "EOF" (fermeture normale), "RESET ..." (coupure brutale), "TIMEOUT" (toujours ouvert)
     * ou "DONNEES ..." (le serveur a encore envoye quelque chose).
     */
    public String describeEnd(int ms) {
        try {
            socket.setSoTimeout(ms);
            String line = in.readLine();
            return line == null ? "EOF" : "DONNEES " + line;
        } catch (SocketTimeoutException e) {
            return "TIMEOUT";
        } catch (IOException e) {
            return "RESET (" + e.getMessage() + ")";
        }
    }

    public static boolean isClosedState(String description) {
        return description.equals("EOF") || description.startsWith("RESET");
    }

    @Override
    public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }
}
