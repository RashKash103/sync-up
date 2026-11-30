package app.morphe.extension.syncforreddit.ui.feedback;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import com.laurencedawson.reddit_sync.ui.views.core.MaterialRow;

import app.morphe.extension.shared.Logger;

/**
 * Puts the way in to a report where the problem is.
 *
 * <p>Sync's menus are layouts rather than lists, so a row is built and inserted at runtime, the
 * same way the archive rows are. The anchor is a row the menu always has, and ours goes after it.
 *
 * <p><b>The row never says only "Report".</b> Sync's own reporting sends a post to the
 * subreddit's moderators and sits in this very menu, so the two would be indistinguishable. Ours
 * names what it is about.
 *
 * @noinspection unused
 */
public final class ProblemRows {
    private static final String SAYS = "Report a Sync problem";

    /**
     * A row the menu always has, used only to find the list ours belongs in.
     *
     * <p>Ours is then <b>appended</b> rather than placed beside it. The ids here are not what
     * they look like — the row saying <i>Report</i> is {@code more_profile} — and the archive
     * patch already inserts two rows just after this same anchor, so anything positioned
     * relative to it would depend on which patch ran first. Last in the list is also where a
     * row about the app itself belongs.
     */
    private static final String ANCHOR_ID = "more_external";

    /** A real vector that follows the theme, rather than one the shrinker left as a stub. */
    private static final String ICON = "outline_report_24";

    private static final String FALLBACK_ICON = "outline_info_24";

    private ProblemRows() {}

    /** Where a post is reached, so an issue can point at the thing being complained about. */
    private static final String A_POST = "https://www.reddit.com/comments/";

    /** Called where the post menu has bound its rows, with the post's own id. */
    public static void addToPostMenu(View root, @Nullable String postId) {
        add(root, Problems.Area.POSTS,
                postId == null || postId.isEmpty() ? null : A_POST + postId);
    }

    private static void add(View root, Problems.Area area, @Nullable String link) {
        // A menu missing a row is a far better outcome than a menu that takes the app down.
        try {
            if (root == null) {
                return;
            }
            Context context = root.getContext();
            Resources resources = context.getResources();
            String packageName = context.getPackageName();

            int anchorId = resources.getIdentifier(ANCHOR_ID, "id", packageName);
            View anchor = anchorId == 0 ? null : root.findViewById(anchorId);
            if (anchor == null || !(anchor.getParent() instanceof ViewGroup)) {
                Logger.printDebug(() -> "problem: no row to put ours beside");
                return;
            }
            ViewGroup parent = (ViewGroup) anchor.getParent();

            int icon = resources.getIdentifier(ICON, "drawable", packageName);
            if (icon == 0) {
                icon = resources.getIdentifier(FALLBACK_ICON, "drawable", packageName);
            }

            MaterialRow row = new MaterialRow(context);
            if (icon != 0) {
                row.d(icon);
            }
            row.k(SAYS);
            row.setOnClickListener(view -> {
                Activity where = activityOf(view.getContext());
                if (where != null) {
                    Problems.offerHere(where, area, link);
                }
            });
            parent.addView(row);
            Logger.printDebug(() -> "problem: added the row to the post menu");
        } catch (Throwable ex) {
            Logger.printInfo(() -> "problem: could not add the row: " + ex);
        }
    }

    /** @return The activity a view belongs to, unwrapped from whatever context it carries. */
    @Nullable
    private static Activity activityOf(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }
}
