package gui.components;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.RoundRectangle2D;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.plaf.basic.BasicScrollBarUI;

import gui.theme.Theme;

/**
 * A {@link Column} that lives in a scroll pane: it follows the viewport width (so text wraps)
 * and scrolls vertically when the content is taller than the window.
 */
public class ScrollColumn extends Column implements Scrollable {

    @Override
    public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }

    @Override
    public Dimension getPreferredSize() {
        int w = getParent() != null ? getParent().getWidth() : 600;
        return new Dimension(w, heightForWidth(w));
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) { return 24; }

    @Override
    public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) {
        return orientation == SwingConstants.VERTICAL ? r.height - 48 : r.width;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() { return true; }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return getParent() != null && getParent().getHeight() > heightForWidth(getParent().getWidth());
    }

    /** Transparent scroll pane with a slim scrollbar. */
    public static JScrollPane wrap(JComponent view) {
        JScrollPane sp = new JScrollPane(view, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.setViewportBorder(null);
        JScrollBar bar = sp.getVerticalScrollBar();
        bar.setUI(new SlimScrollBarUI());
        bar.setOpaque(false);
        bar.setPreferredSize(new Dimension(10, 0));
        bar.setUnitIncrement(24);
        return sp;
    }

    /** Thin rounded thumb, no arrows, invisible track. */
    static final class SlimScrollBarUI extends BasicScrollBarUI {
        @Override protected javax.swing.JButton createDecreaseButton(int o) { return zero(); }
        @Override protected javax.swing.JButton createIncreaseButton(int o) { return zero(); }

        private static javax.swing.JButton zero() {
            javax.swing.JButton b = new javax.swing.JButton();
            b.setPreferredSize(new Dimension(0, 0));
            b.setMinimumSize(new Dimension(0, 0));
            b.setMaximumSize(new Dimension(0, 0));
            return b;
        }

        @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) { }

        @Override
        protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            if (r.isEmpty()) return;
            Graphics2D g2 = Theme.smooth(g.create());
            Color col = isThumbRollover() ? Theme.MUTED : Theme.BORDER_STRONG;
            g2.setColor(col);
            g2.fill(new RoundRectangle2D.Float(r.x + 3, r.y + 2, 5, r.height - 4, 5, 5));
            g2.dispose();
        }
    }
}
