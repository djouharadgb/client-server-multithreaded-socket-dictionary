package cli;

/**
 * Static screens of the CLI: welcome banner, in-app help and command-line usage.
 */
public final class HelpPrinter {

    static final String VERSION = "1.0";
    static final String NAME = "Networks Dictionary";

    private HelpPrinter() { }

    /**
     * Header: app name on the left, live server status on the right, then a rule.
     * <pre>
     *   ◆ Networks Dictionary                          ● localhost:5000
     *   ────────────────────────────────────────────────────────────────
     * </pre>
     */
    static void banner(Terminal t, String server, boolean online) {
        int width = t.cardWidth();
        String status = (online ? t.g.on : t.g.off) + " " + server + (online ? "" : "  offline");
        int gap = Math.max(2, width - 2 - NAME.length() - status.length());
        t.println();
        t.println("  " + t.paint(t.g.diamond, Terminal.MAGENTA) + " " + t.paint(NAME, Terminal.BOLD)
                + Terminal.repeat(" ", gap)
                + t.paint(status, online ? Terminal.GREEN : Terminal.RED));
        t.println("  " + t.paint(Terminal.repeat(t.g.h, width), Terminal.GRAY));
        t.println();
    }

    /** Friendly first lines, with a few words to try. */
    static void welcome(Terminal t) {
        t.println("  " + t.paint("Welcome!", Terminal.BOLD)
                + " Type a networking term and press Enter to read its definition.");
        String dot = t.paint("  " + t.g.dot + "  ", Terminal.GRAY);
        String left = "  " + t.paint("Try  ", Terminal.GRAY)
                + t.paint("socket", Terminal.CYAN) + dot + t.paint("TCP", Terminal.CYAN) + dot
                + t.paint("client-serveur", Terminal.CYAN);
        String right = t.paint("/help", Terminal.CYAN) + t.paint("  all commands", Terminal.GRAY);
        int gap = Math.max(3, t.cardWidth() + 2 - Terminal.visible(left) - Terminal.visible(right));
        t.println(left + Terminal.repeat(" ", gap) + right);
        t.println();
    }

    /** In-app help (/help). */
    static void help(Terminal t) {
        t.println();
        section(t, "Look up");
        row(t, "<word>", "definition of a word  (case and accents ignored)");
        row(t, "?<word>", "words close to <word>  (same as /suggest)");
        row(t, "1 2 3", "open one of the numbered suggestions");
        t.println();
        section(t, "Session");
        row(t, "/history", "words looked up during this session");
        row(t, "/stats", "session statistics");
        row(t, "/ping", "check the server and measure the round trip");
        row(t, "/connect host[:port]", "switch to another server");
        row(t, "/reconnect", "reopen the connection");
        row(t, "/clear", "clear the screen");
        row(t, "/help", "show this help");
        row(t, "/quit", "leave  (also " + (Terminal.isWindows() ? "Ctrl+Z then Enter" : "Ctrl+D") + ")");
        t.println();
        section(t, "Tips");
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
        section(t, "Usage");
        t.println("    java -cp out cli.ConsoleUI [host] [port] [options] [-- word...]");
        t.println("    java -cp out cli.ConsoleUI host:port");
        t.println();
        section(t, "Arguments");
        row(t, "host", "server address               (default: " + ConsoleUI.DEFAULT_HOST + ")");
        row(t, "port", "server port                  (default: " + ConsoleUI.DEFAULT_PORT + ")");
        row(t, "-- word...", "look these words up, print and exit");
        t.println();
        section(t, "Options");
        row(t, "--color, --no-color", "force colours on / off      (auto-detected)");
        row(t, "--unicode, --ascii", "force symbols on / off      (auto-detected)");
        row(t, "-h, --help", "show this help");
        t.println();
        section(t, "Examples");
        t.println("    java -cp out cli.ConsoleUI");
        t.println("    java -cp out cli.ConsoleUI 192.168.1.20 6000");
        t.println("    java -cp out cli.ConsoleUI localhost:5000 -- socket tcp");
        t.println();
    }
}
