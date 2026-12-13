package protocol;

/** Commandes que le client peut envoyer au serveur. */
public enum CommandType {
    LOOKUP(true),    
    SUGGEST(true),  
    HELP(false),     
    PING(false),               
    QUIT(false);             

    private final boolean needsArgument;
    CommandType(boolean needsArgument) { this.needsArgument = needsArgument; }
    public boolean needsArgument() { return needsArgument; }
}
