package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.profile

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.interceptHttpRequests
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.profile.archivedProfilePatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.notes.notesInTheHeaderPatch
import app.morphe.patches.util.drawableNamed
import app.morphe.patches.util.requireExtensionMethods
import org.w3c.dom.Element

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/profile/HiddenPosts;"

private const val WIRE_METHOD =
    "wire(Landroid/view/View;Ljava/lang/String;Ljava/lang/String;)V"

private const val SORTED_METHOD = "sorted(Landroid/view/View;Ljava/lang/String;)V"

private const val CHIP_ROW = "res/layout/view_chip_group_profile.xml"

private const val CHIP_CLASS =
    "com.laurencedawson.reddit_sync.ui.views.responsive.chips.ContentChip"

/** The chip this one is put after, so it is reachable without scrolling the row. */
private const val THE_CHIP_BEFORE = "About"

internal const val CHIP_ID = "sync_up_pull_hidden"

/**
 * What the chip says before it is tapped. The extension writes it again as the state changes,
 * so this is only what the row is built with.
 */
private const val CHIP_SAYS = "Show hidden posts"

/**
 * Icons that survived the resource shrinker, most apt first. Nothing cosmetic may fail a patch,
 * so a build where none of them is real gets a chip without an icon rather than no chip at all.
 */
private val CHIP_ICONS = listOf("outline_restore_24", "outline_history_24", "outline_info_24")

private const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"

/**
 * Puts the chip in the profile's own row.
 *
 * <p>The row is a layout rather than something built at runtime — a `<merge>` of `ContentChip`
 * views, one per entry — so a chip of ours is declared beside Sync's own and found by its id.
 * The id is declared here with `@+id/`, where it is used, rather than in a values file: a file
 * holding nothing but `<item type="id">` is refused when the resource table is written back.
 */
internal val hiddenPostsChipPatch = resourcePatch(
    description = "Adds the chip that asks the archive for what a profile is not showing.",
) {
    execute {
        val icon = CHIP_ICONS.firstNotNullOfOrNull { drawableNamed(it) }

        document(CHIP_ROW).use { document ->
            val chips = document.getElementsByTagName(CHIP_CLASS)
            val after = (0 until chips.length)
                .map { chips.item(it) as Element }
                .firstOrNull { it.getAttribute("android:text") == THE_CHIP_BEFORE }
                ?: throw PatchException("No chip to put the hidden posts one after")

            val chip = document.createElement(CHIP_CLASS)
            chip.setAttributeNS(ANDROID_NAMESPACE, "android:id", "@+id/$CHIP_ID")
            chip.setAttributeNS(ANDROID_NAMESPACE, "android:layout_width", "wrap_content")
            chip.setAttributeNS(ANDROID_NAMESPACE, "android:layout_height", "wrap_content")
            chip.setAttributeNS(ANDROID_NAMESPACE, "android:text", CHIP_SAYS)
            if (icon != null) {
                chip.setAttribute("app:chipIcon", icon)
            }

            after.parentNode.insertBefore(chip, after.nextSibling)
        }
    }
}

/**
 * Shows what a profile is keeping off itself, when the reader asks for it.
 *
 * <p>Reddit lets an author take a post off their own profile while leaving it readable at its
 * link, so a profile can be missing its most recent entry with nothing whatever to say so. The
 * archive still has it, and the interceptor will put it back — but only once the chip has been
 * tapped, so a profile with nothing hidden costs the archive nothing at all.
 *
 * <p>Two injections, and the second is not redundant. The row being dressed is where the chip
 * is wired and told what to say; the sort chip being written is the one place every change of
 * sort goes through, and the chip has to stop claiming anything is merged the moment the
 * listing stops being ordered by time.
 */
@Suppress("unused")
val hiddenPostsPatch = bytecodePatch(
    name = "Show posts hidden from a profile",
    description = "Adds a chip to a profile that fills in the posts and comments its author " +
            "has taken off it, from Project Arctic Shift. Nothing is asked of the archive " +
            "until the chip is tapped.",
    default = true,
) {
    category("3. Archives")

    dependsOn(
        sharedExtensionPatch,
        interceptHttpRequests,
        archivedProfilePatch,
        notesInTheHeaderPatch,
        hiddenPostsChipPatch,
    )

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods(
            "$EXTENSION_CLASS_DESCRIPTOR->$WIRE_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$SORTED_METHOD",
        )

        Fingerprint(
            definingClass = EXTENSION_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)

        // At the top of each, where the parameters still hold what they were handed. Sync's
        // compiler reuses them as scratch locals a few instructions in: `p1` here is overwritten
        // by the section chip's own text before the method is half done.
        profileChipsDressedFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1, p2 }, $EXTENSION_CLASS_DESCRIPTOR->$WIRE_METHOD",
        )

        chipSortWrittenFingerprint.method.addInstructions(
            0,
            "invoke-static { p0, p1 }, $EXTENSION_CLASS_DESCRIPTOR->$SORTED_METHOD",
        )
    }
}
