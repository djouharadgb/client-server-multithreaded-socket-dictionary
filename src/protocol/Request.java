package protocol;

/** Requete deja analysee. argument = "" si la commande n'en a pas. */
public class Request {
    private final CommandType type;
    private final String argument;

    public Request(CommandType type, String argument) { this.type = type; this.argument = argument; }
    public CommandType getType()  { return type; }
    public String getArgument()   { return argument; }

    @Override public String toString() { return type + (argument.isEmpty() ? "" : "(" + argument + ")"); }
}
