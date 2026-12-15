package cli;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The last list of suggestions shown to the user (after a 404 or a SUGGEST).
 *
 * Suggestions are numbered on screen, so the user can simply type "1", "2"...
 * to look one up instead of retyping the word.
 */
public class Suggestions {

    private List<String> current = Collections.emptyList();

    public void set(List<String> words) {
        current = words == null ? Collections.<String>emptyList()
                                : Collections.unmodifiableList(new ArrayList<>(words));
    }

    public void clear() { current = Collections.emptyList(); }

    public boolean isEmpty() { return current.isEmpty(); }

    public int size() { return current.size(); }

    public List<String> asList() { return current; }

    /** True when the input is a small positive number (a candidate suggestion index). */
    public static boolean isIndex(String input) {
        return input.matches("[1-9][0-9]?");
    }

    /**
     * Returns the suggestion selected by a number typed by the user (1-based),
     * or null when the input does not designate one of the current suggestions.
     */
    public String pick(String input) {
        if (!isIndex(input)) return null;
        int i = Integer.parseInt(input);
        return i >= 1 && i <= current.size() ? current.get(i - 1) : null;
    }

    /** "[1] protocole  [2] port  [3] proxy" with colours when available. */
    String render(Terminal t) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < current.size(); i++) {
            if (i > 0) sb.append("   ");
            sb.append(t.paint("[" + (i + 1) + "]", Terminal.CYAN, Terminal.BOLD))
              .append(' ')
              .append(t.paint(current.get(i), Terminal.BOLD));
        }
        return sb.toString();
    }
}
