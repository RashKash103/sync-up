package app.morphe.extension.syncforreddit.ui.profile;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import com.laurencedawson.reddit_sync.ui.fragment_dialogs.bottom.material_dialogs.base.AbstractSelectionDialogBottomSheet;

import java.util.ArrayList;
import java.util.List;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.ui.feedback.Problems;

/**
 * A profile's menu, drawn as Sync's own list sheet: Sync builds it from its class name and
 * reads the account back with {@code Y3()}, so it is public with a public constructor.
 */
public final class ProfileMenuSheet extends AbstractSelectionDialogBottomSheet {
    private final List<ProfileMenu.Entry> entries = new ArrayList<>();

    public ProfileMenuSheet() {
    }

    @Override
    public String getTitle() {
        String name = null;
        try {
            name = Y3();
        } catch (Throwable ignored) {
        }
        if (name == null) {
            return "Profile";
        }
        return ProfileTabs.isMirrored(name) ? name : "u/" + name;
    }

    @Override
    public void A4() {
        try {
            Activity where = Problems.activityOf(this);
            if (where == null) {
                return;
            }
            entries.clear();
            entries.addAll(ProfileMenu.entries(where));
            for (ProfileMenu.Entry entry : entries) {
                t4(new h(entry.icon, entry.says));
            }
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile menu: could not list its entries: " + ex);
        }
    }

    @Override
    public void r0(h tapped) {
        try {
            String says = tapped == null ? null : tapped.b();
            x3();
            for (ProfileMenu.Entry entry : entries) {
                if (entry.says.equals(says)) {
                    // Once this sheet has gone: Sync declines to show a sheet of a kind still
                    // closing, and several entries open one.
                    new Handler(Looper.getMainLooper()).postDelayed(entry.does, 350);
                    return;
                }
            }
        } catch (Throwable ex) {
            Logger.printInfo(() -> "profile menu: could not act on a tap: " + ex);
        }
    }
}
