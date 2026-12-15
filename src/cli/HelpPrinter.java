package cli;

/**
 * Static screens of the CLI: welcome banner, in-app help and command-line usage.
 */
public final class HelpPrinter {

    static final String VERSION = "1.0";
    static final String NAME = "Networks Dictionary";

    private HelpPrinter() { }

    /** Welcome banner: spaced title over a thin rule. */
    static void banner(Terminal t) {
        String first = spaced("NETWORKS");
        String second = spaced("DICTIONARY");
        t.println();
        t.println("  " + t.paint(first, Terminal.CYAN, Terminal.BOLD) + "   " + t.paint(second, Terminal.BOLD));
        t.println("  " + t.paint(Terminal.repeat(t.g.h, first.length() + 3 + second.length()), Terminal.GRAY));
        t.println();
    }

    /** "NETWORKS" -> "N E T W O R K S". */
    private static String spaced(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) sb.append(i == 0 ? "" : " ").append(s.charAt(i));
        return sb.toString();
    }

    /** Short line under the banner. */
    static void tip(Terminal t) {
        t.println("  " + t.paint("Type a word to look it up", Terminal.GRAY)
                + t.paint("  " + t.g.dot + "  ", Terminal.GRAY)
                + t.paint("/help", Terminal.CYAN) + t.paint(" for commands", Terminal.GRAY)
                + t.paint("  " + t.g.dot + "  ", Terminal.GRAY)
                + t.paint("/quit", Terminal.CYAN) + t.paint(" to leave", Terminal.GRAY));
        t.println();
    }

    /** In-app help (/help). */
    static void help(Terminal t) {
        t.println();
        section(t, "LOOK UP");
        row(t, "<word>", "definition of a word  (case and accents ignored)");
        row(t, "?<word>", "words close to <word>  (same as /suggest)");
        row(t, "1 2 3", "open one of the numbered suggestions");
        t.println();
        section(t, "SESSION");
        row(t, "/history", "words looked up during this session");
        row(t, "/stats", "session statistics");
        row(t, "/connect host[:port]", "switch to another server");
        row(t, "/reconnect", "reopen the connection");
        row(t, "/clear", "clear the screen");
        row(t, "/help", "show this help");
        row(t, "/quit", "leave  (also " + (Terminal.isWindows() ? "Ctrl+Z then Enter" : "Ctrl+D") + ")");
        t.println();
        section(t, "TIPS");
        t.println("    " + t.paint("Commands can be shortened: ", Terminal.GRAY)
                + t.paint("/h", Terminal.CYAN) + t.paint(", ", Terminal.GRAY)
                + t.paint("/hist", Terminal.CYAN) + t.paint(", ", Terminal.GRAY)
                + t.paint("/q", Terminal.CYAN) + t.paint(" ...", Terminal.GRAY));
        t.println("    " + t.paint("Try: ", Terminal.GRAY)
                + t.paint("socket", Terminal.BOLD) + "   "
                + t.paint("client-serveur", Terminal.BOLD) + "   "
                + t.paint("protocol", Terminal.BOLD) + "   "
                + t.paint("?tcp", Terminal.BOLD));
        t.println();
    }

    private static void section(Terminal t, String title) {
        t.println("  " + t.paint(title, Terminal.MAGENTA, Terminal.BOLD));
    }

    private static void row(Terminal t, String cmd, String desc) {
        t.println("    " + t.paint(Terminal.padRight(cmd, 22), Terminal.CYAN) + t.paint(desc, Terminal.GRAY));
    }

    /** Command-line usage (--help). */
    static void usage(Terminal t) {
        t.println();
        t.println("  " + t.paint(NAME + " client", Terminal.BOLD) + t.paint("  v" + VERSION, Terminal.GRAY));
        t.println();
        section(t, "USAGE");
        t.println("    java -cp out cli.ConsoleUI [host] [port] [options] [-- word...]");
        t.println("    java -cp out cli.ConsoleUI host:port");
        t.println();
        section(t, "ARGUMENTS");
        row(t, "host", "server address               (default: " + ConsoleUI.DEFAULT_HOST + ")");
        row(t, "port", "server port                  (default: " + ConsoleUI.DEFAULT_PORT + ")");
        row(t, "-- word...", "look these words up, print and exit");
        t.println();
        section(t, "OPTIONS");
        row(t, "--color, --no-color", "force colours on / off      (auto-detected)");
        row(t, "--unicode, --ascii", "force symbols on / off      (auto-detected)");
        row(t, "-h, --help", "show this help");
        t.println();
        section(t, "EXAMPLES");
        t.println("    java -cp out cli.ConsoleUI");
        t.println("    java -cp out cli.ConsoleUI 192.168.1.20 6000");
        t.println("    java -cp out cli.ConsoleUI localhost:5000 -- socket tcp");
        t.println();
    }
}
