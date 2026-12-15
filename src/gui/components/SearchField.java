package gui.components;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import gui.theme.Icons;
import gui.theme.Theme;

/**
 * The main search input: magnifier, text, clear button and a "Look up" button in one rounded field.
 * Focus animates the border and a soft halo; loading keeps the word visible but locks the field.
 */
public class SearchField extends JPanel {

    private static final int GLOW = 5;     // room around the field for the focus halo
    private static final int HEIGHT = 60;

    private final JTextField input = new JTextField() {
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty()) {          // placeholder
                Graphics2D g2 = Theme.smooth(g.create());
                g2.setColor(Theme.FAINT);
                g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(placeholder, getInsets().left, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                g2.dispose();
            }
        }
    };
    private final Button submit = new Button("Look up", Button.Variant.PRIMARY);
    private final ClearButton clear = new ClearButton();

    private String placeholder = "Search a word…";
    private float focus;                    // 0..1 animated
    private float shake;                    // horizontal offset while shaking
    private boolean loading;
    private Anim focusAnim, shakeAnim;
    private Runnable onSubmit = () -> { };
    private Runnable onEscapeWhenEmpty = () -> { };

    public SearchField() {
        super(null);
        setOpaque(false);

        input.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        input.setOpaque(false);
        input.setFont(Theme.sans(18f));
        input.setForeground(Theme.INK);
        input.setCaretColor(Theme.ACCENT);
        input.setSelectionColor(Theme.ACCENT_SOFT);
        input.setSelectedTextColor(Theme.INK);
        input.setDisabledTextColor(Theme.INK_SOFT);
        input.getAccessibleContext().setAccessibleName("Word to look up");
        add(input);
        add(clear);
        add(submit);

        input.addActionListener(e -> submitIfReady());
        submit.addActionListener(e -> submitIfReady());
        submit.getAccessibleContext().setAccessibleName("Look up the word");

        input.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "escape");
        input.getActionMap().put("escape", new AbstractAction() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (loading) return;
                if (!input.getText().isEmpty()) clearText();
                else onEscapeWhenEmpty.run();
            }
        });

        input.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e)  { updateClear(); }
            public void removeUpdate(DocumentEvent e)  { updateClear(); }
            public void changedUpdate(DocumentEvent e) { updateClear(); }
        });
        input.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { animateFocus(1f); }
            @Override public void focusLost(FocusEvent e)  { animateFocus(0f); }
        });
        // clicking anywhere in the field focuses the text
        addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { input.requestFocusInWindow(); }
        });
        setCursor(Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR));
        updateClear();
    }

    // ------------------------------------------------------------------ API

    public void onSubmit(Runnable r)          { this.onSubmit = r; }
    public void onEscapeWhenEmpty(Runnable r) { this.onEscapeWhenEmpty = r; }
    public void setPlaceholder(String p)      { this.placeholder = p; input.repaint(); }

    public String getText()        { return input.getText(); }
    public void setText(String s)  { input.setText(s); input.setCaretPosition(input.getText().length()); }
    public void focusInput()       { input.requestFocusInWindow(); input.selectAll(); }
    public JTextField input()      { return input; }

    public void clearText() {
        input.setText("");
        input.requestFocusInWindow();
    }

    /** Locks the field while a request is running (prevents duplicate requests). */
    public void setLoading(boolean loading) {
        this.loading = loading;
        input.setEditable(!loading);
        submit.setLoading(loading);
        submit.setText(loading ? "Looking up" : "Look up");
        updateClear();
        doLayout();
        repaint();
    }

    public boolean isLoading() { return loading; }

    /** Small horizontal shake, used when the user submits an empty field. */
    public void shake() {
        Anim.stop(shakeAnim);
        shakeAnim = Anim.run(420, Anim.LINEAR, p -> {
            shake = (float) (Math.sin(p * Math.PI * 6) * 7 * (1 - p));
            repaint();
        }, () -> { shake = 0; repaint(); });
    }

    private void submitIfReady() {
        if (!loading) onSubmit.run();
    }

    private void updateClear() {
        clear.setVisible(!loading && !input.getText().isEmpty());
        doLayout();
    }

    private void animateFocus(float target) {
        Anim.stop(focusAnim);
        final float from = focus;
        focusAnim = Anim.run(Theme.MEDIUM, Anim.EASE_OUT, p -> { focus = Anim.lerp(from, target, p); repaint(); }, null);
    }

    // ------------------------------------------------------------------ layout

    @Override
    public Dimension getPreferredSize() { return new Dimension(560, HEIGHT); }

    @Override
    public void doLayout() {
        int w = getWidth(), h = getHeight();
        int innerH = h - GLOW * 2;
        Dimension b = submit.getPreferredSize();
        int bx = w - GLOW - 8 - b.width;
        submit.setBounds(bx, GLOW + (innerH - b.height) / 2, b.width, b.height);
        int cx = bx - 8 - 30;
        clear.setBounds(cx, GLOW + (innerH - 30) / 2, 30, 30);
        int tx = GLOW + 52;
        int tw = (clear.isVisible() ? cx - 6 : bx - 10) - tx;
        input.setBounds(tx, GLOW + 4, Math.max(10, tw), innerH - 8);
    }

    // ------------------------------------------------------------------ painting

    @Override
    public void paint(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(shake, 0);
        super.paint(g2);
        g2.dispose();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g.create());
        float x = GLOW, y = GLOW, w = getWidth() - GLOW * 2f, h = getHeight() - GLOW * 2f;
        float r = 26;

        if (focus > 0) {                       // halo
            g2.setColor(Theme.alpha(Theme.ACCENT, 0.16f * focus));
            g2.setStroke(new BasicStroke(GLOW * 2f - 2));
            g2.draw(new RoundRectangle2D.Float(x, y, w, h, r, r));
        }
        // soft shadow under the field
        g2.setColor(new Color(20, 25, 40, 10));
        g2.fill(new RoundRectangle2D.Float(x, y + 2, w, h, r, r));

        g2.setColor(Theme.SURFACE);
        g2.fill(new RoundRectangle2D.Float(x, y, w, h, r, r));
        g2.setColor(Theme.mix(Theme.BORDER_STRONG, Theme.ACCENT, focus));
        g2.setStroke(new BasicStroke(1f + focus * 0.5f));
        g2.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1, h - 1, r, r));

        Icons.paint(g2, Icons.Kind.SEARCH, x + 18, y + h / 2 - 11, 22,
                Theme.mix(Theme.MUTED, Theme.ACCENT, focus));
        g2.dispose();
    }

    /** Round "x" that empties the field. */
    private final class ClearButton extends JComponent {
        private boolean over;

        ClearButton() {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText("Clear (Esc)");
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { over = true; repaint(); }
                @Override public void mouseExited(MouseEvent e)  { over = false; repaint(); }
                @Override public void mouseClicked(MouseEvent e) { clearText(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g.create());
            if (over) {
                g2.setColor(Theme.HOVER);
                g2.fill(new Ellipse2D.Float(0, 0, getWidth(), getHeight()));
            }
            Icons.paint(g2, Icons.Kind.CLOSE, (getWidth() - 18) / 2.0, (getHeight() - 18) / 2.0, 18,
                    over ? Theme.INK : Theme.MUTED);
            g2.dispose();
        }
    }
}
