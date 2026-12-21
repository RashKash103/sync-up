package app.morphe.extension.syncforreddit.ui.navigation;

import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;
import app.morphe.extension.syncforreddit.ui.ScreenMap;

/**
 * Sync's comment navigation bar, the row along the foot of a thread (issue #82): which of its
 * buttons show, Top and Refresh beside Sync's own, one pill or Sync's separate pieces,
 * horizontal or vertical, its size, and whose colors it wears.
 *
 * <p>The bar is Sync's {@code CommentsNavigationView}, whose parts keep their ButterKnife ids:
 * {@code nav_collapse}, {@code inner_wrapper} holding {@code nav_previous}, {@code nav_icon} and
 * {@code nav_next}, and {@code nav_reply}. Nothing is moved out of it: Sync's own listeners and
 * animations keep the views they were bound to. Sync colors the bar in its {@code e()}, which
 * calls this at its end, and calls {@code e()} again where its theme changes; a change of a
 * setting here has {@code e()} run again, so Sync's colors come back before ours are laid on.
 */
public final class CommentBar {
    private static final String PREFIX = "sync_up_comment_bar";
    static final String SHAPE = PREFIX + "_shape";
    static final String DIRECTION = PREFIX + "_direction";
    static final String SIZE = PREFIX + "_size";
    static final String COLORS = PREFIX + "_colors";
    static final String SHOW = PREFIX + "_show_";
    static final String HORIZONTAL = "horizontal";
    static final String VERTICAL = "vertical";

    /** Overridden by the patch. */
    public static boolean isPatchIncluded() {
        return false;
    }

    private CommentBar() {}

    /** Each thread's fragment by the view it was given, for Top and Refresh. */
    private static final Map<View, Object> threads = new ScreenMap<>();

    /** Called as a thread is given its view. */
    public static void commentsShown(Object fragment, View view) {
        if (view != null) threads.put(view, fragment);
    }

    /** What each part had before it was changed, to be given back. */
    private static final Map<View, int[]> sizes = new ScreenMap<>();
    private static final Map<View, int[]> margins = new ScreenMap<>();
    private static final Map<View, int[]> paddings = new ScreenMap<>();
    private static final Map<View, ViewOutlineProvider> outlines = new ScreenMap<>();
    private static final Map<View, Integer> orientations = new ScreenMap<>();
    /** What each bar was last dressed for, so it is only dressed again when that changes. */
    private static final Map<View, String> dressedFor = new ScreenMap<>();
    /** Bars already watched. */
    private static final Map<View, Boolean> watched = new ScreenMap<>();

    private static boolean dressing;

    /** Called at the end of the bar's {@code e()}, where Sync has just colored it. */
    public static void dress(LinearLayout bar) {
        if (!isPatchIncluded() || bar == null || dressing) return;
        dressing = true;
        try {
            dressedFor.put(bar, key());
            apply(bar);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "comment bar: could not dress the bar: " + ex);
        } finally {
            dressing = false;
        }
        watch(bar);
    }

    /** A change of a setting or of light and dark has Sync color the bar again, and this after. */
    private static void watch(LinearLayout bar) {
        if (watched.put(bar, Boolean.TRUE) != null) return;
        bar.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!bar.isAttachedToWindow()) {
                    bar.getViewTreeObserver().removeOnPreDrawListener(this);
                    return true;
                }
                foot(bar);
                String now = key();
                if (!now.equals(dressedFor.get(bar))) {
                    try {
                        ((com.laurencedawson.reddit_sync.ui.views.comments.CommentsNavigationView) bar).e();
                    } catch (Throwable ex) {
                        dress(bar);
                    }
                }
                return true;
            }
        });
    }

    private static String key() {
        StringBuilder key = new StringBuilder();
        for (String name : new String[] {SHAPE, DIRECTION, SIZE, COLORS}) {
            key.append(SyncUpSettings.word(name, "")).append('/');
        }
        for (String part : PARTS) key.append(shown(part) ? '1' : '0');
        key.append('/').append(fill()).append('/').append(ink());
        try {
            key.append('/').append(com.laurencedawson.reddit_sync.singleton.SettingsSingleton.x()
                    .commentNavigationPosition);
        } catch (Throwable ignored) {
            // Sync's settings are not loaded yet.
        }
        return key.toString();
    }

    /** Sync's parts and ours, in the order they stand. */
    private static final String[] PARTS = {"collapse", "top", "previous", "mode", "next",
            "refresh", "reply"};

    private static boolean shown(String part) {
        boolean fallback = !"top".equals(part) && !"refresh".equals(part);
        return SyncUpSettings.flag(SHOW + part, fallback);
    }

    private static final String TOP_TAG = "sync-up-comment-bar-top";
    private static final String REFRESH_TAG = "sync-up-comment-bar-refresh";

    private static void apply(LinearLayout bar) {
        float density = bar.getResources().getDisplayMetrics().density;
        View collapse = part(bar, "nav_collapse");
        View inner = part(bar, "inner_wrapper");
        View previous = part(bar, "nav_previous");
        View mode = part(bar, "nav_icon");
        View next = part(bar, "nav_next");
        View reply = part(bar, "nav_reply");
        if (!(inner instanceof LinearLayout) || !(inner.getParent() instanceof LinearLayout)) {
            return;
        }
        LinearLayout middle = (LinearLayout) inner;
        // The row Sync's layout holds the pieces in. The bar around it is fitted to the system
        // bars, so it carries their heights as padding: anything drawn on the bar runs from
        // under the status bar's height above the buttons to the bottom of the screen.
        LinearLayout row = (LinearLayout) middle.getParent();

        int fill = fill();
        int ink = ink();
        boolean pill = "pill".equals(SyncUpSettings.word(SHAPE, "pieces"));
        boolean vertical = VERTICAL.equals(SyncUpSettings.word(DIRECTION, HORIZONTAL));
        float scale = scale();

        // Ours, made once, in the middle beside Sync's arrows: Top first, Refresh last.
        View top = ours(middle, TOP_TAG, PillIcon.Shape.TOP, 0, ink, density,
                () -> toTheTop(bar));
        View refresh = ours(middle, REFRESH_TAG, PillIcon.Shape.REFRESH, -1, ink, density,
                () -> refresh(bar));

        show(collapse, shown("collapse"));
        show(top, shown("top"));
        show(previous, shown("previous"));
        show(mode, shown("mode"));
        show(next, shown("next"));
        show(refresh, shown("refresh"));
        show(reply, shown("reply"));
        // The middle goes where everything in it has.
        boolean any = shown("top") || shown("previous") || shown("mode") || shown("next")
                || shown("refresh");
        show(middle, any);
        if (vertical) scale = Math.min(scale, roomFor(bar, pill));

        int orientation = vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL;
        orient(row, orientation);
        orient(middle, orientation);
        int centered = vertical ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL;
        // Lays out again only where it changes (getGravity is API 24).
        row.setGravity(centered);
        middle.setGravity(centered);

        for (View button : new View[] {collapse, top, previous, mode, next, refresh, reply}) {
            size(button, scale, vertical, pill);
        }

        // Colors: Sync has just painted its own, so only ours are laid on.
        if (fill != 0 && !pill) {
            for (View piece : new View[] {middle, collapse, reply}) {
                if (piece != null) piece.setBackgroundColor(fill);
            }
        }
        // One pill in Sync's colors is all the middle's color, so every icon takes its ink.
        if (ink == 0 && pill) ink = sOwnInk(middle);
        if (ink != 0) {
            for (View button : new View[] {collapse, previous, mode, next, reply}) {
                if (button instanceof ImageView) {
                    ((ImageView) button).setImageTintList(ColorStateList.valueOf(ink));
                }
            }
        }

        // One pill: the pieces lose their own grounds, corners, and gaps, and the row wears one.
        int barFill = fill != 0 ? fill : sOwnFill(middle);
        for (View piece : new View[] {middle, collapse, reply}) {
            if (piece == null) continue;
            if (!outlines.containsKey(piece)) outlines.put(piece, piece.getOutlineProvider());
            if (pill) {
                piece.setBackground(null);
                piece.setOutlineProvider(null);
                piece.setClipToOutline(false);
                margin(piece, NONE);
            } else {
                piece.setOutlineProvider(outlines.get(piece));
                piece.setClipToOutline(true);
                // Vertical, Sync's gaps between the pieces run down rather than across.
                margin(piece, vertical ? TURNED : SYNCS);
            }
        }
        place(row, pill, vertical, scale, density);
        if (pill) {
            Drawable now = row.getBackground();
            GradientDrawable ground = now instanceof PillGround ? (GradientDrawable) now
                    : new PillGround();
            ground.setColor(barFill);
            if (now != ground) row.setBackground(ground);
            row.setOutlineProvider(ROUND_ENDS);
            row.setClipToOutline(true);
            // Lifted as the floating button is, so a pill the color of the page still has an
            // edge; a see-through one would show its shadow through itself.
            float lift = (barFill >>> 24) == 0xFF ? 3 * density : 0;
            if (row.getElevation() != lift) row.setElevation(lift);
        } else if (row.getBackground() instanceof PillGround) {
            row.setBackground(null);
            row.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
            row.setClipToOutline(false);
            row.setElevation(0);
        }
        // An earlier build put the pill on the bar itself.
        if (bar.getBackground() instanceof GradientDrawable) {
            bar.setBackground(null);
            bar.setClipToOutline(false);
        }
    }

    /**
     * The largest scale a column of the buttons shown fits at, below the toolbar and clear of
     * the foot, so a larger column with every button in landscape does not run up over the
     * toolbar.
     */
    private static float roomFor(View bar, boolean pill) {
        int shown = 0;
        for (String part : PARTS) if (shown(part)) shown++;
        if (shown == 0) return 1f;
        // Each button is 56dp long; in pieces the mode button is 40 and the three pieces have
        // two 16dp gaps between them.
        float length = shown * 56f;
        if (!pill) length += 32 - (shown("mode") ? 16 : 0);
        float edge = BUTTON_MARGIN_DP + (BUTTON_DP - PILL_DP) / 2f;
        float room = bar.getResources().getConfiguration().screenHeightDp - 24 - 64 - 2 * edge;
        return room <= 0 ? 1f : Math.max(0.6f, room / length);
    }

    /** How thick the pill is at the regular size: a button's 40dp and 8dp either side. */
    private static final int PILL_DP = 56;
    /** Sync's floating button in a thread: 64dp across, 24dp in from the side and the foot. */
    private static final int BUTTON_DP = 64;
    private static final int BUTTON_MARGIN_DP = 24;

    /**
     * Where the row sits and what room it leaves round its buttons. A pill, and the pieces
     * standing in a column, are lined up on the middle of where Sync's floating button sits, at
     * the side Sync's position puts the bar and as far above the foot; the pieces in a row are
     * Sync's own.
     */
    private static void place(LinearLayout row, boolean pill, boolean vertical, float scale,
            float density) {
        if (!(row.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) row.getLayoutParams();
        if (!margins.containsKey(row)) {
            margins.put(row, new int[] {params.leftMargin, params.topMargin,
                    params.rightMargin, params.bottomMargin});
            paddings.put(row, new int[] {row.getPaddingLeft(), row.getPaddingTop(),
                    row.getPaddingRight(), row.getPaddingBottom()});
        }
        int[] margin;
        int[] padding;
        if (!pill && !vertical) {
            feet.remove(row);
            margin = margins.get(row);
            padding = paddings.get(row);
        } else {
            float thickness = pill ? PILL_DP * scale : 40 * scale;
            int edge = Math.round((BUTTON_MARGIN_DP + (BUTTON_DP - thickness) / 2) * density);
            int position = 2;
            try {
                position = com.laurencedawson.reddit_sync.singleton.SettingsSingleton.x()
                        .commentNavigationPosition;
            } catch (Throwable ex) {
                // Sync's default is the middle, and the right is where the button is.
            }
            margin = new int[] {position == 0 ? edge : 0, 0, position == 2 ? edge : 0, edge};
            feet.put(row, edge);
            // The pill's ends are the buttons' own room; only its sides need any.
            int across = pill ? Math.round((PILL_DP - 40) / 2f * scale * density) : 0;
            padding = vertical ? new int[] {across, 0, across, 0}
                    : new int[] {0, across, 0, across};
        }
        if (params.leftMargin != margin[0] || params.topMargin != margin[1]
                || params.rightMargin != margin[2] || params.bottomMargin != margin[3]) {
            params.setMargins(margin[0], margin[1], margin[2], margin[3]);
            row.setLayoutParams(params);
        }
        if (row.getPaddingLeft() != padding[0] || row.getPaddingTop() != padding[1]
                || row.getPaddingRight() != padding[2] || row.getPaddingBottom() != padding[3]) {
            row.setPadding(padding[0], padding[1], padding[2], padding[3]);
        }
    }

    /** Each row standing on its own, and how far it stands from the screen's sides. */
    private static final Map<View, Integer> feet = new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    /**
     * As far from the foot of the screen as from its side. The bar Sync draws it in fits the
     * system's windows, so it holds the navigation bar's height as bottom padding, and a page
     * that stops above the navigation bar leaves a band under the bar as well: measured from
     * either, the gap under the pill was the side gap and the navigation bar's height more.
     * The margin is what is left once whatever lies below is counted, never less than 4dp, so
     * it clears the gesture handle and three-button navigation alike. Asked each frame, since
     * where the bar sits is only known once it is laid out.
     */
    private static void foot(LinearLayout bar) {
        for (int at = 0; at < bar.getChildCount(); at++) {
            View row = bar.getChildAt(at);
            Integer edge = feet.get(row);
            if (edge == null || !(row.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)
                    || bar.getHeight() == 0) {
                continue;
            }
            int[] on = new int[2];
            bar.getLocationOnScreen(on);
            View root = bar.getRootView();
            int[] rootOn = new int[2];
            root.getLocationOnScreen(rootOn);
            int below = Math.max(0, rootOn[1] + root.getHeight() - (on[1] + bar.getHeight()))
                    + bar.getPaddingBottom();
            float density = bar.getResources().getDisplayMetrics().density;
            int wanted = Math.max(Math.round(4 * density), edge - below);
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) row.getLayoutParams();
            if (params.bottomMargin != wanted) {
                params.bottomMargin = wanted;
                row.setLayoutParams(params);
            }
        }
    }

    /** The pill's ground, told from anything else on the row. */
    private static final class PillGround extends GradientDrawable {
        @Override
        protected void onBoundsChange(android.graphics.Rect bounds) {
            super.onBoundsChange(bounds);
            setCornerRadius(Math.min(bounds.width(), bounds.height()) / 2f);
        }
    }

    /** Round at both ends, along whichever side is the longer. */
    private static final ViewOutlineProvider ROUND_ENDS = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                    Math.min(view.getWidth(), view.getHeight()) / 2f);
        }
    };

    /** The middle piece's own color as Sync painted it, for a pill in Sync's colors. */
    private static int sOwnFill(View middle) {
        Drawable drawn = middle.getBackground();
        if (drawn instanceof android.graphics.drawable.ColorDrawable) {
            return ((android.graphics.drawable.ColorDrawable) drawn).getColor();
        }
        try {
            return gb.i.b();
        } catch (Throwable ex) {
            return 0xFF2B2B2B;
        }
    }

    /** One of ours, made where it is not there yet, or given its ink again where it is. */
    private static View ours(LinearLayout middle, String tag, PillIcon.Shape shape, int at,
            int ink, float density, Runnable tap) {
        View found = middle.findViewWithTag(tag);
        int color = ink != 0 ? ink : sOwnInk(middle);
        float stroke = Math.max(2f, 2 * density);
        if (found instanceof ImageView) {
            Drawable now = ((ImageView) found).getDrawable();
            if (!(now instanceof PillIcon) || ((PillIcon) now).color() != color) {
                ((ImageView) found).setImageDrawable(new PillIcon(shape, color, stroke));
            }
            return found;
        }
        ImageView made = new ImageView(middle.getContext());
        made.setTag(tag);
        made.setImageDrawable(new PillIcon(shape, color, stroke));
        made.setContentDescription(shape == PillIcon.Shape.TOP ? "Top" : "Refresh");
        android.util.TypedValue ripple = new android.util.TypedValue();
        if (middle.getContext().getTheme().resolveAttribute(
                android.R.attr.selectableItemBackgroundBorderless, ripple, true)) {
            made.setBackgroundResource(ripple.resourceId);
        }
        made.setOnClickListener(view -> tap.run());
        // Sync's arrows: 56 by 40dp, the icon 24dp in the middle.
        made.setPadding(Math.round(16 * density), Math.round(8 * density),
                Math.round(16 * density), Math.round(8 * density));
        int width = Math.round(56 * density);
        int height = Math.round(40 * density);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        if (at < 0) middle.addView(made, params);
        else middle.addView(made, at, params);
        return made;
    }

    /** The icons' color as Sync painted the arrows, for ours where nothing else is chosen. */
    private static int sOwnInk(View middle) {
        try {
            return gb.i.v();
        } catch (Throwable ex) {
            return 0xFFFFFFFF;
        }
    }

    private static void show(@Nullable View view, boolean shown) {
        if (view == null) return;
        int wanted = shown ? View.VISIBLE : View.GONE;
        if (view.getVisibility() != wanted) view.setVisibility(wanted);
    }

    private static void orient(LinearLayout layout, int orientation) {
        if (!orientations.containsKey(layout)) orientations.put(layout, layout.getOrientation());
        if (layout.getOrientation() != orientation) layout.setOrientation(orientation);
    }

    /**
     * A button at the chosen size, with the room round its icon scaled alike. Vertical, each is
     * turned on end, Sync's 56 by 40dp becoming 40 by 56, so the column is as thick as the row.
     * In a pill every button takes the same length, Sync's narrower mode button among them, so
     * the icons stand evenly along it.
     */
    private static void size(@Nullable View button, float scale, boolean vertical, boolean even) {
        if (button == null || button.getLayoutParams() == null) return;
        ViewGroup.LayoutParams params = button.getLayoutParams();
        if (!sizes.containsKey(button)) {
            sizes.put(button, new int[] {params.width, params.height, button.getPaddingLeft(),
                    button.getPaddingTop(), button.getPaddingRight(), button.getPaddingBottom()});
        }
        int[] was = sizes.get(button);
        int length = was[0];
        if (even && was[1] > 0) length = Math.max(length, Math.round(was[1] * 1.4f));
        int across = Math.round((vertical ? was[1] : length) * scale);
        int down = Math.round((vertical ? length : was[1]) * scale);
        int[] room = vertical ? new int[] {was[3], was[2], was[5], was[4]}
                : new int[] {was[2], was[3], was[4], was[5]};
        for (int at = 0; at < 4; at++) room[at] = Math.round(room[at] * scale);
        if (params.width != across || params.height != down) {
            params.width = across;
            params.height = down;
            button.setLayoutParams(params);
        }
        if (button.getPaddingLeft() != room[0] || button.getPaddingTop() != room[1]
                || button.getPaddingRight() != room[2] || button.getPaddingBottom() != room[3]) {
            button.setPadding(room[0], room[1], room[2], room[3]);
        }
    }

    private static final int NONE = 0;
    private static final int SYNCS = 1;
    private static final int TURNED = 2;

    /** A piece's margins: none, Sync's, or Sync's turned to run down rather than across. */
    private static void margin(View piece, int which) {
        if (!(piece.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) piece.getLayoutParams();
        if (!margins.containsKey(piece)) {
            margins.put(piece, new int[] {params.leftMargin, params.topMargin,
                    params.rightMargin, params.bottomMargin});
        }
        int[] was = margins.get(piece);
        int[] want;
        if (which == NONE) want = new int[] {0, 0, 0, 0};
        else if (which == SYNCS) want = was;
        else want = new int[] {was[1], was[0], was[3], was[2]};
        if (params.leftMargin != want[0] || params.topMargin != want[1]
                || params.rightMargin != want[2] || params.bottomMargin != want[3]) {
            params.setMargins(want[0], want[1], want[2], want[3]);
            piece.setLayoutParams(params);
        }
    }

    private static float scale() {
        switch (SyncUpSettings.word(SIZE, "regular")) {
            case "smaller": return 0.85f;
            // A pill as thick as Sync's floating button is across.
            case "larger": return (float) BUTTON_DP / PILL_DP;
            default: return 1f;
        }
    }

    /** The fill this bar wears, or 0 for Sync's own. */
    private static int fill() {
        return color(true);
    }

    private static int ink() {
        return color(false);
    }

    private static int color(boolean background) {
        String whose = SyncUpSettings.word(COLORS, "auto");
        if ("button".equals(whose)) {
            int button = NavigationPill.buttonColor(background);
            if (!background || button == 0) return button;
            // As see-through as the button is drawn, where the floating bar's glass clears it.
            int kept = 0xFF;
            try {
                kept = app.morphe.extension.syncforreddit.ui.nav.FloatingBar.buttonAlpha();
            } catch (Throwable ignored) {
                // The floating bar is not in the build.
            }
            return ((button >>> 24) * kept / 0xFF) << 24 | (button & 0x00FFFFFF);
        }
        if ("auto".equals(whose)) {
            // Expressive draws it as its floating button, and Glass as a pane of its glass with
            // its icons in the text color, as each draws the navigation pill.
            int expressive = background
                    ? app.morphe.extension.syncforreddit.ui.expressive.Bars.fabFill()
                    : app.morphe.extension.syncforreddit.ui.expressive.Bars.fabInk();
            if (expressive != 0) return expressive;
            try {
                if (app.morphe.extension.syncforreddit.ui.glass.GlassConfig.styled()) {
                    boolean dark = t7.s.e();
                    if (!background) return gb.i.E(dark);
                    // Solid, as the pane reads laid over the page's background: a bar of
                    // buttons over the comments' words cannot be read through a pane as clear as
                    // the panes behind it, and the pane's own color made nearly opaque is far
                    // lighter than it ever looks.
                    int pane = app.morphe.extension.syncforreddit.ui.glass.GlassLook.paneFill(dark);
                    return over(pane, gb.i.Q(dark));
                }
            } catch (Throwable ignored) {
                // Sync's own.
            }
        }
        return 0;
    }

    /** One color laid over another, as it is seen. */
    private static int over(int top, int under) {
        int a = top >>> 24;
        int r = (((top >> 16) & 0xFF) * a + ((under >> 16) & 0xFF) * (0xFF - a)) / 0xFF;
        int g = (((top >> 8) & 0xFF) * a + ((under >> 8) & 0xFF) * (0xFF - a)) / 0xFF;
        int b = ((top & 0xFF) * a + (under & 0xFF) * (0xFF - a)) / 0xFF;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @Nullable
    private static View part(View bar, String name) {
        int id = bar.getResources().getIdentifier(name, "id", bar.getContext().getPackageName());
        return id == 0 ? null : bar.findViewById(id);
    }

    /** The thread the bar belongs to, found among the threads by the view it sits in. */
    @Nullable
    private static Object threadOf(View bar) {
        for (ViewParent up = bar.getParent(); up instanceof View; up = up.getParent()) {
            Object fragment = threads.get((View) up);
            if (fragment != null) return fragment;
        }
        return null;
    }

    private static void toTheTop(View bar) {
        Object fragment = threadOf(bar);
        if (fragment instanceof com.laurencedawson.reddit_sync.ui.fragments.CommentsFragment) {
            ((com.laurencedawson.reddit_sync.ui.fragments.CommentsFragment) fragment)
                    .previousLongPressed();
        }
    }

    private static void refresh(View bar) {
        for (ViewParent up = bar.getParent(); up instanceof View; up = up.getParent()) {
            if (!threads.containsKey((View) up)) continue;
            View list = PillTarget.firstOfClass((View) up, "CommentsRecyclerView");
            SwipeRefreshLayout.j listener = list == null ? null : PillTarget.refreshListener(list);
            if (listener != null) listener.i0();
            return;
        }
    }
}
