package app.morphe.extension.syncforreddit.ui.profile;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.ui.ScreenMap;

/**
 * Says when a window has gone on from a profile to something else.
 *
 * <p>The main screen shows a profile in the same views as any other feed, so going back from one
 * to r/all closes nothing. Sync only puts the profile's chip row away and shows the feed's own,
 * and nothing dresses a profile then. Whatever was added to the header for the profile is given
 * back here, before the frame that shows the next feed is drawn.
 */
final class ProfileLeft {
    private static final class Watched {
        WeakReference<View> chips = new WeakReference<>(null);
        final Map<String, Runnable> gone = new LinkedHashMap<>();
    }

    private static final Map<View, Watched> watched = new ScreenMap<>();

    private ProfileLeft() {
    }

    /** @return Whether a profile's chip row is the one its app bar is showing. */
    static boolean here(@Nullable View chips, View appBar) {
        // Its own visibility rather than isShown, since the header it is in may be put away.
        return chips != null && chips.isAttachedToWindow()
                && chips.getVisibility() == View.VISIBLE
                && ProfileTabs.ancestorNamed(chips, "PostsAppBarLayout") == appBar;
    }

    /** Runs something once, as soon as the app bar shows something other than that profile. */
    static void when(ViewGroup appBar, View chips, String what, Runnable gone) {
        synchronized (watched) {
            Watched one = watched.get(appBar);
            if (one == null) {
                one = new Watched();
                watched.put(appBar, one);
                appBar.getViewTreeObserver().addOnPreDrawListener(
                        new Watching(new WeakReference<>(appBar)));
            }
            one.chips = new WeakReference<>(chips);
            one.gone.put(what, gone);
        }
    }

    private static final class Watching implements ViewTreeObserver.OnPreDrawListener {
        private final WeakReference<ViewGroup> of;

        Watching(WeakReference<ViewGroup> of) {
            this.of = of;
        }

        @Override
        public boolean onPreDraw() {
            ViewGroup appBar = of.get();
            if (appBar == null) {
                return true;
            }
            List<Runnable> all;
            synchronized (watched) {
                Watched one = watched.get(appBar);
                if (one == null || one.gone.isEmpty() || here(one.chips.get(), appBar)) {
                    return true;
                }
                all = new ArrayList<>(one.gone.values());
                one.gone.clear();
            }
            for (Runnable each : all) {
                try {
                    each.run();
                } catch (Throwable ex) {
                    Logger.printInfo(() -> "profile: could not be given back: " + ex);
                }
            }
            // The next feed is drawn once the header has been laid out without them.
            return false;
        }
    }
}
