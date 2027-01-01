package app.morphe.extension.syncforreddit.ui.profile;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.api.RedditCredentials;

/**
 * What the profile's pages of ours read from Reddit: the account's own details, its trophies,
 * its recent activity, and the messages exchanged with it.
 *
 * <p>Every request is made here, off the drawing thread, and each answer is kept for the life of
 * the process so a page opened twice asks once. Reads use whatever authorization the app has
 * shown; messages are the reader's own and need the reader's token.
 */
final class ProfileData {
    /** The account as {@code about.json} gives it. */
    static final class About {
        String bio = "";
        long created;
        int postKarma;
        int commentKarma;
        boolean employee;
        boolean mod;
        @Nullable
        String icon;
    }

    static final class Trophy {
        final String name;
        @Nullable
        final String description;

        Trophy(String name, @Nullable String description) {
            this.name = name;
            this.description = description;
        }
    }

    /** What the newest of the account's activity says, and where it was. */
    static final class Activity {
        long newest;
        int looked;
        /** Subreddit to its count of posts and comments, most first. */
        final List<Community> communities = new ArrayList<>();
    }

    static final class Community {
        final String name;
        int posts;
        int comments;
        /** From the archive, which counts posts and comments together. */
        int together;

        Community(String name) {
            this.name = name;
        }

        int total() {
            return posts + comments + together;
        }
    }

    static final class Message {
        final String id;
        final boolean fromThem;
        final String subject;
        final String body;
        final long created;

        Message(String id, boolean fromThem, String subject, String body, long created) {
            this.id = id;
            this.fromThem = fromThem;
            this.subject = subject;
            this.body = body;
            this.created = created;
        }
    }

    /** Where paging through the reader's messages has got to, for one account. */
    static final class Conversation {
        final List<Message> found = new ArrayList<>();
        @Nullable
        String inboxAfter;
        @Nullable
        String sentAfter;
        boolean inboxDone;
        boolean sentDone;
        int looked;
        /** Whether the last ask ended early because Reddit did not answer. */
        volatile boolean failed;

        boolean done() {
            return inboxDone && sentDone;
        }
    }

    /** How many pages of a hundred the recent activity is read from. */
    private static final int ACTIVITY_PAGES = 3;

    /** How many pages of a hundred of each folder one ask reads. */
    static final int MESSAGE_PAGES_PER_ASK = 5;

    private static final int HELD = 16;

    private static final Map<String, About> abouts = held();
    private static final Map<String, List<Trophy>> trophies = held();
    private static final Map<String, Activity> activities = held();
    private static final Map<String, List<Community>> archived = held();
    private static final Map<String, Conversation> conversations = held();

    private ProfileData() {
    }

    private static <V> Map<String, V> held() {
        return Collections.synchronizedMap(new LinkedHashMap<String, V>(HELD, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, V> eldest) {
                return size() > HELD;
            }
        });
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ENGLISH);
    }

    @Nullable
    static About about(String name) {
        About known = abouts.get(key(name));
        if (known != null) {
            return known;
        }
        JSONObject said = get("https://oauth.reddit.com/user/" + encode(name)
                + "/about.json?raw_json=1", false);
        JSONObject data = said == null ? null : said.optJSONObject("data");
        if (data == null) {
            return null;
        }
        About about = new About();
        JSONObject own = data.optJSONObject("subreddit");
        if (own != null) {
            about.bio = own.optString("public_description", "");
        }
        about.created = data.optLong("created_utc", 0);
        about.postKarma = data.optInt("link_karma", 0);
        about.commentKarma = data.optInt("comment_karma", 0);
        about.employee = data.optBoolean("is_employee", false);
        about.mod = data.optBoolean("is_mod", false);
        String icon = data.optString("icon_img", "");
        about.icon = icon.isEmpty() ? null : icon;
        abouts.put(key(name), about);
        return about;
    }

    static List<Trophy> trophies(String name) {
        List<Trophy> known = trophies.get(key(name));
        if (known != null) {
            return known;
        }
        List<Trophy> list = new ArrayList<>();
        JSONObject said = get("https://oauth.reddit.com/api/v1/user/" + encode(name)
                + "/trophies?raw_json=1", false);
        JSONObject data = said == null ? null : said.optJSONObject("data");
        JSONArray each = data == null ? null : data.optJSONArray("trophies");
        for (int i = 0; each != null && i < each.length(); i++) {
            JSONObject trophy = each.optJSONObject(i);
            JSONObject inner = trophy == null ? null : trophy.optJSONObject("data");
            if (inner == null) {
                continue;
            }
            String title = inner.optString("name", "");
            if (!title.isEmpty()) {
                String description = inner.isNull("description")
                        ? null : inner.optString("description", null);
                list.add(new Trophy(title, description));
            }
        }
        if (said != null) {
            trophies.put(key(name), list);
        }
        return list;
    }

    /**
     * Reads the account's recent posts and comments: when it last wrote, and where it writes.
     * Reddit has no list of the communities an account belongs to, so where it is active is the
     * nearest thing there is.
     */
    @Nullable
    static Activity activity(String name) {
        Activity known = activities.get(key(name));
        if (known != null) {
            return known;
        }
        Activity activity = new Activity();
        Map<String, Community> where = new LinkedHashMap<>();
        String after = null;
        boolean answered = false;
        for (int page = 0; page < ACTIVITY_PAGES; page++) {
            JSONObject said = get("https://oauth.reddit.com/user/" + encode(name)
                    + "/overview.json?limit=100&sort=new&raw_json=1"
                    + (after == null ? "" : "&after=" + encode(after)), false);
            JSONObject data = said == null ? null : said.optJSONObject("data");
            if (data == null) {
                break;
            }
            answered = true;
            JSONArray children = data.optJSONArray("children");
            for (int i = 0; children != null && i < children.length(); i++) {
                JSONObject child = children.optJSONObject(i);
                JSONObject entry = child == null ? null : child.optJSONObject("data");
                if (entry == null) {
                    continue;
                }
                activity.looked++;
                activity.newest = Math.max(activity.newest, entry.optLong("created_utc", 0));
                String subreddit = entry.optString("subreddit", "");
                // An account's own page is a subreddit named after it, and is not a community.
                if (subreddit.isEmpty() || subreddit.toLowerCase(Locale.ENGLISH).startsWith("u_")) {
                    continue;
                }
                Community community = where.get(key(subreddit));
                if (community == null) {
                    community = new Community(subreddit);
                    where.put(key(subreddit), community);
                }
                if ("t3".equals(child.optString("kind"))) {
                    community.posts++;
                } else {
                    community.comments++;
                }
            }
            after = data.isNull("after") ? null : data.optString("after", null);
            if (after == null || after.isEmpty()) {
                break;
            }
        }
        if (!answered) {
            return null;
        }
        activity.communities.addAll(where.values());
        Collections.sort(activity.communities, (a, b) -> b.total() - a.total());
        activities.put(key(name), activity);
        return activity;
    }

    /**
     * Where an account has written over its whole history, from Project Arctic Shift.
     *
     * @return The communities, most first, or null where the archive did not answer, which the
     *         page says before falling back to the account's recent activity on Reddit.
     */
    @Nullable
    static List<Community> wholeHistory(String name) {
        List<Community> known = archived.get(key(name));
        if (known != null) {
            return known;
        }
        JSONArray entries;
        try {
            entries = app.morphe.extension.syncforreddit.http.undelete.ArcticShift
                    .subredditsOf(name);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile: the archive did not say where " + name
                    + " writes: " + ex);
            return null;
        }
        if (entries == null) {
            return null;
        }
        List<Community> list = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry == null) {
                continue;
            }
            // The archive's aggregates name the subreddit as `key` and the number as
            // `doc_count`; this one is read either way.
            String subreddit = entry.optString("subreddit", entry.optString("key", ""));
            int count = entry.optInt("count", entry.optInt("doc_count", 0));
            if (subreddit.isEmpty() || count <= 0
                    || subreddit.toLowerCase(Locale.ENGLISH).startsWith("u_")) {
                continue;
            }
            Community community = new Community(subreddit);
            community.together = count;
            list.add(community);
        }
        Collections.sort(list, (a, b) -> b.total() - a.total());
        archived.put(key(name), list);
        return list;
    }

    static Conversation conversation(String name) {
        synchronized (conversations) {
            Conversation known = conversations.get(key(name));
            if (known == null) {
                known = new Conversation();
                conversations.put(key(name), known);
            }
            return known;
        }
    }

    /**
     * Reads a few more pages of the reader's inbox and sent messages, keeping those exchanged
     * with this account. Reddit cannot be asked for one person's messages, so this is the only
     * way to find them.
     *
     * @return Whether the reader's own token was there to ask with.
     */
    static boolean lookFurther(String name, Conversation conversation) {
        if (RedditCredentials.asTheReader() == null) {
            return false;
        }
        // A page Reddit did not answer is not the end of the folder: the cursor stays where it
        // was, so asking again carries on from there.
        conversation.failed = false;
        for (int page = 0; page < MESSAGE_PAGES_PER_ASK && !conversation.done(); page++) {
            if (!conversation.inboxDone) {
                conversation.inboxAfter = folder("inbox", name, conversation,
                        conversation.inboxAfter, true);
                if (conversation.failed) break;
                conversation.inboxDone = conversation.inboxAfter == null;
            }
            if (!conversation.sentDone) {
                conversation.sentAfter = folder("sent", name, conversation,
                        conversation.sentAfter, false);
                if (conversation.failed) break;
                conversation.sentDone = conversation.sentAfter == null;
            }
        }
        synchronized (conversation.found) {
            Collections.sort(conversation.found, (a, b) -> Long.compare(b.created, a.created));
        }
        return true;
    }

    /**
     * @return The cursor to the next page of the folder, or null where it has ended. Where Reddit
     *         did not answer, the cursor it was handed, with the conversation marked as failed.
     */
    @Nullable
    private static String folder(String folder, String name, Conversation conversation,
                                 @Nullable String after, boolean fromThem) {
        JSONObject said = get("https://oauth.reddit.com/message/" + folder
                + ".json?limit=100&mark=false&raw_json=1"
                + (after == null ? "" : "&after=" + encode(after)), true);
        JSONObject data = said == null ? null : said.optJSONObject("data");
        if (data == null) {
            conversation.failed = true;
            return after;
        }
        JSONArray children = data.optJSONArray("children");
        for (int i = 0; children != null && i < children.length(); i++) {
            JSONObject child = children.optJSONObject(i);
            JSONObject message = child == null ? null : child.optJSONObject("data");
            if (message == null || !"t4".equals(child.optString("kind"))) {
                // Comment replies and mentions are in the inbox too, and are not messages.
                continue;
            }
            conversation.looked++;
            String other = message.optString(fromThem ? "author" : "dest", "");
            if (!other.equalsIgnoreCase(name)) {
                continue;
            }
            synchronized (conversation.found) {
                conversation.found.add(new Message(
                        message.optString("name", ""),
                        fromThem,
                        message.optString("subject", ""),
                        message.optString("body", ""),
                        message.optLong("created_utc", 0)));
            }
        }
        String next = data.isNull("after") ? null : data.optString("after", null);
        return next == null || next.isEmpty() ? null : next;
    }

    @Nullable
    private static JSONObject get(String address, boolean asTheReader) {
        String credentials = asTheReader
                ? RedditCredentials.asTheReader() : RedditCredentials.authorization();
        if (credentials == null) {
            return null;
        }
        HttpURLConnection asking = null;
        try {
            asking = (HttpURLConnection) new URL(address).openConnection();
            asking.setRequestProperty("Authorization", credentials);
            String agent = RedditCredentials.userAgent();
            if (agent != null) {
                asking.setRequestProperty("User-Agent", agent);
            }
            asking.setConnectTimeout(8000);
            asking.setReadTimeout(10000);
            int code = asking.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                Logger.printInfo(() -> "profile: Reddit answered " + code + " for "
                        + address.replaceFirst("\\?.*", ""));
                return null;
            }
            return new JSONObject(read(asking.getInputStream()));
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile: could not read " + address.replaceFirst("\\?.*", "")
                    + ": " + ex);
            return null;
        } finally {
            if (asking != null) {
                asking.disconnect();
            }
        }
    }

    private static String read(InputStream in) throws IOException {
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int got; (got = stream.read(buffer)) > 0; ) {
                out.write(buffer, 0, got);
            }
            return out.toString("UTF-8");
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (Exception ex) {
            return value;
        }
    }
}
