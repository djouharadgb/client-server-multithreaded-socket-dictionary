package gui.components;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;

import javax.swing.JComponent;
import javax.swing.Timer;

import gui.theme.Theme;

/** Small indigo arc turning on a faint track. Runs only while it is showing. */
public class Spinner extends JComponent {

    private final int size;
    private float angle;
    private final Timer timer = new Timer(16, e -> { angle = (angle + 7) % 360; repaint(); });

    public Spinner(int size) {
        this.size = size;
        setOpaque(false);
    }

    @Override
    public void addNotify() {
        super.addNotify();
        timer.start();
    }

    @Override
    public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    @Override
    public Dimension getPreferredSize() { return new Dimension(size, size); }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g.create());
        float s = size - 3f;
        g2.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(Theme.ACCENT_SOFT);
        g2.draw(new Ellipse2D.Float(1.5f, 1.5f, s, s));
        g2.setColor(Theme.ACCENT);
        // the arc grows and shrinks while turning: livelier than a constant arc
        float extent = 70 + 50 * (float) Math.sin(Math.toRadians(angle * 2));
        g2.draw(new Arc2D.Float(1.5f, 1.5f, s, s, -angle, extent, Arc2D.OPEN));
        g2.dispose();
    }
}
