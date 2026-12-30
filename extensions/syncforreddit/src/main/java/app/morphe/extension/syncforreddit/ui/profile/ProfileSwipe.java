package app.morphe.extension.syncforreddit.ui.profile;

import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.PathInterpolator;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.laurencedawson.reddit_sync.singleton.SettingsSingleton;

import java.lang.ref.WeakReference;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;

/**
 * Changing a profile's tab by swiping across it, where that is turned on.
 *
 * <p>Sync's screens are held in a layout that drags the whole screen away to the right, and that
 * layout sees every touch before anything in it does. It is asked here first, so one drag has
 * one meaning:
 *
 * <ul>
 * <li>To the right, the tab before this one, and on the first tab Sync's own swipe back.</li>
 * <li>To the left, the tab after this one, unless the drag began on a post and the reader has
 * swiping a post turned on, which is then what it does.</li>
 * <li>Over anything that scrolls sideways itself (a gallery, a table, the tabs), and over
 * anything floating on the page, nothing: the drag is that thing's.</li>
 * </ul>
 */
public final class ProfileSwipe {
    static final String KEY = "sync_up_profile_swipe";

    /** What {@link #intercepting} answers: Sync's to decide, ours, or nobody's. */
    private static final int SYNCS = 0;
    private static final int OURS = 1;
    private static final int NOBODYS = 2;

    /** How far across, as a share of the page, a slow drag has to go to change the tab. */
    private static final float ENOUGH = 0.3f;
    /** How fast, in dp a second, a flick has to be to change it however short it is. */
    private static final float A_FLICK = 500;
    /** How much of the finger's movement the page follows where there is no tab that way. */
    private static final float AGAINST = 0.12f;
    private static final long AWAY_MS = 120;
    private static final long IN_MS = 220;
    private static final PathInterpolator EASED = new PathInterpolator(0.2f, 0f, 0f, 1f);

    /** The drag being watched. There is one finger dragging one screen at a time. */
    @Nullable
    private static WeakReference<ViewGroup> frame;
    @Nullable
    private static WeakReference<ViewGroup> appBar;
    @Nullable
    private static VelocityTracker speed;
    private static float downX;
    private static float downY;
    private static boolean onAPost;
    private static boolean dragging;
    /** Whether the drag has been left to whoever else wants it, until the finger lifts. */
    private static boolean settled;

    private ProfileSwipe() {
    }

    static boolean on() {
        return ProfileTabs.isPatchIncluded() && SyncUpSettings.flag(KEY, false);
    }

    /**
     * Called first thing as Sync's drag layout is asked whether it takes a touch from what is
     * in it.
     */
    public static int intercepting(View layout, MotionEvent event) {
        try {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                begin(layout, event);
                return SYNCS;
            }
            ViewGroup over = frame == null ? null : frame.get();
            if (over == null || settled) {
                return SYNCS;
            }
            if (speed != null) speed.addMovement(event);
            if (action != MotionEvent.ACTION_MOVE) {
                forget();
                return SYNCS;
            }
            if (event.getPointerCount() > 1) {
                settled = true;
                return SYNCS;
            }
            float x = event.getX() - downX;
            float y = event.getY() - downY;
            float slop = ViewConfiguration.get(layout.getContext()).getScaledTouchSlop();
            if (Math.abs(x) < slop && Math.abs(y) < slop) {
                // Sync's own would begin on less, so it is not shown the drag until it is told
                // apart. A tap is nobody's either way.
                return NOBODYS;
            }
            if (Math.abs(y) > Math.abs(x)) {
                settled = true;
                return SYNCS;
            }
            int step = x > 0 ? -1 : 1;
            ViewGroup bar = appBar == null ? null : appBar.get();
            // To the left of the last tab there is nothing, so the page only gives a little:
            // left to the row under it, the drag would end as a tap on that row.
            if (bar == null || step < 0 && !ProfileTabs.canStep(bar, step) || step > 0 && onAPost
                    || scrollsSideways(over, event, step)) {
                settled = true;
                return SYNCS;
            }
            dragging = true;
            over.animate().cancel();
            move(over, x);
            return OURS;
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile swipe: could not follow a drag: " + ex);
            settled = true;
            return SYNCS;
        }
    }

    /** Called first thing as Sync's drag layout is handed a touch, once one has been taken. */
    public static boolean touched(View layout, MotionEvent event) {
        ViewGroup over = frame == null ? null : frame.get();
        if (!dragging || over == null) {
            return false;
        }
        if (speed != null) speed.addMovement(event);
        float x = event.getX() - downX;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                move(over, x);
                break;
            case MotionEvent.ACTION_UP:
                letGo(over, x);
                forget();
                break;
            case MotionEvent.ACTION_CANCEL:
                comeBack(over);
                forget();
                break;
            default:
                break;
        }
        return true;
    }

    private static void begin(View layout, MotionEvent event) {
        forget();
        if (!on()) {
            return;
        }
        ViewGroup bar = ProfileTabs.shownIn(layout);
        ViewGroup over = bar == null ? null : ProfilePages.feedFrame(bar);
        // Not while the last change is still sliding in.
        if (over == null || !contains(over, event) || over.getTranslationX() != 0f
                || somethingOver(over, event)) {
            return;
        }
        downX = event.getX();
        downY = event.getY();
        onAPost = onAPost(over, event);
        frame = new WeakReference<>(over);
        appBar = new WeakReference<>(bar);
        speed = VelocityTracker.obtain();
        speed.addMovement(event);
    }

    private static void forget() {
        if (speed != null) speed.recycle();
        speed = null;
        frame = null;
        appBar = null;
        dragging = false;
        settled = false;
        onAPost = false;
    }

    private static void move(ViewGroup over, float x) {
        ViewGroup bar = appBar == null ? null : appBar.get();
        // Towards a tab there is not, it follows the finger only a little.
        if (bar != null && x != 0 && !ProfileTabs.canStep(bar, x > 0 ? -1 : 1)) x *= AGAINST;
        over.setTranslationX(x);
        over.setAlpha(1f - 0.6f * Math.min(1f, Math.abs(x) / Math.max(1, over.getWidth())));
    }

    private static void letGo(ViewGroup over, float x) {
        ViewGroup bar = appBar == null ? null : appBar.get();
        float density = over.getResources().getDisplayMetrics().density;
        float across = 0;
        if (speed != null) {
            speed.computeCurrentVelocity(1000);
            across = speed.getXVelocity();
        }
        int step = x > 0 ? -1 : 1;
        boolean flicked = Math.abs(across) > A_FLICK * density && across > 0 == x > 0;
        boolean against = Math.abs(across) > A_FLICK * density && across > 0 != x > 0;
        boolean far = Math.abs(x) > ENOUGH * over.getWidth();
        if (bar == null || x == 0 || against || !(flicked || far)
                || !ProfileTabs.canStep(bar, step)) {
            comeBack(over);
            return;
        }
        float width = over.getWidth();
        over.animate().translationX(-step * width).alpha(0f).setDuration(AWAY_MS)
                .setInterpolator(null).withEndAction(() -> {
                    ProfileTabs.step(bar, step);
                    over.setTranslationX(step * width * 0.3f);
                    over.animate().translationX(0f).alpha(1f).setDuration(IN_MS)
                            .setInterpolator(EASED).start();
                }).start();
    }

    private static void comeBack(ViewGroup over) {
        over.animate().translationX(0f).alpha(1f).setDuration(IN_MS).setInterpolator(EASED)
                .start();
    }

    private static boolean contains(View view, MotionEvent event) {
        Rect at = new Rect();
        return view.getGlobalVisibleRect(at)
                && at.contains(Math.round(event.getRawX()), Math.round(event.getRawY()))
                || onScreen(view, event);
    }

    /** The same asked in screen coordinates, which differ from the window's on a split screen. */
    private static boolean onScreen(View view, MotionEvent event) {
        int[] at = new int[2];
        view.getLocationOnScreen(at);
        float x = event.getRawX() - at[0];
        float y = event.getRawY() - at[1];
        return x >= 0 && y >= 0 && x < view.getWidth() && y < view.getHeight();
    }

    /** Whether the finger is on something laid over the page: the bar, a button, the header. */
    private static boolean somethingOver(ViewGroup over, MotionEvent event) {
        ViewParent parent = over.getParent();
        if (!(parent instanceof ViewGroup)) {
            return false;
        }
        ViewGroup group = (ViewGroup) parent;
        for (int at = 0; at < group.getChildCount(); at++) {
            View child = group.getChildAt(at);
            // Sync's video helper lies over the feed whether or not a video plays, and passes
            // every touch through.
            if (child != over && child.isShown() && child.getAlpha() > 0f
                    && !child.getClass().getSimpleName().equals("VideoHelperView")
                    && onScreen(child, event)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the finger is on a post that swiping would act on. */
    private static boolean onAPost(ViewGroup over, MotionEvent event) {
        // Sync's swipe actions, which are on until turned off, or swiping a post away instead.
        SettingsSingleton.Settings settings = SettingsSingleton.x();
        if (!settings.postSwipeActions && !settings.swipeHidePosts) {
            return false;
        }
        View list = over.findViewById(app.morphe.extension.syncforreddit.ui.Ids.id("recyclerView"));
        if (!(list instanceof RecyclerView) || !list.isShown()) {
            return false;
        }
        ViewGroup rows = (ViewGroup) list;
        for (int at = 0; at < rows.getChildCount(); at++) {
            View row = rows.getChildAt(at);
            if (!onScreen(row, event)) continue;
            Object holder = ((RecyclerView) list).j0(row);
            if (!(holder instanceof tb.a)) return false;
            xa.d post = ((tb.a) holder).j();
            // The kinds Sync gives no swipe: comments, and rows that are not posts.
            int kind = post == null ? 11 : post.Y0();
            return kind != 11 && kind != 12 && kind != 15 && kind != 17;
        }
        return false;
    }

    /** Whether anything under the finger can itself scroll the way the finger is going. */
    private static boolean scrollsSideways(View view, MotionEvent event, int step) {
        if (view.getVisibility() != View.VISIBLE || !onScreen(view, event)) {
            return false;
        }
        if (view.canScrollHorizontally(step)) {
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int at = 0; at < group.getChildCount(); at++) {
                if (scrollsSideways(group.getChildAt(at), event, step)) return true;
            }
        }
        return false;
    }
}
