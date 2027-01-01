package app.morphe.extension.syncforreddit.http;

import app.morphe.extension.syncforreddit.ui.profile.Handles;

import java.util.List;

/**
 * Offline checks for what a profile's bio or private note turns into a link.
 *
 * <p>A wrong link is worse than none, so most of these are things that must stay words.
 */
public final class ProfileHandlesTest {
    private static int checks;

    public static void main(String[] args) {
        // Reddit's own, opened in the app.
        links("alt is u/alt1 and /u/alt2", "https://www.reddit.com/user/alt1",
                "https://www.reddit.com/user/alt2");
        links("mod of r/pics.", "https://www.reddit.com/r/pics");
        links("see user/some_name", "https://www.reddit.com/user/some_name");
        none("reddit.com/u/x is written elsewhere");
        none("a/u/thing");

        // A service named just before the handle.
        links("ig @iguser1", "https://www.instagram.com/iguser1");
        links("IG: iguser1", "https://www.instagram.com/iguser1");
        links("insta - @my.name.", "https://www.instagram.com/my.name");
        links("Instagram:@someone_else", "https://www.instagram.com/someone_else");
        links("twitter: @handle", "https://x.com/handle");
        links("x @handle", "https://x.com/handle");
        links("tiktok: dancer", "https://www.tiktok.com/@dancer");
        links("bsky: name.bsky.social", "https://bsky.app/profile/name.bsky.social");
        links("yt @channel", "https://www.youtube.com/@channel");
        links("github: coder", "https://github.com/coder");
        links("ig @a, twitter @b and u/ccc", "https://www.instagram.com/a", "https://x.com/b",
                "https://www.reddit.com/user/ccc");

        // Words that only look like one.
        none("@someone with nothing to say where");
        none("x marks the spot");
        none("x: 3 and y: 4");
        none("yt: something");
        none("tt video");
        none("my ig is private");
        none("rig @home");
        none("email me at me@ig.com");
        none("");

        System.out.println("ProfileHandlesTest: " + checks + " checks passed");
    }

    private static void links(String words, String... expected) {
        List<Handles.Found> found = Handles.in(words);
        if (found.size() != expected.length) {
            throw new AssertionError(words + " found " + found + ", expected "
                    + String.join(", ", expected));
        }
        for (int i = 0; i < expected.length; i++) {
            if (!found.get(i).address.equals(expected[i])) {
                throw new AssertionError(words + " found " + found + ", expected "
                        + String.join(", ", expected));
            }
        }
        checks++;
    }

    private static void none(String words) {
        links(words);
    }
}
