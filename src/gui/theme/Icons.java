package gui.theme;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Vector icons drawn with Java2D: sharp at any size and on HiDPI screens, no image files needed.
 * Every icon is designed on a 24 x 24 grid and scaled to the requested size.
 */
public final class Icons {

    public enum Kind { SEARCH, CLOSE, BOOK, CLOCK, INFO, PLUG, RETRY, COPY, ARROW, SERVER, QUESTION, CARDS }

    private Icons() { }

    /** Paints an icon in the square (x, y, size). */
    public static void paint(Graphics2D g0, Kind kind, double x, double y, double size, Color color) {
        Graphics2D g = (Graphics2D) g0.create();
        Theme.smooth(g);
        g.translate(x, y);
        g.scale(size / 24.0, size / 24.0);
        g.setColor(color);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (kind) {
            case SEARCH:
                g.draw(new Ellipse2D.Double(4, 4, 13, 13));
                g.draw(new Line2D.Double(14.8, 14.8, 20, 20));
                break;
            case CLOSE:
                g.draw(new Line2D.Double(7, 7, 17, 17));
                g.draw(new Line2D.Double(17, 7, 7, 17));
                break;
            case BOOK: {
                Path2D p = new Path2D.Double();
                p.moveTo(12, 6.5);
                p.curveTo(9.5, 5, 6.5, 4.5, 3.5, 5);
                p.lineTo(3.5, 18.5);
                p.curveTo(6.5, 18, 9.5, 18.5, 12, 20);
                p.curveTo(14.5, 18.5, 17.5, 18, 20.5, 18.5);
                p.lineTo(20.5, 5);
                p.curveTo(17.5, 4.5, 14.5, 5, 12, 6.5);
                p.closePath();
                g.draw(p);
                g.draw(new Line2D.Double(12, 6.5, 12, 20));
                break;
            }
            case CLOCK:
                g.draw(new Ellipse2D.Double(3.5, 3.5, 17, 17));
                g.draw(new Line2D.Double(12, 7.5, 12, 12));
                g.draw(new Line2D.Double(12, 12, 15, 14));
                break;
            case INFO:
                g.draw(new Ellipse2D.Double(3.5, 3.5, 17, 17));
                g.draw(new Line2D.Double(12, 11, 12, 16.5));
                g.fill(new Ellipse2D.Double(11, 7, 2, 2));
                break;
            case PLUG: {
                // plug with its cable, crossed out: "not connected"
                g.draw(new RoundRectangle2D.Double(7, 8.5, 10, 7.5, 3, 3));
                g.draw(new Line2D.Double(10, 4.5, 10, 8.5));
                g.draw(new Line2D.Double(14, 4.5, 14, 8.5));
                g.draw(new Line2D.Double(12, 16, 12, 20.5));
                g.draw(new Line2D.Double(4, 4, 20, 20));
                break;
            }
            case RETRY: {
                g.draw(new Arc2D.Double(4.5, 4.5, 15, 15, 60, 290, Arc2D.OPEN));
                Path2D p = new Path2D.Double();
                p.moveTo(15.5, 3.5); p.lineTo(16.3, 7.2); p.lineTo(12.6, 7.9);
                g.draw(p);
                break;
            }
            case COPY:
                g.draw(new RoundRectangle2D.Double(8.5, 8.5, 11, 11, 3, 3));
                g.draw(new Line2D.Double(5, 15.5, 4.5, 15.5));
                Path2D c = new Path2D.Double();
                c.moveTo(15.5, 5.5); c.lineTo(15.5, 5); c.curveTo(15.5, 4.7, 15.3, 4.5, 15, 4.5);
                c.lineTo(5.5, 4.5); c.curveTo(4.9, 4.5, 4.5, 4.9, 4.5, 5.5); c.lineTo(4.5, 15);
                g.draw(c);
                break;
            case ARROW:
                g.draw(new Line2D.Double(5, 12, 19, 12));
                g.draw(new Line2D.Double(13.5, 6.5, 19, 12));
                g.draw(new Line2D.Double(13.5, 17.5, 19, 12));
                break;
            case SERVER:
                g.draw(new RoundRectangle2D.Double(4, 4, 16, 7, 3, 3));
                g.draw(new RoundRectangle2D.Double(4, 13, 16, 7, 3, 3));
                g.fill(new Ellipse2D.Double(7, 6.6, 1.8, 1.8));
                g.fill(new Ellipse2D.Double(7, 15.6, 1.8, 1.8));
                break;
            case QUESTION: {
                Path2D q = new Path2D.Double();
                q.moveTo(8.5, 9);
                q.curveTo(8.5, 6.5, 10, 5, 12, 5);
                q.curveTo(14.2, 5, 15.7, 6.5, 15.7, 8.5);
                q.curveTo(15.7, 11.5, 12, 11.5, 12, 14.5);
                g.draw(q);
                g.fill(new Ellipse2D.Double(10.9, 17.3, 2.2, 2.2));
                break;
            }
            case CARDS: {
                // index card in front, the edge of another one behind it
                g.draw(new RoundRectangle2D.Double(3.5, 9, 14.5, 11, 3, 3));
                Path2D back = new Path2D.Double();
                back.moveTo(7, 9);
                back.lineTo(7, 6.5);
                back.quadTo(7, 5, 8.5, 5);
                back.lineTo(19, 5);
                back.quadTo(20.5, 5, 20.5, 6.5);
                back.lineTo(20.5, 14.5);
                back.quadTo(20.5, 16, 19, 16);
                back.lineTo(18, 16);
                g.draw(back);
                g.draw(new Line2D.Double(6.5, 13, 13, 13));
                g.draw(new Line2D.Double(6.5, 16.5, 11, 16.5));
                break;
            }
            default:
                break;
        }
        g.dispose();
    }

    // ------------------------------------------------------------------ logo

    /** The application mark: a serif "D" followed by a full stop, on an indigo tile. */
    public static void paintLogo(Graphics2D g0, double x, double y, double size) {
        Graphics2D g = (Graphics2D) g0.create();
        Theme.smooth(g);
        g.setColor(Theme.ACCENT);
        g.fill(new RoundRectangle2D.Double(x, y, size, size, size * 0.32, size * 0.32));

        Font f = Theme.serifBold((float) (size * 0.62));
        g.setFont(f);
        FontMetrics fm = g.getFontMetrics();
        int w = fm.stringWidth("D");
        double dot = size * 0.13;
        double tx = x + (size - w - dot * 1.1) / 2.0;
        double ty = y + (size - fm.getAscent() * 0.72) / 2.0 + fm.getAscent() * 0.72;
        g.setColor(Color.WHITE);
        g.drawString("D", (float) tx, (float) ty);
        g.setColor(new Color(0xF2B45A));
        g.fill(new Ellipse2D.Double(tx + w + dot * 0.15, ty - dot, dot, dot));
        g.dispose();
    }

    /** Window icons in several sizes, so every OS picks a sharp one. */
    public static List<Image> appIcons() {
        List<Image> list = new ArrayList<>();
        for (int s : new int[] { 16, 24, 32, 48, 64, 128, 256 }) {
            BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            paintLogo(g, 0, 0, s);
            g.dispose();
            list.add(img);
        }
        return list;
    }
}
