package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.profile

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.api.redditCredentialsPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.GatheredSettings
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.onboarding.writeIcons
import app.morphe.patches.util.requireExtensionMethods

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/profile/ProfileTabs;"

private const val DRESSED_METHOD = "dressed(Landroid/view/View;Ljava/lang/String;Ljava/lang/String;)V"

private const val SHOW = "sync_up_profile_tabs"
private const val MESSAGES = "sync_up_profile_messages"

private const val MIRRORED = "sync_up_profile_mirrored"

private const val SWIPE = "sync_up_profile_swipe"

private const val PROFILE_SWIPE =
    "Lapp/morphe/extension/syncforreddit/ui/profile/ProfileSwipe;"

private const val INTERCEPTING = "intercepting(Landroid/view/View;Landroid/view/MotionEvent;)I"

private const val TOUCHED = "touched(Landroid/view/View;Landroid/view/MotionEvent;)Z"

internal val profileTabsSettingsPatch = resourcePatch(
    description = "Adds the profile tabs' settings to the posts settings.",
) {
    execute {
        writeIcons(this, listOf("sync_up_ic_place"))

        GatheredSettings.gather(
            "Profiles",
            "",
            ours = listOf(SHOW, SWIPE, MESSAGES, MIRRORED),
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
                    SWIPE,
                    "Swipe between tabs",
                    "Swiping right goes back only from the first tab. A post's own swipe actions " +
                        "come first.",
                    false,
                )
                addSwitch(
                    MESSAGES,
                    "Show a Messages tab",
                    "Looks through your inbox and sent messages for the ones with that account",
                    true,
                )
                addSwitch(
                    MIRRORED,
                    "Tabs on X and Instagram profiles",
                    "An About page, with replies and media from X and reels from Instagram",
                    true,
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
    description = "Puts tabs across the top of a profile for its posts, comments, a page " +
            "about the account, and the messages you have exchanged.",
    default = true,
) {
    category("5. Interface")

    dependsOn(sharedExtensionPatch, redditCredentialsPatch, profileTabsSettingsPatch)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods(
            "$EXTENSION_CLASS_DESCRIPTOR->$DRESSED_METHOD",
            "$PROFILE_SWIPE->$INTERCEPTING",
            "$PROFILE_SWIPE->$TOUCHED",
        )

        Fingerprint(
            definingClass = EXTENSION_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)

        profileChipsDressedFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1, p2 }, $EXTENSION_CLASS_DESCRIPTOR->$DRESSED_METHOD",
        )

        // The layout that drags a screen away as it is swiped back, which sees every touch
        // before what is in it does. It is asked first whether a drag is between two tabs.
        val dragLayout = Fingerprint(
            returnType = "V",
            parameters = emptyList(),
            strings = listOf("Starting drag"),
        ).method.definingClass
        fun touch(name: String) = mutableClassDefBy(dragLayout).methods.singleOrNull {
            it.name == name && it.parameterTypes == listOf("Landroid/view/MotionEvent;")
        }?.also {
            if (it.implementation!!.registerCount - 2 < 1) {
                throw PatchException("$name on the drag layout has no register to borrow")
            }
        } ?: throw PatchException("The drag layout has no $name")

        touch("onInterceptTouchEvent").apply {
            addInstructionsWithLabels(
                0,
                """
                    invoke-static { p0, p1 }, $PROFILE_SWIPE->$INTERCEPTING
                    move-result v0
                    if-eqz v0, :sync
                    and-int/lit8 v0, v0, 0x1
                    return v0
                """,
                ExternalLabel("sync", getInstruction(0)),
            )
        }
        touch("onTouchEvent").apply {
            addInstructionsWithLabels(
                0,
                """
                    invoke-static { p0, p1 }, $PROFILE_SWIPE->$TOUCHED
                    move-result v0
                    if-eqz v0, :sync
                    return v0
                """,
                ExternalLabel("sync", getInstruction(0)),
            )
        }
    }
}
