package app.morphe.extension.syncforreddit.ui.links;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.morphe.extension.syncforreddit.http.imgur.ImgurIds;

/**
 * Where the picture is for a link Sync takes for a picture, so that it can be drawn on a preview
 * card. A website's card is handed the address of a page to be read for its picture; these links
 * lead to one already, by the same few roads Sync's own row for them takes.
 */
public final class PictureLinks {
    private PictureLinks() {}

    /** What Sync asks for the first picture of an Imgur album, which the patches answer. */
    private static final String FIRST_OF_ALBUM = "https://ap.syncforreddit.com/image?url=imgur-album-";

    private static final Pattern IMGUR = Pattern.compile(
            "https?://(?:[\\w-]+\\.)*imgur\\.(?:com|io)/([^?#]+).*", Pattern.CASE_INSENSITIVE);

    private static final Pattern GIPHY = Pattern.compile(
            "https?://(?:[\\w-]+\\.)*giphy\\.com/(?:gifs|media)/([^?#]+).*", Pattern.CASE_INSENSITIVE);

    /** An Imgur picture's id is five or seven characters; one more is the size it is asked at. */
    private static final Pattern IMGUR_ID = Pattern.compile("([A-Za-z0-9]{7}|[A-Za-z0-9]{5})[sbtmlgh]?");

    private static final Pattern PLAIN_ID = Pattern.compile("[A-Za-z0-9]+");

    private static final String[] VIDEOS = {".mp4", ".webm", ".mov", ".m4v"};

    /**
     * @param theirs What Sync's card would load, which is right for the hosts whose pages the
     *               patches already answer for: YouTube, Gfycat, and Tenor.
     * @return The picture's address, or null for a video there is no picture of.
     */
    public static String pictureOf(String link, String theirs) {
        if (link == null) return theirs;

        Matcher imgur = IMGUR.matcher(link);
        if (imgur.matches()) {
            String[] parts = imgur.group(1).split("/");
            String name = parts.length == 0 ? "" : parts[parts.length - 1];
            int dot = name.indexOf('.');
            String id = ImgurIds.fromSlug(dot < 0 ? name : name.substring(0, dot));
            if (parts.length > 1 && ("a".equals(parts[0]) || "gallery".equals(parts[0]))) {
                // An album's link may go on to one picture of it.
                String album = ImgurIds.fromSlug(parts[1]);
                return PLAIN_ID.matcher(album).matches() ? FIRST_OF_ALBUM + album : theirs;
            }
            Matcher known = IMGUR_ID.matcher(id);
            // Imgur keeps a still of everything, a video included, at this size.
            return known.matches() ? "https://i.imgur.com/" + known.group(1) + "h.jpg" : link;
        }

        Matcher giphy = GIPHY.matcher(link);
        if (giphy.matches()) {
            String id = giphy.group(1).split("/")[0];
            id = id.substring(id.lastIndexOf('-') + 1);
            return PLAIN_ID.matcher(id).matches()
                    ? "https://media.giphy.com/media/" + id + "/200.gif" : link;
        }

        String lower = link.toLowerCase(Locale.ROOT);
        String host = hostOf(lower);
        if (isOn(host, "youtube.com") || isOn(host, "youtu.be")
                || isOn(host, "gfycat.com") || isOn(host, "tenor.com")) {
            return theirs;
        }
        if (host.equals("v.redd.it")) return null;
        String path = lower.split("[?#]", 2)[0];
        for (String ending : VIDEOS) {
            if (path.endsWith(ending)) return null;
        }
        return link;
    }

    private static boolean isOn(String host, String site) {
        return host.equals(site) || host.endsWith("." + site);
    }

    private static String hostOf(String lower) {
        int from = lower.indexOf("://");
        if (from < 0) return "";
        return lower.substring(from + 3).split("[/?#:]", 2)[0];
    }
}
