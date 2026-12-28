package app.morphe.extension.syncforreddit.ui.profile;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.laurencedawson.reddit_sync.singleton.SettingsSingleton;
import com.laurencedawson.reddit_sync.ui.views.transparent_status.CustomCoordinatorLayout;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;
import app.morphe.extension.syncforreddit.ui.ScreenMap;

/**
 * Tabs across the top of a profile: its feeds (Overview, Posts, Comments, and on your own
 * profile Saved, Upvoted, Downvoted, and Hidden) and pages of ours (About, Communities, and,
 * where asked for, Messages).
 *
 * <p>The strip is the last child of Sync's app bar with no scroll flags, so the toolbar and the
 * big header scroll away above it and the tabs stay at the top. A feed tab asks Sync for the
 * section exactly as its own *Overview* sheet does, by posting the event that sheet posts, so
 * everything about loading the feed stays Sync's. A page tab is drawn over the feed in the
 * feed's own frame, and the feed is left as it was underneath.
 *
 * <p>Sync dresses the profile's chip row whenever the profile opens and whenever its section
 * changes, and that is where this is called from, so the chosen tab always follows the feed.
 */
public final class ProfileTabs {
    static final String SHOW = "sync_up_profile_tabs";
    static final String MESSAGES = "sync_up_profile_messages";

    private static final String STRIP = "sync_up_profile_tabs";

    /** What each window's tabs are about, and which page of ours is showing, if any. */
    private static final Map<View, State> states = new ScreenMap<>();

    private static final class State {
        String name;
        String section;
        /** The sort the feed was last dressed with. */
        @Nullable
        String sort;
        /** A page of ours being shown over the feed, or null for the feed. */
        @Nullable
        String page;
        /** The chip row the profile was dressed through, which goes when the profile does. */
        java.lang.ref.WeakReference<View> chips;
    }

    private enum Kind { FEED, PAGE }

    private static final class Tab {
        final String says;
        /** Sync's own name for the section, or ours for a page. */
        final String key;
        final Kind kind;

        Tab(String says, String key, Kind kind) {
            this.says = says;
            this.key = key;
            this.kind = kind;
        }
    }

    static final String ABOUT = "about";
    static final String COMMUNITIES = "communities";
    static final String CONVERSATION = "messages";

    private ProfileTabs() {
    }

    public static boolean isPatchIncluded() {
        // Overridden by patch.
        return false;
    }

    /** @return Whether the tabs are on, which is the default where the patch is in. */
    public static boolean on() {
        return isPatchIncluded() && SyncUpSettings.flag(SHOW, true);
    }

    /**
     * Called at the top of the profile chip row's dressing, with what Sync is about to show.
     *
     * @param group  The chip row.
     * @param access Sync's description of the feed, {@code user###<section>###<name>###null}.
     * @param sort   The sort the feed is about to be shown in.
     */
    public static void dressed(View group, @Nullable String access, @Nullable String sort) {
        try {
            if (!isPatchIncluded() || group == null || access == null) {
                return;
            }
            // After the row has been dressed and laid into the header.
            group.post(() -> settle(group, access, sort));
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile tabs: could not be dressed: " + ex);
        }
    }

    private static void settle(View group, String access, @Nullable String sort) {
        try {
            String[] parts = access.split("###");
            if (parts.length < 3 || !parts[0].equals("user")) {
                return;
            }
            String section = parts[1];
            String name = parts[2];

            ViewGroup appBar = ancestorNamed(group, "PostsAppBarLayout");
            if (appBar == null) {
                return;
            }

            // A mirrored account has none of these, and nothing to fill them with.
            if (!on() || name.startsWith("@")) {
                takeAway(appBar);
                showSectionChip(group, true);
                return;
            }

            State state;
            synchronized (states) {
                state = states.get(appBar);
                if (state == null || !name.equalsIgnoreCase(state.name)) {
                    state = new State();
                    states.put(appBar, state);
                    ProfilePages.forget(appBar);
                }
            }
            // A sort chosen from the toolbar while a page is up is a sort of the feed.
            if (state.page != null && state.sort != null && sort != null
                    && !state.sort.equalsIgnoreCase(sort)) {
                state.page = null;
            }
            state.name = name;
            state.section = section;
            state.sort = sort;
            state.chips = new java.lang.ref.WeakReference<>(group);

            showSectionChip(group, false);
            TabRow strip = stripIn(appBar);
            if (strip == null) {
                strip = new TabRow(appBar.getContext());
                strip.setTag(STRIP);
                appBar.addView(strip, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                pin(strip);
                follow(strip, appBar);
            }
            draw(strip, appBar, state, false);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile tabs: could not be drawn: " + ex);
        }
    }

    @Nullable
    private static TabRow stripIn(ViewGroup appBar) {
        View strip = appBar.findViewWithTag(STRIP);
        return strip instanceof TabRow ? (TabRow) strip : null;
    }

    private static void takeAway(ViewGroup appBar) {
        View strip = stripIn(appBar);
        if (strip != null) {
            appBar.removeView(strip);
        }
        synchronized (states) {
            states.remove(appBar);
        }
        ProfilePages.forget(appBar);
    }

    private static List<Tab> tabsFor(String name) {
        List<Tab> tabs = new ArrayList<>();
        tabs.add(new Tab("Overview", "Overview", Kind.FEED));
        tabs.add(new Tab("About", ABOUT, Kind.PAGE));
        tabs.add(new Tab("Posts", "Submitted", Kind.FEED));
        tabs.add(new Tab("Comments", "Comments", Kind.FEED));
        tabs.add(new Tab("Communities", COMMUNITIES, Kind.PAGE));
        boolean own = isOwn(name);
        if (!own && SyncUpSettings.flag(MESSAGES, false)) {
            tabs.add(new Tab("Messages", CONVERSATION, Kind.PAGE));
        }
        if (own) {
            tabs.add(new Tab("Saved", "Saved", Kind.FEED));
            tabs.add(new Tab("Upvoted", "Upvoted", Kind.FEED));
            tabs.add(new Tab("Downvoted", "Downvoted", Kind.FEED));
            tabs.add(new Tab("Hidden", "Hidden", Kind.FEED));
        }
        return tabs;
    }

    static boolean isOwn(String name) {
        try {
            String reader = t7.z.a();
            return reader != null && reader.equalsIgnoreCase(name);
        } catch (Throwable ex) {
            return false;
        }
    }

    /**
     * Keeps the strip where it is while the rest of the app bar scrolls away. Material gives a
     * child it converts the scroll flag, and its setter is renamed, so the one int field of its
     * layout parameters is written instead.
     */
    private static void pin(View strip) {
        ViewGroup.LayoutParams params = strip.getLayoutParams();
        if (params == null) {
            return;
        }
        for (Class<?> type = params.getClass(); type != null
                && type != LinearLayout.LayoutParams.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType() == int.class
                        && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    try {
                        field.setAccessible(true);
                        field.setInt(params, 0);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        strip.setLayoutParams(params);
    }

    /**
     * Watches the strip as it is drawn, for three things that nothing says when they change.
     *
     * <p>Once the header has scrolled away the strip is at the very top of the window, under the
     * status bar. Each frame it takes as much room at its top as it is under the status bar, and
     * no more, so it sits where it is while the header is open and clear of the status bar once
     * it is not. Where the strip is depends only on what is above it, so the room it takes
     * cannot move it.
     *
     * <p>A style or a mode changed under the screen has the tabs and pages made again. And a
     * window whose feed has gone on to something other than a profile has them taken away, since
     * nothing dresses a profile's chip row then.
     */
    private static void follow(TabRow strip, ViewGroup appBar) {
        int[] at = new int[2];
        strip.getViewTreeObserver().addOnPreDrawListener(
                new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!strip.isAttachedToWindow()) {
                    return true;
                }
                State state;
                synchronized (states) {
                    state = states.get(appBar);
                }
                View chips = state == null || state.chips == null ? null : state.chips.get();
                if (chips == null || !chips.isAttachedToWindow()
                        || ancestorNamed(chips, "PostsAppBarLayout") != appBar) {
                    strip.post(() -> takeAway(appBar));
                    return true;
                }
                if (strip.outOfDate()) {
                    ProfilePages.forget(appBar);
                    draw(strip, appBar, state, false);
                }
                android.view.WindowInsets insets = strip.getRootWindowInsets();
                if (insets == null) {
                    return true;
                }
                int bar = insets.getSystemWindowInsetTop();
                strip.getLocationInWindow(at);
                int room = Math.max(0, Math.min(bar, bar - at[1]));
                float pinned = bar == 0 ? 0f : (float) room / bar;
                strip.behind(statusColor(appBar, pinned), room);
                room += Math.round(dp(strip.getContext(), 8) * pinned);
                if (room == strip.getPaddingTop()) {
                    return true;
                }
                strip.setPadding(0, room, 0, 0);
                return false;
            }
        });
    }

    /**
     * What is drawn under the status bar as the header stands, for the tabs to be drawn on once
     * they are against it, so the two are one bar with no seam between them. Sync's screen
     * paints it in two coats, the second, its raised color, only over a whole first, and a style
     * changes both. Sync raises it as its own list scrolls, which a page of ours is not, and in
     * its plain color Sync's chips cannot be told from it, so it is raised for as long as the
     * tabs are on it.
     *
     * @param share How much of it to have, as the tabs come up to the status bar.
     */
    private static int statusColor(View appBar, float share) {
        try {
            ViewGroup found = ancestorNamed(appBar, "CustomCoordinatorLayout");
            if (!(found instanceof CustomCoordinatorLayout)
                    || SettingsSingleton.x().transparentStatus) {
                return 0;
            }
            CustomCoordinatorLayout screen = (CustomCoordinatorLayout) found;
            // Writes nothing where it is so already.
            screen.m0(share);
            if (share <= 0f) {
                return 0;
            }
            int color = screen.M.getColor();
            if (color >>> 24 == 255) {
                int raised = screen.N.getColor();
                int over = raised >>> 24;
                color = 0xFF000000 | mix(color, raised, over, 16) | mix(color, raised, over, 8)
                        | mix(color, raised, over, 0);
            }
            return Math.round((color >>> 24) * share) << 24 | color & 0xFFFFFF;
        } catch (Throwable ex) {
            return 0;
        }
    }

    private static int mix(int under, int over, int alpha, int shift) {
        int from = under >> shift & 0xFF;
        int to = over >> shift & 0xFF;
        return (from + (to - from) * alpha / 255) << shift;
    }

    /** Draws the tabs and whichever page they say, as they now stand. */
    private static void draw(TabRow strip, ViewGroup appBar, State state, boolean moved) {
        List<Tab> tabs = tabsFor(state.name);
        List<String> says = new ArrayList<>();
        String chosen = state.page != null ? state.page : state.section;
        int picked = -1;
        for (int at = 0; at < tabs.size(); at++) {
            says.add(tabs.get(at).says);
            if (tabs.get(at).key.equalsIgnoreCase(chosen)) picked = at;
        }
        strip.show(says, picked, (tab, again) -> {
            State now;
            synchronized (states) {
                now = states.get(appBar);
            }
            if (now == null) {
                return;
            }
            if (again) toTheTop(appBar, now);
            else chose(strip, appBar, now, tabs.get(tab));
        });
        if (state.page != null) {
            ProfilePages.show(appBar, state.page, state.name, moved, chipsOf(state));
        } else {
            ProfilePages.hide(appBar);
        }
        sortable(chipsOf(state), state.page == null);
    }

    @Nullable
    private static View chipsOf(State state) {
        return state.chips == null ? null : state.chips.get();
    }

    private static void chose(TabRow strip, ViewGroup appBar, State state, Tab tab) {
        try {
            if (tab.kind == Kind.PAGE) {
                state.page = tab.key;
                draw(strip, appBar, state, true);
                return;
            }
            boolean sameSection = tab.key.equalsIgnoreCase(state.section);
            state.page = null;
            state.section = tab.key;
            draw(strip, appBar, state, true);
            if (sameSection) {
                return;
            }
            // Sync's own *Overview* sheet posts exactly this, and its feed answers by loading the
            // section and dressing the chip row again, which brings the strip up to date.
            Object bus = Class.forName("j9.a").getMethod("a").invoke(null);
            Object event = Class.forName("h7.d0").getConstructor(String.class, boolean.class)
                    .newInstance("user###" + tab.key + "###" + state.name + "###null", false);
            bus.getClass().getMethod("i", Object.class).invoke(bus, event);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile tabs: could not open " + tab.says + ": " + ex);
        }
    }

    /**
     * The tab already showing goes back to its top and opens the header, as tapping Posts on the
     * bottom bar does.
     */
    private static void toTheTop(ViewGroup appBar, State state) {
        try {
            if (state.page != null) {
                ProfilePages.toTheTop(appBar);
            } else {
                ViewGroup frame = ProfilePages.feedFrame(appBar);
                int id = app.morphe.extension.syncforreddit.ui.Ids.id("recyclerView");
                View list = frame == null || id == 0 ? null : frame.findViewById(id);
                if (list instanceof androidx.recyclerview.widget.RecyclerView) {
                    androidx.recyclerview.widget.RecyclerView.p manager =
                            ((androidx.recyclerview.widget.RecyclerView) list).r0();
                    if (manager != null) {
                        manager.D1(0);
                    }
                }
            }
            // AppBarLayout.setExpanded(expanded, animate), which Sync calls the same way.
            for (Class<?> type = appBar.getClass(); type != null; type = type.getSuperclass()) {
                if (type.getSimpleName().equals("AppBarLayout")) {
                    type.getMethod("J", boolean.class, boolean.class).invoke(appBar, true, true);
                    break;
                }
            }
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile tabs: could not go to the top: " + ex);
        }
    }

    /** What the sort and *Show hidden posts* chips are dimmed to over a page they say nothing of. */
    private static final float DIMMED = 0.38f;

    /**
     * The chips left under the name are about the feed, so over a page of ours they are dimmed
     * and take no taps. They are not put away, which would move the tabs under the finger.
     */
    private static void sortable(@Nullable View group, boolean on) {
        if (!(group instanceof ViewGroup)) {
            return;
        }
        ViewGroup row = (ViewGroup) group;
        float wanted = on ? 1f : DIMMED;
        if (row.getAlpha() == wanted) {
            return;
        }
        row.setAlpha(wanted);
        for (int i = 0; i < row.getChildCount(); i++) {
            row.getChildAt(i).setClickable(on);
        }
    }

    /**
     * The Overview and About chips do what the tabs do, so they are put away while the tabs are
     * shown and put back where they are not.
     */
    private static void showSectionChip(View group, boolean shown) {
        for (String name : new String[]{"chipSection", "chipAbout"}) {
            try {
                Field field = group.getClass().getDeclaredField(name);
                field.setAccessible(true);
                Object chip = field.get(group);
                if (chip instanceof View) {
                    ((View) chip).setVisibility(shown ? View.VISIBLE : View.GONE);
                }
            } catch (Throwable ignored) {
                // A row with no such chip has nothing to put away.
            }
        }
    }

    @Nullable
    static ViewGroup ancestorNamed(View view, String simpleName) {
        ViewParent parent = view.getParent();
        while (parent instanceof ViewGroup) {
            if (parent.getClass().getSimpleName().equals(simpleName)) {
                return (ViewGroup) parent;
            }
            parent = parent.getParent();
        }
        return null;
    }

    static boolean dark() {
        try {
            return t7.s.e();
        } catch (Throwable ex) {
            return false;
        }
    }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ENGLISH);
    }
}
