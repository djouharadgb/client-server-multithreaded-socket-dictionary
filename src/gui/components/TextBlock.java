package gui.components;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JComponent;

import gui.theme.Theme;

/**
 * Typeset paragraph: word-wrapped to the available width, with a chosen line height,
 * an optional maximum number of lines (ending with an ellipsis) and an optional max width
 * to keep lines comfortable to read.
 */
public class TextBlock extends JComponent implements HeightForWidth {

    private static final FontRenderContext FRC = new FontRenderContext(new AffineTransform(), true, true);

    private String text;
    private float lineHeight = 1.45f;
    private int maxLines = Integer.MAX_VALUE;
    private int measureWidth = Integer.MAX_VALUE;
    private boolean center;

    public TextBlock(String text, Font font, Color color) {
        this.text = text == null ? "" : text;
        setFont(font);
        setForeground(color);
        setOpaque(false);
    }

    public TextBlock lineHeight(float lh)  { this.lineHeight = lh; return this; }
    public TextBlock maxLines(int n)       { this.maxLines = n; return this; }
    /** Max length of a line in pixels (readability), the block itself can be wider. */
    public TextBlock measure(int px)       { this.measureWidth = px; return this; }
    public TextBlock center(boolean c)     { this.center = c; return this; }

    public void setText(String text) {
        this.text = text == null ? "" : text;
        revalidate();
        repaint();
    }

    public String getText() { return text; }

    // ------------------------------------------------------------------ layout

    private List<TextLayout> lines(int width) {
        List<TextLayout> out = new ArrayList<>();
        int w = Math.max(20, Math.min(width, measureWidth));
        String[] paragraphs = text.split("\n", -1);
        for (int p = 0; p < paragraphs.length && out.size() < maxLines; p++) {
            String para = paragraphs[p];
            if (para.isEmpty()) {
                out.add(new TextLayout(" ", getFont(), FRC));
                continue;
            }
            AttributedString as = new AttributedString(para);
            as.addAttribute(TextAttribute.FONT, getFont());
            LineBreakMeasurer m = new LineBreakMeasurer(as.getIterator(), FRC);
            while (m.getPosition() < para.length()) {
                int start = m.getPosition();
                TextLayout line = m.nextLayout(w);
                if (out.size() == maxLines - 1 && m.getPosition() < para.length()) {
                    out.add(ellipsize(para.substring(start), w));
                    return out;
                }
                out.add(line);
            }
        }
        return out;
    }

    private TextLayout ellipsize(String rest, int width) {
        String s = rest.trim();
        while (s.length() > 1) {
            TextLayout t = new TextLayout(s + "…", getFont(), FRC);
            if (t.getAdvance() <= width) return t;
            int cut = s.lastIndexOf(' ');
            s = cut > s.length() / 2 ? s.substring(0, cut) : s.substring(0, s.length() - 1);
        }
        return new TextLayout("…", getFont(), FRC);
    }

    private float lineStep() {
        return getFont().getSize2D() * lineHeight;
    }

    @Override
    public int heightForWidth(int width) {
        int n = text.isEmpty() ? 0 : lines(width).size();
        return (int) Math.ceil(n * lineStep());
    }

    @Override
    public Dimension getPreferredSize() {
        if (isPreferredSizeSet()) return super.getPreferredSize();
        float w = 0;
        for (TextLayout l : lines(Integer.MAX_VALUE / 2)) w = Math.max(w, l.getAdvance());
        int width = (int) Math.ceil(Math.min(w, measureWidth)) + 1;
        return new Dimension(width, heightForWidth(width));
    }

    // ------------------------------------------------------------------ painting

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g.create());
        g2.setColor(getForeground());
        float step = lineStep();
        float y = 0;
        for (TextLayout line : lines(getWidth())) {
            // centre the glyphs vertically in their line box
            float baseline = y + (step - (line.getAscent() + line.getDescent())) / 2f + line.getAscent();
            float x = center ? (getWidth() - line.getAdvance()) / 2f : 0;
            line.draw(g2, x, baseline);
            y += step;
        }
        g2.dispose();
    }
}
