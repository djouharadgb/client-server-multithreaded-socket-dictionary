package gui.views;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Timer;

import gui.components.Anim;
import gui.components.Button;
import gui.components.Column;
import gui.components.HeightForWidth;
import gui.components.IconBadge;
import gui.components.ScrollColumn;
import gui.components.TextBlock;
import gui.service.HistoryStore;
import gui.theme.Icons;
import gui.theme.Theme;

/** Previously searched words, newest first. Selecting one searches it again. */
public class HistoryView extends JPanel {

    private final HistoryStore store;
    private final Consumer<String> onOpen;
    private final Runnable onStart;
    private final ScrollColumn column = new ScrollColumn();
    private final Button clear = new Button("Clear history", Button.Variant.QUIET).small();
    private final Timer clearReset;
    private boolean confirming;

    public HistoryView(HistoryStore store, Consumer<String> onOpen, Runnable onStart) {
        super(new BorderLayout());
        this.store = store;
        this.onOpen = onOpen;
        this.onStart = onStart;
        setBackground(Theme.BG);

        column.maxWidth(Theme.CONTENT_WIDTH + 60).centered(true);
        column.setBorder(BorderFactory.createEmptyBorder(44, 56, 48, 56));
        add(ScrollColumn.wrap(column), BorderLayout.CENTER);

        // two-step clear: no modal dialog, no accident
        clearReset = new Timer(3500, e -> { confirming = false; clear.setText("Clear history"); });
        clearReset.setRepeats(false);
        clear.addActionListener(e -> {
            if (!confirming) {
                confirming = true;
                clear.setText("Click again to clear");
                clearReset.restart();
            } else {
                confirming = false;
                clearReset.stop();
                clear.setText("Clear history");
                store.clear();
            }
        });

        store.addListener(this::rebuild);
        rebuild();
    }

    private void rebuild() {
        column.removeAll();
        int n = store.entries().size();
        column.setBorder(BorderFactory.createEmptyBorder(n == 0 ? 120 : 44, 56, 48, 56));
        if (n == 0) {
            buildEmpty();
        } else {
            Column titles = new Column();
            titles.add(new TextBlock("History", Theme.serif(38f), Theme.INK).lineHeight(1.15f), 0);
            titles.add(new TextBlock(n + (n == 1 ? " word" : " words") + " looked up, newest first. "
                    + "Select one to read it again.", Theme.sans(15.5f), Theme.MUTED), 8);
            column.add(new Header(titles, clear), 0);
            boolean first = true;
            for (HistoryStore.Entry e : store.entries()) {
                column.add(new Row(e), first ? 26 : 0);
                first = false;
            }
        }
        column.revalidate();
        column.repaint();
    }

    private void buildEmpty() {
        Column empty = new Column().centered(true);
        empty.add(new IconBadge(Icons.Kind.CARDS, Theme.ACCENT, Theme.ACCENT_SOFT, 72), 0, false);
        empty.add(new TextBlock("No words yet", Theme.serif(30f), Theme.INK).center(true), 22);
        empty.add(new TextBlock("Every word you look up is kept here, so you can come back to it in one click.",
                Theme.sans(16f), Theme.MUTED).lineHeight(1.5f).center(true).measure(380), 10);
        Button start = new Button("Look up a word", Button.Variant.PRIMARY).icon(Icons.Kind.SEARCH);
        start.addActionListener(e -> onStart.run());
        empty.add(start, 26, false);
        column.add(empty, 0);
    }

    // ------------------------------------------------------------------ pieces

    /** Title block on the left, "Clear history" on the right. */
    private static final class Header extends JPanel implements HeightForWidth {
        private final Column titles;
        private final Button action;

        Header(Column titles, Button action) {
            super(null);
            setOpaque(false);
            this.titles = titles;
            this.action = action;
            add(titles);
            add(action);
        }

        @Override
        public int heightForWidth(int width) {
            return Math.max(titles.heightForWidth(width - action.getPreferredSize().width - 34),
                    action.getPreferredSize().height);
        }

        @Override
        public void doLayout() {
            Dimension a = action.getPreferredSize();
            int tw = getWidth() - a.width - 16;
            titles.setBounds(18, 0, tw - 18, titles.heightForWidth(tw - 18));
            action.setBounds(getWidth() - a.width, 8, a.width, a.height);
        }
    }

    /** One history entry. */
    private final class Row extends gui.components.Clickable {
        private final HistoryStore.Entry entry;
        private float hover;
        private Anim anim;

        Row(HistoryStore.Entry entry) {
            this.entry = entry;
            setFocusable(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(entry.word);
            setToolTipText("Look up “" + entry.word + "” again");
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { animate(1f); }
                @Override public void mouseExited(MouseEvent e)  { animate(0f); }
                @Override public void mouseClicked(MouseEvent e) { onOpen.accept(entry.word); }
            });
            addKeyListener(new KeyAdapter() {
                @Override public void keyPressed(KeyEvent e) {
                    if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_SPACE) onOpen.accept(entry.word);
                    else if (e.getKeyCode() == KeyEvent.VK_DOWN) transferFocus();
                    else if (e.getKeyCode() == KeyEvent.VK_UP) transferFocusBackward();
                }
            });
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) {
                    animate(1f);
                    scrollRectToVisible(new java.awt.Rectangle(0, 0, getWidth(), getHeight()));
                }
                @Override public void focusLost(FocusEvent e) { animate(0f); }
            });
        }

        private void animate(float target) {
            Anim.stop(anim);
            final float from = hover;
            anim = Anim.run(Theme.FAST, Anim.EASE_OUT, p -> { hover = Anim.lerp(from, target, p); repaint(); }, null);
        }

        @Override
        public Dimension getPreferredSize() { return new Dimension(400, 76); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g.create());
            int w = getWidth(), h = getHeight();
            if (hover > 0) {
                g2.setColor(Theme.alpha(Theme.HOVER, hover));
                g2.fill(new RoundRectangle2D.Float(0, 4, w, h - 8, 14, 14));
            } else {
                g2.setColor(Theme.BORDER);
                g2.setStroke(new BasicStroke(1f));
                g2.draw(new Line2D.Float(16, h - 0.5f, w - 16, h - 0.5f));
            }

            String when = relative(entry.time);
            g2.setFont(Theme.sans(12.5f));
            FontMetrics small = g2.getFontMetrics();
            int whenW = small.stringWidth(when);
            float arrowShift = 6 * hover;

            g2.setFont(Theme.serif(20f));
            g2.setColor(Theme.INK);
            g2.drawString(entry.word, 18, 33);

            int textMax = w - 18 - whenW - 60;
            if (entry.found) {
                g2.setFont(Theme.sans(13.5f));
                g2.setColor(Theme.MUTED);
                g2.drawString(ellipsize(entry.snippet, g2.getFontMetrics(), textMax), 18, 56);
            } else {
                g2.setColor(Theme.WARNING);
                g2.fill(new Ellipse2D.Float(18, 47.5f, 6, 6));
                g2.setFont(Theme.sans(13.5f));
                g2.drawString("Not in the dictionary", 31, 56);
            }

            g2.setFont(Theme.sans(12.5f));
            g2.setColor(Theme.FAINT);
            g2.drawString(when, w - 46 - whenW, 33);
            Icons.paint(g2, Icons.Kind.ARROW, w - 36 + arrowShift - 6, h / 2.0 - 9, 18,
                    Theme.alpha(Theme.ACCENT, hover));
            g2.dispose();
        }
    }

    // ------------------------------------------------------------------ text helpers

    static String ellipsize(String s, FontMetrics fm, int max) {
        if (fm.stringWidth(s) <= max) return s;
        String t = s;
        while (t.length() > 1 && fm.stringWidth(t + "…") > max) t = t.substring(0, t.length() - 1);
        return t.trim() + "…";
    }

    static String relative(long time) {
        long diff = System.currentTimeMillis() - time;
        long min = diff / 60_000;
        if (min < 1) return "Just now";
        if (min < 60) return min + " min ago";
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(time);
        Calendar now = Calendar.getInstance();
        boolean sameDay = then.get(Calendar.YEAR) == now.get(Calendar.YEAR)
                && then.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR);
        String hour = new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(time));
        if (sameDay) return "Today, " + hour;
        now.add(Calendar.DAY_OF_YEAR, -1);
        if (then.get(Calendar.YEAR) == now.get(Calendar.YEAR)
                && then.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)) return "Yesterday, " + hour;
        return new SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(new Date(time));
    }
}
