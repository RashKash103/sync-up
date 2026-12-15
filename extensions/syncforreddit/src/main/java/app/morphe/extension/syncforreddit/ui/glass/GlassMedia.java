package app.morphe.extension.syncforreddit.ui.glass;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.SeekBar;

import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.syncforreddit.ui.navigation.Frost;

/**
 * The glass look in the picture and video viewer and in the album: dark glass, whatever the
 * theme, since a picture wants a dark frame.
 *
 * <p>The viewer's row of actions becomes a pill floating over the bottom of the picture, its
 * details sheet a rounded pane, and its loose buttons round bubbles. A video's seek bar sits in a
 * glass track. The album's toolbar is a pane rounded at its foot, and its grid a set of rounded
 * tiles. Everything is found by the ids Sync's layouts give it, and given back as it was when the
 * look is turned off.
 */
final class GlassMedia {
    private static final int EDGE = 0x2EFFFFFF;
    private static final int RIPPLE = 0x33FFFFFF;
    /** Behind a picture in the album's grid, in place of Sync's mid gray. */
    private static final int TILE = 0xFF1A1A1C;

    /** The viewer's row of actions, floated as a pill. */
    private static final String ACTIONS = "image_toolbar_bottom_card";
    private static final String[] ACTION_BUTTONS = {
            "image_action_comments", "image_action_external", "image_action_copy",
            "image_action_share", "image_action_save",
    };
    /** The sheet of details the viewer pulls up. */
    private static final String SHEET = "image_bottomsheet_content";
    /** Loose buttons over the picture or a video. */
    private static final String[] BUBBLES = {
            "image_options_button", "image_gif_back", "image_gif_volume", "image_hd",
            "image_gif_controls",
            "image_options_alt_download_button",
    };
    /** A video's seek bar and the strip it sits in. */
    private static final String SEEK_TRACK = "image_gif_seek_wrapper";
    private static final String SEEK = "image_gif_seek";
    /** The album's toolbar and grid. */
    private static final String TOOLBAR = "toolbar";
    private static final String TILE_WRAPPER = "image_view_wrapper";

    private static final float SIDE_DP = 16;
    private static final float BELOW_DP = 12;

    /** What each floated view's layout asked for, to be given back. */
    private static final Map<View, int[]> margins = new WeakHashMap<>();

    /** Which floated views have been asked to blur behind them. */
    private static final Map<View, Boolean> frosted = new WeakHashMap<>();

    /** The least of each sheet that has been seen showing, which is how far it peeks. */
    private static final Map<View, Integer> peeks = new WeakHashMap<>();

    /** @return How far open a sheet is, from 0 where it peeks to 1 where it is all showing. */
    private static float openness(View sheet) {
        // Read against the window, since what is moved may be a parent of this view.
        int[] at = new int[2];
        sheet.getLocationInWindow(at);
        int showing = sheet.getRootView().getHeight() - at[1];
        int whole = sheet.getHeight();
        if (showing <= 0 || whole <= 0) return -1f;
        Integer peek = peeks.get(sheet);
        if (peek == null || showing < peek) {
            peek = showing;
            peeks.put(sheet, peek);
        }
        if (whole <= peek) return -1f;
        return Math.max(0f, Math.min(1f, (showing - peek) / (float) (whole - peek)));
    }

    private GlassMedia() {}

    static void dress(View root, boolean on, float density) {
        // The buttons that change their picture, morphing between the two.
        for (View button : GlassLook.all(root, "image_options_button")) {
            GlassMorph.follow(button, MorphIcon.CHEVRON_TO_CLOSE, GlassMorph.CLOSED);
        }
        for (View button : GlassLook.all(root, "image_gif_controls")) {
            GlassMorph.follow(button, MorphIcon.PAUSE_TO_PLAY, GlassMorph.PLAY);
        }
        for (View button : GlassLook.all(root, "image_gif_volume")) {
            GlassMorph.follow(button, MorphIcon.SOUND_TO_MUTE, GlassMorph.MUTED);
        }
        for (View actions : GlassLook.all(root, ACTIONS)) {
            if (on) {
                float radius = 999 * density;
                GlassLook.wear(actions, () -> pane(radius, density, true));
                lift(actions, density);
                if (actions.getElevation() != 0) actions.setElevation(0);
                round(actions, radius);
                if (!frosted.containsKey(actions)) {
                    frosted.put(actions, Frost.behind(actions, true));
                }
            } else {
                unfloat(actions);
                GlassLook.giveBack(actions);
                if (frosted.remove(actions) == Boolean.TRUE) {
                    Frost.behind(actions, false);
                }
                actions.setClipToOutline(false);
            }
        }
        for (String name : ACTION_BUTTONS) {
            for (View button : GlassLook.all(root, name)) {
                if (on) GlassMotion.pressable(button); else GlassMotion.unpressable(button);
            }
        }
        // Sync paints a view of its own behind the details sheet as it is dragged, darker the
        // further it is pulled up, which covered the glass with Sync's old panel. It is taken
        // away on every frame, since Sync paints it afresh on every frame of a drag.
        for (View behind : GlassLook.all(root, "bottom")) {
            if (on) {
                if (behind.getBackground() != null) behind.setBackground(null);
            }
        }

        // The button opening and closing the details sheet turns with the sheet as it moves,
        // rather than once it has stopped: Sync only changes its picture when the sheet settles.
        for (View sheet : GlassLook.all(root, SHEET)) {
            float open = openness(sheet);
            if (open > 0f && open < 1f) {
                for (View button : GlassLook.all(root, "image_options_button")) {
                    GlassMorph.hold(button, open);
                }
            }
        }

        // The details sheet stops above the navigation bar, so a pane squared off at its foot
        // read as reaching for an edge it never meets. It floats instead, rounded all round and
        // in from the sides and the bottom, and its contents are padded by as much.
        for (View sheet : GlassLook.all(root, SHEET)) {
            int side = Math.round(GlassConfig.sideDp * density);
            if (on) {
                float radius = (GlassConfig.cornerDp + 8) * density;
                GlassLook.wear(sheet, () -> new android.graphics.drawable.InsetDrawable(
                        pane(radius, density, false), side, 0, side, side));
                pad(sheet, side);
                readable(sheet, density);
            } else {
                GlassLook.giveBack(sheet);
                pad(sheet, 0);
            }
        }
        for (String name : BUBBLES) {
            for (View button : GlassLook.all(root, name)) {
                if (on) {
                    GlassLook.wear(button, () -> bubble(density));
                    GlassMotion.pressable(button);
                } else {
                    GlassLook.giveBack(button);
                    GlassMotion.unpressable(button);
                }
            }
        }
        // The seek bar's own strip is left as it is: it sits on the edge of the details pane,
        // and a pane of its own was taller than the bar and overlapped it.
        for (View track : GlassLook.all(root, SEEK_TRACK)) {
            unfloat(track);
            GlassLook.giveBack(track);
        }
        for (View seek : GlassLook.all(root, SEEK)) {
            if (on && seek instanceof SeekBar) {
                SeekBar bar = (SeekBar) seek;
                ColorStateList white = ColorStateList.valueOf(Color.WHITE);
                if (!white.equals(bar.getProgressTintList())) {
                    bar.setProgressTintList(white);
                    bar.setThumbTintList(white);
                    bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x55FFFFFF));
                }
            }
        }
        // The album's toolbar is clear, and each of its buttons is a bubble of its own: a pane
        // across the whole top for a single button in one corner was mostly empty glass.
        for (View toolbar : GlassLook.all(root, TOOLBAR)) {
            if (on) {
                GlassLook.wear(toolbar, (Drawable) null);
            } else {
                GlassLook.giveBack(toolbar);
            }
            buttonsOf(toolbar, on, density, 4);
        }
        for (View tile : GlassLook.all(root, TILE_WRAPPER)) {
            if (on) {
                round(tile, GlassConfig.innerDp() * density);
            } else {
                tile.setClipToOutline(false);
            }
        }
        // The album's grid holds its tiles in rows of its own, which the walk for ids stops
        // short of, so its tiles are reached through it.
        for (View grid : GlassLook.all(root, "image_grid")) {
            if (!(grid instanceof ViewGroup)) continue;
            ViewGroup tiles = (ViewGroup) grid;
            for (int at = 0; at < tiles.getChildCount(); at++) {
                View tile = tiles.getChildAt(at).findViewById(GlassLook.id(TILE_WRAPPER));
                if (tile == null) continue;
                if (on) {
                    round(tile, GlassConfig.innerDp() * density);
                    GlassLook.wear(tile, () -> new android.graphics.drawable.ColorDrawable(TILE));
                    GlassMotion.pressable(tiles.getChildAt(at));
                } else {
                    GlassLook.giveBack(tile);
                    tile.setClipToOutline(false);
                    GlassMotion.unpressable(tiles.getChildAt(at));
                }
            }
        }
    }

    /** Gives every button in a toolbar a bubble, or takes it away. */
    private static void buttonsOf(View view, boolean on, float density, int depth) {
        if (!(view instanceof ViewGroup) || depth == 0) {
            return;
        }
        ViewGroup group = (ViewGroup) view;
        for (int at = 0; at < group.getChildCount(); at++) {
            View child = group.getChildAt(at);
            String name = child.getClass().getName();
            if (child instanceof android.widget.ImageButton || name.contains("ActionMenuItemView")) {
                if (on) {
                    GlassLook.wear(child, () -> bubble(density));
                    GlassMotion.pressable(child);
                } else {
                    GlassLook.giveBack(child);
                    GlassMotion.unpressable(child);
                }
            } else {
                buttonsOf(child, on, density, depth - 1);
            }
        }
    }

    /** How far each view's own padding was added to, so it is added once. */
    private static final Map<View, Integer> padded = new WeakHashMap<>();

    /** Adds this much to a view's padding at the sides and the foot, in place of what was. */
    private static void pad(View view, int by) {
        Integer was = padded.get(view);
        int already = was == null ? 0 : was;
        if (already == by) return;
        view.setPadding(view.getPaddingLeft() - already + by, view.getPaddingTop(),
                view.getPaddingRight() - already + by, view.getPaddingBottom() - already + by);
        if (by == 0) padded.remove(view); else padded.put(view, by);
    }

    /** Moves a full-width strip in from the sides and up from the bottom. */
    private static void lift(View view, float density) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (!(params instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams around = (ViewGroup.MarginLayoutParams) params;
        int side = Math.round(SIDE_DP * density);
        int below = Math.round(BELOW_DP * density);
        if (around.leftMargin == side && around.bottomMargin == below) return;
        if (!margins.containsKey(view)) {
            margins.put(view, new int[] {around.leftMargin, around.topMargin,
                    around.rightMargin, around.bottomMargin});
        }
        around.setMargins(side, around.topMargin, side, below);
        view.setLayoutParams(around);
    }

    private static void unfloat(View view) {
        int[] was = margins.remove(view);
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (was != null && params instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) params).setMargins(was[0], was[1], was[2], was[3]);
            view.setLayoutParams(params);
        }
    }

    private static void round(View view, float radius) {
        if (view.getClipToOutline()) return;
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View of, Outline outline) {
                outline.setRoundRect(0, 0, of.getWidth(), of.getHeight(),
                        Math.min(radius, Math.min(of.getWidth(), of.getHeight()) / 2f));
            }
        });
        view.setClipToOutline(true);
    }

    /** The fill each details pane was last given, since asking the pane needs Android 7. */
    private static final java.util.Map<Drawable, Integer> filled = new java.util.WeakHashMap<>();

    /** The glass the details are drawn on once they are open, whatever the bar is collapsed. */
    private static final int OPEN_FILL = 0x661C1C1E;

    /**
     * Nearly clear and buttons only are for the collapsed bar: over a picture the details can
     * not be read through them. The sheet's glass grows from the chosen fill to the normal one
     * as it is pulled open, following the drag rather than jumping.
     */
    private static void readable(View sheet, float density) {
        if (!(sheet.getBackground() instanceof android.graphics.drawable.InsetDrawable)) return;
        Drawable inner = ((android.graphics.drawable.InsetDrawable) sheet.getBackground()).getDrawable();
        if (!(inner instanceof GradientDrawable)) return;
        int closed = GlassConfig.mediaFill;
        int open = (closed >>> 24) >= (OPEN_FILL >>> 24) ? closed : OPEN_FILL;
        if (closed == open) return;
        float at = Math.max(0f, openness(sheet));
        int alpha = Math.round((closed >>> 24) + ((open >>> 24) - (closed >>> 24)) * at);
        int fill = (alpha << 24) | (open & 0x00FFFFFF);
        GradientDrawable pane = (GradientDrawable) inner;
        Integer had = filled.get(pane);
        if (had == null || had != fill) {
            filled.put(pane, fill);
            pane.setColor(fill);
            pane.setStroke(Math.max(1, Math.round(density)),
                    (Math.round((EDGE >>> 24) * Math.max(at, closed == 0 ? 0f : 1f)) << 24)
                            | (EDGE & 0x00FFFFFF));
        }
    }

    private static Drawable pane(float radius, float density, boolean pressable) {
        GradientDrawable pane = new GradientDrawable();
        pane.setCornerRadius(radius);
        pane.setColor(GlassConfig.mediaFill);
        if (GlassConfig.mediaFill != 0) {
            pane.setStroke(Math.max(1, Math.round(density)), EDGE);
        }
        if (!pressable) return pane;
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(radius);
        mask.setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), pane, mask);
    }

    private static Drawable topPane(float radius, float density) {
        GradientDrawable pane = new GradientDrawable();
        pane.setCornerRadii(new float[] {radius, radius, radius, radius, 0, 0, 0, 0});
        pane.setColor(GlassConfig.mediaFill);
        if (GlassConfig.mediaFill != 0) {
            pane.setStroke(Math.max(1, Math.round(density)), EDGE);
        }
        return pane;
    }

    private static Drawable bottomPane(float radius, float density) {
        GradientDrawable pane = new GradientDrawable();
        pane.setCornerRadii(new float[] {0, 0, 0, 0, radius, radius, radius, radius});
        pane.setColor(GlassConfig.mediaFill);
        if (GlassConfig.mediaFill != 0) {
            pane.setStroke(Math.max(1, Math.round(density)), EDGE);
        }
        return pane;
    }

    private static Drawable bubble(float density) {
        // Kept even where the panes are not, so the buttons can still be seen over a picture.
        int fill = GlassConfig.mediaFill == 0 ? 0x661C1C1E : GlassConfig.mediaFill;
        Bubble round = new Bubble(fill, EDGE, Math.max(1f, density), 2 * density, 22 * density);
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), round, null);
    }
}
