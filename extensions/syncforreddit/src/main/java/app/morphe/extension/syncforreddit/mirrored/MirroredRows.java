package app.morphe.extension.syncforreddit.mirrored;

import android.text.SpannableStringBuilder;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;

/**
 * A post as it is drawn in a feed, in every one of the shapes a feed can take.
 *
 * <p><b>There are six, and they do not share their views.</b> List, Compact, Smaller cards,
 * Small cards, Cards and Slides each have their own holder, and the vote, save and reply
 * buttons on them are different classes from the ones on a `Simple` row — so the work that
 * took the arrows and the bookmark off a mirrored post reached three of the six and no more.
 * Found by sweeping all six on a device rather than by reading, which is the only reason it
 * was found at all.
 *
 * <p>Rather than name a field on each of the six holders, the buttons are found <b>by the type
 * of the view</b>. Each is its own class under `ui/views/buttons` or `ui/views/posts/simple`
 * and those names survive the minifier, because the layouts name them — so a shape of feed
 * nobody has thought of yet is covered as long as it reuses Sync's own buttons.
 *
 * @noinspection unused
 */
public final class MirroredRows {
    /**
     * Buttons that send something to Reddit about a post it has never had, by class name.
     *
     * <p>`SaveButton` names two classes in two packages, which is the whole reason this is done
     * by name rather than by descriptor: the simple row's and the card row's are unrelated.
     *
     * <p>What is left alone: `ShareButton` and `MoreButton`, which work; `ExpandButton`,
     * `TypeButton` and `ProfileButton`, which go somewhere rather than do something; and
     * `CommentButton`, which opens the thread.
     */
    private static final String[] CANNOT_PRESS = {
            "UpvoteButton", "DownvoteButton", "SaveButton", "ReplyButton",
            "HideButton", "ModButton",
    };

    /**
     * The chips a simple row and a slide keep their counts in, which are not buttons.
     *
     * <p>They are taken away only where the number in them is nought, for the same reason the
     * card's stats view is: a grid of posts carries no counts, and a chip reading `0 likes`
     * asserts that nobody liked it. In a thread the figures are real and the chips stay.
     */
    private static final String A_SCORE_CHIP = "VotingChip";
    private static final String A_COMMENT_CHIP = "CommentChip";

    /** How far up to look for the row, so that a walk can never reach the whole screen. */
    private static final int AS_FAR_AS_THE_ROW = 8;

    /** What Sync calls a score, and what a mirror's is. */
    private static final String POINTS = " points";
    private static final String POINT = " point";
    private static final String LIKES = " likes";
    private static final String LIKE = " like";

    /**
     * The views this bundle hid, so that nothing else is ever shown again.
     *
     * <p>**Only what we hid is put back.** A feed's rows are recycled, so a row hidden for a
     * mirrored post can be handed a Reddit one — but Sync hides some of these itself, a `Mod`
     * button to anybody who is not a moderator above all, and showing those again would offer
     * a reader something they are not allowed. Weak keys, so a view that has gone takes its
     * entry with it.
     */
    private static final Map<View, Boolean> OURS = new WeakHashMap<>();

    private MirroredRows() {}

    /**
     * Called as a post's description is written, which every shape of row has.
     *
     * <p>The description is the one view all six holders bind and it is handed the post, so it
     * is the way to reach a row without knowing which shape it is.
     */
    public static void settleRow(Object description, @Nullable xa.d post) {
        try {
            if (!(description instanceof View) || post == null) {
                return;
            }
            boolean mirrored = Mirrored.is(post.U());
            ViewGroup row = rowAround((View) description);
            if (row != null) {
                settle(row, mirrored, post);
            }
        } catch (Throwable ex) {
            // A row drawn with a button too many is far better than a feed that will not draw.
            Logger.printInfo(() -> "mirrored: could not settle the row: " + ex);
        }
    }

    /**
     * @return Whether this post is drawn as a mirror, which answers two of the flags the
     *         description is written from.
     *
     *         <p><b>The counts do not belong under one.</b> A grid of posts is a thinner thing
     *         than a post: Instagram gives an item in one no score and no comment count, so the
     *         line read `0 points • 0 comments`, which asserts that nobody liked or said
     *         anything. Answering the flag takes the whole block away — the line break, the
     *         score, the bullet and the count together. Nothing is lost by it: Sync only writes
     *         them there for a row under a feed, and a post opened as a thread carries its real
     *         counts in a view of its own.
     *
     *         <p><b>And the feed does not belong either, because it is the author.</b> On a
     *         profile Sync names the subreddit each post is in as well as who wrote it, which
     *         on a mirror is the same account twice: `@natgeo • @natgeo • 14d • instagram`.
     *         The flag that gates the subreddit is read in exactly one place, so answering it
     *         takes that segment and its trailing bullet away and nothing else.
     */
    public static boolean drawsAsAMirror(@Nullable xa.d post) {
        try {
            return post != null && Mirrored.is(post.U());
        } catch (Throwable ex) {
            Logger.printInfo(() -> "mirrored: could not read the post: " + ex);
            return false;
        }
    }

    /**
     * Called as the view that carries a card's or a slide's counts finishes being written.
     *
     * <p>That view is not the description, and the counts in it are real where the post has
     * been read as a thread — measured at `8324 points` and `59 comments` on a mirrored post
     * in Cards. So it is taken away only where there is nothing to say, and otherwise it is
     * left standing and the word is corrected.
     */
    public static void settleStats(Object stats, @Nullable xa.d post) {
        try {
            if (!(stats instanceof TextView) || post == null) {
                return;
            }
            TextView view = (TextView) stats;
            if (!Mirrored.is(post.U())) {
                show(view);
                return;
            }
            if (post.L0() <= 0 && post.q0() <= 0) {
                hide(view);
                return;
            }
            show(view);
            reword(view);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "mirrored: could not settle the counts: " + ex);
        }
    }

    /** Says likes where Sync says points, keeping the spans it has just laid over them. */
    private static void reword(TextView view) {
        CharSequence said = view.getText();
        if (said == null || said.length() == 0) {
            return;
        }
        // Already done, which happens because a row is written again every time it is reused.
        if (said.toString().contains(LIKE)) {
            return;
        }
        SpannableStringBuilder words = new SpannableStringBuilder(said);
        // The plural first: `point` is inside `points`, and replacing it first would leave an
        // `s` behind.
        swap(words, POINTS, LIKES);
        swap(words, POINT, LIKE);
        view.setText(words, TextView.BufferType.SPANNABLE);
    }

    private static void swap(SpannableStringBuilder words, String from, String to) {
        int at = words.toString().indexOf(from);
        while (at >= 0) {
            words.replace(at, at + from.length(), to);
            at = words.toString().indexOf(from, at + to.length());
        }
    }

    /**
     * @return The row this view belongs to, or nothing where it cannot be found.
     *
     *         <p>Walks up and stops short of whatever is holding the rows, so a search can
     *         never reach a neighbour's buttons. A feed is a `RecyclerView` and Slides is a
     *         pager, and both keep their names.
     */
    @Nullable
    private static ViewGroup rowAround(View view) {
        View below = view;
        for (int step = 0; step < AS_FAR_AS_THE_ROW; step++) {
            ViewParent above = below.getParent();
            if (!(above instanceof ViewGroup)) {
                return below instanceof ViewGroup ? (ViewGroup) below : null;
            }
            String named = above.getClass().getName();
            if (named.contains("RecyclerView") || named.contains("ViewPager")) {
                return below instanceof ViewGroup ? (ViewGroup) below : null;
            }
            below = (View) above;
        }
        return below instanceof ViewGroup ? (ViewGroup) below : null;
    }

    private static void settle(ViewGroup within, boolean mirrored, xa.d post) {
        for (int each = 0; each < within.getChildCount(); each++) {
            View child = within.getChildAt(each);
            String named = child.getClass().getSimpleName();

            if (isOneOfSync(named)) {
                if (mirrored) {
                    hideOurs(child);
                } else {
                    showOurs(child);
                }
                continue;
            }
            if (A_SCORE_CHIP.equals(named)) {
                settleChip(child, mirrored && post.L0() <= 0);
                continue;
            }
            if (A_COMMENT_CHIP.equals(named)) {
                settleChip(child, mirrored && post.q0() <= 0);
                continue;
            }
            if (child instanceof ViewGroup) {
                settle((ViewGroup) child, mirrored, post);
            }
        }
    }

    private static void settleChip(View chip, boolean saysNothing) {
        if (saysNothing) {
            hideOurs(chip);
        } else {
            showOurs(chip);
        }
    }

    private static boolean isOneOfSync(String named) {
        for (String each : CANNOT_PRESS) {
            if (each.equals(named)) {
                return true;
            }
        }
        return false;
    }

    private static void hideOurs(View view) {
        if (view.getVisibility() == View.GONE) {
            return;
        }
        OURS.put(view, Boolean.TRUE);
        view.setVisibility(View.GONE);
    }

    private static void showOurs(View view) {
        if (OURS.remove(view) != null) {
            view.setVisibility(View.VISIBLE);
        }
    }

    private static void hide(View view) {
        hideOurs(view);
    }

    private static void show(View view) {
        showOurs(view);
    }
}
