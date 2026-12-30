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

import app.morphe.extension.syncforreddit.mirrored.MirroredAbout;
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
    private static final Pattern KARMA = Pattern.compile(
            "([\\p{Nd}][\\p{Nd},.'\u2019\u00a0\u202f\u066c]*)([kKmMbB]?) (karma|followers)");

    private static final String APART = " · ";

    private static final ExecutorService asking = Executors.newSingleThreadExecutor();
    /** Apart from the other, since a mirror that is slow must not hold a Reddit profile up. */
    private static final ExecutorService waiting = Executors.newSingleThreadExecutor();

    /** What a line is to say while one account's profile is up. */
    private static final class Said {
        final String name;
        /** The profile's chip row, which is taken off the header when the profile goes. */
        final java.lang.ref.WeakReference<View> chips;
        /** Sync's own words, once it has written them. */
        volatile String own = "";
        /** What follows them, once it is known. */
        volatile String more = "";
        /** Whether the profile has gone, and the line is Sync's again. */
        volatile boolean left;

        Said(String name, View chips) {
            this.name = name;
            this.chips = new java.lang.ref.WeakReference<>(chips);
        }
    }

    private static final Map<TextView, Said> lines = new ScreenMap<>();

    private ProfileHeader() {
    }

    /** @return Sync's words with the number's thousands separated, which Sync writes bare. */
    static String grouped(String own) {
        java.util.regex.Matcher found = KARMA.matcher(own);
        if (!found.matches() || !found.group(2).isEmpty()) {
            return own;
        }
        try {
            // One already grouped is not a number to this, and is left as it is.
            return Ages.count(Long.parseLong(found.group(1))) + " " + found.group(3);
        } catch (NumberFormatException ex) {
            return own;
        }
    }

    /** Leaves the line to Sync, once the window has gone on to something other than a profile. */
    static void leave(ViewGroup appBar) {
        int id = Ids.id("toolbar_title_description");
        View line = id == 0 ? null : appBar.findViewById(id);
        if (line instanceof TextView) {
            synchronized (lines) {
                Said said = lines.get(line);
                if (said != null) said.left = true;
            }
        }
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
            if (was != null && was.name.equalsIgnoreCase(name) && was.chips.get() == chips
                    && !was.left) {
                return;
            }
            if (was == null) {
                line.getViewTreeObserver().addOnPreDrawListener(new Keep(line));
            }
            said = new Said(name, chips);
            lines.put(line, said);
        }
        if (ProfileTabs.isMirrored(name)) {
            waiting.execute(() -> {
                MirroredAbout about = MirroredAbout.waitFor(name, 20_000);
                if (about == null) {
                    return;
                }
                StringBuilder words = new StringBuilder();
                if (about.posts >= 0) {
                    words.append(APART).append(Ages.count(about.posts))
                            .append(about.posts == 1 ? " post" : " posts");
                }
                if (!about.joined.isEmpty()) {
                    words.append(APART).append("joined").append(about.joined.replace("Joined", ""));
                }
                if (!about.verified.isEmpty()) {
                    words.append(APART).append("verified");
                }
                if (about.isPrivate) {
                    words.append(APART).append("private");
                }
                said.more = words.toString();
                line.postInvalidate();
            });
            return;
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
            if (chips == null || said.left || !chips.isAttachedToWindow()
                    || chips.getVisibility() != View.VISIBLE) {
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
                if (ours >= 0 && said.own.isEmpty()) {
                    // Still the last profile's, which Sync is about to write over.
                    return true;
                }
                said.own = grouped(own);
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
