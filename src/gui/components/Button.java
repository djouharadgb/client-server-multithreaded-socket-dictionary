package gui.components;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JComponent;
import javax.swing.Timer;

import gui.theme.Icons;
import gui.theme.Theme;

/**
 * Button of the design system.
 * PRIMARY: indigo, for the main action. SECONDARY: outlined. QUIET: text only, tinted on hover.
 * Handles hover / pressed / focus / disabled / loading, and Enter or Space when focused.
 */
public class Button extends Clickable {

    public enum Variant { PRIMARY, SECONDARY, QUIET }

    private final Variant variant;
    private String text;
    private Icons.Kind icon;
    private boolean small;
    private boolean loading;
    private float hover;            // 0..1, animated
    private boolean pressed;
    private float spin;
    private Anim hoverAnim;
    private final Timer spinner = new Timer(16, e -> { spin = (spin + 9) % 360; repaint(); });
    private final List<ActionListener> listeners = new ArrayList<>();

    public Button(String text, Variant variant) {
        this.text = text;
        this.variant = variant;
        setFocusable(true);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setFont(Theme.sansStrong(14f));

        addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { animateHover(1f); }
            @Override public void mouseExited(MouseEvent e)  { pressed = false; animateHover(0f); }
            @Override public void mousePressed(MouseEvent e) {
                if (!isEnabled()) return;
                pressed = true;
                repaint();
            }
            @Override public void mouseReleased(MouseEvent e) {
                boolean fire = pressed && contains(e.getPoint());
                pressed = false;
                repaint();
                if (fire) fire();
            }
        });
        addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_SPACE) fire();
            }
        });
        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { repaint(); }
            @Override public void focusLost(FocusEvent e) { repaint(); }
        });
    }

    public Button icon(Icons.Kind kind) { this.icon = kind; revalidate(); return this; }
    public Button small()               { this.small = true; setFont(Theme.sansStrong(13f)); revalidate(); return this; }

    public void setText(String text) {
        this.text = text;
        revalidate();
        repaint();
    }

    public String getText() { return text; }

    public void addActionListener(ActionListener l) { listeners.add(l); }

    /** Shows a spinner instead of the icon and ignores clicks. */
    public void setLoading(boolean loading) {
        this.loading = loading;
        if (loading) spinner.start(); else spinner.stop();
        setCursor(Cursor.getPredefinedCursor(loading ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
        repaint();
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        setCursor(Cursor.getPredefinedCursor(enabled ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        repaint();
    }

    private void fire() {
        if (!isEnabled() || loading) return;
        ActionEvent ev = new ActionEvent(this, ActionEvent.ACTION_PERFORMED, text);
        for (ActionListener l : new ArrayList<>(listeners)) l.actionPerformed(ev);
    }

    private void animateHover(float target) {
        Anim.stop(hoverAnim);
        final float from = hover;
        hoverAnim = Anim.run(Theme.FAST, Anim.EASE_OUT, p -> { hover = Anim.lerp(from, target, p); repaint(); }, null);
    }

    // ------------------------------------------------------------------ size

    private int height()   { return small ? 34 : 42; }
    private int padX()     { return small ? 14 : 20; }
    private int iconSize() { return small ? 16 : 18; }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(getFont());
        int w = padX() * 2 + fm.stringWidth(text);
        if (icon != null || loading) w += iconSize() + 8;
        return new Dimension(w, height());
    }

    @Override
    public Dimension getMaximumSize() { return getPreferredSize(); }

    // ------------------------------------------------------------------ painting

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g.create());
        int w = getWidth(), h = getHeight();
        boolean enabled = isEnabled() && !loading;
        RoundRectangle2D shape = new RoundRectangle2D.Float(1.5f, 1.5f, w - 3f, h - 3f, 16, 16);

        Color fg;
        switch (variant) {
            case PRIMARY: {
                Color bg = !isEnabled() ? Theme.FAINT
                        : Theme.mix(Theme.ACCENT, Theme.ACCENT_DARK, pressed ? 1f : hover * 0.7f);
                if (loading) bg = Theme.mix(Theme.ACCENT, Theme.BG, 0.25f);
                g2.setColor(bg);
                g2.fill(shape);
                fg = Color.WHITE;
                break;
            }
            case SECONDARY: {
                g2.setColor(Theme.mix(Theme.SURFACE, Theme.HOVER, pressed ? 1f : hover));
                g2.fill(shape);
                g2.setColor(Theme.mix(Theme.BORDER_STRONG, Theme.MUTED, hover * 0.5f));
                g2.setStroke(new BasicStroke(1f));
                g2.draw(shape);
                fg = enabled ? Theme.INK : Theme.FAINT;
                break;
            }
            default: {
                if (hover > 0 || pressed) {
                    g2.setColor(Theme.alpha(Theme.ACCENT_SOFT, pressed ? 1f : hover));
                    g2.fill(shape);
                }
                fg = enabled ? Theme.ACCENT : Theme.FAINT;
                break;
            }
        }

        if (isFocusOwner()) {   // keyboard focus ring
            g2.setColor(Theme.alpha(Theme.ACCENT, 0.45f));
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, 18, 18));
        }

        FontMetrics fm = g2.getFontMetrics(getFont());
        int textW = fm.stringWidth(text);
        int iconW = (icon != null || loading) ? iconSize() + 8 : 0;
        int x = (w - textW - iconW) / 2;
        int cy = h / 2;
        if (loading) {
            g2.setColor(fg);
            g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int s = iconSize() - 4;
            g2.draw(new Arc2D.Float(x + 2, cy - s / 2f, s, s, -spin, 270, Arc2D.OPEN));
            x += iconW;
        } else if (icon != null) {
            Icons.paint(g2, icon, x, cy - iconSize() / 2.0, iconSize(), fg);
            x += iconW;
        }
        g2.setFont(getFont());
        g2.setColor(fg);
        g2.drawString(text, x, cy + (fm.getAscent() - fm.getDescent()) / 2f);
        g2.dispose();
    }
}
