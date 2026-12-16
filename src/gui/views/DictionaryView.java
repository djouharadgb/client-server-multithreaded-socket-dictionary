package gui.views;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.datatransfer.StringSelection;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Timer;

import gui.components.Anim;
import gui.components.Button;
import gui.components.Chip;
import gui.components.Column;
import gui.components.FadePanel;
import gui.components.Flow;
import gui.components.IconBadge;
import gui.components.ScrollColumn;
import gui.components.SearchField;
import gui.components.Spinner;
import gui.components.TextBlock;
import gui.service.DictionaryService;
import gui.service.HistoryStore;
import gui.service.LookupOutcome;
import gui.theme.Icons;
import gui.theme.Theme;

/**
 * The main screen. Two layouts blended by one progress value:
 *  - home (0): welcome heading, the search field in the middle, a few words to try;
 *  - results (1): the search field glides to the top and the answer appears below it.
 *
 * States of the answer area: loading, entry found, not found, server unreachable,
 * request refused by the server. An empty search shakes the field with a short hint.
 */
public class DictionaryView extends JPanel {

    private static final String[] EXAMPLES = { "algorithme", "socket", "récursivité", "thread", "compilateur" };
    private static final int LOADING_DELAY_MS = 160;    // no spinner flash for instant answers

    private final DictionaryService service;
    private final HistoryStore history;
    private final Shell shell;

    private final FadePanel hero = new FadePanel();
    private final SearchField search = new SearchField();
    private final TextBlock message = new TextBlock("", Theme.sans(13.5f), Theme.WARNING);
    private final FadePanel examples = new FadePanel();
    private final FadePanel answer = new FadePanel();
    private final ScrollColumn answerColumn = new ScrollColumn();
    private final JScrollPane answerScroll;

    private float mode;               // 0 = home, 1 = results
    private Anim modeAnim;
    private int requestId;
    private boolean busy;
    private Timer loadingTimer;
    private final Timer messageTimer;

    /** What the view needs from the window around it. */
    public interface Shell {
        void toast(String text);
        void openServerSettings();
    }

    public DictionaryView(DictionaryService service, HistoryStore history, Shell shell) {
        super(null);
        this.service = service;
        this.history = history;
        this.shell = shell;
        setOpaque(true);
        setBackground(Theme.BG);

        // ---- welcome block
        Column heroCol = new Column();
        heroCol.add(new TextBlock("REMOTE DICTIONARY", Theme.label(11.5f), Theme.ACCENT), 0);
        heroCol.add(new TextBlock("Find the right word.", Theme.serif(44f), Theme.INK).lineHeight(1.15f), 12);
        heroCol.add(new TextBlock("Type a word and the dictionary server sends back its definition, "
                + "read straight from its word list.", Theme.sans(17f), Theme.MUTED).lineHeight(1.5f).measure(520), 12);
        hero.show(heroCol, false);

        // ---- words to try
        Flow tryRow = new Flow(8, 8);
        javax.swing.JLabel tryLabel = new javax.swing.JLabel("Try");
        tryLabel.setFont(Theme.sans(14f));
        tryLabel.setForeground(Theme.MUTED);
        tryLabel.setPreferredSize(new Dimension(32, 34));
        tryRow.add(tryLabel);
        for (String w : EXAMPLES) tryRow.add(new Chip(w, () -> search(w)));
        examples.show(tryRow, false);

        search.setPlaceholder("Search a word, e.g. socket…");
        search.onSubmit(() -> search(search.getText()));
        search.onEscapeWhenEmpty(this::goHome);

        answerColumn.maxWidth(Theme.CONTENT_WIDTH).centered(true);
        answerColumn.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 56, 48, 56));
        answerColumn.add(answer, 0);
        answerScroll = ScrollColumn.wrap(answerColumn);

        messageTimer = new Timer(2600, e -> message.setText(""));
        messageTimer.setRepeats(false);

        add(hero);
        add(search);
        add(message);
        add(examples);
        add(answerScroll);
    }

    // ------------------------------------------------------------------ public API

    /** Looks a word up (from the field, a suggestion, an example or the history). */
    public void search(String raw) {
        String query = clean(raw);
        if (busy) return;                             // one request at a time
        if (query.isEmpty()) {
            search.shake();
            showMessage("Type a word first, then press Enter.");
            search.focusInput();
            return;
        }
        message.setText("");
        search.setText(query);
        setMode(1f);
        busy = true;
        final int id = ++requestId;

        loadingTimer = new Timer(LOADING_DELAY_MS, e -> {
            if (id != requestId || !busy) return;
            search.setLoading(true);
            answer.show(loadingState(query), true);
            refreshAnswer();
        });
        loadingTimer.setRepeats(false);
        loadingTimer.start();

        service.lookup(query, outcome -> {
            if (id != requestId) return;              // the user went elsewhere meanwhile
            busy = false;
            loadingTimer.stop();
            search.setLoading(false);
            render(outcome);
        });
    }

    public void focusSearch() {
        search.focusInput();
    }

    /** Back to the welcome screen (Esc on an empty field, or clicking "Dictionary" again). */
    public void goHome() {
        if (busy) return;
        requestId++;
        search.setText("");
        message.setText("");
        setMode(0f);
        answer.show(null, false);
        refreshAnswer();
        search.focusInput();
    }

    // ------------------------------------------------------------------ states

    private void render(LookupOutcome o) {
        JComponent view;
        switch (o.kind) {
            case FOUND:
                history.add(o.word, true, o.text);
                view = entryState(o);
                break;
            case NOT_FOUND:
                history.add(o.query, false, "");
                view = notFoundState(o);
                break;
            case REJECTED:
                view = rejectedState(o);
                break;
            default:
                view = networkState(o);
                break;
        }
        answer.show(view, true);
        refreshAnswer();
        answerScroll.getVerticalScrollBar().setValue(0);
    }

    private JComponent loadingState(String query) {
        Column col = new Column();
        Flow row = new Flow(14, 0);
        row.add(new Spinner(22));
        row.add(new TextBlock("Looking up “" + query + "”…", Theme.sans(16f), Theme.INK_SOFT));
        col.add(row, 8);
        TextBlock slow = new TextBlock("", Theme.sans(13.5f), Theme.MUTED);
        col.add(slow, 10);
        Timer later = new Timer(2500, e -> {
            slow.setText("The server is taking a little longer than usual…");
            col.refresh();
        });
        later.setRepeats(false);
        later.start();
        return col;
    }

    private JComponent entryState(LookupOutcome o) {
        Column col = new Column();
        col.add(new TextBlock(o.word, Theme.serif(50f), Theme.INK).lineHeight(1.12f), 4);
        col.add(new AccentRule(), 16, false);
        if (!o.word.equalsIgnoreCase(o.query)) {
            col.add(new TextBlock("You searched “" + o.query + "”", Theme.sans(13.5f), Theme.MUTED), 14);
        }
        col.add(new TextBlock("DEFINITION", Theme.label(11f), Theme.MUTED), 28);
        col.add(new TextBlock(o.text, Theme.sans(18.5f), Theme.INK_SOFT).lineHeight(1.65f).measure(600), 10);

        Flow actions = new Flow(6, 6);
        Button copy = new Button("Copy definition", Button.Variant.QUIET).small().icon(Icons.Kind.COPY);
        copy.addActionListener(e -> copy(o.word + " : " + o.text));
        Button another = new Button("Look up another word", Button.Variant.QUIET).small().icon(Icons.Kind.SEARCH);
        another.addActionListener(e -> search.focusInput());
        actions.add(copy);
        actions.add(another);
        col.add(actions, 30);
        col.add(new TextBlock("Served by " + service.address() + " in " + o.millis + " ms",
                Theme.sans(12.5f), Theme.FAINT), 20);
        return col;
    }

    private JComponent notFoundState(LookupOutcome o) {
        Column col = new Column();
        col.add(new IconBadge(Icons.Kind.QUESTION, Theme.WARNING, Theme.WARNING_SOFT, 56), 8, false);
        col.add(new TextBlock("No entry for “" + o.query + "”", Theme.serif(32f), Theme.INK)
                .lineHeight(1.2f), 20);
        String body = o.suggestions.isEmpty()
                ? "This word isn’t in the dictionary. Check the spelling, or try a related term."
                : "This word isn’t in the dictionary. Did you mean one of these?";
        col.add(new TextBlock(body, Theme.sans(16.5f), Theme.INK_SOFT).lineHeight(1.5f).measure(560), 10);
        if (!o.suggestions.isEmpty()) {
            Flow chips = new Flow(8, 8);
            for (String s : o.suggestions) chips.add(new Chip(s, () -> search(s)));
            col.add(chips, 18);
        }
        col.add(new TextBlock("Server reply: " + o.text, Theme.sans(12.5f), Theme.FAINT), 26);
        return col;
    }

    private JComponent networkState(LookupOutcome o) {
        Column col = new Column();
        col.add(new IconBadge(Icons.Kind.PLUG, Theme.ERROR, Theme.ERROR_SOFT, 56), 8, false);
        col.add(new TextBlock("Can’t reach the dictionary server", Theme.serif(32f), Theme.INK)
                .lineHeight(1.2f), 20);
        col.add(new TextBlock("The server at " + service.address() + " isn’t answering. It may not be "
                + "running yet, or the address may be wrong. Your search is kept, so you can try again "
                + "in a moment.", Theme.sans(16.5f), Theme.INK_SOFT).lineHeight(1.5f).measure(580), 10);

        Flow buttons = new Flow(10, 10);
        Button retry = new Button("Try again", Button.Variant.PRIMARY).icon(Icons.Kind.RETRY);
        retry.addActionListener(e -> search(o.query));
        Button settings = new Button("Change server", Button.Variant.SECONDARY).icon(Icons.Kind.SERVER);
        settings.addActionListener(e -> shell.openServerSettings());
        buttons.add(retry);
        buttons.add(settings);
        col.add(buttons, 24);
        if (!o.text.isEmpty()) {
            col.add(new TextBlock("Details: " + o.text, Theme.sans(12.5f), Theme.FAINT), 22);
        }
        return col;
    }

    private JComponent rejectedState(LookupOutcome o) {
        Column col = new Column();
        col.add(new IconBadge(Icons.Kind.INFO, Theme.WARNING, Theme.WARNING_SOFT, 56), 8, false);
        col.add(new TextBlock("The server couldn’t accept this word", Theme.serif(32f), Theme.INK)
                .lineHeight(1.2f), 20);
        col.add(new TextBlock("Try a shorter or simpler word.", Theme.sans(16.5f), Theme.INK_SOFT), 10);
        col.add(new TextBlock("Server reply: " + o.text, Theme.sans(12.5f), Theme.FAINT), 22);
        return col;
    }

    // ------------------------------------------------------------------ helpers

    /** Trims, removes control characters (they are not allowed by the protocol), collapses spaces. */
    private static String clean(String s) {
        if (s == null) return "";
        return s.replaceAll("\\p{Cntrl}", " ").trim().replaceAll("\\s+", " ");
    }

    private void showMessage(String text) {
        message.setText(text);
        messageTimer.restart();
    }

    private void copy(String text) {
        try {
            getToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
            shell.toast("Definition copied");
        } catch (RuntimeException e) {          // no clipboard available
            shell.toast("Could not access the clipboard");
        }
    }

    private void refreshAnswer() {
        answerColumn.revalidate();
        answerColumn.repaint();
    }

    private void setMode(float target) {
        if (mode == target && (modeAnim == null || !modeAnim.isRunning())) return;
        Anim.stop(modeAnim);
        final float from = mode;
        modeAnim = Anim.run(Theme.SLOW + 60, Anim.EASE_IN_OUT, p -> {
            mode = Anim.lerp(from, target, p);
            hero.setAlpha(1 - mode);
            examples.setAlpha(1 - mode);
            doLayout();
            repaint();
        }, null);
    }

    // ------------------------------------------------------------------ layout & painting

    @Override
    public void doLayout() {
        int w = getWidth(), h = getHeight();
        int colW = Math.min(w - 112, Theme.CONTENT_WIDTH);
        int colX = (w - colW) / 2;

        int heroH = hero.heightForWidth(colW);
        int exH = examples.heightForWidth(colW);
        int block = heroH + 34 + 60 + 26 + exH;
        int homeY = Math.max(48, (h - block) / 2 - 24) + heroH + 34;
        int topY = 34;
        int searchY = Math.round(Anim.lerp(homeY, topY, mode));

        hero.setVisible(mode < 0.99f);
        examples.setVisible(mode < 0.99f);
        hero.setBounds(colX, searchY - 34 - heroH - Math.round(mode * 30), colW, heroH);
        search.setBounds(colX - 5, searchY, colW + 10, 60);
        message.setBounds(colX + 22, searchY + 66, colW - 22, 22);
        examples.setBounds(colX + 4, searchY + 60 + 26, colW, exH);

        int answerY = searchY + 60 + 46;
        answerScroll.setBounds(0, answerY, w, Math.max(0, h - answerY));
        answerScroll.setVisible(mode > 0.01f);
        answerScroll.revalidate();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (mode >= 0.99f) return;
        // typographic watermark, only on the welcome screen
        Graphics2D g2 = Theme.smooth(g.create());
        g2.setFont(Theme.serif(300f));
        g2.setColor(Theme.alpha(Theme.WATERMARK, 1 - mode));
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString("Aa", getWidth() - fm.stringWidth("Aa") + 30, getHeight() + 40);
        g2.dispose();
    }

    /** Short indigo rule under the headword. */
    private static final class AccentRule extends JComponent {
        @Override public Dimension getPreferredSize() { return new Dimension(62, 4); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g.create());
            g2.setColor(Theme.ACCENT);
            g2.fill(new RoundRectangle2D.Float(0, 0, 48, 4, 4, 4));
            g2.setColor(new Color(0xF2B45A));
            g2.fill(new RoundRectangle2D.Float(54, 0, 8, 4, 4, 4));
            g2.dispose();
        }
    }
}
