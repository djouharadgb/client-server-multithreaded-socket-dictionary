package gui.service;

/** What the status indicator shows. */
public enum ConnectionState {
    /** First connection or user-requested reconnection in progress. */
    CONNECTING,
    /** Socket open, last exchange succeeded. */
    CONNECTED,
    /** Server unreachable (not started, wrong address...). Retried in the background. */
    OFFLINE,
    /** The connection broke during an exchange (server stopped, timeout, invalid answer). */
    ERROR
}
