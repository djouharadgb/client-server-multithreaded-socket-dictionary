package gui.components;

import javax.swing.Timer;

/**
 * Minimal animation engine on top of the Swing timer (so every frame runs on the
 * Event Dispatch Thread and can touch components safely).
 *
 *   Anim a = Anim.run(260, Anim.EASE_OUT, p -> { panel.setAlpha(p); }, null);
 *   a.stop();
 */
public final class Anim {

    /** Receives the eased progress, from 0 to 1. */
    public interface Frame { void apply(float progress); }

    public interface Easing { float ease(float t); }

    public static final Easing LINEAR = t -> t;
    public static final Easing EASE_OUT = t -> 1 - (1 - t) * (1 - t) * (1 - t);
    public static final Easing EASE_IN_OUT = t -> t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;

    /** Set to true to jump straight to the end of every animation (tests, reduced motion). */
    public static volatile boolean disabled = Boolean.getBoolean("dictionnaire.noAnimations");

    private final Timer timer;

    private Anim(Timer timer) { this.timer = timer; }

    public static Anim run(int durationMs, Easing easing, Frame frame, Runnable onEnd) {
        if (disabled || durationMs <= 0) {
            frame.apply(1f);
            if (onEnd != null) onEnd.run();
            return new Anim(null);
        }
        final long start = System.nanoTime();
        final Timer[] holder = new Timer[1];
        holder[0] = new Timer(15, e -> {
            float t = Math.min(1f, (System.nanoTime() - start) / 1_000_000f / durationMs);
            frame.apply(easing.ease(t));
            if (t >= 1f) {
                holder[0].stop();
                if (onEnd != null) onEnd.run();
            }
        });
        holder[0].setInitialDelay(0);
        holder[0].start();
        return new Anim(holder[0]);
    }

    /** Stops the animation where it is (the end callback is not called). */
    public void stop() {
        if (timer != null) timer.stop();
    }

    public boolean isRunning() {
        return timer != null && timer.isRunning();
    }

    /** Convenience: stops a possibly-null animation. */
    public static void stop(Anim a) {
        if (a != null) a.stop();
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
