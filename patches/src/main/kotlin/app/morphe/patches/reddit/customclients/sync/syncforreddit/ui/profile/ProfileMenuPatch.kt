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
import app.morphe.patches.util.requireExtensionMethods
import com.android.tools.smali.dexlib2.AccessFlags

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/profile/ProfileMenu;"

private const val DRESSED_METHOD =
    "dressed(Landroid/view/View;Ljava/lang/String;Ljava/lang/String;)V"

private const val MORE_TAPPED_METHOD =
    "moreTapped(Ljava/lang/Object;Landroid/view/MenuItem;)Z"

/** The two sheets of ours that Sync builds by name, which it can only do with public ones. */
private val SHEETS = listOf(
    "Lapp/morphe/extension/syncforreddit/ui/profile/ProfileMenuSheet;",
    "Lapp/morphe/extension/syncforreddit/ui/profile/SearchUserInput;",
)

private const val TIDY = "sync_up_profile_tidy"

internal val profileMenuSettingsPatch = resourcePatch(
    description = "Adds the tidier profile page's switch to the posts settings.",
) {
    execute {
        GatheredSettings.gather(
            "Profiles",
            "",
            ours = listOf(TIDY),
            icon = "outline_person_outline_24",
        )

        document(PROFILE_SETTINGS_SCREEN).use { document ->
            profilesCategory(document).addSwitch(
                TIDY,
                "Tidy the profile page",
                "The actions about a user in \u22ee, and more about the account over its name",
                true,
            )
        }
    }
}

/**
 * Tidies a profile's header.
 *
 * <p>The chips about the user (Message, Follow, Friend, Tag, Paint, Trophies, Share, and Block)
 * leave the row and are offered from ⋮ instead, with a search of the account's posts, and
 * Sync's own *More actions* last. The line over the name gains the account's age, when it was
 * last active, and how many trophies it has.
 */
@Suppress("unused")
val profileMenuPatch = bytecodePatch(
    name = "Tidy the profile page",
    description = "Moves the actions about a user from the row under their name into the " +
            "profile's menu, adds a search of their posts there, and adds the account's age, " +
            "when it was last active, and its trophies to the line over its name.",
    default = true,
) {
    category("5. Interface")

    dependsOn(sharedExtensionPatch, redditCredentialsPatch, profileMenuSettingsPatch)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods(
            "$EXTENSION_CLASS_DESCRIPTOR->$DRESSED_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$MORE_TAPPED_METHOD",
        )
        for (sheet in SHEETS) {
            val found = classDefByOrNull(sheet)
                ?: throw PatchException("$sheet is not in the extension")
            val constructor = found.methods.firstOrNull {
                it.name == "<init>" && it.parameterTypes.isEmpty()
            }
            if (found.accessFlags and AccessFlags.PUBLIC.value == 0 ||
                constructor == null || constructor.accessFlags and AccessFlags.PUBLIC.value == 0
            ) {
                throw PatchException("$sheet must be public with a public constructor")
            }
        }

        Fingerprint(
            definingClass = EXTENSION_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)

        profileChipsDressedFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1, p2 }, $EXTENSION_CLASS_DESCRIPTOR->$DRESSED_METHOD",
        )

        appBarMenuTappedFingerprint.method.apply {
            val registers = implementation!!.registerCount
            // Two parameters with `this`, so anything below them is a local and free at the top.
            if (registers - 2 < 1) {
                throw PatchException("The toolbar's tap has no register to borrow")
            }
            addInstructionsWithLabels(
                0,
                """
                    invoke-static { p0, p1 }, $EXTENSION_CLASS_DESCRIPTOR->$MORE_TAPPED_METHOD
                    move-result v0
                    if-eqz v0, :sync
                    return v0
                """,
                ExternalLabel("sync", getInstruction(0)),
            )
        }
    }
}
