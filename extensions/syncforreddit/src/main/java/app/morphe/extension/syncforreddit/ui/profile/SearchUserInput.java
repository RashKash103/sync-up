package app.morphe.extension.syncforreddit.ui.profile;

import android.app.Activity;
import android.content.Context;

import androidx.fragment.app.FragmentManager;

import com.laurencedawson.reddit_sync.ui.fragment_dialogs.bottom.material_dialogs.base.AbstractInputDialogBottomSheet;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.ui.feedback.Problems;

/**
 * Asks what to look for among one account's posts, in Sync's own input sheet, then opens Sync's
 * own search with Reddit's {@code author:} in front of the words.
 *
 * <p>Reddit's search finds posts, not comments, so that is what this searches.
 */
public final class SearchUserInput extends AbstractInputDialogBottomSheet {
    public SearchUserInput() {
    }

    static void show(Context context, String name) {
        Activity activity = ProfileMenu.activityOf(context);
        FragmentManager manager = Problems.managerOf(activity);
        if (manager != null) {
            s9.g.g(SearchUserInput.class, manager, name);
        }
    }

    public String getTitle() {
        String name = V3();
        return name == null ? "Search" : "Search u/" + name;
    }

    public String b() {
        return "Search";
    }

    public String c() {
        return "Words in their posts";
    }

    @Override
    public void F4(String typed) {
        try {
            String name = V3();
            Activity where = Problems.activityOf(this);
            x3();
            if (name == null || where == null) {
                return;
            }
            String words = typed == null ? "" : typed.trim();
            com.laurencedawson.reddit_sync.ui.activities.CasualActivity.h1(where,
                    ("author:" + name + " " + words).trim(), null);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile: could not search the account: " + ex);
        }
    }
}
