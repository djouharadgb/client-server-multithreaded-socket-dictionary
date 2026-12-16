package gui.components;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.util.HashMap;
import java.util.Map;

import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * Transparent vertical stack. Each child takes the full width (up to an optional max width)
 * and the height it needs for that width, which makes wrapped text behave correctly.
 *
 *   Column col = new Column();
 *   col.add(title);
 *   col.add(text, 12);        // 12 px of space above
 *   col.add(button, 24, false); // keeps its own width
 */
public class Column extends JPanel implements HeightForWidth {

    private final Map<Component, int[]> specs = new HashMap<>();   // {gapBefore, fill(1/0)}
    private int maxWidth = Integer.MAX_VALUE;
    private boolean centered;

    public Column() {
        super(null);
        setOpaque(false);
        setLayout(new ColumnLayout());
    }

    public Column maxWidth(int w)      { this.maxWidth = w; return this; }
    public Column centered(boolean c)  { this.centered = c; return this; }

    public Component add(Component c, int gapBefore) {
        return add(c, gapBefore, true);
    }

    public Component add(Component c, int gapBefore, boolean fill) {
        specs.put(c, new int[] { gapBefore, fill ? 1 : 0 });
        return super.add(c);
    }

    @Override
    public void remove(Component c) {
        specs.remove(c);
        super.remove(c);
    }

    @Override
    public void removeAll() {
        specs.clear();
        super.removeAll();
    }

    @Override
    public int heightForWidth(int width) {
        Insets in = getInsets();
        int inner = Math.min(width - in.left - in.right, maxWidth);
        int h = in.top + in.bottom;
        boolean first = true;
        for (Component c : getComponents()) {
            if (!c.isVisible()) continue;
            int[] spec = spec(c);
            if (!first) h += spec[0];
            first = false;
            h += childHeight(c, spec[1] == 1 ? inner : Math.min(inner, c.getPreferredSize().width));
        }
        return h;
    }

    private int[] spec(Component c) {
        int[] s = specs.get(c);
        return s != null ? s : new int[] { 0, 1 };
    }

    static int childHeight(Component c, int width) {
        if (c instanceof HeightForWidth) return ((HeightForWidth) c).heightForWidth(width);
        return c.getPreferredSize().height;
    }

    private final class ColumnLayout implements LayoutManager {
        public void addLayoutComponent(String name, Component comp) { }
        public void removeLayoutComponent(Component comp) { }

        public Dimension preferredLayoutSize(Container parent) {
            Insets in = getInsets();
            int w = 0;
            for (Component c : getComponents()) if (c.isVisible()) w = Math.max(w, c.getPreferredSize().width);
            w = Math.min(w, maxWidth) + in.left + in.right;
            int width = getWidth() > 0 ? getWidth() : w;
            return new Dimension(w, heightForWidth(width));
        }

        public Dimension minimumLayoutSize(Container parent) {
            return new Dimension(0, 0);
        }

        public void layoutContainer(Container parent) {
            Insets in = getInsets();
            int avail = getWidth() - in.left - in.right;
            int inner = Math.min(avail, maxWidth);
            int x0 = in.left + (centered ? (avail - inner) / 2 : 0);
            int y = in.top;
            boolean first = true;
            for (Component c : getComponents()) {
                if (!c.isVisible()) continue;
                int[] spec = spec(c);
                if (!first) y += spec[0];
                first = false;
                int w = spec[1] == 1 ? inner : Math.min(inner, c.getPreferredSize().width);
                int h = childHeight(c, w);
                int x = spec[1] == 1 || !centered ? x0 : x0 + (inner - w) / 2;
                c.setBounds(x, y, w, h);
                y += h;
            }
        }
    }

    /** Re-lays out after content changes. */
    public void refresh() {
        revalidate();
        repaint();
        if (getParent() instanceof JComponent) {
            ((JComponent) getParent()).revalidate();
        }
    }
}
