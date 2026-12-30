package app.morphe.extension.syncforreddit.ui.profile;

import android.app.Activity;
import android.content.Context;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.ui.ScreenMap;
import app.morphe.extension.syncforreddit.ui.feedback.Problems;

/**
 * A tidier profile: the chips about the user leave the row under the name and are offered from
 * the toolbar's ⋮ instead, ahead of Sync's own actions, and the line under the name says how
 * old the account is, when it was last active, and how many trophies it has.
 *
 * <p>Each entry in the menu taps the chip it stands for, which is still there, only hidden. So
 * Follow, Friend, Block, Tag, Paint, Message, Trophies, and Share go on doing exactly what Sync
 * does, with Sync's own checks and wording, and nothing about them is copied here.
 */
public final class ProfileMenu {
    /** The chips that move to the menu, by their ButterKnife names, in the order offered. */
    private static final String[][] CHIPS = {
            {"chipMessage", "Send a message", "outline_email_24"},
            {"chipFollow", "Follow", "account_eye_outline"},
            {"chipFriend", "Friend", "outline_person_24"},
            {"chipTag", "Tag user", "format_text_variant_outline"},
            {"chipPaint", "Paint user", "format_paint"},
            {"chipTrophy", "Trophies", "trophy_variant_outline"},
            {"chipShare", "Share", "outline_share_24"},
            {"chipBlock", "Block", "outline_block_24"},
    };

    /** The ones that work on an account of another service, being kept on the phone. */
    private static final List<String> ON_A_MIRROR =
            java.util.Arrays.asList("chipTag", "chipPaint", "chipShare");

    static final String SEARCH = "Search their posts…";
    static final String MORE_ACTIONS = "More actions…";

    /** Each app bar's profile: the chip row, and the account it is about. */
    private static final Map<View, Row> rows = new ScreenMap<>();

    /** The chips this hid, so a chip Sync hides itself is never offered. */
    private static final Map<View, Boolean> hidden = new WeakHashMap<>();

    /** What the sheet open now offers, for it to read back when an entry is tapped. */
    @Nullable
    private static volatile Row offering;

    private static final class Row {
        final WeakReference<ViewGroup> chips;
        final String name;

        Row(ViewGroup chips, String name) {
            this.chips = new WeakReference<>(chips);
            this.name = name;
        }
    }

    private ProfileMenu() {
    }

    public static boolean isPatchIncluded() {
        // Overridden by patch.
        return false;
    }

    static final String KEY = "sync_up_profile_tidy";

    static boolean on() {
        return isPatchIncluded()
                && app.morphe.extension.syncforreddit.settings.SyncUpSettings.flag(KEY, true);
    }

    /** Called at the top of the profile chip row's dressing, as the tabs are. */
    public static void dressed(View group, @Nullable String access, @Nullable String sort) {
        try {
            if (!isPatchIncluded() || !(group instanceof ViewGroup) || access == null) {
                return;
            }
            group.post(() -> {
                settle((ViewGroup) group, access);
                SortIcon.show((ViewGroup) group, access, sort);
            });
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile menu: could not be dressed: " + ex);
        }
    }

    private static void settle(ViewGroup group, String access) {
        try {
            String[] parts = access.split("###");
            if (parts.length < 3 || !parts[0].equals("user")) {
                return;
            }
            String name = parts[2];
            ViewGroup appBar = ProfileTabs.ancestorNamed(group, "PostsAppBarLayout");
            if (appBar == null || !ProfileLeft.here(group, appBar)) {
                return;
            }
            // A mirrored account's row has already lost what cannot work there, and keeps the
            // way out to its service.
            if (!on() || ProfileTabs.isMirrored(name) && !ProfileTabs.onMirrors()) {
                synchronized (rows) {
                    rows.remove(appBar);
                }
                return;
            }
            synchronized (rows) {
                rows.put(appBar, new Row(group, name));
            }
            ProfileLeft.when(appBar, group, "menu", () -> {
                synchronized (rows) {
                    rows.remove(appBar);
                }
                ProfileHeader.leave(appBar);
            });
            for (String[] chip : CHIPS) {
                View view = chipNamed(group, chip[0]);
                if (view != null && view.getVisibility() == View.VISIBLE) {
                    view.setVisibility(View.GONE);
                    hidden.put(view, true);
                }
            }
            ProfileHeader.dress(appBar, group, name);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile menu: could not tidy the row: " + ex);
        }
    }

    /**
     * Called first thing when an item on the app bar's toolbar is tapped.
     *
     * @return Whether ⋮ was tapped on a profile and the profile's menu was shown in its place.
     */
    public static boolean moreTapped(Object appBar, MenuItem item) {
        try {
            if (!isPatchIncluded() || !(appBar instanceof View) || item == null) {
                return false;
            }
            View bar = (View) appBar;
            int more = bar.getResources().getIdentifier("menu_more", "id",
                    bar.getContext().getPackageName());
            if (item.getItemId() != more) {
                return false;
            }
            Row row;
            synchronized (rows) {
                row = rows.get(bar);
            }
            if (row == null || !ProfileLeft.here(row.chips.get(), bar)) {
                return false;
            }
            Activity activity = activityOf(bar.getContext());
            FragmentManager manager = Problems.managerOf(activity);
            if (manager == null) {
                return false;
            }
            offering = row;
            s9.g.k(ProfileMenuSheet.class, manager, row.name);
            return true;
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile menu: could not be shown: " + ex);
            return false;
        }
    }

    /** One entry of the menu: what it says, its picture, and what it does. */
    static final class Entry {
        final String says;
        final int icon;
        final Runnable does;

        Entry(String says, int icon, Runnable does) {
            this.says = says;
            this.icon = icon;
            this.does = does;
        }
    }

    /** @return What the menu offers for the profile it was opened on. */
    static List<Entry> entries(Context context) {
        List<Entry> entries = new ArrayList<>();
        Row row = offering;
        ViewGroup group = row == null ? null : row.chips.get();
        if (row == null || group == null) {
            return entries;
        }
        boolean mirrored = ProfileTabs.isMirrored(row.name);
        for (String[] chip : CHIPS) {
            if (mirrored && !ON_A_MIRROR.contains(chip[0])) {
                continue;
            }
            View view = chipNamed(group, chip[0]);
            if (view == null || !Boolean.TRUE.equals(hidden.get(view))
                    || view.getVisibility() == View.VISIBLE) {
                // Sync hid it itself (you cannot follow yourself), or it is still in the row.
                continue;
            }
            entries.add(new Entry(says(chip, view), icon(context, chip[2]), view::performClick));
        }
        String name = row.name;
        if (!mirrored) {
            entries.add(Math.min(1, entries.size()), new Entry(SEARCH,
                    icon(context, "outline_search_24"),
                    () -> SearchUserInput.show(context, name)));
        }
        entries.add(new Entry(MORE_ACTIONS, icon(context, "outline_more_horiz_24"), () -> {
            try {
                Class.forName("com.laurencedawson.reddit_sync.ui.fragment_dialogs.bottom"
                        + ".ActionsBottomSheetFragment")
                        .getMethod("z4", Context.class).invoke(null, context);
            } catch (Throwable ex) {
                Logger.printInfo(() -> "profile menu: could not open More actions: " + ex);
            }
        }));
        return entries;
    }

    /** The words for a chip's entry, which say what tapping it now will do. */
    private static String says(String[] chip, View view) {
        boolean on = view.isSelected();
        switch (chip[0]) {
            case "chipFollow":
                return on ? "Unfollow" : "Follow";
            case "chipFriend":
                return on ? "Remove friend" : "Add friend";
            case "chipTag":
                if (on && view instanceof TextView) {
                    return "Tag: " + ((TextView) view).getText();
                }
                return "Tag user";
            default:
                return chip[1];
        }
    }

    private static int icon(Context context, String name) {
        return context.getResources().getIdentifier(name, "drawable", context.getPackageName());
    }

    /**
     * @return The chip with that ButterKnife name. The trophies chip has none, being bound only
     *         to its tap, so it is found by its words.
     */
    @Nullable
    static View chipNamed(ViewGroup group, String field) {
        if (field.equals("chipTrophy")) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child instanceof TextView
                        && "Trophies".contentEquals(((TextView) child).getText())) {
                    return child;
                }
            }
            return null;
        }
        try {
            Field found = group.getClass().getDeclaredField(field);
            found.setAccessible(true);
            Object chip = found.get(group);
            return chip instanceof View ? (View) chip : null;
        } catch (Throwable ex) {
            return null;
        }
    }

    @Nullable
    static Activity activityOf(Context context) {
        while (context instanceof android.content.ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((android.content.ContextWrapper) context).getBaseContext();
        }
        return null;
    }
}
