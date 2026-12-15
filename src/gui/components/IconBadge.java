package gui.components;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;

import javax.swing.JComponent;

import gui.theme.Icons;
import gui.theme.Theme;

/** Icon on a soft tinted disc: the visual anchor of the empty / error states. */
public class IconBadge extends JComponent {

    private final Icons.Kind icon;
    private final Color tint, background;
    private final int size;

    public IconBadge(Icons.Kind icon, Color tint, Color background, int size) {
        this.icon = icon;
        this.tint = tint;
        this.background = background;
        this.size = size;
        setOpaque(false);
    }

    @Override
    public Dimension getPreferredSize() { return new Dimension(size, size); }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g.create());
        g2.setColor(background);
        g2.fill(new Ellipse2D.Float(0, 0, size, size));
        double s = size * 0.46;
        Icons.paint(g2, icon, (size - s) / 2, (size - s) / 2, s, tint);
        g2.dispose();
    }
}
