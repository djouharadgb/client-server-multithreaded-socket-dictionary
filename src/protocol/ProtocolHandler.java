package protocol;

import dictionary.Dictionary;
import dictionary.LookupResult;

public final class ProtocolHandler {
    private ProtocolHandler() { }

    public static Response handle(String line, Dictionary dict) {
        try {
            Request req = ProtocolParser.parse(line);
            switch (req.getType()) {
                case LOOKUP:  return lookup(req.getArgument(), dict);
                case SUGGEST: return suggest(req.getArgument(), dict);
                case HELP:    return Response.help();
                case PING:    return Response.pong();
                case QUIT:    return Response.bye();
                default:      return Response.serverError("Commande non geree");
            }
        } catch (ProtocolException e) {
            return e.isUnknownCommand() ? Response.unknownCommand(e.getMessage())
                                        : Response.badRequest(e.getMessage());
        } catch (RuntimeException e) {
            return Response.serverError("Erreur interne");   // ne jamais faire tomber le thread
        }
    }

    private static Response lookup(String word, Dictionary dict) {
        LookupResult r = dict.lookup(word);
        switch (r.getStatus()) {
            case OK:        return Response.ok(r.getWord(), r.getDefinition());
            case NOT_FOUND: return Response.notFound(r.getMessage(), r.getSuggestions());
            default:        return Response.badRequest(r.getMessage());   // mot vide / trop long
        }
    }

    private static Response suggest(String word, Dictionary dict) {
        LookupResult r = dict.lookup(word);
        switch (r.getStatus()) {
            case OK:        return Response.suggestions(java.util.Collections.singletonList(r.getWord()));
            case NOT_FOUND: return Response.suggestions(r.getSuggestions());
            default:        return Response.badRequest(r.getMessage());
        }
    }
}
