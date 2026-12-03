package app.morphe.extension.syncforreddit.http.instagram;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.net.Uri;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.preference.Preference;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import app.morphe.extension.syncforreddit.redirects.CertificateDialog;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;

/**
 * Where the reader's own Kittygram is set up, as a screen of Sync's own settings.
 *
 * <p>It used to be one row on the Media screen, which asked for an address and nothing else. An
 * instance somebody runs for themselves is very often not open to the world — behind a reverse
 * proxy asking for a password, or one asking for a client certificate — and none of that fits in
 * a row. It is also not really about media: what it changes is where an Instagram link goes,
 * which is what *Link handling* is for, so the switch that turns it on sits among Sync's own
 * switches for which links open in the app, and this screen holds the setting up.
 *
 * <p>A screen is a class of its own rather than one class told which screen it is: a fragment is
 * rebuilt from its class name when the screen rotates or the activity comes back, and nothing
 * calls the lookup again at that point.
 *
 * @noinspection unused
 */
public final class InstagramScreen extends pa.d {
    /**
     * The screen's id, which has to be a number no screen of Sync's own uses and has to match
     * the integer the patch adds to the app's resources.
     */
    public static final int INSTAGRAM = 8220;

    /** The file the patch writes the screen into. */
    private static final String XML = "cat_sync_up_instagram";

    static final String TITLE = "Instagram mirror";

    /** The row the address is typed into, which is the whole of turning this on. */
    private static final String ADDRESS = "sync_up_instagram_row";

    private static final String BASIC = "sync_up_instagram_basic";

    private static final String USER = "sync_up_instagram_user";

    private static final String PASSWORD = "sync_up_instagram_password";

    private static final String MTLS = "sync_up_instagram_mtls";

    private static final String CERTIFICATE = "sync_up_instagram_certificate";

    private static final String TRY_IT = "sync_up_instagram_try";

    /** The project the instance runs, credited and linked: it is somebody else's work. */
    private static final String PROJECT = "sync_up_instagram_project";

    private static final String KITTYGRAM = "https://codeberg.org/irelephant/kittygram";

    /**
     * Kept for as long as the screen is: the settings keep only a weak hold on a listener, and
     * one that is not kept anywhere is collected and stops being told anything.
     */
    private final List<SharedPreferences.OnSharedPreferenceChangeListener> watching =
            new ArrayList<>();

    /**
     * Called where Sync looks up the fragment for a screen.
     *
     * @return The screen where the id is ours, and null for every other, which leaves Sync to
     *         look the id up as it always did.
     */
    @Nullable
    public static pa.d screenFor(int id) {
        if (id != INSTAGRAM) {
            return null;
        }
        try {
            InstagramScreen screen = new InstagramScreen();
            // Given the same argument Sync gives its own, which is what a search term is
            // passed in.
            screen.a3(new Bundle());
            return screen;
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not open the screen: " + ex);
            return null;
        }
    }

    /** @return The name at the top, where the id is ours, and null for every other. */
    @Nullable
    public static String titleFor(int id) {
        return id == INSTAGRAM ? TITLE : null;
    }

    @Override
    public void C3(Bundle state, String rootKey) {
        t3(ResourceUtils.getIdentifier(ResourceType.XML, XML));
        super.C3(state, rootKey);

        try {
            address();
            typedInto(USER, InstagramCredentials.Which.USER);
            typedInto(PASSWORD, InstagramCredentials.Which.PASSWORD);
            theCertificate();
            switches();
            tryIt();
            opens(PROJECT, KITTYGRAM);
            showWhatApplies();
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not set the screen up: " + ex);
        }
    }

    // region The rows

    private void address() {
        Preference row = y(ADDRESS);
        if (row == null) {
            return;
        }
        sayTheAddress(row);
        row.A0(tapped -> {
            FragmentManager manager = managerOf(this);
            if (manager == null) {
                Logger.printInfo(() -> "instagram: nothing to show the sheet on");
                return true;
            }
            // Told when the sheet saves rather than after a wait, since the reader takes as
            // long as they take to type one.
            InstagramSettings.whenTheAddressChanges(() -> sayTheAddress(tapped));
            InstagramInstanceInput.show(manager);
            return true;
        });
    }

    private static void sayTheAddress(Preference row) {
        String set = Instagram.instance();
        row.D0(set == null || set.isEmpty()
                ? "Not set. Nothing is asked of anything until it is"
                : set);
    }

    /**
     * Keeps the rows under each switch in step with it.
     *
     * <p>The switches are Sync's own kind, so the app stores them itself and nothing here has to
     * write them. All that is left is to fade what they govern, which has to be done again each
     * time one is tapped: `android:dependency` only keys off a checkbox in the same screen's own
     * tree and would not reach what is set in a dialog.
     */
    private void switches() {
        follow(BASIC, this::showWhatApplies);
        follow(MTLS, this::showWhatApplies);
    }

    private void follow(String key, Runnable what) {
        try {
            SharedPreferences settings = SyncUpSettings.store();
            if (settings == null) {
                return;
            }
            SharedPreferences.OnSharedPreferenceChangeListener told = (changed, changedKey) -> {
                if (key.equals(changedKey)) {
                    what.run();
                }
            };
            // Kept for as long as the screen is: the settings keep only a weak hold on a
            // listener, and one that is not kept anywhere is collected and stops being told.
            watching.add(told);
            settings.registerOnSharedPreferenceChangeListener(told);
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not follow " + key + ": " + ex);
        }
    }

    /** What is of no use until the switch above it is on. */
    private void showWhatApplies() {
        enable(new String[]{USER, PASSWORD}, InstagramServer.asksForAPassword());
        enable(new String[]{CERTIFICATE}, InstagramServer.asksForACertificate());
    }

    /**
     * The certificate, asked for by the same dialog as a Rimgo instance's: one row rather than a
     * row for the certificate and another for its password, because the two are of no use apart.
     */
    private void theCertificate() {
        Preference row = y(CERTIFICATE);
        if (row == null) {
            return;
        }
        sayAboutTheCertificate(row);
        row.A0(tapped -> {
            CertificateDialog.ask(tapped.k(), InstagramServer.certificateHolder(),
                    () -> sayAboutTheCertificate(tapped));
            return true;
        });
    }

    private static void sayAboutTheCertificate(Preference row) {
        if (InstagramServer.hasACertificate()) {
            row.D0("Set");
        } else if (InstagramServer.wasCertified()) {
            row.D0("Set up, but not here: a backup does not carry it");
        } else {
            row.D0("Not set");
        }
    }

    private void tryIt() {
        Preference row = y(TRY_IT);
        if (row == null) {
            return;
        }
        row.A0(tapped -> {
            tapped.D0("Asking…");
            // Off the drawing thread: this opens a connection, and an instance that is not
            // there takes as long as the timeout to say so.
            new Thread(() -> {
                String said = InstagramCheck.tryIt();
                onTheScreen(() -> tapped.D0(said), 0);
            }, "sync-up-kittygram-check").start();
            return true;
        });
    }

    // endregion

    // region Typing one thing in

    /**
     * The username and the password, asked for by the same dialog the alert at the top of the
     * settings uses: a restored copy is told there that its password did not come with it, and
     * being asked for it in two different ways would be two things to get right.
     */
    private void typedInto(String key, InstagramCredentials.Which which) {
        try {
            Preference row = y(key);
            if (row == null) {
                return;
            }
            row.D0(InstagramCredentials.saying(which));
            row.A0(tapped -> {
                InstagramCredentials.ask(tapped.k(), which,
                        () -> tapped.D0(InstagramCredentials.saying(which)));
                return true;
            });
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not make " + key
                    + " something to type into: " + ex);
        }
    }

    // endregion

    /**
     * @return A fragment manager to show the sheet with, found by shape.
     *
     *         <p>There is no asking for one by name: androidx is minified with everything else,
     *         so {@code getChildFragmentManager} has no name left. What is asked for instead is
     *         a public method taking nothing and answering a {@link FragmentManager}, tried in
     *         turn because some of them throw where the fragment is not attached.
     */
    @Nullable
    private static FragmentManager managerOf(Object fragment) {
        for (Method each : fragment.getClass().getMethods()) {
            if (each.getParameterTypes().length != 0
                    || !FragmentManager.class.isAssignableFrom(each.getReturnType())) {
                continue;
            }
            try {
                FragmentManager found = (FragmentManager) each.invoke(fragment);
                if (found != null) {
                    return found;
                }
            } catch (Throwable ignored) {
                // Not that one, or not attached. Try the next.
            }
        }
        return null;
    }

    /**
     * Makes a row open a page in whatever the reader opens pages with.
     *
     * <p>Usable whether the mirror is turned on or not: what Kittygram is, and that it has to be
     * run rather than borrowed, are exactly what somebody deciding whether to turn this on wants
     * to read first.
     */
    private void opens(String key, String address) {
        try {
            Preference row = y(key);
            if (row == null) {
                return;
            }
            row.A0(tapped -> {
                try {
                    Intent going = new Intent(Intent.ACTION_VIEW, Uri.parse(address));
                    going.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    tapped.k().startActivity(going);
                } catch (Exception ex) {
                    Logger.printInfo(() -> "instagram: could not open " + address + ": " + ex);
                }
                return true;
            });
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not make " + key + " open a page: " + ex);
        }
    }

    private void enable(String[] keys, boolean enabled) {
        for (String key : keys) {
            Preference row = y(key);
            if (row != null) {
                row.q0(enabled);
            }
        }
    }

    private void onTheScreen(Runnable what, long afterMs) {
        try {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    what.run();
                } catch (Exception ex) {
                    // The screen may have been left by the time an answer arrives.
                    Logger.printDebug(() -> "instagram: nothing to draw on any more: " + ex);
                }
            }, afterMs);
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not get back to the screen: " + ex);
        }
    }
}
