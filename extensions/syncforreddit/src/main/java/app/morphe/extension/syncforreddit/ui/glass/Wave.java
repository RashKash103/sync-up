package app.morphe.extension.syncforreddit.ui.glass;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * A soft band of the button's color that runs out across a whole card from a button that was
 * pressed, and comes back faintly off the card's edges.
 *
 * <p>Drawn in the card's overlay, so it is over everything in the card and cut to the card's
 * rounded outline. The echoes from the edges are the same band drawn from the button's
 * reflection in each edge, which is what a wave meeting a wall looks like, and each is fainter
 * than the ring itself.
 */
final class Wave extends Drawable {
    private static final long MS = 1100;
    private static final float ECHO = 0.4f;
    /** The band's alpha as it leaves the button, out of 255. */
    private static final int PEAK = 72;

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float x;
    private final float y;
    private final float width;
    private final int color;
    private float progress;

    private Wave(float x, float y, int color, float width) {
        this.x = x;
        this.y = y;
        this.color = color;
        this.width = width;
    }

    /** Sends a ripple across the card from this point, in the card's own coordinates. */
    static void across(View card, float x, float y, int color) {
        float density = card.getResources().getDisplayMetrics().density;
        Wave wave = new Wave(x, y, color, 36 * density);
        wave.setBounds(0, 0, card.getWidth(), card.getHeight());
        card.getOverlay().add(wave);
        ValueAnimator running = ValueAnimator.ofFloat(0f, 1f);
        running.setDuration(Math.round(MS * GlassConfig.speed));
        running.setInterpolator(new DecelerateInterpolator(1.2f));
        running.addUpdateListener(animation -> {
            wave.progress = (float) animation.getAnimatedValue();
            wave.invalidateSelf();
            card.invalidate();
        });
        running.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                card.getOverlay().remove(wave);
            }
        });
        running.start();
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect bounds = getBounds();
        float w = bounds.width();
        float h = bounds.height();
        float reach = (float) Math.hypot(Math.max(x, w - x), Math.max(y, h - y)) + width;
        float radius = Math.max(1f, reach * progress);
        // Strongest as it leaves the button, and gone by the time it reaches the far corner.
        float fade = 1f - progress;
        int strength = Math.round(PEAK * fade * fade);
        // Solid at first, as the disc that grows out of the button, then hollowing into a band
        // as it carries across the card.
        float band = width + radius * 0.8f * fade * fade;
        band(canvas, x, y, radius, band, strength);
        // The same band coming back off each edge, from the button's reflection in it. Each is
        // only inside the card once the band has reached that edge.
        int echo = Math.round(strength * ECHO);
        band(canvas, -x, y, radius, band, echo);
        band(canvas, 2 * w - x, y, radius, band, echo);
        band(canvas, x, -y, radius, band, echo);
        band(canvas, x, 2 * h - y, radius, band, echo);
    }

    /** A soft ring of color, clear inside and out, feathered on both sides of its middle. */
    private void band(Canvas canvas, float cx, float cy, float radius, float thick, int alpha) {
        if (alpha <= 0 || radius <= 1f) return;
        int rgb = color & 0x00FFFFFF;
        float inner = Math.max(0f, (radius - thick) / radius);
        float middle = Math.max(inner, (radius - Math.min(thick, width) / 2f) / radius);
        ring.setShader(new android.graphics.RadialGradient(cx, cy, radius,
                new int[] {rgb, rgb, rgb | (alpha << 24), rgb},
                new float[] {0f, inner, middle, 1f},
                android.graphics.Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, ring);
        ring.setShader(null);
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(@Nullable ColorFilter filter) {}

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
