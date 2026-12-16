package gui.service;

import java.util.Collections;
import java.util.List;

/**
 * Result of one lookup, as the UI needs it. Network problems and words missing from the
 * dictionary are different kinds, so the UI never confuses them.
 */
public final class LookupOutcome {

    public enum Kind {
        /** 200: the server returned a definition. */
        FOUND,
        /** 404: the word is not in the dictionary (maybe with suggestions). */
        NOT_FOUND,
        /** 4xx / 5xx: the server refused the request (word too long...). */
        REJECTED,
        /** The server could not be reached or the connection broke. */
        NETWORK_ERROR
    }

    public final Kind kind;
    /** What the user typed. */
    public final String query;
    /** Headword as written in the dictionary (FOUND only). */
    public final String word;
    /** Definition (FOUND), or the message of the server / of the network layer. */
    public final String text;
    public final List<String> suggestions;
    /** Round-trip time of the request. */
    public final long millis;

    private LookupOutcome(Kind kind, String query, String word, String text, List<String> suggestions, long millis) {
        this.kind = kind;
        this.query = query;
        this.word = word;
        this.text = text == null ? "" : text;
        this.suggestions = suggestions == null ? Collections.<String>emptyList() : suggestions;
        this.millis = millis;
    }

    static LookupOutcome found(String query, String word, String definition, long ms) {
        return new LookupOutcome(Kind.FOUND, query, word, definition, null, ms);
    }

    static LookupOutcome notFound(String query, String message, List<String> suggestions, long ms) {
        return new LookupOutcome(Kind.NOT_FOUND, query, null, message, suggestions, ms);
    }

    static LookupOutcome rejected(String query, String message, long ms) {
        return new LookupOutcome(Kind.REJECTED, query, null, message, null, ms);
    }

    static LookupOutcome networkError(String query, String message) {
        return new LookupOutcome(Kind.NETWORK_ERROR, query, null, message, null, 0);
    }
}
