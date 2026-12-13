package client;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Low-level network layer: socket, streams, send/receive, error handling.
 * One instance = one connection. No static state, no console output.
 *
 * Protocole : DRP v1 (voir protocol/SPEC_PROTOCOLE.md).
 *   request : LOOKUP <mot> | SUGGEST <mot> | HELP | PING | QUIT
 *   response: <code>[ <message>][<TAB><suggestions>]  (200, 210, 404, 400...)
 * Le décodage d'une ligne est délégué à protocol.Response.fromLine (Saloua).
 */
public class Connection implements AutoCloseable {

    private static final int CONNECT_TIMEOUT_MS = 3000;
    private static final int READ_TIMEOUT_MS = 5000;

    private final String host;
    private final int port;
    private Socket socket;
    private BufferedReader in;
    private BufferedWriter out;

    public Connection(String host, int port) {
        this.host = host;
        this.port = port;
    }

    // ---------------------------------------------------------------- connect
    public void connect() throws ClientException {
        close();
        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(READ_TIMEOUT_MS);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        } catch (UnknownHostException e) {
            cleanup();
            throw new ClientException("Unknown host: " + host, e);
        } catch (SocketTimeoutException e) {
            cleanup();
            throw new ClientException("Connection timed out (" + host + ":" + port + ").", e);
        } catch (ConnectException e) {
            cleanup();
            throw new ClientException("Server unreachable on " + host + ":" + port
                    + " (is the server started?).", e);
        } catch (IOException e) {
            cleanup();
            throw new ClientException("Connection error: " + e.getMessage(), e);
        }
    }

    public boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    // ------------------------------------------------------------ send/receive
    /** Sends one request line and returns the parsed server response. */
    public Response request(String line) throws ClientException {
        sendLine(line);
        return Response.parse(readLine());
    }

    public void sendLine(String line) throws ClientException {
        if (!isConnected()) {
            throw new ClientException("Not connected to the server.");
        }
        try {
            out.write(line);
            out.write("\n");
            out.flush();
        } catch (IOException e) {
            cleanup();
            throw new ClientException("Connection lost while sending: " + e.getMessage(), e);
        }
    }

    public String readLine() throws ClientException {
        if (!isConnected()) {
            throw new ClientException("Not connected to the server.");
        }
        try {
            String line = in.readLine();
            if (line == null) {
                cleanup();
                throw new ClientException("Server closed the connection.");
            }
            return line;
        } catch (SocketTimeoutException e) {
            throw new ClientException("Server did not answer in time.", e);
        } catch (IOException e) {
            cleanup();
            throw new ClientException("Connection lost: " + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------------ close
    /** Sends QUIT (best effort) then releases socket and streams. */
    @Override
    public void close() {
        if (isConnected()) {
            try {
                out.write("QUIT\n");
                out.flush();
            } catch (IOException ignored) {
                // server already gone: nothing to do
            }
        }
        cleanup();
    }

    private void cleanup() {
        try { if (in != null) in.close(); } catch (IOException ignored) { }
        try { if (out != null) out.close(); } catch (IOException ignored) { }
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
        in = null;
        out = null;
        socket = null;
    }

    // ======================================================== nested classes

    /** Checked exception wrapping every network / protocol problem. */
    public static class ClientException extends Exception {
        private static final long serialVersionUID = 1L;

        public ClientException(String message) {
            super(message);
        }

        public ClientException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Immutable server answer. */
    public static final class Response {

        public enum Status { OK, SUGGESTIONS, NOT_FOUND, ERROR }

        private final Status status;
        private final String content;
        private final List<String> suggestions;

        public Response(Status status, String content, List<String> suggestions) {
            this.status = status;
            this.content = content;
            this.suggestions = Collections.unmodifiableList(new ArrayList<>(suggestions));
        }

        public Status getStatus() { return status; }
        public String getContent() { return content; }
        public List<String> getSuggestions() { return suggestions; }
        public boolean isOk() { return status == Status.OK; }

        /** Parses one response line (DRP v1) with protocol.Response.fromLine. */
        public static Response parse(String line) throws ClientException {
            protocol.Response r;
            try {
                r = protocol.Response.fromLine(line);
            } catch (protocol.ProtocolException e) {
                throw new ClientException("Invalid server response: " + e.getMessage(), e);
            }
            switch (r.getStatus()) {
                case OK:          return new Response(Status.OK, r.getMessage(), r.getSuggestions());
                case SUGGESTIONS: return new Response(Status.SUGGESTIONS, r.getMessage(), r.getSuggestions());
                case NOT_FOUND:   return new Response(Status.NOT_FOUND, r.getMessage(), r.getSuggestions());
                default:          // 211 HELP, 212 PONG, 221 BYE, 4xx, 500
                    Status st = r.getStatus().code() < 400 ? Status.OK : Status.ERROR;
                    return new Response(st, r.getStatus().code() + " " + r.getMessage(), r.getSuggestions());
            }
        }

        @Override
        public String toString() {
            return status + ": " + content + (suggestions.isEmpty() ? "" : " " + suggestions);
        }
    }
}