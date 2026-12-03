package app.morphe.patches.reddit.customclients.sync.syncforreddit.ultra

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.GatheredSettings
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.settingsSearchPatch
import org.w3c.dom.Element

private const val ROOT_SCREEN = "res/xml/cat_root.xml"

private const val BACKUP_SCREEN = "res/xml/cat_backup.xml"

/** The privacy screen, which holds a row Sync shipped hidden. */
private const val PRIVACY_SCREEN = "res/xml/cat_analytics.xml"

/**
 * Where Sync keeps its own settings for how a link is drawn, which is where this one belongs.
 *
 * <p><b>Not the comments screen, which is where it first went.</b> The setting governs a link in
 * a post's own words as much as one in a comment -- measured on a post whose body carried six of
 * them, every one drawn as a card -- so a switch sitting among the comment settings claims a
 * narrower reach than it has. `Link styles` already holds `Expanded comment links` and
 * `Expanded selftext links`, which is exactly this question asked about the two places.
 */
private const val LINKS_SCREEN = "res/xml/cat_links.xml"

/** The category on that screen that is about how a link is drawn rather than who opens it. */
private const val LINK_STYLES = "Link styles"

/**
 * Sync's own switch for drawing a card under a link instead of the link.
 *
 * <p>It is a real setting that this bundle's unlocking already reads, and it sits on the Sync
 * Ultra screen — which is hidden outright, because what is left on it needs servers that no
 * longer answer. So the feature was reachable and the switch was not, which is how it reads as
 * forced on: a comment holding several links becomes several cards tall and there is nothing to
 * press. Reported as issue #64.
 */
private const val WEBSITE_PREVIEWS = "ultra_website_previews"

private const val CHECK_BOX =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncCheckBoxPreference"

private const val CATEGORY_HEADER =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.CategoryHeaderPreference"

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
    dependsOn(settingsSearchPatch)

    execute {
        // *Privacy* is not searched either, and `Log out on exit` lives there -- a row this
        // bundle is the only reason anybody can see, since nothing in the app ever made its
        // category visible.
        GatheredSettings.searchOn(
            "cat_analytics",
            "Privacy",
            "outline_lock_24",
            reference = "ANALYTICS",
        )

        // The switch this patch reveals is Sync's own key, so the gathered screen would not
        // find it by name the way it finds this bundle's.
        GatheredSettings.gather(
            "Link styles",
            unlocks = listOf(WEBSITE_PREVIEWS),
        )

        // **A row this patch reveals is a row this patch is answerable for.** `Log out on exit`
        // was shipped inside a category carrying `app:isPreferenceVisible="false"` that nothing
        // ever undid, so nobody could reach it; this patch undoes it, which makes it one of the
        // settings a reader gained from the patches and so one to gather.
        GatheredSettings.gather(
            "Privacy",
            unlocks = listOf(SHIPPED_HIDDEN),
            icon = "outline_lock_24",
        )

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

        document(LINKS_SCREEN).use { document ->
            val headers = document.getElementsByTagName(CATEGORY_HEADER)
            val category = (0 until headers.length)
                .map { headers.item(it) as Element }
                .firstOrNull { it.getAttribute("app:categoryTitle") == LINK_STYLES }
                ?.parentNode as? Element
                ?: throw PatchException("No $LINK_STYLES section for the preview switch")

            val row = document.createElement(CHECK_BOX)
            row.setAttribute("android:key", WEBSITE_PREVIEWS)
            row.setAttribute("android:title", "Show website previews")
            row.setAttribute(
                "android:summary",
                "Draw a card with a picture and a description under a link in a post or a comment",
            )
            // **No default of its own.** The key is Sync's and may already hold the reader's
            // answer; writing one here would overrule it the first time this screen is opened.
            category.appendChild(row)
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
