package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.profile

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.api.redditCredentialsPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.GatheredSettings
import app.morphe.patches.util.requireExtensionMethods

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/profile/ProfileTabs;"

private const val DRESSED_METHOD = "dressed(Landroid/view/View;Ljava/lang/String;Ljava/lang/String;)V"

private const val SHOW = "sync_up_profile_tabs"
private const val MESSAGES = "sync_up_profile_messages"

internal val profileTabsSettingsPatch = resourcePatch(
    description = "Adds the profile tabs' settings to the posts settings.",
) {
    execute {
        GatheredSettings.gather(
            "Profiles",
            "",
            ours = listOf(SHOW, MESSAGES),
            icon = "outline_person_outline_24",
        )

        document(PROFILE_SETTINGS_SCREEN).use { document ->
            profilesCategory(document).apply {
                addSwitch(
                    SHOW,
                    "Show tabs on profiles",
                    "Overview, About, Posts, Comments, and Communities across the top",
                    true,
                )
                addSwitch(
                    MESSAGES,
                    "Show a Messages tab",
                    "Looks through your inbox and sent messages for the ones with that account",
                    false,
                )
            }
        }
    }
}

/**
 * Puts tabs across the top of a profile.
 *
 * <p>Called from where Sync dresses the profile's chip row, which it does as the profile opens
 * and again whenever its section changes, so the chosen tab follows the feed. At the top of the
 * method, where the parameters still hold what they were handed: `p1` is overwritten with the
 * section chip's own words a few instructions in.
 */
@Suppress("unused")
val profileTabsPatch = bytecodePatch(
    name = "Profile tabs",
    description = "Puts tabs across the top of a profile for its posts, comments, and a page " +
            "about the account, with an optional tab for the messages you have exchanged.",
    default = true,
) {
    category("5. Interface")

    dependsOn(sharedExtensionPatch, redditCredentialsPatch, profileTabsSettingsPatch)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods("$EXTENSION_CLASS_DESCRIPTOR->$DRESSED_METHOD")

        Fingerprint(
            definingClass = EXTENSION_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)

        profileChipsDressedFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1, p2 }, $EXTENSION_CLASS_DESCRIPTOR->$DRESSED_METHOD",
        )
    }
}
