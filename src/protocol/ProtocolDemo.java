package protocol;

import dictionary.Dictionary;

/** Test : java ProtocolDemo [dictionnaire.txt] */
public class ProtocolDemo {
    public static void main(String[] args) throws Exception {
        java.io.PrintStream out = new java.io.PrintStream(System.out, true, "UTF-8");
        Dictionary d = new Dictionary(args.length > 0 ? args[0] : "dictionnaire.txt");
        String[] inputs = {
            "LOOKUP socket", "  lookup   Client-Serveur ", "LOOKUP reseau informatique",
            "LOOKUP protocol", "SUGGEST convolusion", "SUGGEST tcp",
            "HELP", "PING", "QUIT",
            "LOOKUP", "HELP extra", "DANCE now", "", "LOOKUP blockchain", "SUGGEST xyzxyz", "LOOKUP soc\tket", "PING\r"
        };
        for (String in : inputs) {
            Response r = ProtocolHandler.handle(in, d);
            out.printf("%-30s -> %s%n", "\"" + in + "\"", r.toLine());
        }
        // aller-retour client
        Response back = Response.fromLine(ProtocolHandler.handle("LOOKUP protocol", d).toLine());
        out.println("\nclient lit : " + back.getStatus() + " | " + back.getMessage() + " | " + back.getSuggestions());
    }
}
