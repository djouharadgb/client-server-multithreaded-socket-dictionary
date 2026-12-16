package cli;

import client.Connection.ClientException;
import client.Connection.Response;
import client.DictionaryClient;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Interactive command-line interface of the dictionary client.
 *
 *   java -cp out cli.ConsoleUI [host] [port] [--no-color|--color] [--ascii|--unicode] [-- word...]
 *
 * Only uses the public API of the client package (DictionaryClient). Typing a word looks it up;
 * commands start with "/" (see HelpPrinter). The connection is reopened automatically when the
 * server drops it (inactivity timeout, server restart...).
 */
public class ConsoleUI {

    static final String DEFAULT_HOST = "localhost";
    static final int DEFAULT_PORT = 5000;
    private static final int HISTORY_SIZE = 20;

    /** One server call, retried once after an automatic reconnection. */
    private interface Call {
        Response run(DictionaryClient c) throws ClientException;
    }

    /** One entry of /history. */
    private static final class Entry {
        final String time, word;
        final boolean found;
        final long ms;

        Entry(String word, boolean found, long ms) {
            this.time = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
            this.word = word;
            this.found = found;
            this.ms = ms;
        }
    }

    private final Terminal t;
    private final Suggestions suggestions = new Suggestions();
    private final Deque<Entry> history = new ArrayDeque<>();

    private String host;
    private int port;
    private DictionaryClient client;
    private volatile boolean closed;
    private boolean everConnected;

    // session statistics
    private final long startedAt = System.currentTimeMillis();
    private int found, notFound, suggests, errors;
    private long totalMs;

    ConsoleUI(Terminal t, String host, int port) {
        this.t = t;
        this.host = host;
        this.port = port;
        this.client = new DictionaryClient(host, port);
    }

    // ================================================================== entry point

    public static void main(String[] args) {
        Boolean color = null, unicode = null;
        String host = DEFAULT_HOST;
        int port = DEFAULT_PORT;
        List<String> positional = new ArrayList<>();
        List<String> words = new ArrayList<>();
        boolean help = false;
        String bad = null;

        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.equals("--")) {
                for (int j = i + 1; j < args.length; j++) words.add(args[j]);
                break;
            }
            switch (a) {
                case "--color":    color = true; break;
                case "--no-color": color = false; break;
                case "--unicode":  unicode = true; break;
                case "--ascii":    unicode = false; break;
                case "-h": case "--help": case "/?": help = true; break;
                default:
                    if (a.startsWith("-")) bad = "Unknown option: " + a;
                    else positional.add(a);
            }
        }

        Terminal t = Terminal.create(color, unicode);
        if (help) {
            HelpPrinter.usage(t);
            return;
        }
        try {
            if (positional.size() > 2) throw new IllegalArgumentException("Too many arguments.");
            if (!positional.isEmpty()) {
                String first = positional.get(0);
                int colon = first.lastIndexOf(':');
                if (colon > 0 && positional.size() == 1 && first.indexOf(':') == colon) {
                    host = first.substring(0, colon);
                    port = parsePort(first.substring(colon + 1));
                } else {
                    host = first;
                }
            }
            if (positional.size() == 2) port = parsePort(positional.get(1));
            if (bad != null) throw new IllegalArgumentException(bad);
        } catch (IllegalArgumentException e) {
            t.println("  " + t.paint(t.g.ko + " " + e.getMessage(), Terminal.RED)
                    + t.paint("  (see --help)", Terminal.GRAY));
            System.exit(2);
        }

        ConsoleUI ui = new ConsoleUI(t, host, port);
        int code = words.isEmpty() ? ui.interactive() : ui.oneShot(words);
        System.exit(code);
    }

    private static int parsePort(String s) {
        try {
            int p = Integer.parseInt(s.trim());
            if (p >= 1 && p <= 65535) return p;
        } catch (NumberFormatException ignored) {
            // handled below
        }
        throw new IllegalArgumentException("Invalid port: " + s + " (expected 1-65535)");
    }

    // ================================================================== modes

    /** Non-interactive mode: look up each word, print, exit (1 if any word is missing). */
    int oneShot(List<String> words) {
        try {
            client.connect();
            everConnected = true;
        } catch (ClientException e) {
            error(e.getMessage());
            return 2;
        }
        int code = 0;
        for (String w : words) {
            if (!lookup(w)) code = 1;
        }
        close();
        return code;
    }

    /** Read-eval-print loop. */
    int interactive() {
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            public void run() {           // Ctrl+C: leave the terminal clean
                if (closed) return;
                t.reset();
                t.println();
                t.println("  " + t.paint("Interrupted. Goodbye.", Terminal.GRAY));
                close();
            }
        }));

        String problem = null;
        try {
            client.connect();
            everConnected = true;
        } catch (ClientException e) {
            problem = e.getMessage();
        }
        HelpPrinter.banner(t, host + ":" + port, client.isConnected());
        if (problem != null) offline(problem);
        HelpPrinter.welcome(t);

        while (true) {
            String line = t.readLine(prompt());
            if (line == null) {           // Ctrl+D / Ctrl+Z / end of pipe
                t.println();
                break;
            }
            line = line.trim();
            if (line.isEmpty()) continue;
            if (!handle(line)) break;
        }
        t.println("  " + t.paint("See you soon " + t.g.dot + " " + found + " word"
                + (found == 1 ? "" : "s") + " explained this session", Terminal.GRAY));
        t.println();
        close();
        return 0;
    }

    private String prompt() {
        boolean on = client.isConnected();
        if (!t.hasColor()) {
            return (on ? "" : "(offline) ") + t.g.prompt + " ";
        }
        return t.paint(t.g.prompt, on ? Terminal.CYAN : Terminal.RED, Terminal.BOLD) + " ";
    }

    // ================================================================== dispatch

    /** Handles one input line. Returns false to leave. */
    private boolean handle(String line) {
        // numbered suggestion
        if (Suggestions.isIndex(line) && !suggestions.isEmpty()) {
            String word = suggestions.pick(line);
            if (word == null) {
                warn("Pick a number between 1 and " + suggestions.size() + ".");
            } else {
                lookup(word);
            }
            return true;
        }
        if (line.startsWith("?") && line.length() > 1) {
            suggest(line.substring(1));
            return true;
        }
        if (!line.startsWith("/")) {
            lookup(line);
            return true;
        }

        String[] parts = line.substring(1).trim().split("\\s+", 2);
        String arg = parts.length > 1 ? parts[1].trim() : "";
        String cmd = resolve(parts[0].toLowerCase(Locale.ROOT));
        if (cmd == null) return true;

        switch (cmd) {
            case "quit":      return false;
            case "help":      HelpPrinter.help(t); break;
            case "suggest":
                if (arg.isEmpty()) warn("Usage: /suggest <word>");
                else suggest(arg);
                break;
            case "history":   history(); break;
            case "stats":     stats(); break;
            case "ping":      ping(); break;
            case "clear":
                t.clearScreen();
                HelpPrinter.banner(t, host + ":" + port, client.isConnected());
                break;
            case "reconnect": reconnect(); break;
            case "connect":   switchServer(arg); break;
            default:          break;
        }
        return true;
    }

    private static final String[] COMMANDS = {
        "help", "suggest", "history", "stats", "ping", "connect", "reconnect", "clear", "quit"
    };

    /** Exact name, alias or unique prefix -> command name; prints an error and returns null otherwise. */
    private String resolve(String name) {
        switch (name) {
            case "?": case "h": return "help";
            case "q": case "exit": case "bye": return "quit";
            case "s": return "suggest";
            case "cls": return "clear";
            default: break;
        }
        List<String> matches = new ArrayList<>();
        for (String c : COMMANDS) {
            if (c.equals(name)) return c;
            if (!name.isEmpty() && c.startsWith(name)) matches.add(c);
        }
        if (matches.size() == 1) return matches.get(0);
        if (matches.isEmpty()) {
            warn("Unknown command /" + name + ".  Type /help to see the commands.");
        } else {
            StringBuilder sb = new StringBuilder();
            for (String m : matches) sb.append(sb.length() == 0 ? "" : ", ").append('/').append(m);
            warn("/" + name + " is ambiguous: " + sb + ".");
        }
        return null;
    }

    // ================================================================== actions

    /** LOOKUP. Returns true when the word was found. */
    private boolean lookup(final String word) {
        long start = System.nanoTime();
        Response r = call(new Call() {
            public Response run(DictionaryClient c) throws ClientException { return c.lookup(word); }
        });
        long ms = (System.nanoTime() - start) / 1_000_000;
        if (r == null) return false;

        t.println();
        switch (r.getStatus()) {
            case OK: {
                String content = r.getContent();
                int sep = content.indexOf(" : ");
                String head = sep > 0 ? content.substring(0, sep) : word;
                String def = sep > 0 ? content.substring(sep + 3) : content;
                definition(head, def, ms);
                suggestions.clear();
                found++;
                remember(head, true, ms);
                return true;
            }
            case NOT_FOUND: {
                suggestions.set(r.getSuggestions());
                List<String> body = new ArrayList<>();
                body.add(t.paint(r.getContent(), Terminal.YELLOW));
                if (suggestions.isEmpty()) {
                    body.add(t.paint("No close word either. Check the spelling, or try another term.", Terminal.GRAY));
                } else {
                    body.add("");
                    body.add(t.paint("Did you mean   ", Terminal.GRAY) + suggestions.render(t));
                }
                t.card(word.trim(), new String[] { Terminal.BOLD }, "not found", Terminal.YELLOW, body);
                if (!suggestions.isEmpty()) hint("type a number to open a suggestion");
                notFound++;
                remember(word, false, ms);
                return false;
            }
            default:
                serverError(r);
                return false;
        }
    }

    /** SUGGEST. */
    private void suggest(final String word) {
        Response r = call(new Call() {
            public Response run(DictionaryClient c) throws ClientException { return c.suggest(word); }
        });
        if (r == null) return;
        t.println();
        if (r.getStatus() == Response.Status.ERROR) {
            serverError(r);
            return;
        }
        suggests++;
        suggestions.set(r.getSuggestions());
        List<String> body = new ArrayList<>();
        body.add(suggestions.isEmpty()
                ? t.paint("No close word in the dictionary.", Terminal.GRAY)
                : suggestions.render(t));
        t.card("close to " + quote(word.trim()), new String[] { Terminal.BOLD }, "suggestions",
                Terminal.MAGENTA, body);
        if (!suggestions.isEmpty()) hint("type a number to open a suggestion");
    }

    /** Prints a found definition as a card. */
    private void definition(String head, String def, long ms) {
        List<String> body = new ArrayList<>();
        for (String l : Terminal.wrap(def, t.cardTextWidth())) body.add(l);
        t.card(head, new String[] { Terminal.CYAN, Terminal.BOLD }, ms + " ms", Terminal.CYAN, body);
        if (found == 0) {
            hint(t.g.enter + " look up another word  " + t.g.dot + "  ?word for close words  "
                    + t.g.dot + "  /help");
        } else {
            t.println();
        }
    }

    /** Small grey line under a card. */
    private void hint(String text) {
        t.println("    " + t.paint(text, Terminal.GRAY, Terminal.ITALIC));
        t.println();
    }

    /** /ping : round-trip time to the server. */
    private void ping() {
        long start = System.nanoTime();
        Response r = call(new Call() {
            public Response run(DictionaryClient c) throws ClientException { return c.ping(); }
        });
        if (r == null) return;
        long ms = (System.nanoTime() - start) / 1_000_000;
        t.println();
        t.println("  " + t.paint(t.g.on, Terminal.GREEN) + " " + t.paint(host + ":" + port, Terminal.BOLD)
                + t.paint("  answered in " + ms + " ms", Terminal.GRAY));
        t.println();
    }

    /** Explains why the CLI is offline at startup. */
    private void offline(String problem) {
        t.println("  " + t.paint(t.g.off + " " + problem, Terminal.RED));
        t.println("    " + t.paint("Start the server with ", Terminal.GRAY)
                + t.paint("java -cp out server.DictionaryServer", Terminal.BOLD)
                + t.paint(", then just type a word.", Terminal.GRAY));
        t.println();
    }

    private void history() {
        t.println();
        if (history.isEmpty()) {
            t.println("  " + t.paint("Nothing looked up yet.", Terminal.GRAY));
            t.println();
            return;
        }
        section("History", "last " + history.size());
        for (Entry e : history) {
            String mark = e.found ? t.paint(t.g.ok, Terminal.GREEN) : t.paint(t.g.ko, Terminal.YELLOW);
            t.println("    " + t.paint(e.time, Terminal.GRAY) + "  " + mark + "  "
                    + Terminal.padRight(e.word, 30) + t.paint(e.ms + " ms", Terminal.GRAY));
        }
        t.println();
    }

    private void stats() {
        int lookups = found + notFound;
        long secs = (System.currentTimeMillis() - startedAt) / 1000;
        t.println();
        section("Session", "");
        stat("server", host + ":" + port + "  " + (client.isConnected()
                ? t.paint(t.g.on + " online", Terminal.GREEN) : t.paint(t.g.off + " offline", Terminal.RED)));
        stat("duration", String.format(Locale.ROOT, "%d min %02d s", secs / 60, secs % 60));
        stat("lookups", String.valueOf(lookups));
        stat("found", found + (lookups == 0 ? "" : t.paint("  (" + (100 * found / lookups) + " %)", Terminal.GRAY)));
        stat("not found", String.valueOf(notFound));
        stat("suggestions", String.valueOf(suggests));
        stat("errors", String.valueOf(errors));
        stat("avg time", lookups == 0 ? "-" : (totalMs / lookups) + " ms");
        t.println();
    }

    /** "  History ───────────────────── last 3" */
    private void section(String title, String right) {
        int fill = Math.max(2, t.cardWidth() - title.length() - right.length() - 2);
        t.println("  " + t.paint(title, Terminal.MAGENTA, Terminal.BOLD) + " "
                + t.paint(Terminal.repeat(t.g.h, fill), Terminal.GRAY) + " " + t.paint(right, Terminal.GRAY));
    }

    private void stat(String label, String value) {
        t.println("    " + t.paint(Terminal.padRight(label, 14), Terminal.GRAY) + value);
    }

    private void remember(String word, boolean ok, long ms) {
        totalMs += ms;
        history.addLast(new Entry(word, ok, ms));
        while (history.size() > HISTORY_SIZE) history.removeFirst();
    }

    // ================================================================== connection

    /** /reconnect : reopens the connection and prints the result. */
    private void reconnect() {
        t.println();
        try {
            if (client.isConnected()) client.close();
            client.connect();
            everConnected = true;
            status();
            t.println();
        } catch (ClientException e) {
            offline(e.getMessage());
        }
    }

    private void status() {
        t.println("  " + t.paint(t.g.on, Terminal.GREEN) + " "
                + t.paint("Connected to ", Terminal.GRAY) + t.paint(host + ":" + port, Terminal.BOLD));
    }

    /** /connect host[:port] : keeps the current server if the new one is unreachable. */
    private void switchServer(String arg) {
        if (arg.isEmpty()) {
            warn("Usage: /connect host[:port]   (current: " + host + ":" + port + ")");
            return;
        }
        String newHost = arg;
        int newPort = port;
        int colon = arg.lastIndexOf(':');
        if (colon > 0 && arg.indexOf(':') == colon) {
            newHost = arg.substring(0, colon);
            try {
                newPort = parsePort(arg.substring(colon + 1));
            } catch (IllegalArgumentException e) {
                warn(e.getMessage());
                return;
            }
        }
        DictionaryClient next = new DictionaryClient(newHost, newPort);
        try {
            next.connect();
        } catch (ClientException e) {
            t.println();
            error(e.getMessage());
            t.println("    " + t.paint("Still using " + host + ":" + port + ".", Terminal.GRAY));
            t.println();
            return;
        }
        client.close();
        client = next;
        everConnected = true;
        host = newHost;
        port = newPort;
        suggestions.clear();
        t.println();
        status();
        t.println();
    }

    /**
     * Runs a request. If the connection is down (never opened, closed by the server after its
     * inactivity timeout, server restarted...), reconnects once and retries. Returns null and
     * prints the problem when it fails.
     */
    private Response call(Call c) {
        try {
            boolean wasOffline = !client.isConnected();
            if (wasOffline) {
                client.connect();
                announceReconnect();
            }
            try {
                return c.run(client);
            } catch (ClientException e) {
                if (client.isConnected() || wasOffline) throw e;   // not a lost connection
                client.reconnect();
                announceReconnect();
                return c.run(client);
            }
        } catch (ClientException e) {
            errors++;
            t.println();
            error(e.getMessage());
            if (!client.isConnected()) {
                t.println("    " + t.paint("Start the server, then simply try again.", Terminal.GRAY));
            }
            t.println();
            return null;
        }
    }

    private void announceReconnect() {
        t.println("  " + t.paint(t.g.on, Terminal.GREEN) + " "
                + t.paint((everConnected ? "Reconnected to " : "Connected to ") + host + ":" + port, Terminal.GRAY));
        everConnected = true;
    }

    private void close() {
        if (closed) return;
        closed = true;
        client.close();
        t.reset();
    }

    // ================================================================== messages

    private void serverError(Response r) {
        errors++;
        t.println("  " + t.paint("! " + r.getContent(), Terminal.RED));
        t.println();
    }

    private void error(String msg) {
        t.println("  " + t.paint(t.g.ko + " " + msg, Terminal.RED));
    }

    private void warn(String msg) {
        t.println("  " + t.paint(msg, Terminal.YELLOW));
    }

    private String quote(String s) {
        return t.g == Terminal.Glyphs.UNICODE ? "« " + s + " »" : "\"" + s + "\"";
    }
}
