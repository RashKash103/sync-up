package d8;

import java.util.Map;

/**
 * Sync's tags: which users the reader has tagged, and with what.
 *
 * <p>Compile only, and named as the app names it. Only the members used are declared.
 */
public class m {
    /** The one instance, rebuilt from the settings whenever a tag changes. */
    public static m o() {
        throw new UnsupportedOperationException("Stub");
    }

    /** Every tagged user, by name, with the tag. */
    public Map<String, String> t() {
        throw new UnsupportedOperationException("Stub");
    }

    /** Takes a user's tag away, for the given account. */
    public void G(String account, String username) {
        throw new UnsupportedOperationException("Stub");
    }

    /** Opens Sync's box for writing a user's tag, which is their private note. */
    public static void K(android.content.Context context, String user) {
        throw new UnsupportedOperationException("Stub");
    }

    /** @return The tag written for a user. */
    public String p(String user) {
        throw new UnsupportedOperationException("Stub");
    }

    /** @return Whether a user has a tag. */
    public boolean v(String user) {
        throw new UnsupportedOperationException("Stub");
    }
}
