package dictionary;

import java.util.Collections;
import java.util.List;


public class LookupResult {
    public enum Status { OK, NOT_FOUND, ERROR }

    private final Status status;
    private final String word;
    private final String definition;
    private final String message;
    private final List<String> suggestions;

    private LookupResult(Status s, String word, String def, String msg, List<String> sugg) {
        this.status = s; this.word = word; this.definition = def;
        this.message = msg; this.suggestions = sugg;
    }

    public static LookupResult ok(String word, String definition) {
        return new LookupResult(Status.OK, word, definition, null, Collections.<String>emptyList());
    }
    public static LookupResult notFound(String msg, List<String> suggestions) {
        return new LookupResult(Status.NOT_FOUND, null, null, msg, suggestions);
    }
    public static LookupResult error(String msg) {
        return new LookupResult(Status.ERROR, null, null, msg, Collections.<String>emptyList());
    }

    public Status getStatus()            { return status; }
    public String getWord()              { return word; }
    public String getDefinition()        { return definition; }
    public String getMessage()           { return message; }
    public List<String> getSuggestions() { return suggestions; }

    @Override
    public String toString() {
        switch (status) {
            case OK:        return "OK | " + word + " : " + definition;
            case NOT_FOUND: return "NOT_FOUND | " + message + " | suggestions=" + suggestions;
            default:        return "ERROR | " + message;
        }
    }
}
