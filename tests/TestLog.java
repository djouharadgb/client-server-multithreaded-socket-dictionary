import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Affiche dans la console (toujours en UTF-8) ET recopie tout dans
 * tests/results/<nom>_<os>_<date>.txt : ces fichiers servent de preuve pour le rapport.
 */
public final class TestLog {

    private static PrintStream console;
    private static PrintWriter file;
    private static Path path;

    private TestLog() { }

    public static synchronized void start(String name) throws IOException {
        console = new PrintStream(new FileOutputStream(FileDescriptor.out), true, "UTF-8");
        Path dir = ServerProcess.projectRoot().toPath().resolve("tests").resolve("results");
        Files.createDirectories(dir);

        String os = System.getProperty("os.name").toLowerCase();
        String shortOs = os.contains("win") ? "windows" : os.contains("mac") ? "mac" : "linux";
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        path = dir.resolve(name + "_" + shortOs + "_" + stamp + ".txt");
        file = new PrintWriter(Files.newBufferedWriter(path, StandardCharsets.UTF_8), true);

        println("=== " + name + " ===");
        println("Date    : " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        println("Systeme : " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " (" + System.getProperty("os.arch") + ")");
        println("Java    : " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
        println("");
    }

    public static synchronized void println(String s) {
        if (console == null) console = System.out;
        console.println(s);
        if (file != null) file.println(s);
    }

    public static synchronized void print(CharSequence s) {
        if (console == null) console = System.out;
        console.print(s);
        console.flush();
        if (file != null) { file.print(s); file.flush(); }
    }

    public static synchronized Path path() { return path; }

    public static synchronized void close() {
        if (file != null) file.close();
        file = null;
    }

    /** Rend visibles les caracteres invisibles et raccourcit les textes tres longs. */
    public static String vis(String s) {
        if (s == null) return "(fin de flux : connexion fermee)";
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (int i = 0; i < s.length() && shown < 120; i++, shown++) {
            char c = s.charAt(i);
            if (c == '\t') sb.append("<TAB>");
            else if (c == '\r') sb.append("<CR>");
            else if (c < 32) sb.append(String.format("<0x%02X>", (int) c));
            else sb.append(c);
        }
        if (s.length() > 120) sb.append("... (").append(s.length()).append(" caracteres au total)");
        return sb.toString();
    }
}
