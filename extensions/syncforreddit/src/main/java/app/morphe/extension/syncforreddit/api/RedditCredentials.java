package app.morphe.extension.syncforreddit.api;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;

/**
 * What Reddit insists on, borrowed off Sync's own traffic.
 *
 * <p>Anything of ours that reaches Reddit outside an okhttp chain has to carry the same
 * authorization the app does, and there is nowhere to get one but a request going past. This
 * holds the last one seen so that more than one patch can use it without each hooking the
 * traffic for itself.
 */
public final class RedditCredentials {
    @Nullable
    private static volatile String authorization;

    @Nullable
    private static volatile String userAgent;

    private RedditCredentials() {}

    /** Called for every request that goes past, however the header happens to be spelled. */
    public static void notice(@Nullable String header, @Nullable String agent) {
        if (header != null && !header.isEmpty() && !header.equals(authorization)) {
            authorization = header;
            Logger.printDebug(() -> "credentials: noted what to ask Reddit with");
        }
        if (agent != null && !agent.isEmpty()) {
            userAgent = agent;
        }
    }

    /** @return What to send as Authorization, or null where nothing has gone past yet. */
    @Nullable
    public static String authorization() {
        return authorization;
    }

    @Nullable
    public static String userAgent() {
        return userAgent;
    }
}
