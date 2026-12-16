package app.morphe.extension.syncforreddit.ui.nav;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;
import app.morphe.extension.syncforreddit.ui.navigation.Frost;

/**
 * The bottom bar drawn as a rounded bar floating over the feed, and glass behind it and the
 * floating button.
 *
 * <p>The bar's own view is left the full width of the screen and the height it was, plus the gap
 * under the floating bar, so that Sync's behaviour hides it on a scroll exactly as before: it
 * moves the view down by its own height. What is seen is a rounded shell drawn inside it, behind
 * Material's row of buttons, which is moved in from the sides by margins. The view itself is
 * drawn with nothing behind it and stops taking taps, so a tap beside the floating bar reaches
 * the feed under it.
 *
 * <p>Sync paints the bar in {@code SyncBottomNavigationView.R}, which runs as the bar is built
 * and again whenever the theme or Sync's settings change, and this is called at its end. The
 * color it has just painted is read off the view before anything is taken away, so the floating
 * bar is always the color the bar would have been, chosen theme colors included.
 */
public final class FloatingBar {
    static final String FLOATING = "sync_up_bar_floating";
    static final String GLASS = "sync_up_bar_glass";
    static final String SHAPE = "sync_up_bar_shape";
    static final String BESIDE = "sync_up_bar_beside";

    /** The corners of the rounded shape, where it is not a pill. */
    private static final float ROUNDED_DP = 22;

    /** Glass: none, see-through, or frosted where the phone can blur. Matches the patch. */
    static final String OFF = "off";
    static final String CLEAR = "clear";
    static final String FROSTED = "frosted";

    /** What every one of the settings begins with, which is what is listened for. */
    private static final String PREFIX = "sync_up_bar_";

    /** How far in from each side the floating bar sits. */
    private static final int SIDE_DP = 16;

    /** How far above the bottom of the screen, past the gesture handle's own room. */
    private static final int BELOW_DP = 10;

    /** How wide it may grow on a wide screen, where it is centered. */
    private static final int WIDEST_DP = 560;

    /** The floating button's size where it has not been laid out yet, and the gap beside it. */
    private static final int BUTTON_DP = 56;
    private static final int GAP_DP = 10;

    /** How long the floating bar takes to make room for the button or take it back. */
    private static final long ROOM_MS = 220;

    /** How high it floats, for its shadow. */
    private static final float LIFT_DP = 4f;

    /** How much of the bar's color is kept, see-through and over a blur. */
    private static final int SEE_THROUGH = 0xC8;
    private static final int OVER_A_BLUR = 0xA0;

    /** Sync's floating button, found among the bar's neighbours by the name its layout gives it. */
    private static final String THE_BUTTON = "PostsFab";

    /** What the surface of more actions over the floating button is tagged with. */
    private static final String MORE_ACTIONS = "sync-up-fab-actions";

    /** What is remembered about one bar. Only ever read and written on the drawing thread. */
    private static final class Its {
        /** The color Sync last painted the bar. */
        int color;
        @Nullable
        View shell;
        @Nullable
        GradientDrawable shape;
        /** Whether the bar's own view is being blurred behind, in the ordinary style. */
        boolean blurred;
        boolean watched;
        boolean buttonFound;
        /** Whether the screen has been asked to lay itself out under the gesture handle. */
        boolean underTheHandle;
        /** How far in from the sides the floating bar was last put. */
        int side;
        /**
         * How much of the button's room the floating bar is leaving, from nothing to all of it,
         * and how much it is on its way to. Unknown until the button is first seen.
         */
        float room = -1f;
        float roomWanted = -1f;
        @Nullable
        ValueAnimator making;
    }

    private static final Map<View, Its> bars = new WeakHashMap<>();

    /** What each see-through button gave up of its height, to be given back. */
    private static final Map<View, Object[]> lifts = new WeakHashMap<>();

    /** Whether each floating button seen is blurring behind it. */
    private static final Map<View, Boolean> buttons = new WeakHashMap<>();

    /** Which settings are being listened to, since changing account changes the file. */
    @Nullable
    private static SharedPreferences listeningTo;

    private FloatingBar() {}

    /** Called as the bottom bar finishes painting itself. */
    public static void dress(View view) {
        try {
            if (!(view instanceof FrameLayout)) {
                return;
            }
            FrameLayout bar = (FrameLayout) view;
            Its its = bars.get(bar);
            if (its == null) {
                its = new Its();
                bars.put(bar, its);
            }
            Drawable painted = bar.getBackground();
            if (painted instanceof ColorDrawable) {
                its.color = ((ColorDrawable) painted).getColor();
            }
            listen();
            settle(bar, its);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "floating bar: could not dress the bar: " + ex);
        }
    }

    private static boolean floating() {
        return SyncUpSettings.flag(FLOATING, false);
    }

    private static String glass() {
        return SyncUpSettings.word(GLASS, OFF);
    }

    /** @return Whether what is chosen blurs, which it only can from Android 17 QPR2. */
    private static boolean blurs() {
        return FROSTED.equals(glass()) && Frost.can();
    }

    /** @return How much of a color to keep for the glass chosen. */
    private static int kept() {
        String glass = glass();
        if (FROSTED.equals(glass)) {
            return Frost.can() ? OVER_A_BLUR : SEE_THROUGH;
        }
        return CLEAR.equals(glass) ? SEE_THROUGH : 0xFF;
    }

    private static int withKept(int color) {
        int alpha = Math.min(Color.alpha(color), kept());
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    /** Draws one bar as the settings say, whichever way it was drawn before. */
    private static void settle(FrameLayout bar, Its its) {
        ViewGroup row = rowOf(bar);
        if (row == null) {
            Logger.printInfo(() -> "floating bar: no row of buttons in " + bar);
            return;
        }
        int color = withKept(its.color);
        if (floating()) {
            if (its.blurred) {
                its.blurred = Frost.behind(bar, false);
            }
            GradientDrawable shape = its.shape;
            View shell = its.shell;
            if (shell == null || shape == null) {
                shape = new GradientDrawable();
                shell = new View(bar.getContext());
                shell.setBackground(shape);
                // A tap that lands on the floating bar between buttons stays on it, as it did on
                // the bar before; one beside it goes to the feed.
                shell.setClickable(true);
                shell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                bar.addView(shell, 0, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 0));
                its.shell = shell;
                its.shape = shape;
            }
            shape.setColor(color);
            float lift = LIFT_DP * density(bar);
            shell.setElevation(lift);
            // Above the shell, or the shell is drawn over the buttons: a child with a height is
            // drawn after one without. The row has no outline, so it casts no shadow of its own.
            row.setTranslationZ(lift + 1);
            Frost.behind(shell, blurs());
            bar.setBackground(null);
            bar.setClickable(false);
            bar.setClipChildren(false);
            place(bar, row, its);
        } else {
            if (its.underTheHandle) {
                its.underTheHandle = false;
                underTheHandle(bar, false);
            }
            if (its.shell != null) {
                bar.removeView(its.shell);
                its.shell = null;
                its.shape = null;
            }
            row.setTranslationZ(0);
            row.setTranslationY(0);
            if (row.getOutlineProvider() instanceof Rounded) {
                row.setClipToOutline(false);
                row.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
            }
            margins(row, 0, 0, 0);
            row.setTranslationX(0);
            if (its.making != null) {
                its.making.cancel();
                its.making = null;
            }
            its.room = -1f;
            its.roomWanted = -1f;
            putTheButtonBack(bar);
            bar.setBackgroundColor(color);
            bar.setClickable(true);
            bar.setClipChildren(true);

            boolean blur = blurs();
            if (blur || its.blurred) {
                its.blurred = Frost.behind(bar, blur);
            }
        }
        watch(bar, row, its);
        dressTheButton(bar, its);
    }

    /** Moves the row in from the sides and up, and lays the shell exactly behind it. */
    private static void place(FrameLayout bar, ViewGroup row, Its its) {
        View shell = its.shell;
        GradientDrawable shape = its.shape;
        if (shell == null || shape == null) {
            return;
        }
        float density = density(bar);
        int width = bar.getWidth() > 0
                ? bar.getWidth() : bar.getResources().getDisplayMetrics().widthPixels;
        int side = Math.max(Math.round(SIDE_DP * density),
                (width - Math.round(WIDEST_DP * density)) / 2);
        int below = Math.round(BELOW_DP * density);
        View button = buttonBeside(bar);
        int end = side;
        if (button != null) {
            if (its.room < 0) {
                its.room = showing(button) ? 1f : 0f;
                its.roomWanted = its.room;
            }
            int across = button.getWidth() > 0 ? button.getWidth() : Math.round(BUTTON_DP * density);
            // Where the button carries more actions laid out in a row, the row is what needs
            // the room.
            if (bar.getParent() instanceof ViewGroup) {
                View actions = ((ViewGroup) bar.getParent()).findViewWithTag(MORE_ACTIONS);
                if (actions != null && actions.getWidth() > across) {
                    across = actions.getWidth();
                }
            }
            end = side + Math.round((across + GAP_DP * density) * its.room);
        }
        its.side = side;
        // Material centers the row, and caps how wide each button may be, so the row is often
        // narrower than the room it is given. So both sides are given the same margin, which
        // keeps the row centered in a band as wide as the floating bar, and the band is moved
        // across to where the floating bar goes, row and shell together.
        int each = (side + end) / 2;
        float across = (side - end) / 2f;
        margins(row, each, each, below);
        row.setTranslationX(across);
        shell.setTranslationX(across);

        int height = row.getHeight();
        if (height <= 0) {
            return;
        }
        // The pill is lifted above the gesture handle and can reach past the top of the bar,
        // where nothing of it is drawn, which flattened the top of each round end. It is moved
        // down by as much, as a translation so the layout it is measured from never changes.
        float overhang = Math.max(0, -Math.min(shell.getTop(), row.getTop()));
        if (shell.getTranslationY() != overhang) {
            shell.setTranslationY(overhang);
        }
        if (row.getTranslationY() != overhang) {
            row.setTranslationY(overhang);
        }
        float radius = "rounded".equals(SyncUpSettings.word(SHAPE, "pill"))
                ? Math.min(height / 2f, ROUNDED_DP * density) : height / 2f;
        shape.setCornerRadius(radius);
        // The row of buttons has a faint square background of its own, which showed as square
        // corners over the pill wherever there was something dark behind it.
        if (!(row.getOutlineProvider() instanceof Rounded)
                || ((Rounded) row.getOutlineProvider()).radius != radius) {
            row.setOutlineProvider(new Rounded(radius));
            row.setClipToOutline(true);
        }
        FrameLayout.LayoutParams wanted = (FrameLayout.LayoutParams) shell.getLayoutParams();
        ViewGroup.LayoutParams rows = row.getLayoutParams();
        int gravity = rows instanceof FrameLayout.LayoutParams
                ? ((FrameLayout.LayoutParams) rows).gravity : wanted.gravity;
        if (wanted.height != height || wanted.leftMargin != each || wanted.rightMargin != each
                || wanted.bottomMargin != below || wanted.gravity != gravity) {
            wanted.height = height;
            wanted.leftMargin = each;
            wanted.rightMargin = each;
            wanted.bottomMargin = below;
            wanted.gravity = gravity;
            shell.setLayoutParams(wanted);
        }
    }

    private static void margins(View row, int side, int end, int below) {
        ViewGroup.LayoutParams params = row.getLayoutParams();
        if (!(params instanceof ViewGroup.MarginLayoutParams)) {
            return;
        }
        ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;
        if (margins.leftMargin != side || margins.rightMargin != end
                || margins.bottomMargin != below) {
            margins.leftMargin = side;
            margins.rightMargin = end;
            margins.bottomMargin = below;
            row.setLayoutParams(margins);
        }
    }

    /**
     * Follows the bar being laid out again — turned, unfolded, or its buttons given labels — so
     * the shell keeps the row's size. Posted, since a layout cannot be asked for in the middle
     * of one.
     */
    private static void watch(FrameLayout bar, ViewGroup row, Its its) {
        if (its.watched) {
            return;
        }
        its.watched = true;
        View.OnLayoutChangeListener again = (v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l == or - ol && b - t == ob - ot) {
                return;
            }
            bar.post(() -> {
                ViewGroup now = rowOf(bar);
                if (now != null && its.shell != null) {
                    place(bar, now, its);
                }
            });
        };
        bar.addOnLayoutChangeListener(again);
        row.addOnLayoutChangeListener(again);
        // Sync colors the navigation bar again from several places as a screen settles, so it is
        // kept to on every frame while the bar floats. Both checks are a field read.
        bar.getViewTreeObserver().addOnPreDrawListener(() -> {
            // Only while the bar is there to be seen: Sync builds it in tablet mode as well and
            // takes it away, and where the reader has turned the bottom bar off, and a screen
            // with the rail down its side has nothing to float.
            boolean seen = its.shell != null && bar.getVisibility() == View.VISIBLE;
            if (seen != its.underTheHandle) {
                its.underTheHandle = seen;
                underTheHandle(bar, seen);
            } else if (seen) {
                underTheHandle(bar, true);
            }
            if (seen) {
                lineUpTheButton(bar, its);
            }
            // Sync paints the bar in its constructor, before it has been put beside the button,
            // so the button is looked for again until it has been found.
            if (!its.buttonFound) {
                dressTheButton(bar, its);
            }
            return true;
        });
    }

    /** What the screen asks of the system to lay itself out under the gesture handle. */
    private static final int UNDER_THE_HANDLE =
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;

    /** The color each window's navigation bar had before it was made clear. */
    private static final Map<Window, Integer> handles = new WeakHashMap<>();

    /**
     * Lets the feed run on down behind the gesture handle while the bar floats, as it does beside
     * the bar, rather than stopping at a band of the bar's color the system draws under the
     * handle. Sync does not lay its screens out there, so the screen is asked to, and the band is
     * made clear; Material's bar keeps itself above the handle by itself.
     */
    @SuppressWarnings("deprecation")
    private static void underTheHandle(View bar, boolean under) {
        Activity activity = activityOf(bar);
        if (activity == null) {
            return;
        }
        Window window = activity.getWindow();
        View decor = window.getDecorView();
        int asked = decor.getSystemUiVisibility();
        int wanted = under ? asked | UNDER_THE_HANDLE
                : asked & ~View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (wanted != asked) {
            decor.setSystemUiVisibility(wanted);
        }
        if (under) {
            int band = window.getNavigationBarColor();
            if (band != Color.TRANSPARENT) {
                handles.put(window, band);
                window.setNavigationBarColor(Color.TRANSPARENT);
            }
            if (Build.VERSION.SDK_INT >= 29 && window.isNavigationBarContrastEnforced()) {
                window.setNavigationBarContrastEnforced(false);
            }
        } else {
            Integer band = handles.remove(window);
            if (band != null) {
                window.setNavigationBarColor(band);
            }
        }
    }

    @Nullable
    private static Activity activityOf(View view) {
        Context context = view.getContext();
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    /**
     * Gives Sync's floating button the same glass, if it is beside this bar. Kept to on every
     * frame, since the button is given its color again by things that do not dress the bar.
     */
    private static void dressTheButton(FrameLayout bar, Its its) {
        if (!(bar.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup around = (ViewGroup) bar.getParent();
        for (int at = 0; at < around.getChildCount(); at++) {
            View child = around.getChildAt(at);
            if (child != null && child.getClass().getSimpleName().equals(THE_BUTTON)) {
                its.buttonFound = true;
                // Its own record: a button glazed first by something else, such as alone(),
                // would otherwise never be watched, and a surface of actions rebuilt after the
                // first frame kept Sync's square corners and its opaque color.
                boolean first = watchedByTheBar.put(child, Boolean.TRUE) == null;
                glaze(child);
                if (first) {
                    child.getViewTreeObserver().addOnPreDrawListener(
                            new ViewTreeObserver.OnPreDrawListener() {
                                @Override
                                public boolean onPreDraw() {
                                    if (!child.isAttachedToWindow()) {
                                        child.getViewTreeObserver().removeOnPreDrawListener(this);
                                        return true;
                                    }
                                    glaze(child);
                                    return true;
                                }
                            });
                }
            }
        }
    }

    /** The buttons the bar keeps glazed on every frame. */
    private static final Map<View, Boolean> watchedByTheBar = new WeakHashMap<>();

    /** Gives the surface of more actions over the button the same glass, and round ends. */
    private static void glazeTheActions(View button) {
        if (!(button.getParent() instanceof ViewGroup)) return;
        View actions = ((ViewGroup) button.getParent()).findViewWithTag(MORE_ACTIONS);
        if (actions == null) return;
        Drawable behind = actions.getBackground();
        int want = kept();
        if (behind != null && behind.getAlpha() != want) {
            behind.setAlpha(want);
        }
        if (actions.getOutlineProvider() != ROUND_ENDS) {
            actions.setOutlineProvider(ROUND_ENDS);
            actions.setClipToOutline(true);
        }
        if (want < 0xFF && actions.getElevation() != 0) {
            actions.setElevation(0);
        }
    }

    /** Rounded at both ends, along whichever side is the longer. */
    private static final ViewOutlineProvider ROUND_ENDS = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                    Math.min(view.getWidth(), view.getHeight()) / 2f);
        }
    };

    private static void glaze(View button) {
        glazeTheActions(button);
        try {
            // The drawing behind the icon, not the view, so the icon stays solid. Material paints
            // it from its own shape rather than from the view's tint, which is why the tint is
            // not the thing to change.
            Drawable behind = button.getBackground();
            int want = kept();
            if (behind != null && behind.getAlpha() != want) {
                behind.setAlpha(want);
            }
            // A shadow is drawn under the whole of a view, so through a see-through button it
            // shows as a darker shape inside it. The button gives its height up while it is
            // see-through, and has it back after.
            if (want < 0xFF) {
                if (!lifts.containsKey(button)) {
                    lifts.put(button, new Object[] {button.getElevation(),
                            button.getStateListAnimator()});
                    button.setStateListAnimator(null);
                }
                if (button.getElevation() != 0 || button.getTranslationZ() != 0) {
                    button.setElevation(0);
                    button.setTranslationZ(0);
                }
            } else {
                Object[] lift = lifts.remove(button);
                if (lift != null) {
                    button.setElevation((Float) lift[0]);
                    button.setStateListAnimator((StateListAnimator) lift[1]);
                }
            }
            boolean blur = blurs();
            Boolean was = buttons.get(button);
            if (was == null ? blur : was != blur) {
                Frost.behind(button, blur);
            }
            buttons.put(button, blur);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "floating bar: could not dress the floating button: " + ex);
        }
    }

    /** Floating buttons on screens with no bar, each with the listener that keeps it dressed. */
    private static final Map<View, ViewTreeObserver.OnPreDrawListener> alone = new WeakHashMap<>();

    /**
     * Every floating button as Sync paints it. Beside the bar, the bar dresses its button, but a
     * screen with no bar (the inbox, a subreddit's own window) left its button Sync's rounded
     * square, so a reader who chose a round one beside the bar saw it change shape. Such a button
     * is made round, with its glass and the round ends of its actions, while the floating bar and
     * the button beside it are chosen, and given back when they are not.
     */
    public static void alone(View button) {
        try {
            if (button == null || alone.containsKey(button)) return;
            ViewTreeObserver.OnPreDrawListener keep = () -> {
                try {
                    dressAlone(button);
                } catch (Throwable ex) {
                    Logger.printInfo(() -> "floating bar: could not dress a button alone: " + ex);
                }
                return true;
            };
            alone.put(button, keep);
            button.getViewTreeObserver().addOnPreDrawListener(keep);
            dressAlone(button);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "floating bar: could not watch a floating button: " + ex);
        }
    }

    /** Whether a button's screen has a bottom bar of Sync's showing, which dresses it itself. */
    private static boolean hasBar(View button) {
        View root = button.getRootView();
        return root != null && findBar(root) != null;
    }

    @Nullable
    private static View findBar(View view) {
        if (view.getClass().getName().endsWith("SyncBottomNavigationView")) {
            return view.isShown() ? view : null;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int at = 0; at < group.getChildCount(); at++) {
                View found = findBar(group.getChildAt(at));
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Wanted state of the outlines a button alone has been given, to tell ours from Sync's. */
    private static final Map<View, Boolean> roundedAlone = new WeakHashMap<>();

    private static void dressAlone(View button) {
        // Nothing is decided before the button is on the screen and laid out: painted as it is
        // built, its bar is not there yet, and a button beside a bar was taken for one alone.
        if (restingAt.containsKey(button) || watchedByTheBar.containsKey(button)
                || !button.isAttachedToWindow() || button.getHeight() == 0) {
            return;
        }
        boolean wanted = floating() && SyncUpSettings.flag(BESIDE, true) && !hasBar(button);
        boolean was = Boolean.TRUE.equals(roundedAlone.get(button));
        if (wanted) {
            if (button.getOutlineProvider() != ROUND) {
                button.setOutlineProvider(ROUND);
                button.setClipToOutline(true);
            }
            roundedAlone.put(button, true);
            glaze(button);
        } else if (was) {
            roundedAlone.remove(button);
            button.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
            button.setClipToOutline(false);
            Drawable behind = button.getBackground();
            if (behind != null && behind.getAlpha() != 0xFF) behind.setAlpha(0xFF);
            Object[] lift = lifts.remove(button);
            if (lift != null) {
                button.setElevation((Float) lift[0]);
                button.setStateListAnimator((StateListAnimator) lift[1]);
            }
            if (button.getParent() instanceof ViewGroup) {
                View actions = ((ViewGroup) button.getParent()).findViewWithTag(MORE_ACTIONS);
                if (actions != null) {
                    actions.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
                    actions.setClipToOutline(false);
                    Drawable under = actions.getBackground();
                    if (under != null && under.getAlpha() != 0xFF) under.setAlpha(0xFF);
                }
            }
            Boolean blurred = buttons.remove(button);
            if (Boolean.TRUE.equals(blurred)) Frost.behind(button, false);
        }
    }

    /** A circle as wide as the view. */
    private static final ViewOutlineProvider ROUND = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            outline.setOval(0, 0, view.getWidth(), view.getHeight());
        }
    };

    /** Where each floating button was put by its layout, to be given back. */
    private static final Map<View, float[]> restingAt = new WeakHashMap<>();

    /**
     * Sync's floating button, where the reader has it and it is beside this bar, which is when the
     * floating bar is shortened to leave it room at its end.
     *
     * <p>Asked of the setting rather than of whether the button is showing this moment, since
     * Sync hides and shows it as the feed scrolls, and the bar would change length with it.
     */
    @Nullable
    private static View buttonBeside(FrameLayout bar) {
        if (!SyncUpSettings.flag(BESIDE, true)) {
            return null;
        }
        try {
            com.laurencedawson.reddit_sync.singleton.SettingsSingleton.Settings settings =
                    com.laurencedawson.reddit_sync.singleton.SettingsSingleton.x();
            if (settings == null || !settings.mainFab) {
                return null;
            }
        } catch (Throwable ex) {
            return null;
        }
        if (!(bar.getParent() instanceof ViewGroup)) {
            return null;
        }
        ViewGroup around = (ViewGroup) bar.getParent();
        for (int at = 0; at < around.getChildCount(); at++) {
            View child = around.getChildAt(at);
            if (child != null && child.getClass().getSimpleName().equals(THE_BUTTON)) {
                return child;
            }
        }
        return null;
    }

    /**
     * Puts the floating button at the end of the floating bar, its middle level with the bar's,
     * on every frame: the button is placed above the bar by its layout, and goes down with it as
     * the bar hides, so the same offset keeps the two together whatever the bar is doing.
     */
    private static void lineUpTheButton(FrameLayout bar, Its its) {
        View shell = its.shell;
        View button = buttonBeside(bar);
        if (button == null && !restingAt.isEmpty()) {
            putTheButtonBack(bar);
            if (its.room > 0) {
                ViewGroup row = rowOf(bar);
                its.room = -1f;
                its.roomWanted = -1f;
                if (row != null) {
                    place(bar, row, its);
                }
            }
        }
        if (shell == null || button == null || shell.getHeight() <= 0
                || button.getHeight() <= 0 || !(button.getParent() instanceof View)) {
            return;
        }
        float wanted = showing(button) ? 1f : 0f;
        // Material grows and shrinks the button by scaling it, so while it does, the room
        // follows its scale exactly and the bar and the button move as one. Following only
        // whether it was visible made the bar come back long and then shrink.
        float scale = button.getScaleX();
        // Only while it shows: hidden, it sits at full scale and then reappears small, which
        // would otherwise read as shrinking.
        Float was = showing(button) ? lastScale.put(button, scale) : lastScale.remove(button);
        if (its.room >= 0 && showing(button) && scale >= 0f && scale < 0.999f) {
            if (its.making != null) {
                its.making.cancel();
                its.making = null;
            }
            its.roomWanted = 1f;
            // Growing, the room is never taken back below what is already set aside: the bar
            // comes back with it set aside, and the button grows into it. Shrinking, the bar
            // grows with it.
            boolean growing = was == null || scale >= was;
            float room = growing ? Math.max(its.room, scale) : Math.min(its.room, scale);
            if (Math.abs(its.room - room) > 0.001f) {
                its.room = room;
                ViewGroup row = rowOf(bar);
                if (row != null) {
                    place(bar, row, its);
                }
            }
        } else if (its.room >= 0 && !showing(button) && gone(bar)) {
            // Sync shows the bar again before the button, so the room is set aside while
            // nothing of the bar can be seen, and the bar comes back the length it will keep.
            if (its.making != null) {
                its.making.cancel();
                its.making = null;
            }
            its.roomWanted = 0f;
            if (its.room != 1f) {
                its.room = 1f;
                ViewGroup row = rowOf(bar);
                if (row != null) {
                    place(bar, row, its);
                }
            }
        } else if (its.room >= 0 && wanted != its.roomWanted) {
            makeRoom(bar, its, wanted);
        }
        if (!restingAt.containsKey(button)) {
            restingAt.put(button, new float[] {button.getTranslationX(), button.getTranslationY()});
            // Round, as the ends of the floating bar are. Material draws the button as a rounded
            // square from its own shape, so it is cut to a circle rather than reshaped, which
            // also gives its shadow the same outline.
            button.setOutlineProvider(ROUND);
            button.setClipToOutline(true);
        }
        float middle = bar.getY() + shell.getTop() + shell.getTranslationY() + shell.getHeight() / 2f;
        float down = middle - button.getHeight() / 2f - button.getTop();
        // As the bar slides away the button goes with it, which takes a button off the screen
        // but left a surface of actions standing above it cut off at the bottom edge. The
        // button goes further by as much of the surface's height above it as the bar has gone,
        // so the whole stack leaves with the bar and comes back with it.
        View actions = ((ViewGroup) button.getParent()).findViewWithTag(MORE_ACTIONS);
        if (actions != null && actions.getVisibility() == View.VISIBLE && bar.getHeight() > 0) {
            float gone = Math.max(0f, Math.min(1f, bar.getTranslationY() / bar.getHeight()));
            float above = Math.max(0f, actions.getHeight() - button.getHeight());
            down += gone * above;
        }
        int right = ((View) button.getParent()).getWidth() - its.side;
        float across = right - button.getRight();
        if (button.getTranslationY() != down) {
            button.setTranslationY(down);
        }
        if (button.getTranslationX() != across) {
            button.setTranslationX(across);
        }
    }

    /**
     * Whether the button is there to be seen. Sync hides it as the feed scrolls where the reader
     * has it hide, and Material takes it away by shrinking it and then making it invisible, so
     * the floating bar grows into its room once it has gone and gives the room back as it starts
     * to grow again.
     */
    private static boolean showing(View button) {
        return button.getVisibility() == View.VISIBLE;
    }

    /** A rounded rectangle of a given radius, which says what it is so it is set once. */
    private static final class Rounded extends ViewOutlineProvider {
        final float radius;

        Rounded(float radius) {
            this.radius = radius;
        }

        @Override
        public void getOutline(View view, Outline outline) {
            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            // It only cuts; the pill under it casts the shadow.
            outline.setAlpha(0f);
        }
    }

    /** What each button was last scaled to, to tell growing from shrinking. */
    private static final Map<View, Float> lastScale = new java.util.WeakHashMap<>();

    /** @return Whether the bar has been moved wholly off the screen. */
    private static boolean gone(View bar) {
        return bar.getVisibility() != View.VISIBLE
                || (bar.getHeight() > 0 && bar.getTranslationY() >= bar.getHeight() - 1);
    }

    /** Lengthens or shortens the floating bar to leave the button its room, or take it back. */
    private static void makeRoom(FrameLayout bar, Its its, float wanted) {
        its.roomWanted = wanted;
        if (its.making != null) {
            its.making.cancel();
        }
        ValueAnimator making = ValueAnimator.ofFloat(its.room, wanted);
        making.setDuration(ROOM_MS);
        making.setInterpolator(new DecelerateInterpolator());
        making.addUpdateListener(animation -> {
            its.room = (float) animation.getAnimatedValue();
            ViewGroup row = rowOf(bar);
            if (row != null && its.shell != null) {
                place(bar, row, its);
            }
        });
        its.making = making;
        making.start();
    }

    /** Gives the floating button back the place its layout gave it. */
    private static void putTheButtonBack(FrameLayout bar) {
        if (!(bar.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup around = (ViewGroup) bar.getParent();
        for (int at = 0; at < around.getChildCount(); at++) {
            View child = around.getChildAt(at);
            float[] was = child == null ? null : restingAt.remove(child);
            if (was != null) {
                child.setTranslationX(was[0]);
                child.setTranslationY(was[1]);
                child.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
                child.setClipToOutline(false);
            }
        }
    }

    /** @return Material's row of buttons, which is the bar's one child that holds them. */
    @Nullable
    private static ViewGroup rowOf(FrameLayout bar) {
        for (int at = 0; at < bar.getChildCount(); at++) {
            View child = bar.getChildAt(at);
            if (child instanceof ViewGroup && child.getClass().getName().contains("MenuView")) {
                return (ViewGroup) child;
            }
        }
        return null;
    }

    private static float density(View view) {
        return view.getResources().getDisplayMetrics().density;
    }

    private static void listen() {
        SharedPreferences store = SyncUpSettings.store();
        if (store == null || store == listeningTo) {
            return;
        }
        listeningTo = store;
        SyncUpSettings.whenChanged(PREFIX, () -> Utils.runOnMainThread(FloatingBar::again));
    }

    /** The rails seen, against the color Sync last painted each. */
    private static final Map<View, Integer> rails = new WeakHashMap<>();

    /** What each rail and the pane beside it had, to be given back. */
    private static final Map<View, int[]> railHad = new WeakHashMap<>();

    /** How far the floating rail is kept from the edges of the screen. */
    private static final int RAIL_INSET_DP = 10;

    /**
     * Whether this is a bottom bar drawn floating, which is drawn short of the full width of
     * its own view and so is not a band across the bottom of the screen to be kept clear of.
     */
    public static boolean floats(View view) {
        Its its = bars.get(view);
        return its != null && its.shell != null;
    }

    /** Called as the navigation rail of tablet mode finishes painting itself. */
    public static void dressRail(View view) {
        try {
            if (!(view instanceof FrameLayout)) {
                return;
            }
            Drawable painted = view.getBackground();
            if (painted instanceof ColorDrawable) {
                rails.put(view, ((ColorDrawable) painted).getColor());
            } else if (!rails.containsKey(view)) {
                return;
            }
            listen();
            railSettled.remove(view);
            settleRail((FrameLayout) view);
            // Sync paints the rail in its constructor, before it has been laid out beside
            // anything, so it is settled again on its first frames, and on any later one
            // where something it depends on has changed.
            if (!railWatched.containsKey(view)) {
                railWatched.put(view, Boolean.TRUE);
                view.getViewTreeObserver().addOnPreDrawListener(() -> {
                    settleRail((FrameLayout) view);
                    return true;
                });
            }
        } catch (Throwable ex) {
            Logger.printInfo(() -> "floating bar: could not dress the rail: " + ex);
        }
    }

    /** Which rails are watched, and what each was last settled for, so it is settled once. */
    private static final Map<View, Boolean> railWatched = new WeakHashMap<>();
    private static final Map<View, String> railSettled = new WeakHashMap<>();

    /**
     * The rail as a floating pill down the side, in from the edges, rounded at both ends, with
     * the panes beside it moved over by as much as the rail moved in. The rail is laid out in a
     * column of its own, so the panes are pushed rather than drawn over.
     */
    private static void settleRail(FrameLayout rail) {
        Integer painted = rails.get(rail);
        if (painted == null || !(rail.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
            return;
        }
        String now = floating() + "/" + painted + "/" + glass() + "/" + rail.getWidth();
        if (now.equals(railSettled.get(rail))) {
            return;
        }
        railSettled.put(rail, now);
        ViewGroup.MarginLayoutParams around = (ViewGroup.MarginLayoutParams) rail.getLayoutParams();
        View beside = besideTheRail(rail);
        ViewGroup.MarginLayoutParams pushed = beside != null
                && beside.getLayoutParams() instanceof ViewGroup.MarginLayoutParams
                ? (ViewGroup.MarginLayoutParams) beside.getLayoutParams() : null;
        float density = density(rail);
        int color = withKept(painted);
        if (floating()) {
            int inset = Math.round(RAIL_INSET_DP * density);
            if (!railHad.containsKey(rail)) {
                railHad.put(rail, new int[] {around.leftMargin, around.topMargin,
                        around.bottomMargin, pushed == null ? 0 : pushed.leftMargin});
            }
            int[] had = railHad.get(rail);
            if (around.leftMargin != had[0] + inset) {
                around.leftMargin = had[0] + inset;
                around.topMargin = had[1] + inset;
                around.bottomMargin = had[2] + inset;
                rail.setLayoutParams(around);
                if (pushed != null) {
                    pushed.leftMargin = had[3] + 2 * inset;
                    beside.setLayoutParams(pushed);
                }
            }
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(color);
            pill.setCornerRadius(rail.getWidth() > 0 ? rail.getWidth() / 2f : 40 * density);
            rail.setBackground(pill);
            rail.setElevation(LIFT_DP * density);
            rail.setClipToOutline(true);
            Frost.behind(rail, blurs());
        } else {
            int[] had = railHad.remove(rail);
            if (had != null) {
                around.leftMargin = had[0];
                around.topMargin = had[1];
                around.bottomMargin = had[2];
                rail.setLayoutParams(around);
                if (pushed != null) {
                    pushed.leftMargin = had[3];
                    beside.setLayoutParams(pushed);
                }
                rail.setElevation(0);
                rail.setClipToOutline(false);
                Frost.behind(rail, false);
            }
            rail.setBackgroundColor(color);
        }
    }

    /** The pane laid out beside the rail, which Sync moves in from the left by the rail's width. */
    @Nullable
    private static View besideTheRail(View rail) {
        if (!(rail.getParent() instanceof ViewGroup)) {
            return null;
        }
        ViewGroup around = (ViewGroup) rail.getParent();
        for (int at = 0; at < around.getChildCount(); at++) {
            View child = around.getChildAt(at);
            if (child != rail && child.getLayoutParams() instanceof ViewGroup.MarginLayoutParams
                    && ((ViewGroup.MarginLayoutParams) child.getLayoutParams()).leftMargin > 0) {
                return child;
            }
        }
        return null;
    }

    /** Draws every bar still on the screen again. */
    private static void again() {
        for (View rail : new ArrayList<>(rails.keySet())) {
            if (rail instanceof FrameLayout) {
                railSettled.remove(rail);
                try {
                    settleRail((FrameLayout) rail);
                } catch (Throwable ex) {
                    Logger.printInfo(() -> "floating bar: could not draw the rail again: " + ex);
                }
            }
        }
        for (View view : new ArrayList<>(bars.keySet())) {
            Its its = bars.get(view);
            if (view instanceof FrameLayout && its != null) {
                try {
                    settle((FrameLayout) view, its);
                } catch (Throwable ex) {
                    Logger.printInfo(() -> "floating bar: could not draw the bar again: " + ex);
                }
            }
        }
    }
}
