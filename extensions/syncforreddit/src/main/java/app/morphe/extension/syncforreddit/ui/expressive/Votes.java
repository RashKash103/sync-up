package app.morphe.extension.syncforreddit.ui.expressive;

import android.graphics.drawable.Drawable;
import android.view.View;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The up and down arrows under a post as Material 3 Expressive's connected button group: two
 * halves 2dp apart on the tonal container, round at the group's ends and 8dp at the inner
 * corners, squeezing to 4dp as one is pressed and rounding fully once its vote is cast.
 */
final class Votes {
    private Votes() {}

    private static final Map<View, Boolean> worn = new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    static boolean nothingWorn() {
        return worn.isEmpty() && inked.isEmpty();
    }

    static void dress(View root, boolean on, boolean dark, float density) {
        for (int side = 0; side < 2; side++) {
            boolean up = side == 0;
            for (View button : ExpressiveLook.all(root, Press.VOTES[side])) {
                if (!on) {
                    if (worn.remove(button) != null) ExpressiveLook.giveBack(button);
                    // Sync paints the arrow again the next time it binds the post.
                    inked.remove(button);
                    continue;
                }
                boolean fresh = !worn.containsKey(button);
                worn.put(button, Boolean.TRUE);
                ExpressiveLook.wear(button, () -> half(up, dark, density));
                Drawable worn = button.getBackground();
                if (worn instanceof Morph) {
                    boolean voted = app.morphe.extension.syncforreddit.ui.glass.GlassVotes
                            .isVoted(button);
                    if (fresh) ((Morph) worn).settleChosen(voted);
                    else ((Morph) worn).chosen(voted);
                    inkOnTheFill(button, voted, dark);
                }
            }
        }
    }

    /** The filter each voted arrow was given, so it is set once rather than every frame. */
    private static final Map<View, android.graphics.ColorFilter> inked =
            new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    /**
     * A cast vote's arrow in the color made for the fill behind it. Sync paints it in its own
     * vote color, orange by default, which on the chosen half's secondary container sat beside a
     * score in the theme's color: three accents in one control. An arrow not voted is left as
     * Sync draws it, since Sync paints it again as the vote is taken back.
     */
    private static void inkOnTheFill(View button, boolean voted, boolean dark) {
        if (!(button instanceof android.widget.ImageView)) return;
        android.widget.ImageView arrow = (android.widget.ImageView) button;
        android.graphics.ColorFilter ours = inked.get(button);
        if (!voted) {
            if (ours != null) inked.remove(button);
            return;
        }
        if (ours != null && arrow.getColorFilter() == ours) return;
        ours = new android.graphics.PorterDuffColorFilter(Colors.onSecondaryContainer(dark),
                android.graphics.PorterDuff.Mode.SRC_IN);
        inked.put(button, ours);
        arrow.setColorFilter(ours);
    }

    private static Morph half(boolean up, boolean dark, float density) {
        Morph morph = new Morph();
        morph.shares = false;
        float tall = 40 * density;
        float full = tall / 2f;
        float innerRest = 8 * density;
        float innerPressed = 4 * density;
        // Top-left, top-right, bottom-right, bottom-left.
        int[] outer = up ? new int[] {0, 3} : new int[] {1, 2};
        int[] inner = up ? new int[] {1, 2} : new int[] {0, 3};
        for (int corner : outer) {
            morph.rest[corner] = full;
            morph.pressed[corner] = full;
            morph.chosenRadii[corner] = full;
        }
        for (int corner : inner) {
            morph.rest[corner] = innerRest;
            morph.pressed[corner] = innerPressed;
            morph.chosenRadii[corner] = full;
        }
        morph.fill = Colors.containerHigh(dark);
        morph.chosenFill = Colors.secondaryContainer(dark);
        morph.layer = Colors.stateLayer(dark);
        // 40dp tall, centered down the button, and 1dp in from the side the two meet on.
        float gap = density;
        if (up) {
            morph.inset[0] = 4 * density;
            morph.inset[2] = gap;
        } else {
            morph.inset[0] = gap;
            morph.inset[2] = 4 * density;
        }
        morph.tallest = tall;
        return morph;
    }
}
