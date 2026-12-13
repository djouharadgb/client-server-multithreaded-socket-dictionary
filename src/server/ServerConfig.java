package server;

/**
 * Configuration du serveur : port, taille du pool de threads, fichier du dictionnaire.
 *
 * Valeurs par défaut modifiables en ligne de commande :
 *   java -cp out server.DictionaryServer [port] [poolSize] [dictionaryFile]
 * Exemple :
 *   java -cp out server.DictionaryServer 5000 10 src/dictionary/dictionnaire.txt
 */
public final class ServerConfig {

    public static final int DEFAULT_PORT = 5000;
    public static final int DEFAULT_POOL_SIZE = 10;
    public static final String DEFAULT_DICTIONARY_FILE = "src/dictionary/dictionnaire.txt";

    /** Un client inactif plus longtemps que ça est déconnecté sans message (spec §5). */
    public static final int CLIENT_TIMEOUT_MS = 60 * 1000; // 60 secondes

    /** Temps laissé aux clients en cours pour terminer lors de l'arrêt du serveur. */
    public static final int SHUTDOWN_TIMEOUT_SECONDS = 5;

    private final int port;
    private final int poolSize;
    private final String dictionaryFile;

    public ServerConfig(int port, int poolSize, String dictionaryFile) {
        if (dictionaryFile == null || dictionaryFile.trim().isEmpty()) {
            throw new IllegalArgumentException("Fichier du dictionnaire non précisé");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Port invalide : " + port + " (doit être entre 1 et 65535)");
        }
        if (poolSize < 1) {
            throw new IllegalArgumentException("Taille du pool invalide : " + poolSize + " (doit être >= 1)");
        }
        this.port = port;
        this.poolSize = poolSize;
        this.dictionaryFile = dictionaryFile;
    }

    /** Construit la configuration à partir des arguments de main (tous optionnels). */
    public static ServerConfig fromArgs(String[] args) {
        int port = DEFAULT_PORT;
        int poolSize = DEFAULT_POOL_SIZE;
        String file = DEFAULT_DICTIONARY_FILE;
        try {
            if (args.length > 0) port = Integer.parseInt(args[0]);
            if (args.length > 1) poolSize = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Le port et la taille du pool doivent être des nombres entiers.");
        }
        if (args.length > 2) file = args[2];
        return new ServerConfig(port, poolSize, file);
    }

    public int getPort() { return port; }
    public int getPoolSize() { return poolSize; }
    public String getDictionaryFile() { return dictionaryFile; }

    @Override
    public String toString() {
        return "port=" + port + ", pool=" + poolSize + " threads, dictionnaire=" + dictionaryFile;
    }
}
