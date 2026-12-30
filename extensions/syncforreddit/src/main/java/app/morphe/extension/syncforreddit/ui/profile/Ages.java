package app.morphe.extension.syncforreddit.ui.profile;

import java.text.NumberFormat;
import java.util.Locale;

/** How long ago something was, in the words a profile uses. Plain Java, tested on a desktop. */
public final class Ages {
    private static final long MINUTE = 60;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;
    private static final long MONTH = 30 * DAY;
    private static final long YEAR = 365 * DAY;

    private Ages() {
    }

    /** @return {@code 3 years}, {@code 5 months}, or {@code 12 days} since the moment. */
    public static String span(long seconds) {
        return span(seconds, System.currentTimeMillis() / 1000);
    }

    public static String span(long seconds, long now) {
        long since = Math.max(0, now - seconds);
        if (since >= YEAR) {
            return plural(since / YEAR, "year");
        }
        if (since >= MONTH) {
            return plural(since / MONTH, "month");
        }
        return plural(Math.max(1, since / DAY), "day");
    }

    /** @return {@code just now}, {@code 5 minutes ago}, {@code 3 days ago}, and so on. */
    public static String ago(long seconds) {
        return ago(seconds, System.currentTimeMillis() / 1000);
    }

    public static String ago(long seconds, long now) {
        long since = Math.max(0, now - seconds);
        if (since < MINUTE) {
            return "just now";
        }
        if (since < HOUR) {
            return plural(since / MINUTE, "minute") + " ago";
        }
        if (since < DAY) {
            return plural(since / HOUR, "hour") + " ago";
        }
        if (since < MONTH) {
            return plural(since / DAY, "day") + " ago";
        }
        if (since < YEAR) {
            return plural(since / MONTH, "month") + " ago";
        }
        return plural(since / YEAR, "year") + " ago";
    }

    /** @return A number with its thousands separated, the way the phone's language writes them. */
    public static String count(long number) {
        return NumberFormat.getIntegerInstance(Locale.getDefault()).format(number);
    }

    private static String plural(long count, String word) {
        return count + " " + word + (count == 1 ? "" : "s");
    }
}
