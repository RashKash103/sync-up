package app.morphe.extension.syncforreddit.http.instagram;

import java.util.HashMap;
import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.http.ArchiveRequests;

/**
 * Asking the instance whether it is there, which is the one thing a reader cannot tell from the
 * settings screen.
 *
 * <p>Everything about this feature fails the same way from the outside — a post that will not
 * show — and the reasons are all different: the address is wrong, the server is not running, the
 * password is wrong, the certificate is not the one it wanted. Asking once, on purpose, from a
 * row that says what came back separates those out before a reader goes looking at posts.
 *
 * <p>`/api/info` is what it asks: it is the one endpoint Kittygram serves without a token, it
 * answers JSON naming the instance's own version, and it needs nothing of Instagram's — so it
 * says whether the server is reachable and willing without spending any of its rate limit.
 */
final class InstagramCheck {
    /** Long enough for a server waking up, short enough to wait out while looking at the row. */
    private static final int LONG_ENOUGH = 10000;

    private InstagramCheck() {}

    /** @return What to put on the row, in a few words a reader can act on. */
    static String tryIt() {
        String instance = Instagram.instance();
        if (instance == null || instance.isEmpty()) {
            return "No address set yet";
        }
        String asked = instance + "/api/info";
        try {
            Map<String, String> headers = new HashMap<>(1);
            String authorization = InstagramServer.authorization();
            if (authorization != null) {
                headers.put("Authorization", authorization);
            }
            ArchiveRequests.Said said = ArchiveRequests.getEvenIfRefused(
                    asked, "application/json", LONG_ENOUGH, headers.isEmpty() ? null : headers);

            if (said.answered()) {
                // It answers its own version, which is worth showing: it is the one thing that
                // says this is a Kittygram rather than something else at the same address.
                String version = between(said.body, "\"version\":\"", "\"");
                return version == null
                        ? "Answered. It is there and talking"
                        : "Answered. Kittygram " + version;
            }

            switch (said.code) {
                case 401:
                case 403:
                    return InstagramServer.asksForAPassword()
                            ? "Refused the password. Check the username and password"
                            : "Asked for a password. Turn that on above and fill it in";
                case 404:
                    return "Answered, but not as a Kittygram. Check the address";
                case 502:
                case 503:
                case 504:
                    return "Reached something, but not the instance behind it. Is it running?";
                default:
                    return "Answered " + said.code;
            }
        } catch (Exception ex) {
            Logger.printInfo(() -> "instagram: could not reach " + asked + ": " + ex);
            String said = String.valueOf(ex);
            if (said.contains("SSLHandshakeException") || said.contains("CertPath")) {
                return InstagramServer.asksForACertificate()
                        ? "Would not take the certificate. Check it and its password"
                        : "Wanted a certificate. Turn that on below and attach one";
            }
            if (said.contains("UnknownHostException")) {
                return "Could not find that host. Check the address";
            }
            return "Could not be reached on this network";
        }
    }

    /** @return What sits between the two, or null where either is not there. */
    private static String between(String said, String after, String before) {
        if (said == null) {
            return null;
        }
        int from = said.indexOf(after);
        if (from < 0) {
            return null;
        }
        from += after.length();
        int to = said.indexOf(before, from);
        return to < 0 ? null : said.substring(from, to);
    }
}
