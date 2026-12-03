package app.morphe.extension.syncforreddit.mirror;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Every site this build can read through a front end, so that one can be found again by name.
 *
 * <p>A sheet of ours is rebuilt from its class name after the process has been away, and what it
 * is about has to travel in its arguments rather than in a static — so the arguments carry the
 * site's key prefix and the site itself is looked up here. The same lookup is what lets one
 * screen, one dialog and one set of alerts serve every site there is.
 */
public final class MirrorSites {
    private static final List<MirrorSite> known = new ArrayList<>(2);

    private MirrorSites() {}

    /** Called once per site, as its patch readies itself. */
    public static synchronized void register(MirrorSite site) {
        for (MirrorSite each : known) {
            if (each.keyPrefix().equals(site.keyPrefix())) {
                return;
            }
        }
        known.add(site);
    }

    /** @return Every site in this build, which is none where no mirror patch was applied. */
    public static synchronized List<MirrorSite> all() {
        return new ArrayList<>(known);
    }

    /** @return The site that key prefix belongs to, or null where this build has no such site. */
    @Nullable
    public static synchronized MirrorSite byPrefix(@Nullable String prefix) {
        if (prefix == null) {
            return null;
        }
        for (MirrorSite site : known) {
            if (site.keyPrefix().equals(prefix)) {
                return site;
            }
        }
        return null;
    }
}
