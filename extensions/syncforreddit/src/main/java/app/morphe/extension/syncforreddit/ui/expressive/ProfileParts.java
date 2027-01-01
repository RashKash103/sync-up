package app.morphe.extension.syncforreddit.ui.expressive;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/**
 * What the Expressive style draws on a profile's page: its tabs as a connected button group, and
 * the pages behind them as segmented groups, the way it draws the settings.
 */
public final class ProfileParts {
    /** The gap between two segments, and between two buttons of a connected group. */
    public static final float GAP_DP = 2;

    private ProfileParts() {}

    /** @return Whether the Expressive style is in this build and is the style chosen. */
    public static boolean on() {
        return ExpressiveConfig.styled();
    }

    /**
     * A tab: one button of a connected group. The two at the ends are round on their outer side
     * and the corners between are small, a press squeezes them, and the chosen one springs out
     * to a full round in the secondary container, as a cast vote does.
     */
    public static TextView tab(Context context, String says, boolean first, boolean last) {
        boolean dark = t7.s.e();
        float density = context.getResources().getDisplayMetrics().density;
        TextView tab = new TextView(context);
        tab.setText(says);
        tab.setSingleLine(true);
        tab.setGravity(Gravity.CENTER);
        tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        try {
            Typeface medium = t7.r0.d(2);
            if (medium != null) tab.setTypeface(medium);
        } catch (Throwable ex) {
            // Drawn in Android's own font.
        }
        int side = Math.round(16 * density);
        tab.setPadding(side, 0, side, 0);
        tab.setMinimumHeight(Math.round(40 * density));

        Morph shape = new Morph();
        for (int corner = 0; corner < 4; corner++) {
            boolean outer = corner == 0 || corner == 3 ? first : last;
            shape.rest[corner] = outer ? 0.5f : 0.2f;
            shape.pressed[corner] = outer ? 0.3f : 0.1f;
            shape.chosenRadii[corner] = 0.5f;
        }
        shape.fill = Colors.containerHigh(dark);
        shape.chosenFill = Colors.secondaryContainer(dark);
        shape.layer = Colors.stateLayer(dark);
        tab.setBackground(shape);
        return tab;
    }

    /** Marks a tab chosen or not, springing there where it is asked to move. */
    public static void choose(TextView tab, boolean chosen, boolean move) {
        boolean dark = t7.s.e();
        tab.setTextColor(chosen ? Colors.onSecondaryContainer(dark)
                : Colors.onSurfaceVariant(dark));
        Drawable shape = tab.getBackground();
        if (!(shape instanceof Morph)) return;
        if (move) ((Morph) shape).chosen(chosen);
        else ((Morph) shape).settleChosen(chosen);
    }

    /** One segment of a group: round where the group ends, and nearly square between. */
    public static void segment(View row, boolean first, boolean last) {
        boolean dark = t7.s.e();
        float density = row.getResources().getDisplayMetrics().density;
        float outer = 20 * density;
        float inner = 4 * density;
        row.setBackground(Parts.segment(Colors.segment(dark), first ? outer : inner,
                last ? outer : inner, Math.round(GAP_DP / 2 * density), dark));
    }

    /** The fill of a chip on a segment, and of the words on it. */
    public static int chip() {
        return Colors.secondaryContainer(t7.s.e());
    }

    /** Material's loading indicator, turning through its shapes. */
    public static Drawable loading() {
        return new Loading(0, Colors.primary(t7.s.e()));
    }
}
