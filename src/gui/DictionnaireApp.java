package gui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.UIManager;

import gui.service.DictionaryService;
import gui.service.HistoryStore;
import gui.service.Settings;
import gui.theme.Icons;
import gui.theme.Theme;

/**
 * Desktop client of the remote dictionary.
 *
 *   java -cp out gui.DictionnaireApp [host] [port]
 *
 * Without arguments it reconnects to the last server used (default localhost:5000).
 */
public final class DictionnaireApp {

    private DictionnaireApp() { }

    public static void main(String[] args) {
        // crisp text everywhere, including on Linux where it is off by default
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");

        Settings settings = new Settings(Settings.dataDir());
        String host = settings.host();
        int port = settings.port();
        try {
            if (args.length >= 1) host = args[0];
            if (args.length >= 2) port = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            System.err.println("Invalid port: " + args[1] + "   Usage: java -cp out gui.DictionnaireApp [host] [port]");
            System.exit(2);
        }

        final String h = host;
        final int p = port;
        SwingUtilities.invokeLater(() -> start(settings, h, p));
    }

    private static void start(Settings settings, String host, int port) {
        styleTooltips();
        DictionaryService service = new DictionaryService(host, port);
        HistoryStore history = new HistoryStore(Settings.dataDir());
        AppShell shell = new AppShell(service, history, settings);

        JFrame frame = new JFrame("Dictionnaire");
        frame.setIconImages(Icons.appIcons());
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setContentPane(shell);
        frame.getContentPane().setBackground(Theme.BG);
        frame.setMinimumSize(new Dimension(860, 580));
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) {
                service.shutdown();            // sends QUIT and closes the socket
                System.exit(0);
            }
        });
        frame.setVisible(true);
        service.start();
    }

    private static void styleTooltips() {
        UIManager.put("ToolTip.background", Theme.INK);
        UIManager.put("ToolTip.foreground", Color.WHITE);
        UIManager.put("ToolTip.font", Theme.sans(12.5f));
        UIManager.put("ToolTip.border", BorderFactory.createEmptyBorder(6, 10, 6, 10));
        ToolTipManager.sharedInstance().setInitialDelay(500);
    }
}
