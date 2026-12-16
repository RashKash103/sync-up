package app.morphe.extension.syncforreddit.ui.glass;

import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.View;

import java.lang.reflect.Field;

import app.morphe.extension.shared.Logger;

/**
 * Draws one of Sync's preview mock screens as the Glass style would: the wash behind it, each
 * post as a pane of glass with the light edge, and the bottom bar floating as a pill. Sync has
 * colored it in Glass's colors by then, so the text, links, and icons are already right.
 */
final class GlassPreview {
    private GlassPreview() {}

    private static final String[] CARDS = {"contentOne", "contentTwo", "contentThree"};

    static void glaze(View screen, boolean dark) {
        float density = screen.getResources().getDisplayMetrics().density;
        int background;
        int accent;
        try {
            background = gb.i.Q(dark);
            // Asked afresh, since a color just picked may not have reached GlassConfig yet.
            int wash = app.morphe.extension.syncforreddit.ui.theme.ThemeColours.wash();
            accent = wash != 0 ? wash : gb.i.r(dark);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "glass: could not read the preview's colors: " + ex);
            return;
        }
        screen.setBackground(new Aurora(background, accent, dark));
        int fill = GlassLook.fillColor(dark);
        int edge = GlassLook.edgeColor(dark);
        // The preview is about half the size of the real screen, and so are its corners.
        float corner = GlassConfig.cornerDp * density * 0.5f;
        for (String name : CARDS) {
            View card = field(screen, name);
            if (card == null) continue;
            card.setBackground(pane(fill, edge, corner, density));
        }
        View bar = field(screen, "bottomNav");
        if (bar != null) {
            int side = Math.round(6 * density);
            int below = Math.round(3 * density);
            bar.setBackground(new InsetDrawable(pane(fill, edge, 999 * density, density),
                    side, below, side, below));
        }
    }

    /** The rail, the post, and the comment a two-pane preview adds, drawn as glass. */
    static void glazeThread(View rail, View post, View comment, boolean dark) {
        float density = rail.getResources().getDisplayMetrics().density;
        int fill = GlassLook.fillColor(dark);
        int edge = GlassLook.edgeColor(dark);
        float corner = GlassConfig.cornerDp * density * 0.5f;
        post.setBackground(pane(fill, edge, corner, density));
        comment.setBackground(pane(fill, edge, corner, density));
        int side = Math.round(3 * density);
        rail.setBackground(new InsetDrawable(pane(fill, edge, 999 * density, density),
                side, side, side, side));
    }

    private static GradientDrawable pane(int fill, int edge, float corner, float density) {
        GradientDrawable pane = new GradientDrawable();
        pane.setColor(fill);
        pane.setCornerRadius(corner);
        if ((edge >>> 24) != 0) pane.setStroke(Math.max(1, Math.round(density * 0.75f)), edge);
        return pane;
    }

    private static View field(View screen, String name) {
        try {
            Field field = screen.getClass().getDeclaredField(name);
            field.setAccessible(true);
            Object value = field.get(screen);
            return value instanceof View ? (View) value : null;
        } catch (Throwable ex) {
            return null;
        }
    }
}
