package gui.components;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JComponent;
import javax.swing.Timer;

import gui.service.ConnectionState;
import gui.theme.Theme;

/**
 * Connection indicator at the bottom of the sidebar: coloured dot, state, server address.
 * The dot pulses while connecting. Clicking it opens the server settings.
 */
public class StatusBadge extends Clickable {

    private ConnectionState state = ConnectionState.CONNECTING;
    private String address = "";
    private float hover;
    private float pulse;
    private Anim hoverAnim;
    private final Timer pulseTimer = new Timer(30, e -> { pulse = (pulse + 0.03f) % 1f; repaint(); });

    public StatusBadge(Runnable onClick) {
        setFocusable(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        getAccessibleContext().setAccessibleName("Server connection");
        addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) { animate(1f); }
            @Override public void mouseExited(MouseEvent e)  { animate(0f); }
            @Override public void mouseClicked(MouseEvent e) { onClick.run(); }
        });
        addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_SPACE) onClick.run();
            }
        });
    }

    public void setState(ConnectionState state, String address, String detail) {
        this.state = state;
        this.address = address;
        if (state == ConnectionState.CONNECTING) pulseTimer.start(); else { pulseTimer.stop(); pulse = 0; }
        setToolTipText(detail == null || detail.isEmpty() ? "Server: " + address + "  (click to change)" : detail);
        repaint();
    }

    private void animate(float target) {
        Anim.stop(hoverAnim);
        final float from = hover;
        hoverAnim = Anim.run(Theme.FAST, Anim.EASE_OUT, p -> { hover = Anim.lerp(from, target, p); repaint(); }, null);
    }

    public static Color color(ConnectionState s) {
        switch (s) {
            case CONNECTED:  return Theme.SUCCESS;
            case CONNECTING: return Theme.WARNING;
            case ERROR:      return Theme.ERROR;
            default:         return Theme.MUTED;
        }
    }

    public static String label(ConnectionState s) {
        switch (s) {
            case CONNECTED:  return "Connected";
            case CONNECTING: return "Connecting…";
            case ERROR:      return "Connection error";
            default:         return "Offline";
        }
    }

    @Override
    public Dimension getPreferredSize() { return new Dimension(180, 54); }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g.create());
        int w = getWidth(), h = getHeight();
        if (hover > 0 || isFocusOwner()) {
            g2.setColor(Theme.alpha(Theme.HOVER, Math.max(hover, isFocusOwner() ? 1f : 0f)));
            g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 14, 14));
        }
        Color c = color(state);
        float cx = 18, cy = 20;
        if (state == ConnectionState.CONNECTING) {        // expanding ring
            float r = 4 + pulse * 7;
            g2.setColor(Theme.alpha(c, 0.35f * (1 - pulse)));
            g2.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
        } else if (state == ConnectionState.CONNECTED) {  // soft halo
            g2.setColor(Theme.alpha(c, 0.18f));
            g2.fill(new Ellipse2D.Float(cx - 7, cy - 7, 14, 14));
        }
        g2.setColor(c);
        g2.fill(new Ellipse2D.Float(cx - 4, cy - 4, 8, 8));

        g2.setFont(Theme.sansStrong(13f));
        FontMetrics fm = g2.getFontMetrics();
        g2.setColor(Theme.INK);
        g2.drawString(label(state), 34, cy + (fm.getAscent() - fm.getDescent()) / 2f);
        g2.setFont(Theme.sans(12f));
        g2.setColor(Theme.MUTED);
        g2.drawString(address, 34, cy + 19);
        g2.dispose();
    }
}
