package app.morphe.extension.syncforreddit.mirrored;

import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;

/**
 * The chip under a mirrored post, which should not look like something to press.
 *
 * <p>Sync draws a post's score as an arrow, a number and another arrow. A mirrored post cannot be
 * voted on — the write is refused and the post is marked locked and archived — so the arrows
 * offer something that cannot happen, and the number beside them is a count of likes rather than
 * of votes. Both are corrected here.
 *
 * <p><b>One place, not six.</b> The arrows looked like layout work — one holder per view type,
 * which is the surface that made `richContent` draw into text rather than inject a view — and
 * they are not: `VotingChip` is a single class, it *is* the text view, and its `p` is handed the
 * post. The arrows are its own compound drawables, so taking them away is one call.
 *
 * @noinspection unused
 */
public final class MirroredChips {
    /** What a like count is called, which is not what a score is called. */
    private static final String LIKES = " likes";

    private MirroredChips() {}

    /**
     * Called as the chip finishes being filled in, with the post it is about.
     *
     * @param chip The chip itself, which is a text view.
     */
    public static void settle(Object chip, @Nullable xa.d post) {
        try {
            if (!(chip instanceof TextView) || post == null) {
                return;
            }
            if (!Mirrored.is(post.U())) {
                return;
            }

            // **Deferred by a frame, for two reasons.** The call sits at the very top of the
            // method, because by the end the register the post arrived in has been reused for a
            // `Drawable` — reading it there failed verification and took the app down the moment
            // any feed was drawn. And the number is not written until further down, so there
            // would be nothing to read back from here anyway.
            ((TextView) chip).post(() -> apply((TextView) chip));
        } catch (Throwable ex) {
            Logger.printInfo(() -> "mirrored: could not settle the chip: " + ex);
        }
    }

    /**
     * Called as the save button beside the chip is filled in.
     *
     * <p>Taken away rather than left to fail: saving is stored by Reddit against the account,
     * so it can hold nothing of Instagram's, and the row is the one place a reader would try it
     * without opening a menu first. Deferred for the same reason as the chip — by the end of
     * that method the post's register has been put to other use.
     */
    public static void settleSave(Object button, @Nullable xa.d post) {
        try {
            if (!(button instanceof View) || post == null || !Mirrored.is(post.U())) {
                return;
            }
            ((View) button).post(() -> {
                try {
                    ((View) button).setVisibility(View.GONE);
                } catch (Throwable ex) {
                    Logger.printInfo(() -> "mirrored: could not take the save away: " + ex);
                }
            });
        } catch (Throwable ex) {
            Logger.printInfo(() -> "mirrored: could not settle the save: " + ex);
        }
    }

    private static void apply(TextView said) {
        try {

            // The arrows are the chip's own compound drawables, so they go without touching a
            // layout. The tap is already refused where it would be sent; this is so that
            // nothing invites one.
            said.setCompoundDrawables(null, null, null, null);
            said.setCompoundDrawablesRelative(null, null, null, null);

            // Whatever Sync formatted, said in Instagram's words. Read back rather than
            // reformatted, so the thousands and millions are abbreviated exactly as the app
            // abbreviates everything else.
            CharSequence number = said.getText();
            if (number != null && number.length() > 0 && !endsWithLikes(number)) {
                said.setText(number + LIKES);
            }
        } catch (Throwable ex) {
            // A chip that reads oddly is far better than a feed that will not draw.
            Logger.printInfo(() -> "mirrored: could not word the chip: " + ex);
        }
    }

    /**
     * @return Whether this has been said already. The chip is filled in again whenever its row
     *         is reused, and a feed scrolled far enough would otherwise read `12 likes likes`.
     */
    private static boolean endsWithLikes(CharSequence said) {
        int at = said.length() - LIKES.length();
        return at >= 0 && said.subSequence(at, said.length()).toString().equals(LIKES);
    }
}
