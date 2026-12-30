package app.morphe.extension.syncforreddit.mirrored;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What a mirror said about an account, for the profile's own page to draw.
 *
 * <p>Sync's profile header asks for an account as it opens, and the answer it is given is in
 * Reddit's shape, which has nowhere to put a website, a join date, or a count of posts. The
 * rest of what the instance said is kept here instead, so nothing is asked of it twice.
 */
public final class MirroredAbout {
    /** One link the account lists on itself. */
    public static final class Link {
        public final String says;
        public final String address;

        public Link(String says, String address) {
            this.says = says;
            this.address = address;
        }
    }

    public final Mirrored.Source source;
    public String fullname = "";
    public String bio = "";
    /** What its badge says, such as {@code Verified business}, or empty where it has none. */
    public String verified = "";
    public String pronouns = "";
    public String location = "";
    /** As the service writes it, such as {@code Joined March 2006}. */
    public String joined = "";
    public final List<Link> links = new ArrayList<>();
    public boolean isPrivate;
    /** Each count, or -1 where the instance did not say. */
    public long posts = -1;
    public long followers = -1;
    public long following = -1;
    public long likes = -1;
    public long media = -1;

    public MirroredAbout(Mirrored.Source source) {
        this.source = source;
    }

    private static final int ENOUGH = 32;

    /** Each account's, or null against its name where the instance would not say. */
    private static final Map<String, MirroredAbout> known =
            new LinkedHashMap<String, MirroredAbout>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, MirroredAbout> eldest) {
                    return size() > ENOUGH;
                }
            };

    /** Called as a mirror answers, with nothing where it could not read the account. */
    public static void note(String handle, @Nullable MirroredAbout about) {
        synchronized (known) {
            String key = key(handle);
            // A refusal does not throw away what an earlier answer said.
            if (about != null || known.get(key) == null) {
                known.put(key, about);
            }
            known.notifyAll();
        }
    }

    /**
     * @return What is known about the account, waiting for the request the header has already
     *         made; or null where the instance would not say, or has not in that time. Not for
     *         the drawing thread.
     */
    @Nullable
    public static MirroredAbout waitFor(String handle, long most) {
        long until = System.currentTimeMillis() + most;
        String key = key(handle);
        synchronized (known) {
            while (!known.containsKey(key)) {
                long left = until - System.currentTimeMillis();
                if (left <= 0) {
                    return null;
                }
                try {
                    known.wait(left);
                } catch (InterruptedException ex) {
                    return null;
                }
            }
            return known.get(key);
        }
    }

    /**
     * @return The service an account is of: the one a post of its was read from, or the only
     *         mirror set up. The profile's tabs differ by it.
     */
    @Nullable
    public static Mirrored.Source sourceOf(String handle) {
        Mirrored.Source read = Mirrored.sourceOfHandle(handle);
        if (read != null) {
            return read;
        }
        for (Mirrored.Source each : Mirrored.Source.values()) {
            if (MirroredHandles.mayBeClaimedBy(each.keyPrefix, handle)) {
                return each;
            }
        }
        return null;
    }

    private static String key(String handle) {
        String bare = handle.startsWith("@") ? handle.substring(1) : handle;
        return bare.toLowerCase(Locale.ROOT);
    }
}
