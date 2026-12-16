package gui.components;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.LayoutManager;

import javax.swing.JPanel;

/** Transparent horizontal row that wraps onto new lines when it runs out of width. */
public class Flow extends JPanel implements HeightForWidth {

    private final int hgap, vgap;

    public Flow(int hgap, int vgap) {
        super(null);
        this.hgap = hgap;
        this.vgap = vgap;
        setOpaque(false);
        setLayout(new FlowWrap());
    }

    @Override
    public int heightForWidth(int width) {
        return place(width, false);
    }

    /** Places (or only measures) the children; returns the total height. */
    private int place(int width, boolean apply) {
        int x = 0, y = 0, rowH = 0;
        for (Component c : getComponents()) {
            if (!c.isVisible()) continue;
            Dimension d = c.getPreferredSize();
            if (x > 0 && x + d.width > width) {
                x = 0;
                y += rowH + vgap;
                rowH = 0;
            }
            if (apply) c.setBounds(x, y, Math.min(d.width, width), d.height);
            x += d.width + hgap;
            rowH = Math.max(rowH, d.height);
        }
        return y + rowH;
    }

    private final class FlowWrap implements LayoutManager {
        public void addLayoutComponent(String name, Component comp) { }
        public void removeLayoutComponent(Component comp) { }

        public Dimension preferredLayoutSize(Container parent) {
            int w = 0;
            for (Component c : getComponents()) if (c.isVisible()) w += c.getPreferredSize().width + hgap;
            w = Math.max(0, w - hgap);
            return new Dimension(w, place(getWidth() > 0 ? getWidth() : w, false));
        }

        public Dimension minimumLayoutSize(Container parent) { return new Dimension(0, 0); }

        public void layoutContainer(Container parent) { place(getWidth(), true); }
    }
}
