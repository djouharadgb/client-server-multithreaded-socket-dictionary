package gui.components;

import java.awt.BasicStroke;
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
import java.awt.geom.RoundRectangle2D;

import javax.swing.JComponent;

import gui.theme.Theme;

/** Clickable word in a pill ("Try: socket"), used for examples and suggestions. */
public class Chip extends Clickable {

    private final String text;
    private float hover;
    private Anim anim;

    public Chip(String text, Runnable action) {
        this.text = text;
        setFont(Theme.sans(14f));
        setFocusable(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        getAccessibleContext().setAccessibleName(text);
        addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { animate(1f); }
            @Override public void mouseExited(MouseEvent e)  { animate(0f); }
            @Override public void mouseClicked(MouseEvent e) { action.run(); }
        });
        addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_SPACE) action.run();
            }
        });
        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { animate(1f); }
            @Override public void focusLost(FocusEvent e)  { animate(0f); }
        });
    }

    private void animate(float target) {
        Anim.stop(anim);
        final float from = hover;
        anim = Anim.run(Theme.FAST, Anim.EASE_OUT, p -> { hover = Anim.lerp(from, target, p); repaint(); }, null);
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(getFont());
        return new Dimension(fm.stringWidth(text) + 30, 34);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g.create());
        RoundRectangle2D r = new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f,
                getHeight(), getHeight());
        g2.setColor(Theme.mix(Theme.SURFACE, Theme.ACCENT_SOFT, hover));
        g2.fill(r);
        g2.setColor(Theme.mix(Theme.BORDER, Theme.alpha(Theme.ACCENT, 0.45f), hover));
        g2.setStroke(new BasicStroke(1f));
        g2.draw(r);
        if (isFocusOwner()) {
            g2.setColor(Theme.alpha(Theme.ACCENT, 0.5f));
            g2.setStroke(new BasicStroke(1.6f));
            g2.draw(r);
        }
        g2.setFont(getFont());
        FontMetrics fm = g2.getFontMetrics();
        g2.setColor(Theme.mix(Theme.INK_SOFT, Theme.ACCENT_DARK, hover));
        g2.drawString(text, 15, (getHeight() + fm.getAscent() - fm.getDescent()) / 2f);
        g2.dispose();
    }
}
