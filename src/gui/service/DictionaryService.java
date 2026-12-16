package gui.service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;

import client.Connection.ClientException;
import client.Connection.Response;
import client.DictionaryClient;

/**
 * Bridge between the Swing UI and the socket client (client.DictionaryClient, protocol DRP v1).
 *
 * Threading model:
 *  - every network call runs on ONE background thread ("dictionary-network"), so requests never
 *    overlap on the socket and the Event Dispatch Thread never blocks;
 *  - results and state changes are handed back to the EDT with SwingUtilities.invokeLater.
 *
 * Connection management:
 *  - connects at start-up, retries quietly every few seconds while the server is unreachable;
 *  - sends PING when idle, which keeps the connection open past the server's 60 s inactivity
 *    timeout and detects a server that went away;
 *  - if a request fails because the connection was lost, reconnects once and replays it.
 */
public final class DictionaryService {

    public interface StateListener {
        void stateChanged(ConnectionState state, String detail);
    }

    private static final long TICK_SECONDS = 5;
    private static final long KEEPALIVE_MS = 20_000;

    private final ScheduledExecutorService net = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "dictionary-network");
        t.setDaemon(true);
        return t;
    });
    private final List<StateListener> listeners = new CopyOnWriteArrayList<>();

    private volatile String host;
    private volatile int port;
    private volatile ConnectionState state = ConnectionState.CONNECTING;
    private volatile String detail = "";

    // only touched from the network thread
    private DictionaryClient client;
    private long lastExchange;

    public DictionaryService(String host, int port) {
        this.host = host;
        this.port = port;
    }

    // ------------------------------------------------------------------ public API (any thread)

    public void start() {
        net.execute(this::connectNow);
        net.scheduleWithFixedDelay(this::tick, TICK_SECONDS, TICK_SECONDS, TimeUnit.SECONDS);
    }

    public String host()            { return host; }
    public int port()               { return port; }
    public String address()         { return host + ":" + port; }
    public ConnectionState state()  { return state; }
    public String detail()          { return detail; }

    /** Listener called on the EDT, immediately with the current state, then on every change. */
    public void addStateListener(StateListener l) {
        listeners.add(l);
        final ConnectionState s = state;
        final String d = detail;
        SwingUtilities.invokeLater(() -> l.stateChanged(s, d));
    }

    /** Looks a word up in the background; the callback runs on the EDT. */
    public void lookup(String query, Consumer<LookupOutcome> callback) {
        net.execute(() -> {
            LookupOutcome outcome = doLookup(query);
            SwingUtilities.invokeLater(() -> callback.accept(outcome));
        });
    }

    /** User-requested reconnection ("Try again"). */
    public void reconnect() {
        net.execute(() -> {
            closeClient();
            connectNow();
        });
    }

    /** Switches to another server. */
    public void setServer(String newHost, int newPort) {
        net.execute(() -> {
            closeClient();
            host = newHost;
            port = newPort;
            connectNow();
        });
    }

    /** Closes the connection (sends QUIT) and stops the network thread. */
    public void shutdown() {
        net.execute(this::closeClient);
        net.shutdown();
        try {
            net.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ------------------------------------------------------------------ network thread

    private boolean connected() {
        return client != null && client.isConnected();
    }

    /** Opens the connection, reporting CONNECTING then CONNECTED / OFFLINE. */
    private void connectNow() {
        setState(ConnectionState.CONNECTING, "");
        tryConnect();
    }

    private boolean tryConnect() {
        try {
            if (client == null) client = new DictionaryClient(host, port);
            client.connect();
            lastExchange = System.currentTimeMillis();
            setState(ConnectionState.CONNECTED, "");
            return true;
        } catch (ClientException e) {
            closeClient();
            setState(ConnectionState.OFFLINE, e.getMessage());
            return false;
        }
    }

    /** Periodic task: background reconnection, or keep-alive PING. */
    private void tick() {
        if (!connected()) {
            tryConnect();            // quiet: no CONNECTING flash every 5 s
            return;
        }
        if (System.currentTimeMillis() - lastExchange < KEEPALIVE_MS) return;
        try {
            client.ping();
            lastExchange = System.currentTimeMillis();
        } catch (ClientException e) {
            closeClient();
            setState(ConnectionState.ERROR, e.getMessage());
            tryConnect();            // server restarted? come back at once
        }
    }

    private LookupOutcome doLookup(String query) {
        if (!connected()) {
            setState(ConnectionState.CONNECTING, "");
            if (!tryConnect()) return LookupOutcome.networkError(query, detail);
        }
        long start = System.nanoTime();
        Response r;
        try {
            r = client.lookup(query);
        } catch (ClientException first) {
            // connection lost (server restarted, idle timeout...): reconnect once and replay
            closeClient();
            if (!tryConnect()) return LookupOutcome.networkError(query, first.getMessage());
            try {
                start = System.nanoTime();
                r = client.lookup(query);
            } catch (ClientException second) {
                closeClient();
                setState(ConnectionState.ERROR, second.getMessage());
                return LookupOutcome.networkError(query, second.getMessage());
            }
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        lastExchange = System.currentTimeMillis();
        if (state != ConnectionState.CONNECTED) setState(ConnectionState.CONNECTED, "");

        switch (r.getStatus()) {
            case OK: {
                // "200 <word> : <definition>"
                String content = r.getContent();
                int sep = content.indexOf(" : ");
                String word = sep > 0 ? content.substring(0, sep) : query;
                String definition = sep > 0 ? content.substring(sep + 3) : content;
                return LookupOutcome.found(query, word, definition, ms);
            }
            case NOT_FOUND:
                return LookupOutcome.notFound(query, r.getContent(), r.getSuggestions(), ms);
            default:
                return LookupOutcome.rejected(query, stripCode(r.getContent()), ms);
        }
    }

    /** "400 Mot trop long" -> "Mot trop long". */
    private static String stripCode(String s) {
        return s.matches("^\\d{3} .*") ? s.substring(4) : s;
    }

    private void closeClient() {
        if (client != null) {
            client.close();
            client = null;
        }
    }

    private void setState(ConnectionState s, String d) {
        state = s;
        detail = d == null ? "" : d;
        final String dd = detail;
        SwingUtilities.invokeLater(() -> {
            for (StateListener l : listeners) l.stateChanged(s, dd);
        });
    }
}
