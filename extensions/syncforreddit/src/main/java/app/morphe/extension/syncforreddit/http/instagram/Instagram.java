package app.morphe.extension.syncforreddit.http.instagram;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.annotation.Nullable;

import java.nio.charset.Charset;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;

/**
 * Where an Instagram post is read from, and how one is named so that Sync will ask for it.
 *
 * <p>Nothing here talks to Instagram. Everything goes to one address the reader supplies — their
 * own Kittygram — and that address is the whole of the opting in: with none set, every method
 * here answers as though the feature were absent.
 *
 * <p><b>Only an address the reader typed, never one from a list.</b> Kittygram publishes an
 * instance list and this deliberately does not read it, and neither does anything that calls
 * into here. Reading somebody else's Instagram through somebody else's server tells that server
 * what the reader reads, and a post is fetched here rather than merely linked, so the choice has
 * to be made once, knowingly, by the person it concerns.
 */
public final class Instagram {
    /** The reader's own instance, as scheme and host. Empty means the whole feature is off. */
    private static final String INSTANCE = "sync_up_instagram_instance";

    /**
     * The file it is kept in, which is ours and not one Sync writes to.
     *
     * <p>Sync's Backup walks the settings it knows and writes every one of them out, and that
     * file is copied between devices and handed to whoever is helping. The address of a server
     * the reader runs themselves says that they run one and where it is, which is not something
     * to travel in a backup by accident. A file Sync has never heard of cannot be written into
     * one — the same reasoning that keeps the client id out of there.
     */
    private static final String STORE = "sync_up_servers";

    /**
     * What a thread of ours is named. The shortcode is written into the id itself rather than
     * remembered, so a thread survives the process going away — which it does on an account
     * switch, and which a note held in memory would not.
     */
    private static final String ID_PREFIX = "ig";

    /** Separates a comment's index from the thread it belongs to. Not a hex digit. */
    private static final char COMMENT_MARK = 'z';

    /**
     * What a name for the next page of comments begins with. Not `ig` alone, so that a page is
     * never mistaken for a post: `m` is not a hex digit, so reading one as a shortcode fails.
     */
    private static final String A_PAGE = "igm";

    private static final Charset UTF_8 = Charset.forName("UTF-8");

    /**
     * What marks a feed as an Instagram account rather than a subreddit.
     *
     * <p>Sync reads `subreddit` and nothing beside it — there is no `subreddit_name_prefixed` in
     * the whole of its parser — so what is drawn under a mirrored post is also what is asked for
     * when it is tapped. A bare handle is therefore indistinguishable from a subreddit of the
     * same name, and `r/nasa` would be ours rather than Reddit's.
     *
     * <p>Reddit allows only letters, digits and underscores in a subreddit's name, so an `@`
     * can never be one. Writing it in front settles the question with no state at all: a feed
     * is ours exactly when it starts with this, in any session, and a real subreddit is never
     * shadowed. It reads as what it is, too, since the line under a mirrored post then says
     * `@nasa`.
     */
    private static final String A_HANDLE = "@";

    private Instagram() {}

    /** @return The reader's own instance as a base address, or null where none is set. */
    @Nullable
    public static String instance() {
        try {
            SharedPreferences settings = store();
            String typed = settings == null ? null : settings.getString(INSTANCE, "");
            return tidy(typed);
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not read the instance: " + ex);
            return null;
        }
    }

    /**
     * @return Whether this address is on the reader's own instance.
     *
     *         <p>Asked wherever an address is about to be handed to somebody else. A mirrored
     *         post's media and its page both live on a server the reader runs, and that server's
     *         name is the one thing about this feature that is theirs alone: it says what they
     *         self-host and, on a home address, where they are.
     */
    public static boolean isOurAddress(@Nullable String address) {
        if (address == null || address.isEmpty()) {
            return false;
        }
        String instance = instance();
        if (instance == null || instance.isEmpty() || !address.startsWith(instance)) {
            return false;
        }
        // Up to a boundary, so that a host merely beginning with the same characters is not
        // taken for it: the instance is kept without its trailing slash, so what follows is
        // either nothing or the start of a path.
        String rest = address.substring(instance.length());
        return rest.isEmpty() || rest.charAt(0) == '/' || rest.charAt(0) == '?';
    }

    /**
     * Whether the reader has asked for Instagram links to open in Sync.
     *
     * <p>Kept here rather than beside the settings rows so that the one thing every hook asks
     * carries nothing of the settings screens with it: `InstagramLinks` is checked offline
     * against stubs, and a gate reaching into a preference screen would take the whole of
     * androidx with it.
     */
    private static final String ON = "sync_up_instagram";

    /** Whether the switch has been looked at since the address stopped being the switch. */
    private static final String ADOPTED = "sync_up_instagram_adopted";

    /** @return Whether the patch was applied at all. Overridden by the patch. */
    public static boolean isPatchIncluded() {
        // Overridden by patch.
        return false;
    }

    /**
     * @return Whether the reader has asked for this, whatever else is or is not set up.
     *
     *         <p>Apart from {@link #isOn} because the alerts have to tell the two cases apart:
     *         asked for with nothing to read from is exactly what a copy restored from a backup
     *         looks like, and it is the one worth saying something about.
     */
    public static boolean isAskedFor() {
        // The flag is what keeps the alerts quiet in a build without this patch, where the
        // switch can still be set: it is one of Sync's own and so travels in a backup, which
        // may well land in a copy that was never patched for this at all.
        return isPatchIncluded() && askedFor();
    }

    /** @return What the switch says, without asking whether this build has the patch. */
    private static boolean askedFor() {
        adoptWhatTheAddressSaid();
        return SyncUpSettings.flag(ON, false);
    }

    /**
     * @return Whether an Instagram link should be read in Sync, which needs both halves: the
     *         reader has asked for it, and there is an instance to ask. Nothing whatever is
     *         fetched until both are true.
     */
    public static boolean isOn() {
        // Not the patch flag: every caller is code the patch injected, so reaching one at all
        // says the patch is there, and asking again would only make this untestable offline.
        if (!askedFor()) {
            return false;
        }
        String instance = instance();
        return instance != null && !instance.isEmpty();
    }

    /**
     * Called once, so that a mirror set up before there was a switch keeps working.
     *
     * <p>Before there was a switch, an address being set <b>was</b> the switch. Somebody who had
     * set one would otherwise come back to a mirror that had silently stopped working, so the
     * switch adopts what the address already said, once, the first time anything reads it.
     */
    private static void adoptWhatTheAddressSaid() {
        try {
            SharedPreferences ours = store();
            if (ours == null || ours.getBoolean(ADOPTED, false)) {
                return;
            }
            ours.edit().putBoolean(ADOPTED, true).apply();

            String instance = instance();
            if (instance == null || instance.isEmpty()) {
                return;
            }
            SharedPreferences syncs = SyncUpSettings.store();
            if (syncs != null && !syncs.contains(ON)) {
                syncs.edit().putBoolean(ON, true).apply();
                Logger.printInfo(() ->
                        "instagram: turned the switch on for the instance already set");
            }
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not adopt the address: " + ex);
        }
    }

    /** Sets it, which is the whole of turning the feature on or, with nothing, off again. */
    public static void setInstance(@Nullable String typed) {
        SharedPreferences settings = store();
        if (settings == null) {
            return;
        }
        String address = tidy(typed);
        String before = instance();
        settings.edit().putString(INSTANCE, address == null ? "" : address).apply();

        // Setting a first address turns the switch on. Two gates is one too many for somebody
        // who has just gone to the trouble of typing in the address of a server they run: a
        // reader who sets one and does not notice a switch elsewhere would get nothing, and
        // nothing is exactly what a broken feature looks like. Only the first time, so a switch
        // deliberately turned off is not turned back on by correcting a port.
        if (address != null && !address.isEmpty() && (before == null || before.isEmpty())) {
            try {
                SharedPreferences syncs = SyncUpSettings.store();
                if (syncs != null && !syncs.getBoolean(ON, false)) {
                    syncs.edit().putBoolean(ON, true).apply();
                    Logger.printInfo(() -> "instagram: turned the switch on with the address");
                }
            } catch (Exception ex) {
                Logger.printInfo(() -> "instagram: could not turn the switch on: " + ex);
            }
        }
        Logger.printInfo(() -> "instagram: the instance is now "
                + (address == null ? "unset" : address));
    }

    @Nullable
    static SharedPreferences store() {
        Context context = Utils.getContext();
        return context == null
                ? null
                : context.getSharedPreferences(STORE, Context.MODE_PRIVATE);
    }

    /**
     * @return The address with no trailing slash and a scheme, or null where what was typed
     *         cannot be one. A bare host is taken as https, since a reader types a name.
     */
    @Nullable
    static String tidy(@Nullable String typed) {
        if (typed == null) {
            return null;
        }
        String address = typed.trim();
        while (address.endsWith("/")) {
            address = address.substring(0, address.length() - 1);
        }
        if (address.isEmpty()) {
            return null;
        }
        if (!address.contains("://")) {
            address = "https://" + address;
        }
        if (!address.startsWith("http://") && !address.startsWith("https://")) {
            return null;
        }
        // A host and nothing else. Anything carrying a path is a misunderstanding of the
        // setting rather than an instance, and quietly appending to it would ask the wrong
        // server for the wrong thing.
        String host = address.substring(address.indexOf("://") + 3);
        if (host.isEmpty() || host.contains("/")) {
            return null;
        }
        return address;
    }

    /** @return Where to ask that instance for a post, with its comments attached. */
    public static String postAt(String instance, String shortcode, @Nullable String cursor) {
        String where = instance + "/p/" + Uri.encode(shortcode) + "?json=true";
        return cursor == null || cursor.isEmpty()
                ? where
                : where + "&cursor=" + Uri.encode(cursor);
    }

    /** @return Where to ask that instance for an author's own posts. */
    public static String timelineAt(String instance, String handle, @Nullable String cursor) {
        String where = instance + "/" + Uri.encode(handle) + "?json=true";
        return cursor == null || cursor.isEmpty()
                ? where
                : where + "&cursor=" + Uri.encode(cursor);
    }

    /**
     * @return Where that instance will serve this picture, so that nothing is ever fetched from
     *         Meta directly. A post carries signed `cdninstagram.com` addresses, and handing one
     *         to Sync would have the app ask Instagram for it with the reader's own connection —
     *         which is the whole of what a frontend exists to avoid.
     */
    public static String mediaAt(String instance, @Nullable String address) {
        if (address == null || address.isEmpty()) {
            return "";
        }
        // Ending in the kind of file it is, which Sync decides what to draw by. Without it a
        // post is taken for a link to a website that happens to have a picture, and is drawn
        // with the whole proxied address written underneath in a strip. The instance ignores a
        // parameter it does not know, so this costs nothing but the ending.
        return instance + "/mediaproxy?url=" + Uri.encode(address) + "&sync-up=" + endingOf(address);
    }

    /**
     * The same, with the post it belongs to written alongside.
     *
     * <p>So that anything handed out can be turned back into Instagram's own address: Sync's
     * <i>Copy link</i> hands out a post's `url`, and for a mirrored post that is the picture as
     * served by the reader's own instance. Copying it would tell whoever it was sent to that
     * the reader runs a server and where it is. The shortcode travels in the address itself
     * rather than being remembered, for the same reason the thread's id does.
     */
    public static String mediaAt(String instance, @Nullable String address, String shortcode) {
        return mediaAt(instance, address, shortcode, false);
    }

    /**
     * @param asVideo Whether Sync is to read this as a video rather than as a link to a site.
     */
    public static String mediaAt(String instance, @Nullable String address, String shortcode,
                                 boolean asVideo) {
        if (address == null || address.isEmpty()) {
            return "";
        }
        String video = asVideo ? "&" + READS_AS_VIDEO + "=1" : "";
        // **The ending stays last.** Sync decides whether an address is a picture with
        // `endsWith`, so anything appended after the ending stops it being one — the post is
        // then drawn as a link to a website and tapping it leaves the app for a browser. Adding
        // this marker after the ending is exactly how that happened once.
        return instance + "/mediaproxy?url=" + Uri.encode(address)
                + "&" + FROM + "=" + Uri.encode(shortcode) + video
                + "&sync-up=" + endingOf(address);
    }

    /** Names the post a proxied address belongs to. Ignored by the instance. */
    static final String FROM = "sync-up-p";

    /**
     * What makes Sync read an address as a video.
     *
     * <p><b>Its classification is by host, not by what the file is.</b> `Lc8/e;->h` asks
     * `Ly7/c;->u`, which is `url.contains("v.redd.it")`, and nothing anywhere makes an address
     * ending in `.mp4` a video on its own — which is why giving a post Reddit's `is_video` and
     * its `reddit_video` block changed nothing, twice. The test is a `contains`, so the words
     * are carried as a parameter the instance ignores, and the video itself is still fetched
     * from the reader's own server.
     *
     * <p>Ugly, and the alternative is that half of Instagram is drawn as a website link: of
     * twenty posts taken off an instance, ten were video.
     */
    public static final String READS_AS_VIDEO = "v.redd.it";

    /**
     * @return The kind of file an Instagram address names, as an ending. Instagram writes it
     *         into the path before its own parameters, so the question is answered by the path
     *         alone and never by what follows a `?`.
     */
    private static String endingOf(String address) {
        int query = address.indexOf('?');
        String path = query < 0 ? address : address.substring(0, query);
        int dot = path.lastIndexOf('.');
        int slash = path.lastIndexOf('/');
        if (dot > slash && dot < path.length() - 1) {
            String ending = path.substring(dot).toLowerCase(Locale.ROOT);
            // Only the ones Sync knows how to draw, so an unexpected ending cannot talk it into
            // treating a picture as something it is not.
            for (String each : new String[]{".jpg", ".jpeg", ".png", ".webp", ".gif", ".mp4"}) {
                if (ending.equals(each)) {
                    return ending;
                }
            }
        }
        return ".jpg";
    }

    // region Naming

    /** @return The id a thread of ours carries, which the shortcode can be read back out of. */
    public static String idFor(String shortcode) {
        StringBuilder id = new StringBuilder(ID_PREFIX);
        for (byte each : shortcode.getBytes(UTF_8)) {
            id.append(Character.forDigit((each >> 4) & 0xF, 16));
            id.append(Character.forDigit(each & 0xF, 16));
        }
        return id.toString();
    }

    /** @return The id the nth comment of that thread carries. */
    public static String commentIdFor(String shortcode, int nth) {
        return idFor(shortcode) + COMMENT_MARK + nth;
    }

    /**
     * @return The shortcode this id was made from, or null where it is an ordinary Reddit id.
     *         A comment of ours answers with the thread's own shortcode.
     */
    @Nullable
    public static String shortcodeIn(@Nullable String id) {
        if (id == null || !id.startsWith(ID_PREFIX)) {
            return null;
        }
        String hex = id.substring(ID_PREFIX.length());
        int mark = hex.indexOf(COMMENT_MARK);
        if (mark >= 0) {
            hex = hex.substring(0, mark);
        }
        if (hex.isEmpty() || hex.length() % 2 != 0) {
            return null;
        }

        byte[] bytes = new byte[hex.length() / 2];
        for (int each = 0; each < bytes.length; each++) {
            int high = Character.digit(hex.charAt(each * 2), 16);
            int low = Character.digit(hex.charAt(each * 2 + 1), 16);
            if (high < 0 || low < 0) {
                return null;
            }
            bytes[each] = (byte) ((high << 4) | low);
        }
        String shortcode = new String(bytes, UTF_8);
        // A shortcode is what Instagram puts in an address, so anything else means this id was
        // never ours however it began.
        for (int each = 0; each < shortcode.length(); each++) {
            char letter = shortcode.charAt(each);
            boolean allowed = (letter >= 'a' && letter <= 'z')
                    || (letter >= 'A' && letter <= 'Z')
                    || (letter >= '0' && letter <= '9')
                    || letter == '-' || letter == '_';
            if (!allowed) {
                return null;
            }
        }
        return shortcode.isEmpty() ? null : shortcode;
    }

    /** @return Whether this id names something this bundle made up. */
    public static boolean isOurs(@Nullable String id) {
        return shortcodeIn(id) != null;
    }

    /**
     * @return A name for the next page of comments, carrying the cursor the instance gave.
     *
     *         <p>Written into the name rather than remembered, for the same reason a thread's
     *         own id is: Sync hands the name straight back when the reader scrolls to the
     *         bottom, and the process may have been away in between.
     */
    public static String pageFor(String cursor) {
        StringBuilder named = new StringBuilder(A_PAGE);
        for (byte each : cursor.getBytes(UTF_8)) {
            named.append(Character.forDigit((each >> 4) & 0xF, 16));
            named.append(Character.forDigit(each & 0xF, 16));
        }
        return named.toString();
    }

    /** @return The cursor a page name carries, or null where it names something else. */
    @Nullable
    public static String cursorIn(@Nullable String name) {
        if (name == null || !name.startsWith(A_PAGE)) {
            return null;
        }
        String hex = name.substring(A_PAGE.length());
        if (hex.isEmpty() || hex.length() % 2 != 0) {
            return null;
        }
        byte[] bytes = new byte[hex.length() / 2];
        for (int each = 0; each < bytes.length; each++) {
            int high = Character.digit(hex.charAt(each * 2), 16);
            int low = Character.digit(hex.charAt(each * 2 + 1), 16);
            if (high < 0 || low < 0) {
                return null;
            }
            bytes[each] = (byte) ((high << 4) | low);
        }
        return new String(bytes, UTF_8);
    }

    // endregion

    /**
     * Whether the profile last asked about is a mirrored account.
     *
     * <p>For the header, which draws a number and the word `karma` — Reddit's word for a thing
     * Instagram does not have. The view that draws it is handed nothing but the number, so it
     * cannot be asked whose profile it is; what can be done is to watch the request that always
     * comes immediately before it.
     *
     * <p><b>Kept honest by watching Reddit's as well as ours.</b> Every `about` for an ordinary
     * user clears this, so a Reddit profile opened after an Instagram one cannot inherit the
     * wording. Volatile rather than synchronised: one is written and read per screen.
     */
    private static volatile boolean lastProfileWasMirrored;

    /** Called for every profile asked about, ours or Reddit's. */
    public static void noticeProfile(boolean mirrored) {
        lastProfileWasMirrored = mirrored;
    }

    /** @return Whether the profile being drawn is a mirrored account. */
    public static boolean profileIsMirrored() {
        return lastProfileWasMirrored;
    }

    // region Handles

    /** @return The feed name a mirrored post carries, which is never a subreddit's. */
    public static String feedFor(String handle) {
        return A_HANDLE + handle;
    }

    /**
     * @return The account a feed of ours is about, or null where it is an ordinary subreddit.
     */
    @Nullable
    public static String handleIn(@Nullable String feed) {
        if (feed == null || !feed.startsWith(A_HANDLE)) {
            return null;
        }
        String handle = feed.substring(A_HANDLE.length()).trim();
        return handle.isEmpty() ? null : handle;
    }

    // endregion
}
