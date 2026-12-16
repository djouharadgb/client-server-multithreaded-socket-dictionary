package gui.theme;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Design system of the desktop client: colours, typography, spacing and motion.
 * Every component takes its values from here, never from hard-coded literals.
 */
public final class Theme {

    private Theme() { }

    // ------------------------------------------------------------------ palette

    /** White background of the reading area. */
    public static final Color BG = new Color(0xFFFFFF);
    /** Very light cool grey for the sidebar. */
    public static final Color SIDEBAR = new Color(0xF6F7F9);
    /** White surfaces (search field, inputs). */
    public static final Color SURFACE = new Color(0xFFFFFF);
    /** Hover tint on the paper background. */
    public static final Color HOVER = new Color(0xF0F1F4);

    public static final Color BORDER = new Color(0xE5E7EB);
    public static final Color BORDER_STRONG = new Color(0xD2D5DC);

    /** Deep ink: titles and the looked-up word. */
    public static final Color INK = new Color(0x1D1E24);
    /** Body text. */
    public static final Color INK_SOFT = new Color(0x45474F);
    /** Secondary information. */
    public static final Color MUTED = new Color(0x737784);
    /** Placeholder and disabled text. */
    public static final Color FAINT = new Color(0xA6AAB4);

    /** Muted indigo accent. */
    public static final Color ACCENT = new Color(0x4C56A8);
    public static final Color ACCENT_DARK = new Color(0x3C4590);
    public static final Color ACCENT_SOFT = new Color(0xE9EAF6);

    public static final Color SUCCESS = new Color(0x3E8A5C);
    public static final Color WARNING = new Color(0xB97A1E);
    public static final Color WARNING_SOFT = new Color(0xF6ECDA);
    public static final Color ERROR = new Color(0xB04A48);
    public static final Color ERROR_SOFT = new Color(0xF5E3E1);

    /** Decorative glyphs in the background. */
    public static final Color WATERMARK = new Color(0xF3F4F7);

    // ------------------------------------------------------------------ spacing & shape

    public static final int RADIUS = 10;
    public static final int RADIUS_SMALL = 7;
    public static final int CONTENT_WIDTH = 660;
    public static final int SIDEBAR_WIDTH = 224;

    // ------------------------------------------------------------------ motion (ms)

    public static final int FAST = 140;
    public static final int MEDIUM = 260;
    public static final int SLOW = 420;

    // ------------------------------------------------------------------ typography

    private static final String[] SANS = {
        "Inter", "Segoe UI", "SF Pro Text", "Helvetica Neue", "Noto Sans", "Cantarell", "Ubuntu", "DejaVu Sans"
    };
    private static final String[] SANS_SEMIBOLD = {
        "Inter SemiBold", "Segoe UI Semibold", "Noto Sans SemiBold"
    };
    private static final String[] SERIF = {
        "Noto Serif", "Source Serif 4", "Source Serif Pro", "Georgia", "Cambria", "Liberation Serif", "DejaVu Serif"
    };

    private static final Set<String> INSTALLED = new HashSet<>(Arrays.asList(
            GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
    private static final String SANS_FAMILY = pick(SANS, Font.SANS_SERIF);
    private static final String SEMIBOLD_FAMILY = pick(SANS_SEMIBOLD, null);
    private static final String SERIF_FAMILY = pick(SERIF, Font.SERIF);

    private static String pick(String[] candidates, String fallback) {
        for (String c : candidates) if (INSTALLED.contains(c)) return c;
        return fallback;
    }

    public static Font sans(float size) {
        return new Font(SANS_FAMILY, Font.PLAIN, 1).deriveFont(size);
    }

    /** Medium/semibold weight when the font has one, bold otherwise. */
    public static Font sansStrong(float size) {
        if (SEMIBOLD_FAMILY != null) return new Font(SEMIBOLD_FAMILY, Font.PLAIN, 1).deriveFont(size);
        return new Font(SANS_FAMILY, Font.BOLD, 1).deriveFont(size);
    }

    public static Font serif(float size) {
        return new Font(SERIF_FAMILY, Font.PLAIN, 1).deriveFont(size);
    }

    public static Font serifBold(float size) {
        return new Font(SERIF_FAMILY, Font.BOLD, 1).deriveFont(size);
    }

    /** Small uppercase label with letter spacing ("DEFINITION"). */
    public static Font label(float size) {
        Map<TextAttribute, Object> attrs = new HashMap<>();
        attrs.put(TextAttribute.TRACKING, 0.12f);
        return sansStrong(size).deriveFont(attrs);
    }

    // ------------------------------------------------------------------ helpers

    /** Turns on anti-aliasing for shapes and text. Returns the same graphics for chaining. */
    public static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g2;
    }

    /** Linear mix of two colours (t = 0 gives a, t = 1 gives b). */
    public static Color mix(Color a, Color b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
                Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    public static Color alpha(Color c, float a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(255 * Math.max(0f, Math.min(1f, a))));
    }
}
