package dictionary;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;

public class Dictionary {
    private static final String SEP = ":";
    private static final int MAX_WORD_LENGTH = 100;

    
    private final Map<String, String[]> entries;
    private final List<String> warnings;

    
    public Dictionary(String path) throws DictionaryException {
        List<String> lines;
        try {
            Path p = Paths.get(path);
            if (Files.isDirectory(p))
                throw new DictionaryException("Ce chemin est un dossier, pas un fichier : " + path);
            lines = Files.readAllLines(p, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            throw new DictionaryException("Fichier introuvable : " + path, e);
        } catch (AccessDeniedException e) {
            throw new DictionaryException("Accès refusé : " + path, e);
        } catch (MalformedInputException e) {
            throw new DictionaryException("Encodage invalide (UTF-8 attendu) : " + path, e);
        } catch (InvalidPathException e) {
            throw new DictionaryException("Chemin invalide : " + path, e);
        } catch (IOException e) {
            throw new DictionaryException("Erreur de lecture : " + e.getMessage(), e);
        }

        Map<String, String[]> map = new HashMap<>();
        List<String> warn = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (i == 0 && line.startsWith("\uFEFF")) line = line.substring(1); // BOM éventuel
            line = line.trim();
            int n = i + 1;

            if (line.isEmpty() || line.startsWith("#")) continue;   // vide ou commentaire

            int idx = line.indexOf(SEP);
            if (idx < 0) {
                warn.add("Ligne " + n + " ignorée (séparateur ':' manquant)");
                continue;
            }
            String word = line.substring(0, idx).trim();
            String def  = line.substring(idx + 1).trim();
            if (word.isEmpty() || def.isEmpty()) {
                warn.add("Ligne " + n + " ignorée (mot ou définition vide)");
                continue;
            }
            String key = normalize(word);
            if (map.containsKey(key)) {
                warn.add("Ligne " + n + " ignorée (doublon : " + word + ")");
                continue;
            }
            map.put(key, new String[]{word, def});
        }

        if (map.isEmpty()) throw new DictionaryException("Le dictionnaire est vide ou illisible");

        this.entries = Collections.unmodifiableMap(map);
        this.warnings = Collections.unmodifiableList(warn);
    }

    
    static String normalize(String s) {
        s = s.trim().toLowerCase(Locale.ROOT)
             .replace('’', '\'')   // apostrophe typographique ’ -> '
             .replace('‘', '\'')   // ‘ -> '
             .replace('-', ' ');        // "client-serveur" == "client serveur"
        String n = Normalizer.normalize(s, Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "").replaceAll("\\s+", " ");
    }

    
    public LookupResult lookup(String word) {
        if (word == null || word.trim().isEmpty())
            return LookupResult.error("Mot vide");
        if (word.length() > MAX_WORD_LENGTH)
            return LookupResult.error("Mot trop long (max " + MAX_WORD_LENGTH + " caractères)");

        String key = normalize(word);
        String[] e = entries.get(key);
        if (e != null) return LookupResult.ok(e[0], e[1]);

        return LookupResult.notFound(
                "Aucune définition pour « " + word.trim() + " »", suggest(key));
    }

    public int size() { return entries.size(); }
    public List<String> getWarnings() { return warnings; }

    // ---------- suggestions (distance de Levenshtein) ----------
    private List<String> suggest(final String key) {
        final int max = key.length() / 3 + 1;
        List<String> keys = new ArrayList<>();
        for (String k : entries.keySet()) {
            if (levenshtein(key, k) <= max || (key.length() >= 2 && k.startsWith(key)))
                keys.add(k);
        }
        Collections.sort(keys, new Comparator<String>() {
            public int compare(String a, String b) {
                boolean pa = key.length() >= 2 && a.startsWith(key);
                boolean pb = key.length() >= 2 && b.startsWith(key);
                if (pa != pb) return pa ? -1 : 1;          // les mots qui commencent par la saisie d'abord
                int d = levenshtein(key, a) - levenshtein(key, b);
                return d != 0 ? d : a.compareTo(b);
            }
        });
        List<String> res = new ArrayList<>();
        for (int i = 0; i < Math.min(3, keys.size()); i++) res.add(entries.get(keys.get(i))[0]);
        return res;
    }

    private static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }

    // ---------- test rapide : java Dictionary [fichier] ----------
    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, "UTF-8");   // accents corrects sur Windows/Linux
        String path = args.length > 0 ? args[0] : "dictionnaire.txt";
        try {
            Dictionary d = new Dictionary(path);
            out.println(d.size() + " entrées chargées.");
            for (String w : d.getWarnings()) out.println("[WARN] " + w);

            StringBuilder trop = new StringBuilder();
            for (int i = 0; i < 150; i++) trop.append('a');

            String[] tests = {
                "socket", "TCP", "tcp", "tCp",                // casse
                "RESEAU INFORMATIQUE", "transparence d'acces", // accents / casse
                "  serveur  ",                                  // espaces
                "protocol", "convolusion",                      // fautes -> suggestions
                "blockchain",                                   // inconnu
                "", "   ", trop.toString()                      // vide, trop long
            };
            for (String t : tests) {
                String shown = t.length() > 30 ? t.substring(0, 30) + "..." : t;
                out.println("\"" + shown + "\" -> " + d.lookup(t));
            }
        } catch (DictionaryException e) {
            System.err.println("[ERREUR] " + e.getMessage());
        }
    }
}
