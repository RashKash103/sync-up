package com.laurencedawson.reddit_sync.singleton;

/**
 * Sync's own settings, read for the few that this bundle follows rather than writes. The class and the fields keep their names; only the getter is renamed.
 *
 * <p>Compile only.
 */
public class SettingsSingleton {
    /** The settings as they stand. */
    public static Settings x() {
        return null;
    }

    public static class Settings {
        /** {@code Show FAB}. */
        public boolean mainFab;

        /** {@code Autohide FAB}, which is the one that hides it as a feed scrolls. */
        public boolean mainFabAutohide;

        /** {@code Use colorful backgrounds}, behind a picture in the viewer. */
        public boolean imageColorfulBackground;
    }
}
