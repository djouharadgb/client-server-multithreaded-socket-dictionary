package protocol;

import java.util.ArrayList;
import java.util.List;


public class Response {
    private final Status status;
    private final String message;
    private final List<String> suggestions;

    public Response(Status status, String message, List<String> suggestions) {
        this.status = status;
        this.message = message == null ? "" : message;
        this.suggestions = suggestions == null ? new ArrayList<String>() : suggestions;
    }
    public Response(Status status, String message) { this(status, message, null); }

    public Status getStatus()            { return status; }
    public String getMessage()           { return message; }
    public List<String> getSuggestions() { return suggestions; }

    // ---- fabriques ----
    public static Response ok(String word, String definition) { return new Response(Status.OK, word + " : " + definition); }
    public static Response notFound(String msg, List<String> sugg) { return new Response(Status.NOT_FOUND, msg, sugg); }
    public static Response suggestions(List<String> words)    { return new Response(Status.SUGGESTIONS, "", words); }
    public static Response help()    { return new Response(Status.HELP, "LOOKUP <mot> | SUGGEST <mot> | HELP | PING | QUIT"); }
    public static Response pong()    { return new Response(Status.PONG, "PONG"); }
    public static Response bye()     { return new Response(Status.BYE, "Au revoir"); }
    public static Response badRequest(String why)     { return new Response(Status.BAD_REQUEST, why); }
    public static Response unknownCommand(String why) { return new Response(Status.UNKNOWN_COMMAND, why); }
    public static Response serverError(String why)    { return new Response(Status.SERVER_ERROR, why); }

    /** Ligne a ecrire sur le socket (sans le \n final : utiliser println/BufferedWriter.newLine). */
    public String toLine() {
        StringBuilder sb = new StringBuilder();
        sb.append(status.code());
        if (!message.isEmpty()) sb.append(' ').append(escape(message));
        if (!suggestions.isEmpty()) {
            sb.append('\t');
            for (int i = 0; i < suggestions.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(escape(suggestions.get(i)).replace(",", "\\,"));
            }
        }
        return sb.toString();
    }

    
    public static Response fromLine(String line) throws ProtocolException {
        if (line == null) throw new ProtocolException("Connexion fermee");
        String head = line, sugg = "";
        int tab = line.indexOf('\t');
        if (tab >= 0) { head = line.substring(0, tab); sugg = line.substring(tab + 1); }

        String[] p = head.split(" ", 2);
        Status s;
        try { s = Status.fromCode(Integer.parseInt(p[0])); }
        catch (NumberFormatException e) { throw new ProtocolException("Code invalide : " + p[0]); }
        if (s == null) throw new ProtocolException("Code inconnu : " + p[0]);

        List<String> list = new ArrayList<String>();
        if (!sugg.isEmpty()) {
            StringBuilder cur = new StringBuilder();
            for (int i = 0; i < sugg.length(); i++) {
                char c = sugg.charAt(i);
                if (c == '\\' && i + 1 < sugg.length()) { char n = sugg.charAt(++i); cur.append(n == 'n' ? '\n' : n); }
                else if (c == ',') { list.add(cur.toString()); cur.setLength(0); }
                else cur.append(c);
            }
            list.add(cur.toString());
        }
        return new Response(s, p.length > 1 ? unescape(p[1]) : "", list);
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\r", "").replace("\n", "\\n").replace("\t", " ");
    }
    private static String unescape(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) { char n = s.charAt(++i); sb.append(n == 'n' ? '\n' : n); }
            else sb.append(c);
        }
        return sb.toString();
    }
}
