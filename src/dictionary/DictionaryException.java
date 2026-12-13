package dictionary;

/** Erreur fatale lors du chargement du dictionnaire (fichier absent, vide, encodage invalide...). */
public class DictionaryException extends Exception {
    public DictionaryException(String message) { super(message); }
    public DictionaryException(String message, Throwable cause) { super(message, cause); }
}
