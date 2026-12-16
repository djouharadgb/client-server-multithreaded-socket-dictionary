package gui;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import gui.components.Anim;
import gui.components.FadePanel;
import gui.components.Sidebar;
import gui.components.Toast;
import gui.service.DictionaryService;
import gui.service.HistoryStore;
import gui.service.Settings;
import gui.theme.Icons;
import gui.theme.Theme;
import gui.views.AboutView;
import gui.views.DictionaryView;
import gui.views.HistoryView;
import gui.views.ServerDialog;

/**
 * Content of the window: sidebar on the left, the current page on the right, toasts on top.
 * Pages cross-fade when the user navigates; nothing is rebuilt or reloaded.
 */
public class AppShell extends JLayeredPane implements DictionaryView.Shell {

    public static final int DICTIONARY = 0, HISTORY = 1, ABOUT = 2;

    private final DictionaryService service;
    private final Settings settings;
    private final Sidebar sidebar;
    private final DictionaryView dictionary;
    private final HistoryView history;
    private final AboutView about;
    private final FadePanel page = new FadePanel();
    private final Toast toast = new Toast();
    private int current = -1;

    public AppShell(DictionaryService service, HistoryStore store, Settings settings) {
        this.service = service;
        this.settings = settings;
        setOpaque(true);
        setBackground(Theme.BG);

        dictionary = new DictionaryView(service, store, this);
        history = new HistoryView(store, word -> {
            show(DICTIONARY);
            dictionary.search(word);
        }, () -> {
            show(DICTIONARY);
            dictionary.goHome();
        });
        about = new AboutView(service);

        sidebar = new Sidebar(new String[] { "Dictionary", "History", "About" },
                new Icons.Kind[] { Icons.Kind.BOOK, Icons.Kind.CLOCK, Icons.Kind.INFO },
                this::navigate, this::openServerSettings);

        add(sidebar, JLayeredPane.DEFAULT_LAYER);
        add(page, JLayeredPane.DEFAULT_LAYER);
        add(toast, JLayeredPane.PALETTE_LAYER);

        service.addStateListener((state, detail) -> sidebar.status().setState(state, service.address(), detail));
        installShortcuts();
        show(DICTIONARY);
    }

    // ------------------------------------------------------------------ navigation

    /** Sidebar click: clicking "Dictionary" while on it goes back to the welcome screen. */
    private void navigate(int index) {
        if (index == DICTIONARY && current == DICTIONARY) {
            dictionary.goHome();
            return;
        }
        show(index);
    }

    public void show(int index) {
        if (index == current) return;
        current = index;
        sidebar.select(index);
        Component view = index == DICTIONARY ? dictionary : index == HISTORY ? history : about;
        page.show(view, !Anim.disabled);
        doLayout();
        if (index == DICTIONARY) SwingUtilities.invokeLater(dictionary::focusSearch);
    }

    public DictionaryView dictionary() { return dictionary; }

    private void installShortcuts() {
        boolean mac = System.getProperty("os.name", "").toLowerCase().contains("mac");
        int mod = mac ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_K, mod), "search", () -> { show(DICTIONARY); dictionary.focusSearch(); });
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_L, mod), "search2", () -> { show(DICTIONARY); dictionary.focusSearch(); });
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_1, mod), "page1", () -> show(DICTIONARY));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_2, mod), "page2", () -> show(HISTORY));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_3, mod), "page3", () -> show(ABOUT));
    }

    private void bind(KeyStroke ks, String name, Runnable r) {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(ks, name);
        getActionMap().put(name, new AbstractAction() {
            public void actionPerformed(ActionEvent e) { r.run(); }
        });
    }

    // ------------------------------------------------------------------ DictionaryView.Shell

    @Override
    public void toast(String text) {
        toast.show(text);
        doLayout();
    }

    @Override
    public void openServerSettings() {
        Window w = SwingUtilities.getWindowAncestor(this);
        ServerDialog.open(w, service.host(), service.port(), (host, port) -> {
            settings.setServer(host, port);
            service.setServer(host, port);
            toast("Connecting to " + host + ":" + port + "…");
        });
    }

    // ------------------------------------------------------------------ layout

    @Override
    public Dimension getPreferredSize() { return new Dimension(1100, 740); }

    @Override
    public void doLayout() {
        int w = getWidth(), h = getHeight();
        int sw = Theme.SIDEBAR_WIDTH;
        sidebar.setBounds(0, 0, sw, h);
        page.setBounds(sw, 0, w - sw, h);
        Dimension t = toast.getPreferredSize();
        toast.setBounds(sw + (w - sw - t.width) / 2, h - t.height - 28, t.width, t.height + 10);
    }

    @Override
    protected void paintComponent(java.awt.Graphics g) {
        g.setColor(getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
    }
}
