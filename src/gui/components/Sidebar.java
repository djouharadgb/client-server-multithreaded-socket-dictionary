package gui.components;

import java.awt.BasicStroke;
import java.awt.Color;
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
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import javax.swing.JComponent;
import javax.swing.JPanel;

import gui.theme.Icons;
import gui.theme.Theme;

/**
 * Slim navigation column: logo and name, three sections, connection status at the bottom.
 * The active-section highlight slides from one item to the next.
 */
public class Sidebar extends JPanel {

    private static final int ITEM_H = 40;
    private static final int ITEMS_TOP = 104;

    private final List<Item> items = new ArrayList<>();
    private final StatusBadge status;
    private final IntConsumer onSelect;
    private int selected;
    private float highlightY = ITEMS_TOP;
    private Anim slide;

    public Sidebar(String[] labels, Icons.Kind[] icons, IntConsumer onSelect, Runnable onStatusClick) {
        super(null);
        this.onSelect = onSelect;
        setBackground(Theme.SIDEBAR);
        setOpaque(true);
        for (int i = 0; i < labels.length; i++) {
            Item it = new Item(i, labels[i], icons[i]);
            items.add(it);
            add(it);
        }
        status = new StatusBadge(onStatusClick);
        add(status);
    }

    public StatusBadge status() { return status; }

    /** Moves the highlight (called by the shell when the page changes). */
    public void select(int index) {
        if (index == selected) return;
        selected = index;
        Anim.stop(slide);
        final float from = highlightY;
        final float to = ITEMS_TOP + index * (ITEM_H + 4);
        slide = Anim.run(Theme.MEDIUM, Anim.EASE_IN_OUT, p -> { highlightY = Anim.lerp(from, to, p); repaint(); }, null);
        for (Item it : items) it.repaint();
    }

    @Override
    public Dimension getPreferredSize() { return new Dimension(Theme.SIDEBAR_WIDTH, 600); }

    @Override
    public void doLayout() {
        int w = getWidth();
        for (int i = 0; i < items.size(); i++) {
            items.get(i).setBounds(14, ITEMS_TOP + i * (ITEM_H + 4), w - 28, ITEM_H);
        }
        status.setBounds(12, getHeight() - 54 - 18, w - 24, 54);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = Theme.smooth(g.create());
        int w = getWidth();

        // brand
        Icons.paintLogo(g2, 22, 30, 32);
        g2.setFont(Theme.serifBold(21f));
        g2.setColor(Theme.INK);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString("Dictionnaire", 64, 30 + 16 + (fm.getAscent() - fm.getDescent()) / 2f);

        g2.setFont(Theme.label(10.5f));
        g2.setColor(Theme.FAINT);
        g2.drawString("MENU", 28, ITEMS_TOP - 14);

        // sliding highlight of the active section
        g2.setColor(Theme.SURFACE);
        g2.fill(new RoundRectangle2D.Float(14, highlightY, w - 28, ITEM_H, 12, 12));
        g2.setColor(Theme.BORDER);
        g2.draw(new RoundRectangle2D.Float(14.5f, highlightY + 0.5f, w - 29, ITEM_H - 1, 12, 12));
        g2.setColor(Theme.ACCENT);
        g2.fill(new RoundRectangle2D.Float(14, highlightY + 11, 3, ITEM_H - 22, 3, 3));

        // separator above the status + right edge
        g2.setColor(Theme.BORDER);
        g2.setStroke(new BasicStroke(1f));
        g2.draw(new Line2D.Float(20, getHeight() - 86, w - 20, getHeight() - 86));
        g2.draw(new Line2D.Float(w - 0.5f, 0, w - 0.5f, getHeight()));
        g2.dispose();
    }

    /** One navigation entry. */
    private final class Item extends Clickable {
        private final int index;
        private final String label;
        private final Icons.Kind icon;
        private float hover;
        private Anim anim;

        Item(int index, String label, Icons.Kind icon) {
            this.index = index;
            this.label = label;
            this.icon = icon;
            setFocusable(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(label);
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { animate(1f); }
                @Override public void mouseExited(MouseEvent e)  { animate(0f); }
                @Override public void mouseClicked(MouseEvent e) { onSelect.accept(Item.this.index); }
            });
            addKeyListener(new KeyAdapter() {
                @Override public void keyPressed(KeyEvent e) {
                    int k = e.getKeyCode();
                    if (k == KeyEvent.VK_ENTER || k == KeyEvent.VK_SPACE) onSelect.accept(Item.this.index);
                    else if (k == KeyEvent.VK_DOWN) items.get(Math.min(items.size() - 1, Item.this.index + 1)).requestFocusInWindow();
                    else if (k == KeyEvent.VK_UP) items.get(Math.max(0, Item.this.index - 1)).requestFocusInWindow();
                }
            });
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { repaint(); }
                @Override public void focusLost(FocusEvent e) { repaint(); }
            });
        }

        private void animate(float target) {
            Anim.stop(anim);
            final float from = hover;
            anim = Anim.run(Theme.FAST, Anim.EASE_OUT, p -> { hover = Anim.lerp(from, target, p); repaint(); }, null);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g.create());
            boolean active = index == selected;
            if (!active && hover > 0) {
                g2.setColor(Theme.alpha(Theme.HOVER, hover));
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
            }
            if (isFocusOwner()) {
                g2.setColor(Theme.alpha(Theme.ACCENT, 0.45f));
                g2.setStroke(new BasicStroke(1.6f));
                g2.draw(new RoundRectangle2D.Float(1, 1, getWidth() - 2, getHeight() - 2, 12, 12));
            }
            Color fg = active ? Theme.INK : Theme.mix(Theme.INK_SOFT, Theme.INK, hover);
            Icons.paint(g2, icon, 16, (getHeight() - 19) / 2.0, 19, active ? Theme.ACCENT : Theme.mix(Theme.MUTED, Theme.INK_SOFT, hover));
            g2.setFont(active ? Theme.sansStrong(14f) : Theme.sans(14f));
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(fg);
            g2.drawString(label, 46, (getHeight() + fm.getAscent() - fm.getDescent()) / 2f);
            g2.dispose();
        }
    }
}
