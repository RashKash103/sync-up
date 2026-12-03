package app.morphe.extension.syncforreddit.http.instagram;

import android.net.Uri;

import java.util.ArrayList;
import java.util.List;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.redirects.CertificateDialog;
import app.morphe.extension.syncforreddit.settings.SettingsAlert;

/**
 * What the Instagram mirror has to say at the top of the settings.
 *
 * <p>All of it is one thing seen from different angles: the parts that identify the reader — the
 * address of their own server, the password it is reached with, and the client certificate it
 * asks for — are kept out of Sync's Backup on purpose, while the switches saying they are
 * <i>needed</i> are Sync's own and travel in it. So a copy restored onto another device comes
 * back set up to use them and without them, and nothing on any screen says so: posts simply stop
 * being mirrored, which reads as the feature having broken.
 *
 * <p>Each alert takes the reader to the thing that fixes it, opened there and then rather than
 * three screens away.
 *
 * @noinspection unused
 */
public final class InstagramAlerts {
    /**
     * What each alert is called, for remembering that it has been put away.
     *
     * <p>Named after the thing rather than the words, so that rewording any of this later does
     * not bring back everything anyone had ever dismissed.
     */
    private static final String NO_ADDRESS = "instagram.address";

    private static final String NO_PASSWORD = "instagram.password";

    private static final String NO_CERTIFICATE = "instagram.certificate";

    private InstagramAlerts() {}

    /** @return Everything wrong with the mirror's settings, which is usually nothing. */
    public static List<SettingsAlert> whatIsWrong() {
        List<SettingsAlert> saying = new ArrayList<>();
        try {
            // Only where the reader has asked for the feature at all. Something missing from a
            // feature nobody has turned on is not worth opening the settings to be told about.
            if (!Instagram.isAskedFor()) {
                return saying;
            }

            String instance = Instagram.instance();
            if (instance == null || instance.isEmpty()) {
                saying.add(noAddress());
                // Nothing else can be said until there is a server to say it about.
                return saying;
            }

            if (InstagramServer.asksForAPassword()
                    && InstagramCredentials.held(InstagramCredentials.Which.PASSWORD) == null) {
                saying.add(noPassword(instance));
            }
            if (InstagramServer.asksForACertificate() && !InstagramServer.hasACertificate()) {
                saying.add(noCertificate(instance));
            }
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not work out what is wrong: " + ex);
        }
        return saying;
    }

    /**
     * Turned on with nowhere to read from, which is what a restored copy looks like: the switch
     * travels in a backup and the address does not.
     */
    private static SettingsAlert noAddress() {
        return new SettingsAlert(
                NO_ADDRESS,
                SettingsAlert.Level.ERROR,
                "No Kittygram to read Instagram posts from",
                "Instagram posts are set to open in Sync, and a backup does not carry the "
                        + "address of a server you host. Tap to set it again.",
                (context, afterwards) -> InstagramSettings.askForTheAddress(context, afterwards));
    }

    private static SettingsAlert noPassword(String instance) {
        return new SettingsAlert(
                NO_PASSWORD,
                SettingsAlert.Level.WARNING,
                "No password for " + hostOf(instance),
                "This instance is set to be reached with one, and a backup does not carry it. "
                        + "Tap to type it again.",
                (context, afterwards) -> InstagramCredentials.ask(
                        context, InstagramCredentials.Which.PASSWORD, afterwards));
    }

    private static SettingsAlert noCertificate(String instance) {
        return new SettingsAlert(
                NO_CERTIFICATE,
                SettingsAlert.Level.WARNING,
                "No client certificate for " + hostOf(instance),
                "This instance is set to be sent one, and a backup does not carry it. "
                        + "Tap to attach it again.",
                (context, afterwards) -> CertificateDialog.ask(
                        context, InstagramServer.certificateHolder(), afterwards));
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
