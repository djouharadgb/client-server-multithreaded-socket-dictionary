import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Lance le VRAI serveur (server.DictionaryServer) dans un processus Java separe,
 * exactement comme on le ferait a la main, et capture tout ce qu'il affiche.
 * Meme code et meme comportement sous Linux et sous Windows.
 */
public class ServerProcess {

    private final Process process;
    private final List<String> lines = Collections.synchronizedList(new ArrayList<String>());
    public final int port;

    private ServerProcess(Process process, int port) {
        this.process = process;
        this.port = port;
        Thread pump = new Thread(new Runnable() {
            @Override public void run() {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String l;
                    while ((l = r.readLine()) != null) lines.add(l);
                } catch (IOException ignored) { }
            }
        }, "server-output-pump");
        pump.setDaemon(true);
        pump.start();
    }

    // ------------------------------------------------------------------ lancement

    /** Lance le serveur avec port / taille du pool / fichier dictionnaire (null = defaut). */
    public static ServerProcess launch(int port, int pool, String dictionaryFile) throws IOException {
        if (dictionaryFile == null) return launchArgs(String.valueOf(port), String.valueOf(pool));
        return launchArgs(String.valueOf(port), String.valueOf(pool), dictionaryFile);
    }

    /** Lance le serveur avec des arguments bruts (pour tester les arguments invalides). */
    public static ServerProcess launchArgs(String... args) throws IOException {
        List<String> cmd = new ArrayList<String>();
        cmd.add(javaExecutable());
        cmd.add("-Dfile.encoding=UTF-8");
        cmd.add("-Dstdout.encoding=UTF-8");
        cmd.add("-Dstderr.encoding=UTF-8");
        cmd.add("-cp");
        cmd.add(absoluteClasspath());
        cmd.add("server.DictionaryServer");
        for (String a : args) cmd.add(a);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(projectRoot());          // les chemins relatifs (src/dictionary/...) partent de la racine
        pb.redirectErrorStream(true);         // stdout + stderr dans le meme flux
        int port = 0;
        try { port = Integer.parseInt(args[0]); } catch (Exception ignored) { }
        return new ServerProcess(pb.start(), port);
    }

    // ------------------------------------------------------------------ observation

    public boolean waitForLine(String fragment, long timeoutMs) {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            if (contains(fragment)) return true;
            if (!process.isAlive() && !contains(fragment)) {
                sleep(100);                      // laisse le temps au flux de se vider
                return contains(fragment);
            }
            sleep(20);
        }
        return contains(fragment);
    }

    public boolean waitReady(long timeoutMs) {
        return waitForLine("En attente de clients", timeoutMs);
    }

    /** Code de sortie, ou null si le processus tourne encore apres timeoutMs. */
    public Integer waitExit(long timeoutMs) throws InterruptedException {
        if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) return null;
        sleep(150);                              // laisse le flux se vider
        return process.exitValue();
    }

    public boolean isAlive() { return process.isAlive(); }

    public List<String> lines() {
        synchronized (lines) { return new ArrayList<String>(lines); }
    }

    public String output() {
        StringBuilder sb = new StringBuilder();
        for (String l : lines()) sb.append(l).append('\n');
        return sb.toString();
    }

    private boolean contains(String fragment) {
        synchronized (lines) {
            for (String l : lines) if (l.contains(fragment)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ arret

    /**
     * Arret "poli" : SIGTERM sous Linux/macOS (le shutdown hook du serveur s'execute et ecrit
     * son journal), TerminateProcess sous Windows (arret immediat, pas de hook).
     *
     * Process.destroy() ferme tout de suite le tube de sortie : les messages du shutdown hook
     * seraient perdus. On passe donc par ProcessHandle (Java 9+) qui envoie seulement le signal.
     *
     * @return true si le journal d'arret du serveur a pu etre capture (Java 9+).
     */
    public boolean stop() {
        boolean logsKept = signalWithoutClosingStreams();
        if (!logsKept) process.destroy();
        try {
            if (!process.waitFor(8, TimeUnit.SECONDS)) process.destroyForcibly();
            process.waitFor(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
        }
        sleep(300);                              // laisse le flux se vider
        return logsKept;
    }

    private boolean signalWithoutClosingStreams() {
        try {
            Object handle = Process.class.getMethod("toHandle").invoke(process);
            Class.forName("java.lang.ProcessHandle").getMethod("destroy").invoke(handle);
            return true;
        } catch (Throwable notJava9) {
            return false;
        }
    }

    /** Arret brutal (kill -9) : aucun hook, aucune fermeture propre. */
    public void kill() {
        process.destroyForcibly();
        try { process.waitFor(3, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
    }

    // ------------------------------------------------------------------ utilitaires

    public static int freePort() throws IOException {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        }
    }

    /** Racine du projet = dossier qui contient src/dictionary/dictionnaire.txt (on peut lancer depuis tests/). */
    public static File projectRoot() {
        File d = new File(System.getProperty("user.dir")).getAbsoluteFile();
        for (int i = 0; i < 3 && d != null; i++, d = d.getParentFile()) {
            if (new File(d, "src" + File.separator + "dictionary" + File.separator + "dictionnaire.txt").isFile()) {
                return d;
            }
        }
        throw new IllegalStateException(
                "Lancez les tests depuis la racine du projet (le dossier qui contient src/ et tests/).");
    }

    private static String javaExecutable() {
        File bin = new File(System.getProperty("java.home"), "bin");
        File exe = new File(bin, "java");
        if (exe.isFile()) return exe.getPath();
        return new File(bin, "java.exe").getPath();
    }

    /** Le processus fils recoit le meme classpath que le test, converti en chemins absolus. */
    private static String absoluteClasspath() {
        StringBuilder sb = new StringBuilder();
        for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) {
            if (sb.length() > 0) sb.append(File.pathSeparator);
            sb.append(new File(entry).getAbsolutePath());
        }
        return sb.toString();
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
