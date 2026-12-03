package app.morphe.extension.syncforreddit.http.instagram;

import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;

import androidx.annotation.Nullable;

import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.redirects.CertificateDialog;
import app.morphe.extension.syncforreddit.redirects.ClientCertificate;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;

/**
 * What it takes to reach the instance, beyond its address.
 *
 * <p>An instance a reader runs themselves is very often not open to the world — it sits behind a
 * reverse proxy asking for a password, or behind one asking for a client certificate, because
 * publishing an Instagram front end with nothing in front of it invites everybody else's traffic
 * and the rate limit that comes with it. Neither of those can be typed into an address, so both
 * are asked for here.
 *
 * <p><b>All of it is kept in `sync_up_servers`, with the address.</b> Sync's Backup walks the
 * settings it knows and writes every one of them out, and that file is copied between devices
 * and handed to whoever is helping — so a password for the reader's own server has no business
 * in it, any more than the address does. Same reasoning, same file, and nothing new to remember
 * about where this lives.
 */
public final class InstagramServer {
    /** Whether the instance is asked for a password at all. */
    private static final String BASIC = "sync_up_instagram_basic";

    private static final String USER = "sync_up_instagram_user";

    private static final String PASSWORD = "sync_up_instagram_password";

    /** Whether a client certificate is offered to it. */
    private static final String MTLS = "sync_up_instagram_mtls";

    private static final String CERTIFICATE = "sync_up_instagram_certificate";

    private static final String CERTIFICATE_PASSWORD =
            "sync_up_instagram_certificate_password";

    /**
     * That one was attached at some point.
     *
     * <p>Kept apart from the certificate itself so the screen can say *attached* without having
     * to hold the thing it is talking about, which is what lets a reader see that something is
     * set without the row having to read it back out.
     */
    private static final String WAS_CERTIFIED = "sync_up_instagram_was_certified";

    private InstagramServer() {}

    // region What is set

    /**
     * @return Whether the instance is asked for a password.
     *
     *         <p>The two switches are Sync's own kind and so are kept where Sync keeps its
     *         settings, which means they travel in a backup — deliberately. That a server asks
     *         for a password is not a secret, and a restored copy that already knows to ask
     *         leaves only the password itself to fill in. What the password <b>is</b> stays in
     *         our own file, which a backup cannot reach.
     */
    public static boolean asksForAPassword() {
        return SyncUpSettings.flag(BASIC, false);
    }

    /** @return Whether a client certificate is offered to the instance. Kept as above. */
    public static boolean asksForACertificate() {
        return SyncUpSettings.flag(MTLS, false);
    }

    @Nullable
    public static String user() {
        return text(USER);
    }

    @Nullable
    public static String password() {
        return text(PASSWORD);
    }

    @Nullable
    public static String certificate() {
        return text(CERTIFICATE);
    }

    @Nullable
    public static String certificatePassword() {
        return text(CERTIFICATE_PASSWORD);
    }

    public static boolean hasACertificate() {
        return ClientCertificate.looksSet(certificate());
    }

    public static boolean wasCertified() {
        try {
            SharedPreferences settings = Instagram.store();
            return settings != null && settings.getBoolean(WAS_CERTIFIED, false);
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not read " + WAS_CERTIFIED + ": " + ex);
            return false;
        }
    }

    public static void setUser(@Nullable String typed) {
        put(USER, typed);
    }

    public static void setPassword(@Nullable String typed) {
        put(PASSWORD, typed);
    }

    // endregion

    /**
     * @return Where the instance's own certificate is kept, in the shape the dialog that asks
     *         for one speaks. The dialog itself is the redirects' — a certificate is a
     *         certificate, and the reader should be asked for one the same way wherever they
     *         are asked.
     */
    public static CertificateDialog.Holder certificateHolder() {
        return new CertificateDialog.Holder() {
            @Override
            public String name() {
                String instance = Instagram.instance();
                return instance == null ? "your Kittygram" : hostOf(instance);
            }

            @Override
            public String whoItGoesTo() {
                String instance = Instagram.instance();
                return instance == null
                        ? "Offered to your Kittygram once its address is set, and to nothing else."
                        : "Offered to " + hostOf(instance) + " and to nothing else.";
            }

            @Override
            public boolean isSet() {
                return hasACertificate();
            }

            @Override
            public boolean wasSet() {
                return wasCertified();
            }

            @Override
            public void set(String pasted, String password) {
                put(CERTIFICATE, pasted);
                put(CERTIFICATE_PASSWORD, password);
                SharedPreferences settings = Instagram.store();
                if (settings != null) {
                    settings.edit().putBoolean(WAS_CERTIFIED, true).apply();
                }
            }

            @Override
            public void clear() {
                put(CERTIFICATE, null);
                put(CERTIFICATE_PASSWORD, null);
                SharedPreferences settings = Instagram.store();
                if (settings != null) {
                    settings.edit().remove(WAS_CERTIFIED).apply();
                }
            }
        };
    }

    // region Reaching it

    /**
     * @return The `Authorization` header the instance is asked with, or null where it is not
     *         asked for a password. Built here rather than at each call so that the one place
     *         that knows the password is the one place that encodes it.
     */
    @Nullable
    public static String authorization() {
        if (!asksForAPassword()) {
            return null;
        }
        String user = user();
        String password = password();
        if (user == null || user.isEmpty()) {
            return null;
        }
        try {
            String pair = user + ":" + (password == null ? "" : password);
            return "Basic " + Base64.encodeToString(pair.getBytes("UTF-8"), Base64.NO_WRAP);
        } catch (UnsupportedEncodingException ex) {
            Logger.printInfo(() -> "instagram: could not encode the instance's password: " + ex);
            return null;
        }
    }

    /**
     * Offers the instance's client certificate to a connection about to be made to it.
     *
     * <p>Asked of every request to the instance and of nothing else: a certificate names whoever
     * holds it, so offering one to a host that merely asked would hand the reader's name to
     * whoever cared to ask for it.
     */
    public static void offerOn(HttpURLConnection asking) {
        if (!asksForACertificate()) {
            return;
        }
        String pasted = certificate();
        if (ClientCertificate.looksSet(pasted)) {
            ClientCertificate.offerOn(asking, pasted, certificatePassword());
        }
    }

    // endregion

    @Nullable
    private static String text(String key) {
        try {
            SharedPreferences settings = Instagram.store();
            String held = settings == null ? null : settings.getString(key, "");
            return held == null || held.isEmpty() ? null : held;
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not read " + key + ": " + ex);
            return null;
        }
    }

    private static void put(String key, @Nullable String value) {
        SharedPreferences settings = Instagram.store();
        if (settings == null) {
            return;
        }
        if (value == null || value.isEmpty()) {
            settings.edit().remove(key).apply();
        } else {
            settings.edit().putString(key, value).apply();
        }
    }

    private static String hostOf(String address) {
        try {
            String host = Uri.parse(address).getHost();
            return host == null ? address : host;
        } catch (Exception ex) {
            return address;
        }
    }
}
