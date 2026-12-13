package protocol;

import java.util.Locale;


public final class ProtocolParser {

   
    public static final int MAX_LINE_LENGTH = 512;

    private ProtocolParser() { }

  
    public static Request parse(String line) throws ProtocolException {
        if (line == null) throw new ProtocolException("Ligne nulle");
        if (line.length() > MAX_LINE_LENGTH)
            throw new ProtocolException("Ligne trop longue (max " + MAX_LINE_LENGTH + ")");

        if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);   // \r final ignoré
        for (int i = 0; i < line.length(); i++)
            if (Character.isISOControl(line.charAt(i)))
                throw new ProtocolException("Caracteres de controle interdits");

        String trimmed = line.trim();
        if (trimmed.isEmpty()) throw new ProtocolException("Commande vide");

        String[] parts = trimmed.split("\\s+", 2);
        String arg = parts.length > 1 ? parts[1].trim() : "";

        CommandType type;
        try {
            type = CommandType.valueOf(parts[0].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ProtocolException("Commande inconnue : " + parts[0], true);
        }

        if (type.needsArgument() && arg.isEmpty())
            throw new ProtocolException(type + " necessite un argument");
        if (!type.needsArgument() && !arg.isEmpty())
            throw new ProtocolException(type + " n'accepte pas d'argument");
        return new Request(type, arg);
    }
}
