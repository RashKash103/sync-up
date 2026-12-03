package app.morphe.extension.syncforreddit.mirrored;

import androidx.annotation.Nullable;

import app.morphe.extension.syncforreddit.http.instagram.Instagram;

/**
 * What may be done with something that is not on Reddit at all.
 *
 * <p>A mirrored post is drawn by Sync exactly as a Reddit one is, which is the whole point — and
 * it means every control the app offers is offered for it too. Most of them cannot work: a vote,
 * a save or a report would be sent to Reddit about a post it has never heard of, and tagging or
 * painting an author would store a note against a Reddit account that does not exist.
 *
 * <p>Rather than answer that one control at a time, this is the one place that knows. A patch
 * asks whether something may be done and is told; where the answer is no, the reader is either
 * not offered it or is told why, depending on which of Sync's two kinds of menu it sits in.
 *
 * <p><b>Stateless, from the id alone.</b> A mirrored thing is recognised by the name it was
 * given, which carries where it came from — so this is right after the process has been away,
 * and needs nothing remembered and nothing passed around.
 *
 * @noinspection unused
 */
public final class Mirrored {
    /** Where something came from, so that an answer can say which service it means. */
    public enum Source {
        INSTAGRAM("Instagram");

        public final String named;

        Source(String named) {
            this.named = named;
        }
    }

    /**
     * The things Sync offers that have to be asked about.
     *
     * <p>Each is something the app can do to a post or a comment. What is <em>not</em> here is
     * everything that reads rather than writes — opening a picture, copying text, translating —
     * since those work on a mirror exactly as they do on anything else.
     */
    public enum Ability {
        /** Voting, which would be sent to Reddit about a post it does not have. */
        VOTE,
        /** Replying, likewise, and there is nowhere for the reply to go. */
        REPLY,
        /** Saving, which Reddit stores against the account and so cannot hold this. */
        SAVE,
        /** Hiding, the same. */
        HIDE,
        /** Reporting, which would report a Reddit post that does not exist. */
        REPORT,
        /** Changing how the comments are ordered, which the mirror answers in one order. */
        SORT,
        /**
         * Putting the feed into one of Reddit's own collections, which would send Reddit a
         * subreddit name it has never had.
         */
        COLLECT_THE_FEED,
    }

    private Mirrored() {}

    /** @return Where this came from, or null where it is Reddit's own. */
    @Nullable
    public static Source sourceOf(@Nullable String id) {
        return Instagram.isOurs(id) ? Source.INSTAGRAM : null;
    }

    /** @return Whether this is a mirror of something kept somewhere else. */
    public static boolean is(@Nullable String id) {
        return sourceOf(id) != null;
    }

    /**
     * @return Whether this may be done to the thing with this id. Anything of Reddit's may
     *         always be done, so a question about an ordinary post is cheap and answers yes.
     */
    public static boolean may(@Nullable String id, Ability ability) {
        Source source = sourceOf(id);
        if (source == null) {
            return true;
        }
        switch (ability) {
            case VOTE:
            case REPLY:
            case SAVE:
            case HIDE:
            case REPORT:
            case SORT:
            case COLLECT_THE_FEED:
                return false;
            default:
                return true;
        }
    }

    /**
     * @return What to tell a reader who asked for something that cannot be done, or null where
     *         it can. Written to say where the thing actually lives rather than that something
     *         failed, since nothing has.
     */
    @Nullable
    public static String whyNot(@Nullable String id, Ability ability) {
        Source source = sourceOf(id);
        if (source == null || may(id, ability)) {
            return null;
        }
        if (ability == Ability.COLLECT_THE_FEED) {
            return "An account mirrored from " + source.named
                    + " is not a subreddit, so it cannot go in a multireddit";
        }
        if (ability == Ability.SORT) {
            return "A post mirrored from " + source.named
                    + " comes in one order, which cannot be changed here";
        }
        return "This is mirrored from " + source.named + ". Open it there to take part";
    }
}
