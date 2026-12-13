package protocol;

/** Requete mal formee (-> reponse 400) ou commande inconnue (-> 401). */
public class ProtocolException extends Exception {
    private final boolean unknownCommand;

    public ProtocolException(String message) { this(message, false); }
    public ProtocolException(String message, boolean unknownCommand) {
        super(message);
        this.unknownCommand = unknownCommand;
    }
    public boolean isUnknownCommand() { return unknownCommand; }
}
