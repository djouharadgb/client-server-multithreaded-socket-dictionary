package server;

import dictionary.Dictionary;
import dictionary.DictionaryException;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Serveur de dictionnaire multithreadé.
 *
 * 1. Charge le dictionnaire (partie d'Amel) une seule fois au démarrage.
 * 2. Ouvre un ServerSocket sur le port configuré.
 * 3. Boucle : accept() attend un client, puis la connexion est confiée
 *    à un ClientHandler exécuté par le pool de threads (ExecutorService).
 *    Le thread principal retourne tout de suite à accept() : plusieurs
 *    clients sont donc servis en même temps.
 * 4. Ctrl+C déclenche un arrêt propre (shutdown hook).
 */
public class DictionaryServer {

    private final ServerConfig config;
    private final Dictionary dictionary;
    private final ExecutorService pool;

    /** Sockets clients ouverts, pour pouvoir les fermer à l'arrêt. */
    private final Set<Socket> activeClients = ConcurrentHashMap.newKeySet();
    private final AtomicInteger clientCounter = new AtomicInteger(0);

    private volatile ServerSocket serverSocket;
    private volatile boolean running = false;

    public DictionaryServer(ServerConfig config, Dictionary dictionary) {
        this.config = config;
        this.dictionary = dictionary;
        this.pool = Executors.newFixedThreadPool(config.getPoolSize(), new NamedThreadFactory());
    }

    /** Démarre le serveur et bloque jusqu'à son arrêt. */
    public void start() throws IOException {
        serverSocket = new ServerSocket(config.getPort());
        running = true;
        log("Serveur démarré (" + config + ")");
        log("En attente de clients... (Ctrl+C pour arrêter)");

        while (running) {
            try {
                Socket client = serverSocket.accept();
                int id = clientCounter.incrementAndGet();
                activeClients.add(client);
                log("Client #" + id + " connecté depuis " + client.getRemoteSocketAddress()
                        + " (" + activeClients.size() + " connecté(s))");
                pool.execute(new ClientHandler(id, client, dictionary, this));
            } catch (SocketException e) {
                // accept() lève SocketException quand stop() ferme le ServerSocket : c'est normal.
                if (running) {
                    log("Erreur réseau sur accept() : " + e.getMessage());
                }
            } catch (IOException e) {
                // Erreur sur une connexion : on continue à servir les autres clients.
                log("Erreur lors de l'acceptation d'un client : " + e.getMessage());
            }
        }
    }

    /** Arrêt propre : plus de nouveaux clients, on laisse finir, puis on ferme tout. */
    public synchronized void stop() {
        if (!running) return;
        running = false;
        log("Arrêt du serveur...");

        try {
            if (serverSocket != null) serverSocket.close(); // débloque accept()
        } catch (IOException ignored) { }

        pool.shutdown(); // n'accepte plus de nouvelles tâches
        for (Socket s : activeClients) {          // débloque les readLine() en cours
            try { s.close(); } catch (IOException ignored) { }
        }
        try {
            if (!pool.awaitTermination(ServerConfig.SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
        log("Serveur arrêté. Clients servis au total : " + clientCounter.get());
    }

    /** Appelé par ClientHandler quand un client se déconnecte. */
    void clientDisconnected(int id, Socket socket) {
        activeClients.remove(socket);
        log("Client #" + id + " déconnecté (" + activeClients.size() + " connecté(s))");
    }

    boolean isRunning() {
        return running;
    }

    static void log(String message) {
        System.out.println("[" + Thread.currentThread().getName() + "] " + message);
    }

    /** Donne des noms lisibles aux threads du pool : worker-1, worker-2, ... */
    private static class NamedThreadFactory implements java.util.concurrent.ThreadFactory {
        private final AtomicInteger n = new AtomicInteger(0);
        @Override
        public Thread newThread(Runnable r) {
            return new Thread(r, "worker-" + n.incrementAndGet());
        }
    }

    public static void main(String[] args) {
        ServerConfig config;
        try {
            config = ServerConfig.fromArgs(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Erreur de configuration : " + e.getMessage());
            System.err.println("Usage : java -cp out server.DictionaryServer [port] [poolSize] [fichierDictionnaire]");
            System.exit(1);
            return;
        }

        Dictionary dictionary;
        try {
            dictionary = new Dictionary(config.getDictionaryFile());
            log("Dictionnaire chargé : " + dictionary.size() + " mots");
            for (String w : dictionary.getWarnings()) {
                log("[AVERTISSEMENT] " + w);
            }
        } catch (DictionaryException e) {
            System.err.println("Impossible de charger le dictionnaire : " + e.getMessage());
            System.exit(1);
            return;
        }

        DictionaryServer server = new DictionaryServer(config, dictionary);
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "shutdown-hook"));

        try {
            server.start();
        } catch (IOException e) {
            System.err.println("Impossible de démarrer le serveur sur le port "
                    + config.getPort() + " : " + e.getMessage());
            System.exit(1);
        }
    }
}
