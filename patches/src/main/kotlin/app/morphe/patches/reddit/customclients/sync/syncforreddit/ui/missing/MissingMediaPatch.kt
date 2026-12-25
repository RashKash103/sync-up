package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.missing

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.util.requireExtensionMethods

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/missing/MissingMedia;"

private const val FAILED_METHOD = "failed(Ljava/lang/Object;Ljava/lang/String;I)V"

@Suppress("unused")
val missingMediaPatch = bytecodePatch(
    name = "Say why media is missing",
    description = "Says when a picture, GIF, or video was deleted from Reddit, RedGifs, Imgur, " +
            "or Streamable, where Sync showed a general error.",
    default = true,
) {
    category("2. Media")

    dependsOn(sharedExtensionPatch)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods("$EXTENSION_CLASS_DESCRIPTOR->$FAILED_METHOD")

        // Both screens find their message by its ButterKnife name, so a build where it was
        // renamed fails here rather than quietly saying nothing on a device.
        listOf(viewerErrorFingerprint, peekErrorFingerprint).forEach { fingerprint ->
            if (fingerprint.classDef.fields.none { it.name == "mErrorMessage" }) {
                throw PatchException("${fingerprint.classDef.type} has no mErrorMessage")
            }

            // At the top, where nothing can branch over it: the screen, the address, and
            // Sync's error number are still the parameters there.
            fingerprint.method.apply {
                val first = implementation!!.registerCount - 3
                if (first + 2 > 15) {
                    throw PatchException("The parameters of $name are out of reach of a call")
                }
                addInstruction(
                    0,
                    "invoke-static { v$first, v${first + 1}, v${first + 2} }, " +
                        "$EXTENSION_CLASS_DESCRIPTOR->$FAILED_METHOD",
                )
            }
        }
    }
}
