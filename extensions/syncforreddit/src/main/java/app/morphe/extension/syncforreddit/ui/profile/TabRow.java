package app.morphe.extension.syncforreddit.ui.profile;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.laurencedawson.reddit_sync.ui.views.responsive.chips.ContentChip;
import com.laurencedawson.reddit_sync.ui.views.util.ConsumingHorizontalScrollView;

import java.util.ArrayList;
import java.util.List;

import app.morphe.extension.syncforreddit.ui.expressive.ProfileParts;

/**
 * A row of tabs, drawn as each style draws one.
 *
 * <p>Sync's own tabs, the ones along the foot of a tablet's second pane, are its chips in a row
 * that scrolls, with the chosen one filled. These are the same chips in the same scroller, so
 * Stock draws them as Sync does and Glass draws them as it does every other chip. Expressive has
 * a component for exactly this, the connected button group, which it already draws votes with.
 *
 * <p>A tap changes the two tabs it concerns and nothing else, so a press is seen through, and
 * Expressive's shapes spring from one to the other.
 */
final class TabRow extends ConsumingHorizontalScrollView {
    interface Tapped {
        /** @param again Whether the tab tapped was the one already chosen. */
        void on(int tab, boolean again);
    }

    private final LinearLayout row;
    private final List<TextView> tabs = new ArrayList<>();
    private List<String> says = new ArrayList<>();
    /** What the tabs were drawn for: the style and the mode. */
    private int drawnFor = -1;
    private int chosen = -1;
    private int ground;
    private int groundFrom;

    TabRow(Context context) {
        super(context);
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(View.OVER_SCROLL_NEVER);
        setClipToPadding(false);
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        // Where the chips above begin, and the same room over the tabs as under them, since they
        // are drawn on a band of their own once the header has gone. Padding, since a margin on
        // a tab moves it within the row.
        int side = ProfileTabs.dp(context, 16);
        int room = ProfileTabs.dp(context, 8);
        row.setPadding(side, room, side, room);
        addView(row, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static int look() {
        return (ProfileParts.on() ? 2 : 0) + (ProfileTabs.dark() ? 1 : 0);
    }

    /** @return Whether the style or the mode has changed since the tabs were drawn. */
    boolean outOfDate() {
        return drawnFor != look();
    }

    /** Says what the tabs are and which is chosen, making them only where something changed. */
    void show(List<String> wanted, int choose, Tapped tapped) {
        boolean anew = outOfDate() || !wanted.equals(says);
        if (anew) {
            make(wanted, tapped);
        }
        if (choose != chosen || anew) {
            for (int at = 0; at < tabs.size(); at++) {
                boolean on = at == choose;
                if (anew || on || at == chosen) mark(tabs.get(at), on, !anew);
            }
            chosen = choose;
            bringIn(choose, !anew);
        }
    }

    /**
     * What the row is drawn on, from under the status bar down, which Sync paints itself. Only
     * written where it has changed, since it is asked on every frame.
     */
    void behind(int color, int from) {
        if (color == ground && from == groundFrom) return;
        ground = color;
        groundFrom = from;
        setBackground(color >>> 24 == 0 ? null
                : new InsetDrawable(new ColorDrawable(color), 0, from, 0, 0));
    }

    private void make(List<String> wanted, Tapped tapped) {
        drawnFor = look();
        says = new ArrayList<>(wanted);
        tabs.clear();
        row.removeAllViews();
        Context context = getContext();
        boolean expressive = ProfileParts.on();
        for (int at = 0; at < says.size(); at++) {
            TextView tab;
            LinearLayout.LayoutParams where = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (expressive) {
                tab = ProfileParts.tab(context, says.get(at), at == 0, at == says.size() - 1);
                if (at > 0) where.leftMargin = ProfileTabs.dp(context, ProfileParts.GAP_DP);
            } else {
                tab = new ContentChip(context);
                tab.setText(says.get(at));
                if (at > 0) where.leftMargin = ProfileTabs.dp(context, 8);
            }
            tab.setClickable(true);
            tab.setFocusable(true);
            int which = at;
            tab.setOnClickListener(view -> tapped.on(which, which == chosen));
            tabs.add(tab);
            row.addView(tab, where);
        }
    }

    private static void mark(TextView tab, boolean on, boolean move) {
        if (ProfileParts.on()) {
            tab.setSelected(on);
            ProfileParts.choose(tab, on, move);
        } else {
            // Sync's chip colors itself as it is chosen, and Glass follows.
            tab.setSelected(on);
        }
        tab.setContentDescription(tab.getText() + (on ? ", selected" : ""));
    }

    /** Scrolls the chosen tab to the middle, as far as the row goes, so its neighbors show. */
    private void bringIn(int which, boolean move) {
        if (which < 0 || which >= tabs.size()) return;
        View tab = tabs.get(which);
        post(() -> {
            int to = tab.getLeft() + tab.getWidth() / 2 - getWidth() / 2;
            to = Math.max(0, Math.min(to, row.getWidth() - getWidth()));
            if (move) smoothScrollTo(to, 0);
            else scrollTo(to, 0);
        });
    }

    /** A chip that does something, on one of the pages. */
    static ContentChip chip(Context context, String says, int icon) {
        ContentChip chip = new ContentChip(context);
        chip.setText(says);
        if (icon != 0) {
            chip.Q(icon);
        }
        if (ProfileParts.on()) {
            chip.N(ColorStateList.valueOf(ProfileParts.chip()));
        } else if (!ProfilePages.glass()) {
            // The color of the chips on a card, since a chip is otherwise the card's own.
            chip.N(ColorStateList.valueOf(gb.i.i(ProfileTabs.dark())));
        }
        return chip;
    }
}
