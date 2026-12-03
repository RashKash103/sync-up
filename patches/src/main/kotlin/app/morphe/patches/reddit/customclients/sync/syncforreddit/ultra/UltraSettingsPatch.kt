package app.morphe.patches.reddit.customclients.sync.syncforreddit.ultra

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element

private const val ROOT_SCREEN = "res/xml/cat_root.xml"

private const val BACKUP_SCREEN = "res/xml/cat_backup.xml"

/** The privacy screen, which holds a row Sync shipped hidden. */
private const val PRIVACY_SCREEN = "res/xml/cat_analytics.xml"

/**
 * *Log out on exit*, which this bundle unlocks the behaviour of and which nothing in the app ever
 * makes visible.
 *
 * <p>Its category carries `app:isPreferenceVisible="false"` in Sync's own XML and no code undoes
 * it, so the row has never been reachable by anyone — one of the features that were finished and
 * then not given out. `HomeActivity.l0` reads the setting and asks the subscription about it,
 * which `unlockUltraPatch` answers, so without this the behaviour is unlocked and the switch for
 * it cannot be found.
 *
 * <p><b>*Incognito Mode* is deliberately not treated the same way.</b> It sits in a hidden
 * category of `cat_ultra.xml` and looks like the same case, but its key — `preview_sites` — is
 * read by nothing whatever in the app. Revealing it would offer a switch that cannot do
 * anything, which is worse than a row nobody can see.
 */
private const val SHIPPED_HIDDEN = "ultra_default_to_logged_out"

/** The way in to the subscription, which sits among the screens rather than under one. */
private const val THE_WAY_IN = "Sync Ultra"

/**
 * *Restore purchases*, which has nothing left to restore once this patch is applied.
 *
 * <p>The screen behind it offers *Ads removed* and a *Restore* button, both of which ask Google
 * Play to re-grant an entitlement the patches already grant on the device — and a cloned build
 * carries a package name no purchase was ever made against, so Play has nothing to match it to.
 * It is hidden here rather than anywhere else precisely because it is only pointless once the
 * subscription is unlocked: a reader who leaves this patch out keeps the row.
 */
private const val NOTHING_LEFT_TO_RESTORE = "Restore purchases"

/** What is kept on Sync's own servers, which stopped answering. */
private val KEPT_ON_THEIR_SERVERS = setOf("ultra_backup", "ultra_backup_divider")

/**
 * Takes the subscription out of the settings.
 *
 * <p>Nothing there can be bought any more, and what it offered is either turned on already or
 * kept on servers that no longer answer. A screen that can only disappoint is worse than no
 * screen at all.
 *
 * <p>Hidden rather than taken away. Sync looks these up by name when it builds the screen and
 * speaks to whatever comes back, so a row that is gone is not a row it skips — it is a crash on
 * opening the screen that held it. Hiding one is Sync's own way of leaving a row out, used in
 * four of its own screens.
 *
 * <p>Has no name, and so is not offered on its own.
 */

/** How Sync itself leaves a row out of a screen it has built. */
private const val OUT_OF_SIGHT = "app:isPreferenceVisible"

/** The same attribute, the other way about. */
private const val IN_SIGHT = "true"
internal val ultraSettingsPatch = resourcePatch(
    description = "Hides the Sync Ultra screen, the cloud backup that needs it, and the " +
            "purchases there is nothing left to restore, and shows the one row Sync left " +
            "hidden.",
) {
    execute {
        document(ROOT_SCREEN).use { document ->
            val rows = document.getElementsByTagName("*")
            val theWayIn = (0 until rows.length)
                .map { rows.item(it) as Element }
                .firstOrNull { it.getAttribute("android:title") == THE_WAY_IN }
                ?: throw PatchException("No way in to the subscription to take out")

            theWayIn.setAttribute(OUT_OF_SIGHT, "false")

            val restore = (0 until rows.length)
                .map { rows.item(it) as Element }
                .firstOrNull { it.getAttribute("android:title") == NOTHING_LEFT_TO_RESTORE }
                ?: throw PatchException("No $NOTHING_LEFT_TO_RESTORE row to take out")

            restore.setAttribute(OUT_OF_SIGHT, "false")
        }

        document(BACKUP_SCREEN).use { document ->
            val rows = document.getElementsByTagName("*")
            val theirs = (0 until rows.length)
                .map { rows.item(it) as Element }
                .filter { it.getAttribute("android:key") in KEPT_ON_THEIR_SERVERS }

            if (theirs.isEmpty()) {
                throw PatchException("No cloud backup to take out")
            }
            theirs.forEach { it.setAttribute(OUT_OF_SIGHT, "false") }
        }

        document(PRIVACY_SCREEN).use { document ->
            val rows = document.getElementsByTagName("*")
            val row = (0 until rows.length)
                .map { rows.item(it) as Element }
                .firstOrNull { it.getAttribute("android:key") == SHIPPED_HIDDEN }
                ?: throw PatchException("No $SHIPPED_HIDDEN row to show")

            // The attribute is on the category, not the row, so it is the parent that decides
            // whether either is drawn. Walking up rather than assuming a depth keeps this
            // working if the row is ever moved.
            generateSequence(row) { it.parentNode as? Element }
                .firstOrNull { it.getAttribute(OUT_OF_SIGHT) == "false" }
                ?.setAttribute(OUT_OF_SIGHT, IN_SIGHT)
                ?: throw PatchException("Nothing hides $SHIPPED_HIDDEN any more")
        }
    }
}
