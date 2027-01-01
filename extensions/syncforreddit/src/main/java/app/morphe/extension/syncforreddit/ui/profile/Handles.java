package app.morphe.extension.syncforreddit.ui.profile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds what a profile's words name that can be opened: a Reddit account or subreddit, and an
 * account on another service where the words say which service.
 *
 * <p>A bare {@code @name} is left alone, because nothing says where it lives, and a wrong link is
 * worse than none. A handle is a link only where a service's name sits just before it, as in
 * {@code ig @name}, {@code twitter: name} or {@code bsky: name.bsky.social}. Short names that are
 * also ordinary words or letters ({@code x}, {@code tt}, {@code yt}) need the {@code @} as well.
 *
 * <p>Plain Java with no Android in it, so it is tested on a desktop.
 */
public final class Handles {
    /** Something in the words that can be opened. */
    public static final class Found {
        public final int start;
        public final int end;
        public final String address;

        Found(int start, int end, String address) {
            this.start = start;
            this.end = end;
            this.address = address;
        }

        @Override
        public String toString() {
            return start + "-" + end + " " + address;
        }
    }

    private static final class Service {
        final String[] names;
        final String address;
        /** Whether a handle with no {@code @} is enough after a colon. */
        final boolean bareAfterColon;
        /** Whether a handle may hold dots, as a domain does. */
        final boolean dots;

        Service(String address, boolean bareAfterColon, boolean dots, String... names) {
            this.names = names;
            this.address = address;
            this.bareAfterColon = bareAfterColon;
            this.dots = dots;
        }
    }

    private static final Service[] SERVICES = {
            new Service("https://www.instagram.com/%s", true, true,
                    "instagram", "insta", "ig"),
            new Service("https://x.com/%s", true, false, "twitter", "tw"),
            new Service("https://x.com/%s", false, false, "x"),
            new Service("https://www.tiktok.com/@%s", true, true, "tiktok"),
            new Service("https://www.tiktok.com/@%s", false, true, "tt"),
            new Service("https://www.threads.net/@%s", true, true, "threads"),
            new Service("https://bsky.app/profile/%s", true, true, "bluesky", "bsky"),
            new Service("https://www.youtube.com/@%s", true, true, "youtube"),
            new Service("https://www.youtube.com/@%s", false, true, "yt"),
            new Service("https://www.twitch.tv/%s", true, false, "twitch"),
            new Service("https://github.com/%s", true, false, "github"),
            new Service("https://www.snapchat.com/add/%s", true, true, "snapchat", "snap"),
            new Service("https://www.facebook.com/%s", true, true, "facebook", "fb"),
    };

    /** {@code u/name}, {@code /u/name}, {@code user/name}, {@code r/name} and {@code /r/name}. */
    private static final Pattern REDDIT = Pattern.compile(
            "(?<![\\w/.])/?(u|user|r)/([A-Za-z0-9_-]{2,21})\\b");

    private static final Pattern SERVICE;

    static {
        List<String> names = new ArrayList<>();
        for (Service service : SERVICES) {
            Collections.addAll(names, service.names);
        }
        // Longest first, so `insta` is not read as `ig`'s neighbor and `tiktok` before `tt`.
        Collections.sort(names, (a, b) -> b.length() - a.length());
        StringBuilder alternatives = new StringBuilder();
        for (String name : names) {
            if (alternatives.length() > 0) {
                alternatives.append('|');
            }
            alternatives.append(Pattern.quote(name));
        }
        // The service, then a colon or a dash or nothing, then the handle with or without `@`.
        SERVICE = Pattern.compile("(?i)(?<![\\w@/.])(" + alternatives
                + ")(?![\\w])\\s*(:|-|–|—)?\\s*(@?)([A-Za-z0-9_][A-Za-z0-9_.]{0,59})");
    }

    private Handles() {
    }

    /** @return Everything in the words that can be opened, in order and never overlapping. */
    public static List<Found> in(String words) {
        List<Found> found = new ArrayList<>();
        if (words == null || words.isEmpty()) {
            return found;
        }

        Matcher reddit = REDDIT.matcher(words);
        while (reddit.find()) {
            String kind = reddit.group(1).toLowerCase(Locale.ENGLISH);
            String name = reddit.group(2);
            String address = kind.equals("r")
                    ? "https://www.reddit.com/r/" + name
                    : "https://www.reddit.com/user/" + name;
            found.add(new Found(reddit.start(), reddit.end(), address));
        }

        Matcher service = SERVICE.matcher(words);
        while (service.find()) {
            Service which = serviceNamed(service.group(1));
            if (which == null) {
                continue;
            }
            boolean colon = service.group(2) != null;
            boolean at = !service.group(3).isEmpty();
            if (!at && !(colon && which.bareAfterColon)) {
                continue;
            }
            String handle = service.group(4);
            if (!which.dots) {
                int dot = handle.indexOf('.');
                if (dot >= 0) {
                    handle = handle.substring(0, dot);
                }
            }
            // A sentence's own full stop is not part of the handle.
            while (handle.endsWith(".")) {
                handle = handle.substring(0, handle.length() - 1);
            }
            if (handle.isEmpty() || !Character.isLetterOrDigit(handle.charAt(0))
                    && handle.charAt(0) != '_') {
                continue;
            }
            int handleStart = service.start(4);
            int start = at ? service.start(3) : handleStart;
            int end = handleStart + handle.length();
            if (overlaps(found, start, end)) {
                continue;
            }
            found.add(new Found(start, end, String.format(Locale.ENGLISH, which.address, handle)));
        }

        Collections.sort(found, (a, b) -> a.start - b.start);
        return found;
    }

    private static Service serviceNamed(String name) {
        for (Service service : SERVICES) {
            for (String each : service.names) {
                if (each.equalsIgnoreCase(name)) {
                    return service;
                }
            }
        }
        return null;
    }

    private static boolean overlaps(List<Found> found, int start, int end) {
        for (Found each : found) {
            if (start < each.end && each.start < end) {
                return true;
            }
        }
        return false;
    }
}
