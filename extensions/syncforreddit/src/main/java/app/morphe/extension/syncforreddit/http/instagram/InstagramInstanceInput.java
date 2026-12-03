package app.morphe.extension.syncforreddit.http.instagram;

import androidx.fragment.app.FragmentManager;

import com.laurencedawson.reddit_sync.ui.fragment_dialogs.bottom.material_dialogs.base.AbstractInputDialogBottomSheet;

import app.morphe.extension.shared.Logger;

/**
 * Asking for the address of the instance the reader runs, in Sync's own sheet.
 *
 * <p>A subclass of the panel Sync types one thing into, so the box is the app's rather than
 * ours — the same field, button and keyboard behaviour as its own <i>Report</i> box.
 *
 * <p><b>It must stay public with a public no-argument constructor.</b> Sync's sheet helper
 * builds a sheet with {@code Class.newInstance()}, and androidx rebuilds a fragment from its
 * class name after the process has been away. The patch checks both before injecting anything.
 *
 * @noinspection unused
 */
public final class InstagramInstanceInput extends AbstractInputDialogBottomSheet {
    /** The helper refuses an empty string, so something is always passed. */
    private static final String NOTHING_YET = "-";

    /** Required: a public no-argument constructor is how Sync's helper builds a sheet. */
    public InstagramInstanceInput() {}

    /** Shows it, the way Sync shows every one of its own sheets. */
    public static void show(FragmentManager manager) {
        String set = Instagram.instance();
        s9.g.g(InstagramInstanceInput.class, manager, set == null ? NOTHING_YET : set);
    }

    public String getTitle() {
        return "Your Kittygram";
    }

    public String b() {
        return "Save";
    }

    public String c() {
        return "Address of the instance you host";
    }

    /**
     * Called once the sheet is built, which is where the field is given what is already set.
     *
     * <p><b>The field came up empty over an address that was already there.</b> The row beneath
     * it says what is set, so a reader opening the sheet to change a port had to type the whole
     * address again — and pressing <i>Save</i> over the empty field would have cleared it, since
     * an empty address is how the feature is turned off. Sync's own hook for this is the one
     * method the base class leaves empty, and {@code H4} is what it writes a field with.
     */
    @Override
    public void E4() {
        String set = Instagram.instance();
        if (set != null && !set.isEmpty()) {
            H4(set);
        }
    }

    @Override
    public void F4(String typed) {
        try {
            // Emptied on purpose is how the feature is turned off again, so nothing is
            // rejected here: an address that cannot be one is stored as nothing at all.
            Instagram.setInstance(typed);
            InstagramSettings.addressChanged();
            String set = Instagram.instance();
            Logger.printInfo(() -> "instagram: the reader "
                    + (set == null ? "cleared the instance" : "set an instance"));
            x3();
        } catch (Throwable ex) {
            Logger.printInfo(() -> "instagram: could not save the instance: " + ex);
            x3();
        }
    }
}
