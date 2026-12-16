package gui.components;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.RoundRectangle2D;

import javax.swing.BorderFactory;
import javax.swing.JTextField;

import gui.theme.Theme;

/** Plain single-line input with the same focus treatment as the search field (dialogs). */
public class InputField extends JTextField {

    private float focus;
    private Anim anim;
    private boolean invalid;

    public InputField(String text, int columns) {
        super(text, columns);
        setOpaque(false);
        setFont(Theme.sans(15f));
        setForeground(Theme.INK);
        setCaretColor(Theme.ACCENT);
        setSelectionColor(Theme.ACCENT_SOFT);
        setSelectedTextColor(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { animate(1f); selectAll(); }
            @Override public void focusLost(FocusEvent e)  { animate(0f); }
        });
    }

    public void setInvalid(boolean invalid) {
        this.invalid = invalid;
        repaint();
    }

    private void animate(float target) {
        Anim.stop(anim);
        final float from = focus;
        anim = Anim.run(Theme.FAST, Anim.EASE_OUT, p -> { focus = Anim.lerp(from, target, p); repaint(); }, null);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(super.getPreferredSize().width, 44);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g.create());
        float w = getWidth(), h = getHeight();
        if (focus > 0) {
            g2.setColor(Theme.alpha(invalid ? Theme.ERROR : Theme.ACCENT, 0.15f * focus));
            g2.setStroke(new BasicStroke(5f));
            g2.draw(new RoundRectangle2D.Float(2.5f, 2.5f, w - 5, h - 5, 16, 16));
        }
        g2.setColor(Theme.SURFACE);
        g2.fill(new RoundRectangle2D.Float(2.5f, 2.5f, w - 5, h - 5, 16, 16));
        g2.setColor(invalid ? Theme.ERROR : Theme.mix(Theme.BORDER_STRONG, Theme.ACCENT, focus));
        g2.setStroke(new BasicStroke(1.2f));
        g2.draw(new RoundRectangle2D.Float(3, 3, w - 6, h - 6, 16, 16));
        g2.dispose();
        super.paintComponent(g);
    }
}
