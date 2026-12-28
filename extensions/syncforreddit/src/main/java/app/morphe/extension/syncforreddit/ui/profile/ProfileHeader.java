package app.morphe.extension.syncforreddit.ui.profile;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.TextView;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import app.morphe.extension.syncforreddit.ui.Ids;
import app.morphe.extension.syncforreddit.ui.ScreenMap;

/**
 * Adds to the line over a profile's name, which Sync fills with the karma alone: how long the
 * account has been on Reddit, when it last wrote anything, and how many trophies it has.
 *
 * <p>Sync writes that line again whenever the account's details arrive, so the words are put
 * back on the next frame wherever they have gone, rather than written once. It also blanks the
 * line on every section but Overview, which with the sections as tabs reads as the header
 * losing its words, so what Sync last wrote there for the account is put back too.
 */
final class ProfileHeader {
    /** Sync's own words on that line, which are the only thing it ever writes there. */
    private static final Pattern KARMA = Pattern.compile("[\\d,.]+[kKmM]? karma");

    private static final String APART = " · ";

    private static final ExecutorService asking = Executors.newSingleThreadExecutor();

    /** What a line is to say while one account's profile is up. */
    private static final class Said {
        final String name;
        /** The profile's chip row, which is taken off the header when the profile goes. */
        final java.lang.ref.WeakReference<View> chips;
        /** Sync's own words, once it has written them. */
        volatile String own = "";
        /** What follows them, once it is known. */
        volatile String more = "";

        Said(String name, View chips) {
            this.name = name;
            this.chips = new java.lang.ref.WeakReference<>(chips);
        }
    }

    private static final Map<TextView, Said> lines = new ScreenMap<>();

    private ProfileHeader() {
    }

    static void dress(ViewGroup appBar, View chips, String name) {
        int id = Ids.id("toolbar_title_description");
        View found = id == 0 ? null : appBar.findViewById(id);
        if (!(found instanceof TextView)) {
            return;
        }
        TextView line = (TextView) found;
        Said said;
        synchronized (lines) {
            Said was = lines.get(line);
            if (was != null && was.name.equalsIgnoreCase(name) && was.chips.get() == chips) {
                return;
            }
            if (was == null) {
                line.getViewTreeObserver().addOnPreDrawListener(new Keep(line));
            }
            said = new Said(name, chips);
            lines.put(line, said);
        }
        asking.execute(() -> {
            ProfileData.About about = ProfileData.about(name);
            ProfileData.Activity activity = ProfileData.activity(name);
            List<ProfileData.Trophy> trophies = ProfileData.trophies(name);
            StringBuilder words = new StringBuilder();
            if (about != null && about.created > 0) {
                words.append(APART).append(Ages.span(about.created));
            }
            if (activity != null && activity.newest > 0) {
                words.append(APART).append("active ").append(Ages.ago(activity.newest));
            }
            if (!trophies.isEmpty()) {
                words.append(APART).append(trophies.size())
                        .append(trophies.size() == 1 ? " trophy" : " trophies");
            }
            said.more = words.toString();
            line.postInvalidate();
        });
    }

    /** Puts the words back after Sync's own, whenever Sync has written the line again. */
    private static final class Keep implements ViewTreeObserver.OnPreDrawListener {
        private final java.lang.ref.WeakReference<TextView> line;

        Keep(TextView line) {
            this.line = new java.lang.ref.WeakReference<>(line);
        }

        @Override
        public boolean onPreDraw() {
            TextView view = line.get();
            if (view == null) {
                return true;
            }
            Said said;
            synchronized (lines) {
                said = lines.get(view);
            }
            View chips = said == null ? null : said.chips.get();
            if (chips == null || !chips.isAttachedToWindow()) {
                return true;
            }
            CharSequence text = view.getText();
            String now = text == null ? "" : text.toString();
            if (!said.own.isEmpty() && now.length() == said.own.length() + said.more.length()
                    && now.startsWith(said.own) && now.endsWith(said.more)
                    && view.getVisibility() == View.VISIBLE) {
                return true;
            }
            int ours = now.indexOf(APART);
            String own = ours >= 0 ? now.substring(0, ours) : now;
            if (KARMA.matcher(own).matches()) {
                said.own = own;
            } else if (!own.trim().isEmpty()) {
                return true;
            }
            String wanted = said.own.isEmpty() ? "" : said.own + said.more;
            if (wanted.isEmpty()) {
                return true;
            }
            // Sync hides the line as well as emptying it.
            if (view.getVisibility() != View.VISIBLE) {
                view.setVisibility(View.VISIBLE);
            }
            if (wanted.equals(now)) {
                return true;
            }
            view.setText(wanted);
            return false;
        }
    }
}
