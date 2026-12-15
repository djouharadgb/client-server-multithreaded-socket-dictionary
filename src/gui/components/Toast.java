package gui.components;

import java.awt.AlphaComposite;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JComponent;
import javax.swing.Timer;

import gui.theme.Theme;

/** Short confirmation ("Definition copied") that fades in at the bottom and fades out by itself. */
public class Toast extends JComponent {

    private String text = "";
    private float alpha;
    private Anim anim;
    private final Timer hide = new Timer(2200, e -> fade(0f));

    public Toast() {
        setOpaque(false);
        setFont(Theme.sansStrong(13f));
        hide.setRepeats(false);
        setVisible(false);
    }

    public void show(String message) {
        text = message;
        setVisible(true);
        hide.restart();
        fade(1f);
        if (getParent() != null) getParent().doLayout();
    }

    private void fade(float target) {
        Anim.stop(anim);
        final float from = alpha;
        anim = Anim.run(Theme.MEDIUM, Anim.EASE_OUT, p -> { alpha = Anim.lerp(from, target, p); repaint(); },
                () -> { if (target == 0f) setVisible(false); });
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(getFont());
        return new Dimension(fm.stringWidth(text) + 40, 40);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g.create());
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));
        g2.translate(0, (1 - alpha) * 8);
        g2.setColor(Theme.INK);
        g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), getHeight(), getHeight()));
        g2.setColor(Theme.BG);
        g2.setFont(getFont());
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(text, 20, (getHeight() + fm.getAscent() - fm.getDescent()) / 2f);
        g2.dispose();
    }
}
