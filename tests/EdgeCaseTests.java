import client.Connection.ClientException;
import client.Connection.Response;
import client.DictionaryClient;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Tests automatiques des cas limites et des erreurs du projet "Dictionnaire a distance".
 *
 *   F1..F9  fichier dictionnaire (absent, vide, mal forme, mauvais encodage...)
 *   R1..R8  reseau (port occupe, serveur absent, coupures, serveur muet, inactivite...)
 *   P1..P20 protocole et saisies (vide, trop long, caracteres speciaux, casse, accents, vocabulaire)
 *
 * Chaque test lance / interroge le VRAI serveur dans un processus separe.
 * Usage (depuis la racine du projet) :
 *   java -cp tests/out EdgeCaseTests          tests rapides (~40 s)
 *   java -cp tests/out EdgeCaseTests --full   ajoute le test d'inactivite de 60 s (R8)
 * Resultat : affichage console + fichier tests/results/edge-cases_<os>_<date>.txt
 * Code de sortie : 0 si tout passe, 1 sinon.
 */
public class EdgeCaseTests {

    interface Body { void run() throws Exception; }

    private static final boolean WINDOWS = System.getProperty("os.name").toLowerCase().contains("win");

    private static final List<String> summary = new ArrayList<String>();
    private static final List<Closeable> toClose = new ArrayList<Closeable>();
    private static final List<ServerProcess> toKill = new ArrayList<ServerProcess>();
    private static StringBuilder evidence;
    private static int passed = 0, failed = 0, skipped = 0;
    private static ServerProcess shared;           // serveur principal pour les tests de protocole

    // =====================================================================================
    public static void main(String[] args) throws Exception {
        boolean full = Arrays.asList(args).contains("--full");
        TestLog.start("edge-cases");

        shared = ServerProcess.launch(ServerProcess.freePort(), 10, null);
        if (!shared.waitReady(15000)) {
            TestLog.println("IMPOSSIBLE DE DEMARRER LE SERVEUR DE TEST :");
            TestLog.println(shared.output());
            System.exit(2);
        }
        TestLog.println("Serveur de test demarre sur le port " + shared.port + " (pool = 10)");
        TestLog.println("");

        TestLog.println("---------- F : FICHIER DICTIONNAIRE ----------");
        fileTests();
        TestLog.println("---------- R : RESEAU ----------");
        networkTests(full);
        TestLog.println("---------- P : PROTOCOLE ET SAISIES ----------");
        protocolTests();

        shared.stop();

        TestLog.println("");
        TestLog.println("==================== RESUME ====================");
        for (String s : summary) TestLog.println(s);
        TestLog.println("------------------------------------------------");
        TestLog.println("Reussis : " + passed + "   Echoues : " + failed + "   Ignores : " + skipped);
        TestLog.println("Journal : " + TestLog.path());
        TestLog.close();
        System.exit(failed == 0 ? 0 : 1);
    }

    // =====================================================================================
    //  F : fichier dictionnaire
    // =====================================================================================
    private static void fileTests() {
        test("F1", "Fichier dictionnaire absent -> arret propre, message clair", () ->
                expectStartupFailure("Fichier introuvable", port(), "5", "src/dictionary/inexistant.txt"));

        test("F2", "Fichier vide (0 octet) -> arret propre", () ->
                expectStartupFailure("vide ou illisible", port(), "5", "src/dictionary/test_vide.txt"));

        test("F3", "Fichier ne contenant que des commentaires -> arret propre", () ->
                expectStartupFailure("vide ou illisible", port(), "5", "src/dictionary/test_commentaires_seuls.txt"));

        test("F4", "Fichier encode en ANSI/Latin-1 (pas UTF-8) -> arret propre", () ->
                expectStartupFailure("Encodage invalide", port(), "5", "src/dictionary/test_ansi.txt"));

        test("F5", "Le chemin donne est un dossier -> arret propre", () ->
                expectStartupFailure("dossier", port(), "5", "src/dictionary"));

        test("F6", "Lignes mal formees -> ignorees avec avertissements, le serveur demarre", () -> {
            ServerProcess s = spawn(ServerProcess.freePort(), 5, "src/dictionary/test_mal_forme.txt");
            check(s.waitReady(10000), "le serveur devait demarrer malgre les lignes invalides");
            int warnings = 0;
            for (String l : s.lines()) {
                if (l.contains("[AVERTISSEMENT]")) { warnings++; ev("serveur : " + TestLog.vis(l)); }
            }
            check(warnings == 3, "3 avertissements attendus (separateur manquant, mot vide, definition vide), obtenu " + warnings);
            RawClient c = conn(s.port);
            String r = ask(c, "LOOKUP serveur");
            check(r != null && r.startsWith("200"), "la ligne valide 'serveur' doit rester consultable");
        });

        test("F7", "Doublon (socket / SOCKET) -> la 1re definition est gardee, avertissement", () -> {
            ServerProcess s = spawn(ServerProcess.freePort(), 5, "src/dictionary/test_doublon.txt");
            check(s.waitReady(10000), "le serveur devait demarrer");
            boolean warned = false;
            for (String l : s.lines()) {
                if (l.contains("[AVERTISSEMENT]") && l.contains("doublon")) { warned = true; ev("serveur : " + TestLog.vis(l)); }
            }
            check(warned, "un avertissement 'doublon' etait attendu");
            String r = ask(conn(s.port), "LOOKUP socket");
            check(r.contains("Premier.") && !r.contains("Doublon du premier"), "la premiere definition doit etre conservee");
        });

        test("F8", "Arguments de ligne de commande invalides -> message d'usage, pas de plantage", () -> {
            expectStartupFailure("Erreur de configuration", "abc");              // port non numerique
            expectStartupFailure("Erreur de configuration", "70000");            // port hors limites
            expectStartupFailure("Erreur de configuration", "0");                // port 0
            expectStartupFailure("Erreur de configuration", "5000", "0");        // pool 0
            expectStartupFailure("Erreur de configuration", "5000", "x");        // pool non numerique
        });

        test("F9", "Dictionnaire reel (src/dictionary/dictionnaire.txt) charge sans avertissement", () -> {
            int size = -1, warnings = 0;
            for (String l : shared.lines()) {
                if (l.contains("Dictionnaire charg\u00e9 :")) { ev("serveur : " + TestLog.vis(l)); size = parseFirstInt(l); }
                if (l.contains("[AVERTISSEMENT]")) { warnings++; ev("serveur : " + TestLog.vis(l)); }
            }
            check(size >= 400, "au moins 400 mots attendus (dictionnaire d'informatique), obtenu " + size);
            check(warnings == 0, warnings + " avertissement(s) dans le dictionnaire reel");
        });
    }

    // =====================================================================================
    //  R : reseau
    // =====================================================================================
    private static void networkTests(final boolean full) {
        test("R1", "Port deja utilise (BindException) -> 2e serveur s'arrete proprement, le 1er continue", () -> {
            int port = ServerProcess.freePort();
            ServerProcess first = spawn(port, 5, null);
            check(first.waitReady(10000), "le premier serveur devait demarrer");
            ServerProcess second = spawn(port, 5, null);
            Integer code = second.waitExit(10000);
            for (String l : second.lines()) ev("2e serveur : " + TestLog.vis(l));
            check(code != null && code == 1, "le 2e serveur devait se terminer avec le code 1, obtenu " + code);
            check(second.output().contains("Impossible de d\u00e9marrer le serveur sur le port " + port),
                    "message 'Impossible de demarrer le serveur sur le port' attendu");
            check(!hasStackTrace(second.output()), "trace d'exception brute affichee");
            String r = ask(conn(port), "PING");
            check(r != null && r.startsWith("212"), "le 1er serveur doit repondre normalement");
        });

        test("R2", "Connexion refusee (serveur non demarre) -> message clair cote client", () -> {
            DictionaryClient c = new DictionaryClient("localhost", ServerProcess.freePort());
            try {
                c.connect();
                check(false, "connect() aurait du echouer");
            } catch (ClientException e) {
                ev("ClientException : " + e.getMessage());
                check(e.getMessage().contains("unreachable") || e.getMessage().contains("timed out"),
                        "message 'Server unreachable' attendu");
            }
            check(!c.isConnected(), "le client ne doit pas se croire connecte");
            try {
                c.lookup("socket");
                check(false, "lookup() sans connexion aurait du echouer");
            } catch (ClientException e) {
                ev("lookup sans connexion -> ClientException : " + e.getMessage());
                check(e.getMessage().contains("Not connected"), "message 'Not connected' attendu");
            }
        });

        test("R3", "Nom d'hote inconnu -> message clair, pas de blocage", () -> {
            DictionaryClient c = new DictionaryClient("no-such-host.invalid", 5000);
            long t0 = System.nanoTime();
            try {
                c.connect();
                check(false, "connect() aurait du echouer");
            } catch (ClientException e) {
                ev("ClientException : " + e.getMessage());
            }
            long ms = (System.nanoTime() - t0) / 1000000;
            ev("duree : " + ms + " ms");
            check(ms < 10000, "la resolution du nom ne doit pas bloquer plus de 10 s");
        });

        test("R4", "Clients qui disparaissent brutalement (RST, sans donnees, ligne coupee) -> le serveur survit", () -> {
            RawClient a = conn();
            ask(a, "LOOKUP socket");
            a.abort();                                         // RST au lieu de QUIT
            ev("client A : coupure brutale (RST) apres une requete");

            RawClient b = conn();
            b.send("LOOKUP serveur");
            b.abort();                                         // part sans lire la reponse
            ev("client B : requete envoyee puis coupure sans lire la reponse");

            RawClient c = conn();
            c.sendBytes("LOOKUP soc".getBytes(StandardCharsets.UTF_8));   // pas de \n
            c.close();
            ev("client C : ligne incomplete (pas de \\n) puis fermeture");

            conn().close();
            ev("client D : connexion ouverte puis fermee sans rien envoyer");

            Thread.sleep(400);
            String r = ask(conn(), "PING");
            check(r != null && r.startsWith("212"), "le serveur doit toujours repondre");
            check(shared.isAlive(), "le processus serveur doit etre vivant");
            check(!hasStackTrace(shared.output()), "trace d'exception dans le journal du serveur");
        });

        test("R5", "Arret du serveur avec des clients connectes -> les clients sont informes, reconnexion possible", () -> {
            int port = ServerProcess.freePort();
            ServerProcess s = spawn(port, 10, null);
            check(s.waitReady(10000), "serveur non demarre");

            DictionaryClient dc = new DictionaryClient("localhost", port);
            dc.connect();
            Response ok = dc.lookup("socket");
            ev("avant l'arret : lookup(socket) -> " + ok.getStatus());
            RawClient r1 = conn(port), r2 = conn(port);
            check(ask(r1, "PING").startsWith("212"), "r1 PING");
            check(ask(r2, "PING").startsWith("212"), "r2 PING");

            ev("--- arret du serveur (" + (WINDOWS ? "TerminateProcess" : "SIGTERM -> shutdown hook") + ") ---");
            boolean logsKept = s.stop();
            for (String l : s.lines()) ev("serveur : " + TestLog.vis(l));

            String e1 = r1.describeEnd(8000), e2 = r2.describeEnd(8000);
            ev("client brut 1 : " + e1);
            ev("client brut 2 : " + e2);
            check(RawClient.isClosedState(e1) && RawClient.isClosedState(e2),
                    "les clients doivent voir la connexion se fermer, pas rester bloques");

            try {
                dc.lookup("serveur");
                check(false, "lookup() aurait du echouer apres l'arret du serveur");
            } catch (ClientException e) {
                ev("DictionaryClient : " + e.getMessage());
                check(e.getMessage().contains("closed") || e.getMessage().contains("lost"),
                        "message 'Server closed the connection' ou 'Connection lost' attendu");
            }
            check(!dc.isConnected(), "le client doit savoir qu'il est deconnecte");
            if (!WINDOWS && logsKept) {
                check(s.output().contains("Arr\u00eat du serveur") && s.output().contains("Serveur arr\u00eat\u00e9"),
                        "arret propre attendu dans le journal du serveur");
            }

            ServerProcess again = spawn(port, 10, null);
            check(again.waitReady(10000), "le serveur doit pouvoir redemarrer sur le meme port");
            dc.reconnect();
            Response back = dc.lookup("socket");
            ev("apres redemarrage + reconnect() : lookup(socket) -> " + back.getStatus());
            check(back.isOk(), "le client doit fonctionner apres reconnexion");
            dc.close();
        });

        test("R6", "Serveur qui ne repond pas -> le client abandonne apres ~5 s (pas de blocage infini)", () -> {
            final ServerSocket mute = new ServerSocket(0);
            toClose.add(mute);
            Thread t = new Thread(new Runnable() {
                @Override public void run() {
                    try (Socket s = mute.accept()) { Thread.sleep(12000); } catch (Exception ignored) { }
                }
            });
            t.setDaemon(true);
            t.start();

            DictionaryClient c = new DictionaryClient("localhost", mute.getLocalPort());
            c.connect();
            long t0 = System.nanoTime();
            try {
                c.lookup("socket");
                check(false, "lookup() aurait du echouer par timeout");
            } catch (ClientException e) {
                long ms = (System.nanoTime() - t0) / 1000000;
                ev("ClientException apres " + ms + " ms : " + e.getMessage());
                check(e.getMessage().contains("did not answer in time"), "message 'did not answer in time' attendu");
                check(ms >= 4500 && ms <= 9000, "delai attendu ~5000 ms, obtenu " + ms);
            }
            c.close();
        });

        test("R7", "Reponse tardive apres un timeout -> la requete suivante ne doit pas recevoir l'ancienne reponse", () -> {
            final ServerSocket slow = new ServerSocket(0);
            toClose.add(slow);
            Thread t = new Thread(new Runnable() {
                @Override public void run() {
                    try (Socket s = slow.accept();
                         BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                         PrintWriter out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true)) {
                        in.readLine();                       // requete 1
                        Thread.sleep(6500);                  // plus lent que le delai du client (5 s)
                        out.println("200 premier : reponse-1");
                        in.readLine();                       // requete 2
                        out.println("200 second : reponse-2");
                        Thread.sleep(500);
                    } catch (Exception ignored) { }
                }
            });
            t.setDaemon(true);
            t.start();

            DictionaryClient c = new DictionaryClient("localhost", slow.getLocalPort());
            c.connect();
            try {
                c.lookup("premier");
                check(false, "le 1er lookup aurait du expirer");
            } catch (ClientException e) {
                ev("requete 1 : " + e.getMessage());
            }
            ev("apres le timeout, isConnected() = " + c.isConnected());
            check(!c.isConnected(), "apres un timeout, le client doit fermer la connexion (sinon la reponse tardive "
                    + "sera lue comme reponse a la requete suivante)");
            try {
                Response r2 = c.lookup("second");
                ev("requete 2 : lookup(second) -> " + r2);
                check(r2.getContent().contains("reponse-2"),
                        "DESYNCHRONISATION : la reponse a 'second' est l'ancienne reponse de 'premier' ("
                                + r2.getContent() + "). Apres un timeout, Connection devrait fermer la connexion (cleanup()).");
            } catch (ClientException e) {
                ev("requete 2 : ClientException " + e.getMessage() + " (acceptable : le client a ferme la connexion)");
            }
            c.close();
        });

        if (full) {
            test("R8", "Client inactif 60 s -> le serveur ferme la connexion sans message et libere le thread", () -> {
                RawClient idle = new RawClient("localhost", shared.port, 80000);
                toClose.add(idle);
                long t0 = System.nanoTime();
                String end = idle.describeEnd(80000);
                long s = (System.nanoTime() - t0) / 1000000000L;
                ev("connexion inactive : " + end + " apres " + s + " s");
                check(RawClient.isClosedState(end), "le serveur devait fermer la connexion inactive");
                check(s >= 55 && s <= 70, "fermeture attendue vers 60 s, obtenue apres " + s + " s");
                check(shared.waitForLine("inactif trop longtemps", 3000), "message d'inactivite attendu dans le journal serveur");
                check(ask(conn(), "PING").startsWith("212"), "le serveur doit rester disponible");
            });
        } else {
            skipped++;
            summary.add("[SKIP] R8   Client inactif 60 s (lancer avec --full)");
            TestLog.println("[SKIP] R8   Client inactif 60 s (lancer avec --full pour l'executer, ~65 s)");
        }
    }

    // =====================================================================================
    //  P : protocole et saisies
    // =====================================================================================
    private static void protocolTests() {
        test("P1", "Ligne vide / espaces seuls -> 400, la connexion reste ouverte", () -> {
            RawClient c = conn();
            expect(ask(c, ""), "400");
            expect(ask(c, "     "), "400");
            expect(ask(c, "PING"), "212");
        });

        test("P2", "Saisie vide cote client -> refusee localement, rien n'est envoye", () -> {
            DictionaryClient dc = new DictionaryClient("localhost", shared.port);
            dc.connect();
            for (String bad : new String[] { "", "   ", "a\tb", "a\nb" }) {
                try {
                    dc.lookup(bad);
                    check(false, "lookup(" + TestLog.vis(bad) + ") aurait du etre refuse");
                } catch (ClientException e) {
                    ev("lookup(" + TestLog.vis(bad) + ") -> " + e.getMessage());
                }
            }
            check(dc.isConnected(), "la connexion doit rester ouverte");
            check(dc.lookup("socket").isOk(), "le client doit rester utilisable");
            dc.close();
        });

        test("P3", "Argument manquant ou en trop -> 400", () -> {
            RawClient c = conn();
            expect(ask(c, "LOOKUP"), "400");
            expect(ask(c, "SUGGEST"), "400");
            expect(ask(c, "HELP extra"), "400");
            expect(ask(c, "PING x"), "400");
            expect(ask(c, "QUIT now"), "400");
            expect(ask(c, "PING"), "212");
        });

        test("P4", "Commande inconnue (dont une requete HTTP) -> 401, la connexion reste ouverte", () -> {
            RawClient c = conn();
            expect(ask(c, "DANCE now"), "401");
            expect(ask(c, "GET / HTTP/1.1"), "401");
            expect(ask(c, "PING"), "212");
        });

        test("P5", "Limite du mot : 100 caracteres accepte, 101 refuse", () -> {
            RawClient c = conn();
            expect(ask(c, "LOOKUP " + rep('a', 100)), "404");
            String r = ask(c, "LOOKUP " + rep('a', 101));
            expect(r, "400");
            check(r.contains("trop long"), "message 'Mot trop long' attendu");
        });

        test("P6", "Limite de la ligne : 512 caracteres traites, 513 refuses", () -> {
            RawClient c = conn();
            String at = ask(c, "LOOKUP " + rep('a', 505));                  // ligne de 512 car.
            expect(at, "400");
            check(at.contains("Mot trop long"), "512 : la ligne passe, c'est le mot qui est trop long");
            String over = ask(c, "LOOKUP " + rep('a', 506));                // ligne de 513 car.
            expect(over, "400");
            check(over.contains("Ligne trop longue"), "513 : 'Ligne trop longue' attendu");
            expect(ask(c, "PING"), "212");
        });

        test("P7", "Ligne geante (2 millions de caracteres) -> 400, le serveur survit", () -> {
            RawClient c = new RawClient("localhost", shared.port, 20000);
            toClose.add(c);
            String r = ask(c, "LOOKUP " + rep('x', 2000000));
            expect(r, "400");
            check(r.contains("Ligne trop longue"), "'Ligne trop longue' attendu");
            expect(ask(c, "PING"), "212");
        });

        test("P8", "Caracteres de controle (tabulation, NUL, sequence ANSI) -> 400", () -> {
            RawClient c = conn();
            expect(ask(c, "LOOKUP soc\tket"), "400");
            expect(ask(c, "LOOKUP a\u0000b"), "400");
            expect(ask(c, "LOOKUP \u001b[31mrouge"), "400");
            expect(ask(c, "PING"), "212");
        });

        test("P9", "Insensible a la casse (mot et commande)", () -> {
            RawClient c = conn();
            String a = ask(c, "LOOKUP socket");
            expect(a, "200");
            check(a.equals(ask(c, "LOOKUP SOCKET")), "SOCKET doit donner la meme reponse");
            check(a.equals(ask(c, "LOOKUP SoCkEt")), "SoCkEt doit donner la meme reponse");
            check(a.equals(ask(c, "lookup socket")), "commande en minuscules acceptee");
            expect(ask(c, "ping"), "212");
        });

        test("P10", "Accents, tirets, apostrophes typographiques ignores a la recherche", () -> {
            RawClient c = conn();
            String ref = ask(c, "LOOKUP r\u00e9seau informatique");
            expect(ref, "200 r\u00e9seau informatique : ");
            check(ref.equals(ask(c, "LOOKUP reseau informatique")), "sans accents");
            check(ref.equals(ask(c, "LOOKUP R\u00c9SEAU INFORMATIQUE")), "majuscules accentuees");
            String cs = ask(c, "LOOKUP client-serveur");
            expect(cs, "200");
            check(cs.equals(ask(c, "LOOKUP client serveur")), "tiret = espace");
            expect(ask(c, "LOOKUP pair a pair"), "200");                       // entree : pair-a-pair (avec accent)
            expect(ask(c, "LOOKUP transparence d\u2019acces"), "200");          // apostrophe typographique
        });

        test("P11", "Espaces superflus (debut, fin, entre les mots) ignores", () -> {
            RawClient c = conn();
            String ref = ask(c, "LOOKUP serveur");
            expect(ref, "200");
            check(ref.equals(ask(c, "   lookup     serveur   ")), "espaces autour de la commande et du mot");
            expect(ask(c, "LOOKUP    r\u00e9seau      informatique"), "200");
        });

        test("P12", "Mot inconnu -> 404 avec suggestions (distance de Levenshtein)", () -> {
            RawClient c = conn();
            String r = ask(c, "LOOKUP protocol");
            expect(r, "404");
            check(r.contains("\t") && r.contains("protocole"), "'protocole' doit etre suggere apres la tabulation");
            expect(ask(c, "LOOKUP blockchain"), "404");
            expect(ask(c, "LOOKUP xyzxyz"), "404");
        });

        test("P13", "SUGGEST -> 210 et liste de mots proches", () -> {
            RawClient c = conn();
            String r = ask(c, "SUGGEST protocl");
            expect(r, "210");
            check(r.contains("protocole"), "'protocole' attendu");
            String exact = ask(c, "SUGGEST socket");
            expect(exact, "210");
            check(exact.contains("socket"), "un mot exact se suggere lui-meme");
        });

        test("P14", "HELP -> 211, PING -> 212", () -> {
            RawClient c = conn();
            expect(ask(c, "HELP"), "211");
            expect(ask(c, "PING"), "212 PONG");
        });

        test("P15", "QUIT -> 221 puis le serveur ferme la connexion et libere le thread", () -> {
            RawClient c = conn();
            expect(ask(c, "QUIT"), "221");
            String end = c.describeEnd(3000);
            ev("apres QUIT : " + end);
            check(RawClient.isClosedState(end), "le serveur doit fermer la connexion apres QUIT");
            check(shared.waitForLine("d\u00e9connect\u00e9", 3000), "deconnexion attendue dans le journal du serveur");
        });

        test("P16", "Unicode (arabe, japonais, emoji) -> 404 sans plantage ; accents corrects dans les definitions", () -> {
            RawClient c = conn();
            String arabic = "\u0634\u0628\u0643\u0629";
            String r = ask(c, "LOOKUP " + arabic);
            expect(r, "404");
            check(r.contains(arabic), "le mot arabe doit revenir intact (aller-retour UTF-8)");
            expect(ask(c, "LOOKUP \u65e5\u672c\u8a9e"), "404");
            expect(ask(c, "LOOKUP \uD83D\uDE42"), "404");
            String def = ask(c, "LOOKUP r\u00e9seau informatique");
            check(def.contains("d'\u00e9quipements reli\u00e9s") && !def.contains("\u00c3") && !def.contains("\uFFFD"),
                    "accents de la definition alteres (probleme d'encodage)");
            expect(ask(c, "PING"), "212");
        });

        test("P17", "Octets UTF-8 invalides -> reponse correcte, pas de plantage", () -> {
            RawClient c = conn();
            byte[] head = "LOOKUP ".getBytes(StandardCharsets.UTF_8);
            byte[] data = new byte[head.length + 3];
            System.arraycopy(head, 0, data, 0, head.length);
            data[head.length] = (byte) 0xFF;
            data[head.length + 1] = (byte) 0xFE;
            data[head.length + 2] = '\n';
            c.sendBytes(data);
            String r = c.readLine();
            ev("> LOOKUP <0xFF><0xFE>");
            ev("< " + TestLog.vis(r));
            check(r != null && r.matches("^[0-9]{3}.*"), "une reponse au format du protocole etait attendue");
            expect(ask(c, "PING"), "212");
        });

        test("P18", "Fins de ligne Windows (\\r\\n) acceptees", () -> {
            RawClient c = conn();
            c.sendBytes("PING\r\n".getBytes(StandardCharsets.UTF_8));
            String r1 = c.readLine();
            ev("> PING<CR><LF>");
            ev("< " + TestLog.vis(r1));
            check(r1 != null && r1.startsWith("212"), "PING\\r\\n doit donner 212");
            c.sendBytes("LOOKUP socket\r\n".getBytes(StandardCharsets.UTF_8));
            String r2 = c.readLine();
            ev("> LOOKUP socket<CR><LF>");
            ev("< " + TestLog.vis(r2));
            check(r2 != null && r2.startsWith("200"), "LOOKUP socket\\r\\n doit donner 200");
        });

        test("P19", "Requetes enchainees dans un seul envoi -> reponses dans le bon ordre", () -> {
            RawClient c = conn();
            c.sendBytes("PING\nLOOKUP socket\nHELP\nPING\n".getBytes(StandardCharsets.UTF_8));
            ev("> PING / LOOKUP socket / HELP / PING  (en un seul envoi)");
            String[] expected = { "212", "200", "211", "212" };
            for (String code : expected) {
                String r = c.readLine();
                ev("< " + TestLog.vis(r));
                check(r != null && r.startsWith(code), "reponse " + code + " attendue, obtenu " + TestLog.vis(r));
            }
        });

        test("P20", "Vocabulaire general d'informatique (pas seulement reseau) + homonymes distincts", () -> {
            RawClient c = conn();
            expect(ask(c, "LOOKUP algorithme"), "200 algorithme : ");
            expect(ask(c, "LOOKUP R\u00c9CURSIVIT\u00c9"), "200 r\u00e9cursivit\u00e9 : ");
            expect(ask(c, "LOOKUP compilateur"), "200 compilateur : ");
            expect(ask(c, "LOOKUP table de hachage"), "200 table de hachage : ");
            String kernel = ask(c, "LOOKUP noyau");
            String osKernel = ask(c, "LOOKUP noyau du systeme");
            expect(kernel, "200 noyau : ");
            expect(osKernel, "200 noyau du syst\u00e8me : ");
            check(!kernel.equals(osKernel), "'noyau' (convolution) et 'noyau du systeme' doivent avoir des definitions differentes");
            String sugg = ask(c, "SUGGEST compil");
            expect(sugg, "210");
            check(sugg.contains("compilateur"), "'compilateur' doit etre suggere pour 'compil'");
        });
    }

    // =====================================================================================
    //  Mecanique de test
    // =====================================================================================
    private static void test(String id, String title, Body body) {
        evidence = new StringBuilder();
        long t0 = System.nanoTime();
        String error = null;
        try {
            body.run();
        } catch (AssertionError e) {
            error = e.getMessage();
        } catch (Throwable e) {
            error = e.getClass().getSimpleName() + " : " + e.getMessage();
        } finally {
            cleanup();
        }
        long ms = (System.nanoTime() - t0) / 1000000;
        String status = error == null ? "PASS" : "FAIL";
        if (error == null) passed++; else failed++;
        String line = String.format("[%s] %-4s %s  (%d ms)", status, id, title, ms);
        TestLog.println(line);
        TestLog.print(evidence);
        if (error != null) TestLog.println("         !! " + error);
        summary.add(String.format("[%s] %-4s %s", status, id, title));
    }

    private static void cleanup() {
        for (Closeable c : toClose) { try { c.close(); } catch (IOException ignored) { } }
        toClose.clear();
        for (ServerProcess p : toKill) p.kill();
        toKill.clear();
    }

    private static void expectStartupFailure(String fragment, String... args) throws Exception {
        ServerProcess p = spawnArgs(args);
        Integer code = p.waitExit(10000);
        ev("arguments : " + Arrays.toString(args));
        for (String l : p.lines()) ev("serveur : " + TestLog.vis(l));
        check(code != null, "le serveur est reste en marche alors qu'il aurait du s'arreter");
        ev("code de sortie : " + code);
        check(code == 1, "code de sortie 1 attendu, obtenu " + code);
        check(p.output().contains(fragment), "message attendu : << " + fragment + " >>");
        check(!hasStackTrace(p.output()), "une trace d'exception brute est affichee a l'utilisateur");
    }

    private static ServerProcess spawn(int port, int pool, String dict) throws IOException {
        ServerProcess p = ServerProcess.launch(port, pool, dict);
        toKill.add(p);
        return p;
    }

    private static ServerProcess spawnArgs(String... args) throws IOException {
        ServerProcess p = ServerProcess.launchArgs(args);
        toKill.add(p);
        return p;
    }

    private static RawClient conn() throws IOException { return conn(shared.port); }

    private static RawClient conn(int port) throws IOException {
        RawClient c = new RawClient("localhost", port, 5000);
        toClose.add(c);
        return c;
    }

    /** Envoie une ligne, lit la reponse, et garde la trace de l'echange pour le rapport. */
    private static String ask(RawClient c, String line) throws IOException {
        c.send(line);
        String reply = c.readLine();
        ev("> " + TestLog.vis(line));
        ev("< " + TestLog.vis(reply));
        return reply;
    }

    private static void expect(String reply, String prefix) {
        check(reply != null && reply.startsWith(prefix),
                "reponse commencant par << " + prefix + " >> attendue, obtenu << " + TestLog.vis(reply) + " >>");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void ev(String s) {
        evidence.append("         ").append(s).append('\n');
    }

    private static String port() throws IOException { return String.valueOf(ServerProcess.freePort()); }

    private static boolean hasStackTrace(String output) {
        return output.contains("Exception in thread") || output.contains("\tat ");
    }

    private static String rep(char c, int n) {
        char[] a = new char[n];
        Arrays.fill(a, c);
        return new String(a);
    }

    private static int parseFirstInt(String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(s);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }
}
