package gui.components;

import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;

import javax.swing.JPanel;

import gui.theme.Theme;

/**
 * Wraps one component and lets it enter with a fade and a small upward slide.
 * Used for every state change of the main area, so transitions feel like one system.
 */
public class FadePanel extends JPanel implements HeightForWidth {

    private float alpha = 1f;
    private float offset;          // px, slides up to 0
    private Anim anim;

    public FadePanel() {
        super(new BorderLayout());
        setOpaque(false);
    }

    /** Replaces the content and plays the entrance animation. */
    public void show(Component content, boolean animate) {
        removeAll();
        if (content != null) add(content, BorderLayout.CENTER);
        revalidate();
        Anim.stop(anim);
        if (!animate) {
            alpha = 1f;
            offset = 0;
            repaint();
            return;
        }
        alpha = 0f;
        offset = 14;
        anim = Anim.run(Theme.SLOW, Anim.EASE_OUT, p -> {
            alpha = p;
            offset = 14 * (1 - p);
            repaint();
        }, null);
    }

    public void setAlpha(float a) {
        this.alpha = a;
        repaint();
    }

    @Override
    public int heightForWidth(int width) {
        if (getComponentCount() == 0) return 0;
        return Column.childHeight(getComponent(0), width);
    }

    @Override
    public void paint(Graphics g) {
        if (alpha <= 0.01f) return;
        Graphics2D g2 = (Graphics2D) g.create();
        if (alpha < 1f) g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        g2.translate(0, offset);
        super.paint(g2);
        g2.dispose();
    }
}
