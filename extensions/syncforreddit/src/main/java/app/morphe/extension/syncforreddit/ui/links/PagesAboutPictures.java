package app.morphe.extension.syncforreddit.ui.links;

import java.util.Locale;

/**
 * Tells a web page that is only given a picture's address from the picture itself.
 *
 * <p>A reverse image search is written {@code https://tineye.com/search?url=https://i.redd.it/x.jpeg}.
 * Sync asks whether an address holds a picture host anywhere in it, or ends as a picture does, and
 * this does both, so it was drawn as a picture that never came and opened in the picture viewer,
 * which could only say that the image was a web page.
 */
public final class PagesAboutPictures {
    private PagesAboutPictures() {}

    private static final String[] ENDINGS = {
            ".jpg", ".jpeg", ".png", ".gif", ".gifv", ".webp", ".bmp", ".apng", ".avif",
            ".mp4", ".webm", ".mov", ".m4v",
    };

    /** Another address inside this one's query, plain or escaped. */
    private static final String[] CARRIED = {"http://", "https://", "http%3a", "https%3a"};

    /** What a server that hands back the picture it is given the address of has in its own. */
    private static final String[] SERVES_IT = {
            "proxy", "image", "img", "thumb", "media", "photo", "resize", "/iu/", "/pic/",
            "wsrv.nl", "weserv.nl", "preview.redd.it", "ap.syncforreddit.com",
    };

    /** The mark on every address this bundle writes for a mirror, whose media is real. */
    private static final String OURS = "sync-up";

    /** @return Whether the address is a page about a picture, rather than a picture. */
    public static boolean is(String address) {
        if (address == null) return false;
        int query = address.indexOf('?');
        if (query < 0) return false;
        String lower = address.toLowerCase(Locale.ROOT);
        if (lower.contains(OURS)) return false;

        boolean carries = false;
        String after = lower.substring(query + 1);
        for (String each : CARRIED) carries |= after.contains(each);
        if (!carries) return false;

        String before = lower.substring(0, query);
        for (String ending : ENDINGS) {
            if (before.endsWith(ending)) return false;
        }
        // Asked before the names a picture server has, which a search for images has too.
        if (before.contains("search")) return true;
        for (String each : SERVES_IT) {
            if (before.contains(each)) return false;
        }
        return true;
    }
}
