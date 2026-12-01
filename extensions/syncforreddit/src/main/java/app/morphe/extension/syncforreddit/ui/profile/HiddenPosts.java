package app.morphe.extension.syncforreddit.ui.profile;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;

import androidx.annotation.Nullable;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.Utils;

/**
 * The chip that asks the archive for what a profile is not showing.
 *
 * <p>Reddit lets an author keep a post off their own profile while leaving it readable at its
 * link, so a profile can be missing its most recent post with nothing to say so. Project Arctic
 * Shift recorded it, and {@code ArchivedProfilePatch} will merge it back in — but only when
 * asked. Nothing here reaches the network: this marks the author, and the request that follows
 * is what the interceptor acts on.
 *
 * <p><b>Asked rather than always.</b> The archive is a free service, and a profile that is
 * perfectly complete is the ordinary case, so fetching on every profile opened would be a
 * request per reader per profile for nothing. The chip is the whole of the opting in.
 *
 * @noinspection unused
 */
public final class HiddenPosts {
    /** What the chip says before it has been tapped. */
    private static final String OFFER = "Show hidden posts";

    /** And once the archive is being merged in. */
    private static final String SHOWING = "Hidden posts shown";

    /**
     * Said once, where the reader moves off New having asked. The archive can only be read
     * newest first, so there is nothing to merge into a listing ordered any other way.
     */
    private static final String ONLY_NEW = "Hidden posts are only shown when sorted by New";

    /**
     * Said where the archive would not answer. These are free services and being briefly down
     * is ordinary rather than exceptional, so the asking is undone as well: the chip must not
     * go on claiming that something is shown when nothing was put back, and tapping it again
     * is then a retry.
     */
    private static final String UNREACHABLE = "The archive could not be reached";

    /** Sync's own name for the only sort this works with. An unset sort is this one. */
    private static final String NEW = "new";

    /** Bounded: a reader works through a handful of profiles, not thousands. */
    private static final int ASKED_HELD = 64;

    private static final Set<String> asked =
            Collections.synchronizedSet(new LinkedHashSet<String>());

    /**
     * What each chip group on the screen is about, so that a sort changing later can be matched
     * to the profile it belongs to. Held weakly and keyed by the group, because two windows can
     * be showing two profiles at once — a subreddit opened over a feed leaves the one underneath
     * drawing.
     */
    private static final Map<View, String> aboutWhom = new WeakHashMap<>();

    /** Said at most once a profile, so a reader changing sort repeatedly is not nagged. */
    private static final Set<String> told =
            Collections.synchronizedSet(new LinkedHashSet<String>());

    private HiddenPosts() {}

    /** Overridden by the patch, as the interceptor's own flag is. */
    public static boolean isPatchIncluded() {
        return false;
    }

    /**
     * @return Whether the reader has asked for this author's hidden posts, which is what the
     *         interceptor reads before it merges anything in.
     */
    public static boolean askedAbout(@Nullable String author) {
        String named = normalise(author);
        return named != null && asked.contains(named);
    }

    /**
     * Called where the archive would not answer, so that nothing goes on claiming otherwise.
     *
     * <p>The asking is forgotten rather than merely reported: the chip reads its state off the
     * same answer {@link #askedAbout} gives, so leaving it set would leave the row saying
     * hidden posts are shown over a listing holding none of them.
     */
    public static void couldNotReach(@Nullable String author) {
        String named = normalise(author);
        if (named == null) {
            return;
        }
        asked.remove(named);
        Utils.runOnMainThread(() -> gb.p.d(UNREACHABLE));
    }

    /**
     * Called as a profile's chip row is dressed, which happens when the profile is opened and
     * again whenever what it is showing changes.
     *
     * @param group  The chip row itself, which holds the chip the patch added to its layout.
     * @param access Sync's own description of the feed, as {@code user###Overview###name###…}.
     * @param sort   What the listing is ordered by, or nothing where it is the default.
     */
    public static void wire(View group, String access, @Nullable String sort) {
        // A profile that draws without the chip is a far better outcome than one that does not
        // draw at all.
        try {
            if (!isPatchIncluded() || !(group instanceof ViewGroup)) {
                return;
            }

            String author = authorOf(access);
            if (author == null) {
                return;
            }

            synchronized (aboutWhom) {
                aboutWhom.put(group, access);
            }

            CheckBox chip = chipIn((ViewGroup) group);
            if (chip == null) {
                return;
            }

            chip.setOnClickListener(tapped -> ask(tapped, author));
            say(chip, author, sort);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "hidden: could not offer the chip: " + ex);
        }
    }

    /**
     * Called wherever a chip row writes its sort, which is every change of sort on every feed.
     * A row this has never been told about is not a profile's and is left alone.
     */
    public static void sorted(View group, @Nullable String sort) {
        try {
            if (!isPatchIncluded() || !(group instanceof ViewGroup)) {
                return;
            }

            String access;
            synchronized (aboutWhom) {
                access = aboutWhom.get(group);
            }
            if (access == null) {
                return;
            }

            String author = authorOf(access);
            CheckBox chip = chipIn((ViewGroup) group);
            if (author == null || chip == null) {
                return;
            }

            say(chip, author, sort);

            // Rather than quietly dropping what the archive gave, the chip goes back to
            // offering and the reason is said once. Reddit's own Top and Hot are perfectly
            // good listings, so the sort itself is left alone.
            if (asked.contains(normalise(author)) && !isNewest(sort) && told.add(author)) {
                Utils.runOnMainThread(() -> gb.p.d(ONLY_NEW));
            }
        } catch (Throwable ex) {
            Logger.printInfo(() -> "hidden: could not follow the sort: " + ex);
        }
    }

    /** What the chip reads, which is the whole of the indication that anything is merged in. */
    private static void say(CheckBox chip, String author, @Nullable String sort) {
        boolean showing = asked.contains(normalise(author)) && isNewest(sort);
        chip.setText(showing ? SHOWING : OFFER);
    }

    private static void ask(View chip, String author) {
        try {
            String named = normalise(author);
            if (named == null) {
                return;
            }

            synchronized (asked) {
                asked.add(named);
                while (asked.size() > ASKED_HELD) {
                    asked.remove(asked.iterator().next());
                }
            }
            Logger.printInfo(() -> "hidden: asked for what " + author + " is not showing");

            if (chip instanceof CheckBox) {
                ((CheckBox) chip).setText(SHOWING);
            }
            refresh(chip);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "hidden: could not ask: " + ex);
        }
    }

    /**
     * Fetches the listing again, so that the interceptor sees a fresh request and merges.
     *
     * <p>The feed is wrapped in a {@code SwipeRefreshLayout}, and what a pull does is call the
     * listener it holds. That listener is the posts fragment itself, whose accessors are all
     * renamed, so it is found by the field's <em>type</em> rather than by any name. Refreshing
     * takes the list back to the top, which for a deliberate tap is the right way round.
     */
    private static void refresh(View from) {
        View root = rootOf(from);
        if (root == null) {
            Logger.printInfo(() -> "hidden: nothing on the screen to refresh");
            return;
        }

        SwipeRefreshLayout.j listener = refreshListenerIn(root);
        if (listener == null) {
            Logger.printInfo(() -> "hidden: the feed has nothing to refresh it with, under "
                    + root.getClass().getName());
            return;
        }

        Logger.printDebug(() -> "hidden: refreshing the feed");
        listener.i0();
    }

    @Nullable
    private static SwipeRefreshLayout.j refreshListenerIn(View view) {
        if (view instanceof SwipeRefreshLayout) {
            // Up the hierarchy, not merely the class in hand: Sync wraps its feed in a subclass
            // of its own, and a subclass declares none of what it inherits. Looking only at the
            // exact class found the layout and then nothing on it.
            for (Class<?> level = view.getClass();
                 level != null && View.class.isAssignableFrom(level);
                 level = level.getSuperclass()) {
                for (Field each : level.getDeclaredFields()) {
                    if (!SwipeRefreshLayout.j.class.isAssignableFrom(each.getType())) {
                        continue;
                    }
                    try {
                        each.setAccessible(true);
                        Object held = each.get(view);
                        if (held instanceof SwipeRefreshLayout.j) {
                            return (SwipeRefreshLayout.j) held;
                        }
                    } catch (Throwable ex) {
                        Logger.printInfo(() -> "hidden: could not read the listener: " + ex);
                    }
                }
            }
        }

        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int each = 0; each < group.getChildCount(); each++) {
                SwipeRefreshLayout.j found = refreshListenerIn(group.getChildAt(each));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Nullable
    private static CheckBox chipIn(ViewGroup group) {
        int id = ResourceUtils.getIdentifier(ResourceType.ID, "sync_up_pull_hidden");
        if (id == 0) {
            Logger.printInfo(() -> "hidden: the chip is not in this build");
            return null;
        }
        View chip = group.findViewById(id);
        return chip instanceof CheckBox ? (CheckBox) chip : null;
    }

    /**
     * @return The window's own content, so the feed is looked for beside the toolbar the chip
     *         sits in rather than inside it. Taken from the view's activity, since a subreddit
     *         opened over a feed leaves two windows drawing at once and only this one is meant.
     */
    @Nullable
    private static View rootOf(View view) {
        Context context = view.getContext();
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return ((Activity) context).findViewById(android.R.id.content);
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    /**
     * @return The author a profile is about, or null where this is not a profile at all. Sync
     *         writes the feed as parts joined by {@code ###}, the third of which is the name.
     */
    @Nullable
    private static String authorOf(@Nullable String access) {
        if (access == null) {
            return null;
        }
        String[] parts = access.split("###");
        if (parts.length < 3 || !parts[0].equalsIgnoreCase("user")) {
            return null;
        }
        return parts[2].isEmpty() ? null : parts[2];
    }

    /** An unset sort is the newest, which is what a profile opens on. */
    private static boolean isNewest(@Nullable String sort) {
        return sort == null || sort.isEmpty() || sort.equalsIgnoreCase(NEW);
    }

    @Nullable
    private static String normalise(@Nullable String author) {
        if (author == null) {
            return null;
        }
        String named = author.trim().toLowerCase(Locale.ROOT);
        return named.isEmpty() ? null : named;
    }
}
