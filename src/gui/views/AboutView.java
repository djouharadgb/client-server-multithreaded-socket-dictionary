package gui.views;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;

import gui.components.Column;
import gui.components.HeightForWidth;
import gui.components.ScrollColumn;
import gui.components.StatusBadge;
import gui.components.TextBlock;
import gui.service.ConnectionState;
import gui.service.DictionaryService;
import gui.theme.Theme;

/** Project information: what the app does, how a search travels, technical details. */
public class AboutView extends JPanel {

    private final TextBlock liveStatus = new TextBlock("", Theme.sans(14.5f), Theme.INK_SOFT);

    public AboutView(DictionaryService service) {
        super(new BorderLayout());
        setBackground(Theme.BG);

        ScrollColumn col = new ScrollColumn();
        col.maxWidth(Theme.CONTENT_WIDTH).centered(true);
        col.setBorder(BorderFactory.createEmptyBorder(44, 56, 56, 56));

        col.add(new TextBlock("ABOUT", Theme.label(11.5f), Theme.ACCENT), 0);
        col.add(new TextBlock("Dictionnaire", Theme.serif(40f), Theme.INK).lineHeight(1.15f), 10);
        col.add(new TextBlock("A remote computer science dictionary, built for the network programming course. You type a word, "
                + "the client sends it to a server through a TCP socket, and the server answers with the "
                + "definition it finds in its dictionary file.", Theme.sans(17f), Theme.INK_SOFT)
                .lineHeight(1.6f).measure(600), 14);

        col.add(section("HOW A SEARCH TRAVELS"), 40);
        String[] steps = {
            "You open the desktop client and type a word.",
            "The client sends LOOKUP <word> as one line of text through its socket.",
            "On the server, a thread from the pool reads the request.",
            "The server looks the word up in the dictionary loaded from its file.",
            "It sends back one line: the definition, or “not found” with close words.",
            "The client shows the answer, and keeps the connection open for the next word."
        };
        for (int i = 0; i < steps.length; i++) col.add(new Step(i + 1, steps[i]), i == 0 ? 16 : 12);

        col.add(section("UNDER THE HOOD"), 40);
        col.add(new Def("Protocol", "DRP v1: one UTF-8 text line per request and per response, over TCP."), 14);
        col.add(new Def("Requests", "LOOKUP <word>  ·  SUGGEST <word>  ·  PING  ·  HELP  ·  QUIT"), 12);
        col.add(new Def("Responses", "200 definition  ·  404 not found, with suggestions  ·  "
                + "4xx invalid request  ·  500 server error"), 12);
        col.add(new Def("Server", "Multithreaded: each client is served by a thread of a fixed pool. The "
                + "dictionary file is loaded once and shared read-only between threads."), 12);
        col.add(new Def("This client", "Java Swing. Network calls run on a dedicated background thread so "
                + "the window never freezes. A PING every 20 s keeps the connection alive, and a lost "
                + "connection is reopened automatically."), 12);
        col.add(new Def("Connected to", liveStatus), 12);

        col.add(section("KEYBOARD"), 40);
        String mod = System.getProperty("os.name", "").toLowerCase().contains("mac") ? "Cmd" : "Ctrl";
        col.add(new Def("Enter", "Look up the word"), 14);
        col.add(new Def("Esc", "Clear the field, press again to go back to the start"), 10);
        col.add(new Def(mod + " + K", "Jump to the search field from anywhere"), 10);
        col.add(new Def(mod + " + 1 / 2 / 3", "Dictionary, History, About"), 10);

        col.add(new TextBlock("Version 1.0  ·  Programmation réseau", Theme.sans(12.5f), Theme.FAINT), 44);

        add(ScrollColumn.wrap(col), BorderLayout.CENTER);

        service.addStateListener((state, detail) -> {
            liveStatus.setText(service.address() + "  ·  " + StatusBadge.label(state)
                    + (state == ConnectionState.CONNECTED || detail.isEmpty() ? "" : "  (" + detail + ")"));
            liveStatus.setForeground(state == ConnectionState.CONNECTED ? Theme.SUCCESS : Theme.INK_SOFT);
            col.revalidate();
        });
    }

    private static JComponent section(String title) {
        return new TextBlock(title, Theme.label(11f), Theme.MUTED);
    }

    /** Numbered step: serif numeral in the accent colour, then the text. */
    private static final class Step extends JComponent implements HeightForWidth {
        private final int n;
        private final TextBlock text;

        Step(int n, String s) {
            this.n = n;
            this.text = new TextBlock(s, Theme.sans(15.5f), Theme.INK_SOFT).lineHeight(1.5f);
            setLayout(null);
            add(text);
        }

        @Override public int heightForWidth(int w) { return text.heightForWidth(w - 40); }
        @Override public Dimension getPreferredSize() { return new Dimension(400, heightForWidth(getWidth() > 0 ? getWidth() : 400)); }
        @Override public void doLayout() { text.setBounds(40, 0, getWidth() - 40, text.heightForWidth(getWidth() - 40)); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g.create());
            g2.setFont(Theme.serif(19f));
            g2.setColor(Theme.ACCENT);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(String.valueOf(n), 6, 15.5f * 1.5f / 2 + (fm.getAscent() - fm.getDescent()) / 2f);
            g2.dispose();
        }
    }

    /** Term on the left, description on the right. */
    private static final class Def extends JComponent implements HeightForWidth {
        private static final int TERM_W = 150;
        private final TextBlock term;
        private final TextBlock desc;

        Def(String term, String desc) {
            this(term, new TextBlock(desc, Theme.sans(14.5f), Theme.INK_SOFT));
        }

        Def(String term, TextBlock desc) {
            this.term = new TextBlock(term, Theme.sansStrong(14.5f), Theme.INK).lineHeight(1.5f);
            this.desc = desc.lineHeight(1.5f);
            setLayout(null);
            add(this.term);
            add(this.desc);
        }

        @Override
        public int heightForWidth(int w) {
            return Math.max(term.heightForWidth(TERM_W), desc.heightForWidth(w - TERM_W));
        }

        @Override public Dimension getPreferredSize() { return new Dimension(400, heightForWidth(getWidth() > 0 ? getWidth() : 400)); }

        @Override
        public void doLayout() {
            term.setBounds(0, 0, TERM_W - 12, term.heightForWidth(TERM_W - 12));
            desc.setBounds(TERM_W, 0, getWidth() - TERM_W, desc.heightForWidth(getWidth() - TERM_W));
        }
    }
}
