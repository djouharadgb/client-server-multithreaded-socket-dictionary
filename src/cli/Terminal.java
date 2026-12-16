package cli;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.lang.reflect.Method;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Everything that depends on the terminal: input, output, colours, symbols, width.
 *
 * Works the same on Linux, macOS and Windows:
 *  - colours (ANSI) are only used when the terminal understands them
 *    (any Unix terminal, Windows Terminal, VS Code, ConEmu, Git Bash...), never when piped;
 *  - Unicode symbols are only used when the output charset can encode them,
 *    otherwise plain ASCII is used (e.g. the old Windows console in cp850);
 *  - input goes through java.io.Console when possible so accents are decoded with
 *    the console code page on Windows.
 *
 * Both choices can be forced from the command line (--color / --no-color, --unicode / --ascii).
 */
final class Terminal {

    // ---- styles (ANSI SGR codes) ----
    static final String BOLD = "1";
    static final String DIM = "2";
    static final String ITALIC = "3";
    static final String RED = "31";
    static final String GREEN = "32";
    static final String YELLOW = "33";
    static final String BLUE = "34";
    static final String MAGENTA = "35";
    static final String CYAN = "36";
    static final String GRAY = "90";

    private static final String ESC = "\u001b[";
    private static final String UNICODE_SAMPLE = "─│╭╮╰╯▎●○❯✓✗◆·…→«»↵";

    /** Symbols, in a Unicode and an ASCII flavour. */
    static final class Glyphs {
        final String h, v, tl, tr, bl, br, bar, on, off, prompt, ok, ko, diamond, dot, arrow, ellipsis, enter;

        private Glyphs(String... s) {
            h = s[0]; v = s[1]; tl = s[2]; tr = s[3]; bl = s[4]; br = s[5]; bar = s[6]; on = s[7];
            off = s[8]; prompt = s[9]; ok = s[10]; ko = s[11]; diamond = s[12]; dot = s[13];
            arrow = s[14]; ellipsis = s[15]; enter = s[16];
        }

        static final Glyphs UNICODE = new Glyphs(
                "─", "│", "╭", "╮", "╰", "╯", "▎", "●", "○", "❯", "✓", "✗", "◆", "·", "→", "…", "↵");
        static final Glyphs ASCII = new Glyphs(
                "-", "|", "+", "+", "+", "+", "|", "*", "o", ">", "+", "x", "#", "-", "->", "...", "Enter");
    }

    final Glyphs g;
    private final boolean color;
    private final boolean interactive;
    private final boolean windows;
    private final int width;
    private final Console console;
    private final PrintWriter out;
    private final BufferedReader in;

    private Terminal(boolean color, boolean unicode, boolean interactive, Console console) {
        this.windows = isWindows();
        this.color = color;
        this.interactive = interactive;
        this.console = interactive ? console : null;
        this.g = unicode ? Glyphs.UNICODE : Glyphs.ASCII;
        if (this.console != null) {
            this.out = this.console.writer();
            this.in = null;
        } else {
            this.out = new PrintWriter(System.out, true);
            this.in = new BufferedReader(new InputStreamReader(System.in, Charset.defaultCharset()));
        }
        this.width = detectWidth(interactive);
    }

    /**
     * @param forceColor   null = auto-detect, otherwise forced on/off
     * @param forceUnicode null = auto-detect, otherwise forced on/off
     */
    static Terminal create(Boolean forceColor, Boolean forceUnicode) {
        Console c = System.console();
        boolean interactive = c != null && isTerminal(c);
        boolean color = forceColor != null ? forceColor : detectColor(interactive);
        boolean unicode = forceUnicode != null ? forceUnicode : outputCharset(interactive ? c : null)
                .newEncoder().canEncode(UNICODE_SAMPLE);
        return new Terminal(color, unicode, interactive, c);
    }

    // ------------------------------------------------------------------ output

    private boolean lastBlank = true;   // avoids stacking empty lines

    void print(String s) {
        out.print(s);
        out.flush();
        if (!s.isEmpty()) lastBlank = false;
    }

    void println(String s) {
        if (s.isEmpty()) { println(); return; }
        out.println(s);
        out.flush();
        lastBlank = false;
    }

    /** Prints an empty line, unless the previous line was already empty. */
    void println() {
        if (lastBlank) return;
        out.println();
        out.flush();
        lastBlank = true;
    }

    /** Wraps text in an ANSI style (or returns it unchanged when colours are off). */
    String paint(String text, String... styles) {
        if (!color || styles.length == 0 || text.isEmpty()) return text;
        return ESC + String.join(";", styles) + "m" + text + ESC + "0m";
    }

    boolean hasColor()      { return color; }
    boolean isInteractive() { return interactive; }

    /** Usable width for text blocks (kept readable on very wide terminals). */
    int width() { return Math.max(40, Math.min(width, 100)); }

    void clearScreen() {
        if (color) {
            print(ESC + "H" + ESC + "2J" + ESC + "3J");
            return;
        }
        if (windows && interactive) {
            try {
                new ProcessBuilder("cmd", "/c", "cls").inheritIO().start().waitFor();
                return;
            } catch (IOException | InterruptedException ignored) {
                // fall through
            }
        }
        for (int i = 0; i < 40; i++) out.println();
        out.flush();
    }

    /** Resets the terminal style (used on exit / Ctrl+C). */
    void reset() {
        if (color) print(ESC + "0m");
    }

    // ------------------------------------------------------------------ input

    /** Reads one line. Returns null on end of input (Ctrl+D, Ctrl+Z on Windows, end of pipe). */
    String readLine(String prompt) {
        lastBlank = false;
        if (console != null) {
            return console.readLine("%s", prompt);
        }
        print(prompt);
        try {
            String line = in.readLine();
            if (line != null) println(line);   // echo, so piped sessions read like a transcript
            return line;
        } catch (IOException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ cards

    /** Total width of a card, border included. */
    int cardWidth() { return Math.min(width(), 84) - 2; }

    /** Width available for the text inside a card. */
    int cardTextWidth() { return cardWidth() - 4; }

    /**
     * Prints a framed block:
     * <pre>
     *   ╭─ title ─────────────────── right ─╮
     *   │ line                              │
     *   ╰───────────────────────────────────╯
     * </pre>
     * Lines may contain colours; they must already fit in {@link #cardTextWidth()}.
     */
    void card(String title, String[] titleStyle, String right, String border, List<String> lines) {
        int total = cardWidth();
        int rightLen = right.isEmpty() ? 0 : right.length() + 2;
        int fill = Math.max(1, total - 4 - (title.length() + 2) - rightLen);
        String b = border;
        StringBuilder top = new StringBuilder("  ");
        top.append(paint(g.tl + g.h, b)).append(' ').append(paint(title, titleStyle)).append(' ')
           .append(paint(repeat(g.h, fill), b));
        if (!right.isEmpty()) top.append(' ').append(paint(right, GRAY)).append(' ');
        top.append(paint(g.h + g.tr, b));
        println(top.toString());

        String side = paint(g.v, b);
        for (String line : lines) {
            int pad = Math.max(0, total - 4 - visible(line));
            println("  " + side + " " + line + repeat(" ", pad) + " " + side);
        }
        println("  " + paint(g.bl + repeat(g.h, total - 2) + g.br, b));
    }

    /** Length of a string as displayed (ANSI codes removed). */
    static int visible(String s) {
        return s.replaceAll("\u001b\\[[0-9;]*m", "").length();
    }

    // ------------------------------------------------------------------ text helpers

    /** Word-wraps a text to the given width (hard-breaks words longer than a line). */
    static List<String> wrap(String text, int max) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.trim().split("\\s+")) {
                if (word.isEmpty()) continue;
                while (word.length() > max) {
                    if (line.length() > 0) { lines.add(line.toString()); line.setLength(0); }
                    lines.add(word.substring(0, max));
                    word = word.substring(max);
                }
                if (line.length() > 0 && line.length() + 1 + word.length() > max) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                if (line.length() > 0) line.append(' ');
                line.append(word);
            }
            lines.add(line.toString());
        }
        return lines;
    }

    static String repeat(String s, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(s);
        return sb.toString();
    }

    static String padRight(String s, int n) {
        return s.length() >= n ? s : s + repeat(" ", n - s.length());
    }

    // ------------------------------------------------------------------ detection

    static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /** Java 22+ returns a Console even when redirected: ask it (by reflection, to stay Java 8 compatible). */
    private static boolean isTerminal(Console c) {
        try {
            Method m = Console.class.getMethod("isTerminal");
            return (Boolean) m.invoke(c);
        } catch (ReflectiveOperationException e) {
            return true;   // before Java 22, a non-null Console means a real terminal
        }
    }

    private static boolean detectColor(boolean interactive) {
        if (System.getenv("NO_COLOR") != null) return false;          // https://no-color.org
        if (!interactive) return false;
        String term = env("TERM");
        if ("dumb".equals(term)) return false;
        if (!isWindows()) return true;
        // Windows: the legacy console only understands ANSI when the program enables it,
        // which Java does not do. Modern hosts set one of these variables.
        return env("WT_SESSION") != null           // Windows Terminal
                || "ON".equalsIgnoreCase(env("ConEmuANSI"))
                || env("ANSICON") != null
                || env("TERM_PROGRAM") != null     // VS Code, ...
                || term != null;                   // Git Bash / MSYS / Cygwin
    }

    private static Charset outputCharset(Console c) {
        if (c != null) {
            try {   // Console.charset() exists since Java 17
                return (Charset) Console.class.getMethod("charset").invoke(c);
            } catch (ReflectiveOperationException ignored) {
                // older Java
            }
        }
        for (String prop : new String[] { "stdout.encoding", "sun.stdout.encoding" }) {
            String name = System.getProperty(prop);
            if (name != null) {
                try { return Charset.forName(name); } catch (RuntimeException ignored) { }
            }
        }
        return Charset.defaultCharset();
    }

    private static int detectWidth(boolean interactive) {
        String cols = env("COLUMNS");
        if (cols != null) {
            try {
                int n = Integer.parseInt(cols.trim());
                if (n > 0) return n;
            } catch (NumberFormatException ignored) { }
        }
        if (interactive && !isWindows()) {
            try {
                Process p = new ProcessBuilder("sh", "-c", "stty size < /dev/tty 2>/dev/null")
                        .redirectErrorStream(true).start();
                if (p.waitFor(400, TimeUnit.MILLISECONDS)) {
                    BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
                    String line = r.readLine();
                    if (line != null && line.trim().contains(" ")) {
                        int n = Integer.parseInt(line.trim().split("\\s+")[1]);
                        if (n > 0) return n;
                    }
                } else {
                    p.destroy();
                }
            } catch (IOException | InterruptedException | RuntimeException ignored) {
                // no stty: keep the default
            }
        }
        return 80;
    }

    private static String env(String name) {
        String v = System.getenv(name);
        return v == null || v.isEmpty() ? null : v;
    }
}
