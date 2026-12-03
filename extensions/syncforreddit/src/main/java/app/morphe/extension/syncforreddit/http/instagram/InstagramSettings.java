package app.morphe.extension.syncforreddit.http.instagram;

import androidx.preference.Preference;

import app.morphe.extension.shared.Logger;

/**
 * The switch that turns the mirror on, which lives among Sync's own.
 *
 * <p>It is declared in Sync's `cat_links.xml` and left hidden there, so a build where the
 * bytecode half did not apply shows no switch rather than one that does nothing. A screen that
 * does not hold it is left alone, and every screen comes through here.
 *
 * <p><b>Reading an Instagram link is a link-handling question, not a media one.</b> The row used
 * to sit on *Media* and ask for an address, which was the wrong place twice over: what it
 * changes is where a link goes, and an address was never the whole of what an instance behind a
 * password or a certificate needs. The switch is in Sync's own list of which links it opens
 * itself now, and the setting up is on a screen of ours.
 *
 * @noinspection unused
 */
public final class InstagramSettings {
    /** What the switch is called in `cat_links.xml`. */
    private static final String ON = "sync_up_instagram";

    /** The heading of the section holding the way in, hidden and shown with the switch. */
    private static final String THE_WAY_IN = "Instagram mirror";

    private InstagramSettings() {}

    /**
     * What to run once the address has been changed, for whatever put the sheet up.
     *
     * <p>One at a time and thrown away as it is run: only one sheet can be up, and a listener
     * left behind would fire for a screen that has gone.
     */
    @androidx.annotation.Nullable
    private static Runnable afterTheAddress;

    /** Registers what to run once the sheet has saved. */
    static void whenTheAddressChanges(@androidx.annotation.Nullable Runnable what) {
        afterTheAddress = what;
    }

    /** Called by the sheet once it has saved, whatever it saved. */
    static void addressChanged() {
        Runnable what = afterTheAddress;
        afterTheAddress = null;
        if (what == null) {
            return;
        }
        try {
            what.run();
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: nothing to tell about the address: " + ex);
        }
    }

    /**
     * Puts the sheet that asks for the address up, from wherever the reader is.
     *
     * <p>Shown on the manager of the activity the row was drawn in, found by shape: androidx is
     * minified with everything else, so there is no asking for one by name.
     */
    public static void askForTheAddress(android.content.Context context,
                                        @androidx.annotation.Nullable Runnable afterwards) {
        try {
            android.app.Activity where = activityOf(context);
            androidx.fragment.app.FragmentManager manager =
                    where == null ? null : managerOf(where);
            if (manager == null) {
                Logger.printInfo(() -> "instagram: nothing to show the address sheet on");
                return;
            }
            // Told when the sheet saves rather than after a wait: the reader takes as long as
            // they take to type an address, and a timer started when the sheet opened fires
            // long before that. Measured — the alert stayed on the screen over an address that
            // had plainly been saved.
            whenTheAddressChanges(afterwards);
            InstagramInstanceInput.show(manager);
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not ask for the address: " + ex);
        }
    }

    @androidx.annotation.Nullable
    private static android.app.Activity activityOf(android.content.Context context) {
        while (context instanceof android.content.ContextWrapper) {
            if (context instanceof android.app.Activity) {
                return (android.app.Activity) context;
            }
            context = ((android.content.ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    @androidx.annotation.Nullable
    private static androidx.fragment.app.FragmentManager managerOf(Object of) {
        for (java.lang.reflect.Method each : of.getClass().getMethods()) {
            if (each.getParameterTypes().length != 0
                    || !androidx.fragment.app.FragmentManager.class
                            .isAssignableFrom(each.getReturnType())) {
                continue;
            }
            try {
                androidx.fragment.app.FragmentManager found =
                        (androidx.fragment.app.FragmentManager) each.invoke(of);
                if (found != null) {
                    return found;
                }
            } catch (Throwable ignored) {
                // Not that one, or not attached. Try the next.
            }
        }
        return null;
    }

    /** Called as a settings screen finishes loading its rows, whichever screen that is. */
    public static void settle(pa.d screen) {
        try {
            // Reading it is what adopts an address set before there was a switch.
            Instagram.isAskedFor();

            Preference row = screen.y(ON);
            if (row == null) {
                // Every other screen in the app, which is the ordinary case.
                return;
            }
            row.H0(true);
            reveal(screen);
            Logger.printDebug(() -> "instagram: the switch is ready");
        } catch (Throwable ex) {
            Logger.printInfo(() -> "instagram: could not ready the switch: " + ex);
        }
    }

    /**
     * Shows the section holding the way in to the screen of ours.
     *
     * <p>Its category is hidden in the XML along with the switch, and a category is what decides
     * whether what is inside it is drawn — so showing the row alone would leave it inside
     * something that is not.
     *
     * <p>The row is looked up by the screen's own id as text, because that is the key it has:
     * Sync's row for a screen reads the id out of the XML and calls
     * {@code setKey(Integer.toString(it))} in its constructor, so any key written into the file
     * is thrown away before anything can look it up.
     */
    private static void reveal(pa.d screen) {
        try {
            Preference way = screen.y(Integer.toString(InstagramScreen.INSTAGRAM));
            if (way == null) {
                return;
            }
            way.H0(true);
            androidx.preference.PreferenceGroup section = way.u();
            if (section != null) {
                section.H0(true);
            }
        } catch (Throwable ex) {
            Logger.printInfo(() -> "instagram: could not show the way in: " + ex);
        }
    }
}
