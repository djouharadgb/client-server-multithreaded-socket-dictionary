import client.Connection.ClientException;
import client.Connection.Response;
import client.DictionaryClient;
import dictionary.Dictionary;
import dictionary.LookupResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test de charge : lance N clients en parallele (un thread + un DictionaryClient chacun),
 * qui envoient chacun M requetes (LOOKUP connus, inconnus, SUGGEST).
 *
 * Chaque reponse recue est comparee a la reponse attendue, calculee localement avec la
 * classe Dictionary : on verifie donc que, meme avec beaucoup de clients en meme temps,
 * personne ne recoit la reponse d'un autre ni une reponse alteree.
 *
 * Options :
 *   --clients N   nombre de clients simultanes                         (defaut 20)
 *   --requests M  requetes par client                                   (defaut 50)
 *   --pool P      taille du pool de threads du serveur lance par le test (defaut 10)
 *   --hold S      apres sa 1re requete, chaque client reste connecte S secondes sans rien faire
 *                 (permet de tester la capacite : N clients connectes EN MEME TEMPS)
 *   --expect K    nombre de clients qui doivent etre entierement servis (defaut = N)
 *   --no-spawn    ne pas lancer de serveur : utiliser celui deja demarre a la main
 *   --host H --port X   adresse du serveur avec --no-spawn              (defaut localhost:5000)
 *
 * Exemples (depuis la racine du projet) :
 *   java -cp tests/out LoadTest                                  20 clients x 50 requetes
 *   java -cp tests/out LoadTest --clients 100 --requests 20      montee en charge
 *   java -cp tests/out LoadTest --hold 7 --pool 20               20 clients connectes en meme temps
 *   java -cp tests/out LoadTest --hold 7 --pool 10 --expect 10   limite du pool (voir EdgeCases.md)
 *   java -cp tests/out LoadTest --no-spawn                       contre le serveur lance a la main
 */
public class LoadTest {

    private static final String DICTIONARY_FILE = "src/dictionary/dictionnaire.txt";

    private static class Options {
        int clients = 20, requests = 50, pool = 10, holdSeconds = 0, expect = -1, port = 5000;
        String host = "localhost";
        boolean spawn = true;
    }

    private static class ClientResult {
        final int id;
        int done, failures, wrong;
        boolean connected;
        long totalNs, maxNs;
        final List<Long> latencies = new ArrayList<Long>();
        final List<String> problems = new ArrayList<String>();
        ClientResult(int id) { this.id = id; }
        boolean fullyServed(int requests) { return connected && failures == 0 && wrong == 0 && done == requests; }
    }

    // =====================================================================================
    public static void main(String[] args) throws Exception {
        final Options o = parse(args);
        if (o.expect < 0) o.expect = o.clients;

        String name = "load_" + o.clients + "x" + o.requests + "_pool" + o.pool + (o.holdSeconds > 0 ? "_hold" + o.holdSeconds : "");
        TestLog.start(name);

        final Dictionary oracle;
        try {
            oracle = new Dictionary(DICTIONARY_FILE);
        } catch (Exception e) {
            TestLog.println("Impossible de charger " + DICTIONARY_FILE + " : " + e.getMessage());
            TestLog.close();
            System.exit(2);
            return;
        }
        final List<String> words = knownWords();

        ServerProcess server = null;
        if (o.spawn) {
            o.host = "localhost";
            o.port = ServerProcess.freePort();
            server = ServerProcess.launch(o.port, o.pool, null);
            if (!server.waitReady(15000)) {
                TestLog.println("Le serveur de test n'a pas demarre :\n" + server.output());
                TestLog.close();
                System.exit(2);
            }
            TestLog.println("Serveur lance par le test : port " + o.port + ", pool = " + o.pool + " threads");
        } else {
            TestLog.println("Serveur existant : " + o.host + ":" + o.port + " (lance a la main)");
        }
        TestLog.println("Scenario : " + o.clients + " clients en parallele x " + o.requests + " requetes"
                + (o.holdSeconds > 0 ? ", chacun reste connecte " + o.holdSeconds + " s apres sa 1re requete" : "")
                + " (" + words.size() + " mots dans le dictionnaire)");
        TestLog.println("");

        // ---------------------------------------------------------------- lancement des clients
        final CountDownLatch go = new CountDownLatch(1);
        final List<ClientResult> results = new ArrayList<ClientResult>();
        List<Thread> threads = new ArrayList<Thread>();
        for (int i = 1; i <= o.clients; i++) {
            final ClientResult r = new ClientResult(i);
            results.add(r);
            Thread t = new Thread(new Runnable() {
                @Override public void run() { runClient(r, o, words, oracle, go); }
            }, "client-" + i);
            threads.add(t);
            t.start();
        }
        Thread.sleep(300);                       // laisse tous les threads se mettre en place
        TestLog.println(o.clients + " clients prets, depart simultane...");
        long t0 = System.nanoTime();
        go.countDown();
        for (Thread t : threads) t.join();
        double wallSeconds = (System.nanoTime() - t0) / 1e9;

        // ---------------------------------------------------------------- resultats par client
        TestLog.println("");
        TestLog.println("Client | connecte | requetes OK | echecs | reponses fausses | latence moy. (ms) | max (ms)");
        TestLog.println("-------+----------+-------------+--------+------------------+-------------------+---------");
        int served = 0, totalDone = 0, totalFail = 0, totalWrong = 0;
        List<Long> all = new ArrayList<Long>();
        for (ClientResult r : results) {
            double avg = r.done == 0 ? 0 : r.totalNs / 1e6 / r.done;
            TestLog.println(String.format("%6d | %8s | %11d | %6d | %16d | %17.2f | %7.2f",
                    r.id, r.connected ? "oui" : "NON", r.done, r.failures, r.wrong, avg, r.maxNs / 1e6));
            if (r.fullyServed(o.requests)) served++;
            totalDone += r.done;
            totalFail += r.failures;
            totalWrong += r.wrong;
            all.addAll(r.latencies);
        }
        TestLog.println("");
        for (ClientResult r : results) {
            int shown = 0;
            for (String p : r.problems) {
                if (shown++ < 2) TestLog.println("  client " + r.id + " : " + p);
            }
        }

        Collections.sort(all);
        TestLog.println("");
        TestLog.println("---------- SYNTHESE ----------");
        TestLog.println("Clients entierement servis : " + served + " / " + o.clients);
        TestLog.println("Requetes reussies          : " + totalDone + "   (echecs : " + totalFail + ", reponses fausses : " + totalWrong + ")");
        TestLog.println(String.format("Duree totale               : %.2f s%s", wallSeconds,
                o.holdSeconds > 0 ? "  (dont " + o.holdSeconds + " s d'attente volontaire)" : ""));
        if (!all.isEmpty() && o.holdSeconds == 0) {
            TestLog.println(String.format("Debit                      : %.0f requetes/s", totalDone / wallSeconds));
        }
        if (!all.isEmpty()) {
            TestLog.println(String.format("Latence (ms)               : min %.2f | mediane %.2f | p95 %.2f | max %.2f",
                    all.get(0) / 1e6, pct(all, 50) / 1e6, pct(all, 95) / 1e6, all.get(all.size() - 1) / 1e6));
        }

        // ---------------------------------------------------------------- verification cote serveur
        boolean serverOk = true;
        if (server != null) {
            TestLog.println("");
            TestLog.println("---------- JOURNAL DU SERVEUR ----------");
            serverOk = checkServer(server, o);
        } else {
            TestLog.println("");
            TestLog.println("(Regardez la console du serveur : une ligne 'Client #n connecte' par client, "
                    + "avec le nombre de clients connectes en meme temps.)");
        }

        boolean expectedServed = served == o.expect;
        boolean ok = expectedServed && serverOk && (o.expect != o.clients || (totalFail == 0 && totalWrong == 0));
        TestLog.println("");
        TestLog.println("Attendu : " + o.expect + " client(s) entierement servi(s) -> obtenu " + served);
        TestLog.println(ok ? "RESULTAT : PASS" : "RESULTAT : FAIL");
        TestLog.println("Journal : " + TestLog.path());
        TestLog.close();
        System.exit(ok ? 0 : 1);
    }

    // =====================================================================================
    //  Un client
    // =====================================================================================
    private static void runClient(ClientResult r, Options o, List<String> words, Dictionary oracle, CountDownLatch go) {
        try { go.await(); } catch (InterruptedException e) { return; }
        DictionaryClient c = new DictionaryClient(o.host, o.port);
        try {
            c.connect();
            r.connected = true;
            for (int k = 0; k < o.requests; k++) {
                if (!oneRequest(c, r, k, words, oracle)) break;       // echec : ce client s'arrete
                if (k == 0 && o.holdSeconds > 0) Thread.sleep(o.holdSeconds * 1000L);
            }
        } catch (ClientException e) {
            r.failures++;
            r.problems.add("connexion impossible : " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            c.close();
        }
    }

    /** Envoie la requete numero k, verifie la reponse. Retourne false si le client doit s'arreter. */
    private static boolean oneRequest(DictionaryClient c, ClientResult r, int k, List<String> words, Dictionary oracle) {
        int kind = k % 5;
        String sent, expectedContent = null;
        List<String> expectedList = null;
        Response.Status expectedStatus;
        boolean suggest = false;

        if (kind <= 2) {                                              // LOOKUP d'un mot connu
            String w = words.get((r.id * 7 + k * 3) % words.size());
            sent = (k % 2 == 0) ? w : w.toUpperCase(Locale.ROOT);     // majuscules : teste la normalisation
            LookupResult lr = oracle.lookup(sent);
            expectedStatus = Response.Status.OK;
            expectedContent = lr.getWord() + " : " + lr.getDefinition();
        } else if (kind == 3) {                                       // LOOKUP d'un mot inconnu
            sent = "motinconnu" + r.id + "x" + k;
            LookupResult lr = oracle.lookup(sent);
            expectedStatus = Response.Status.NOT_FOUND;
            expectedContent = lr.getMessage();
            expectedList = lr.getSuggestions();
        } else {                                                      // SUGGEST d'un mot avec faute
            String w = words.get((r.id * 11 + k) % words.size());
            sent = w.length() > 3 ? w.substring(0, w.length() - 1) : w + "x";
            LookupResult lr = oracle.lookup(sent);
            expectedStatus = Response.Status.SUGGESTIONS;
            expectedList = lr.getStatus() == LookupResult.Status.OK
                    ? Collections.singletonList(lr.getWord()) : lr.getSuggestions();
            suggest = true;
        }

        long t = System.nanoTime();
        try {
            Response resp = suggest ? c.suggest(sent) : c.lookup(sent);
            long ns = System.nanoTime() - t;
            r.latencies.add(ns);
            r.totalNs += ns;
            r.maxNs = Math.max(r.maxNs, ns);
            r.done++;

            boolean good = resp.getStatus() == expectedStatus
                    && (expectedContent == null || expectedContent.equals(resp.getContent()))
                    && (expectedList == null || expectedList.equals(resp.getSuggestions()));
            if (!good) {
                r.wrong++;
                r.problems.add("reponse inattendue a '" + TestLog.vis(sent) + "' : recu " + TestLog.vis(resp.toString())
                        + " | attendu " + expectedStatus + " " + TestLog.vis(String.valueOf(expectedContent)) + " " + expectedList);
            }
            return true;
        } catch (ClientException e) {
            r.failures++;
            r.problems.add("requete " + (k + 1) + " ('" + TestLog.vis(sent) + "') : " + e.getMessage());
            return false;
        }
    }

    // =====================================================================================
    //  Verification du journal du serveur
    // =====================================================================================
    private static boolean checkServer(ServerProcess server, Options o) throws Exception {
        boolean ok = true;

        // le serveur repond-il encore ?
        String pong = null;
        try {
            RawClient c = new RawClient("localhost", server.port, 5000);
            c.send("PING");
            pong = c.readLine();
            c.close();
        } catch (IOException e) {
            pong = "erreur : " + e.getMessage();
        }
        boolean alive = pong != null && pong.startsWith("212");
        TestLog.println("PING apres la charge          : " + pong + (alive ? "   [OK]" : "   [ECHEC]"));
        ok &= alive;

        Thread.sleep(300);
        List<String> log = server.lines();
        int connected = 0, disconnected = 0, peak = 0;
        Set<String> workers = new HashSet<String>();
        Pattern peakPattern = Pattern.compile("\\((\\d+) connect");
        for (String l : log) {
            if (l.contains("connect\u00e9 depuis")) {
                connected++;
                Matcher m = peakPattern.matcher(l);
                if (m.find()) peak = Math.max(peak, Integer.parseInt(m.group(1)));
            }
            if (l.contains("d\u00e9connect\u00e9 (")) disconnected++;
            Matcher w = Pattern.compile("^\\[(worker-\\d+)\\] Client #").matcher(l);
            if (w.find()) workers.add(w.group(1));
        }
        TestLog.println("Connexions acceptees          : " + connected + "   (attendu " + (o.clients + 1) + " : les clients + le PING)");
        TestLog.println("Deconnexions                  : " + disconnected);
        TestLog.println("Pic de connexions ouvertes    : " + peak);
        TestLog.println("Threads du pool utilises      : " + workers.size() + " (sur " + o.pool + ")");
        ok &= connected == o.clients + 1;

        // Attention : le dictionnaire contient des mots comme "ConnectException" -> on ne cherche
        // donc pas le mot "Exception" partout, mais seulement de vraies traces ou erreurs du serveur.
        Pattern serverError = Pattern.compile("^\\[[^\\]]+\\] (Erreur|Client #\\d+ : connexion perdue)");
        boolean dirty = false;
        for (String l : log) {
            if (l.contains("Exception in thread") || l.startsWith("\tat ") || serverError.matcher(l).find()) {
                dirty = true;
                TestLog.println("  anomalie : " + TestLog.vis(l));
            }
        }
        TestLog.println("Erreurs dans le journal       : " + (dirty ? "OUI [ECHEC]" : "aucune   [OK]"));
        ok &= !dirty;

        boolean logsKept = server.stop();
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        String stopLine = null;
        for (String l : server.lines()) if (l.contains("Serveur arr\u00eat\u00e9")) stopLine = l;
        if (stopLine != null) {
            TestLog.println("Arret propre                  : " + TestLog.vis(stopLine) + "   [OK]");
            Matcher m = Pattern.compile("total : (\\d+)").matcher(stopLine);
            if (m.find() && Integer.parseInt(m.group(1)) != o.clients + 1) {
                TestLog.println("  compteur inattendu (attendu " + (o.clients + 1) + ")   [ECHEC]");
                ok = false;
            }
        } else if (windows || !logsKept) {
            TestLog.println("Arret propre                  : non verifiable ici (" + (windows ? "arret force du processus sous Windows" : "Java 8 : journal d'arret non capturable") + ")");
        } else {
            TestLog.println("Arret propre                  : message 'Serveur arrete' absent   [ECHEC]");
            ok = false;
        }
        return ok;
    }

    // =====================================================================================
    //  Utilitaires
    // =====================================================================================
    /** Mots du fichier dictionnaire (partie avant le premier ':'), sans commentaires. */
    private static List<String> knownWords() throws IOException {
        List<String> words = new ArrayList<String>();
        for (String line : Files.readAllLines(Paths.get(DICTIONARY_FILE), StandardCharsets.UTF_8)) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int idx = line.indexOf(':');
            if (idx > 0) words.add(line.substring(0, idx).trim());
        }
        return words;
    }

    private static long pct(List<Long> sorted, int p) {
        int i = (int) Math.ceil(p / 100.0 * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(i, sorted.size() - 1)));
    }

    private static Options parse(String[] args) {
        Options o = new Options();
        try {
            for (int i = 0; i < args.length; i++) {
                String a = args[i];
                if (a.equals("--clients")) o.clients = Integer.parseInt(args[++i]);
                else if (a.equals("--requests")) o.requests = Integer.parseInt(args[++i]);
                else if (a.equals("--pool")) o.pool = Integer.parseInt(args[++i]);
                else if (a.equals("--hold")) o.holdSeconds = Integer.parseInt(args[++i]);
                else if (a.equals("--expect")) o.expect = Integer.parseInt(args[++i]);
                else if (a.equals("--port")) o.port = Integer.parseInt(args[++i]);
                else if (a.equals("--host")) o.host = args[++i];
                else if (a.equals("--no-spawn")) o.spawn = false;
                else throw new IllegalArgumentException("option inconnue : " + a);
            }
        } catch (RuntimeException e) {
            System.err.println("Arguments invalides (" + e.getMessage() + "). Voir l'en-tete de LoadTest.java.");
            System.exit(2);
        }
        return o;
    }
}
