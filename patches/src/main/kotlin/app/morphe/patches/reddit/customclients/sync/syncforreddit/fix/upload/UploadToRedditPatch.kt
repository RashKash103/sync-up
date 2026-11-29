package app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.upload

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.returnEarly
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.api.redditCredentialsPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.interceptHttpRequests
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/api/RedditUploads;"

private const val INTERCEPTOR_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/http/submit/SubmitPicturePatch;"

private const val TAKE_METHOD =
    "take(Landroid/content/Context;Landroid/net/Uri;" +
            "Lcom/android/volley/Response\$Listener;" +
            "Lcom/android/volley/Response\$ErrorListener;)Z"

private const val FOR_A_POST_METHOD = "forAPost()V"

@Suppress("unused")
val uploadToRedditPatch = bytecodePatch(
    name = "Post a picture to Reddit",
    description = "Posts a picture through Reddit, which hosts them itself, rather than through " +
            "Imgur. Sync's own Imgur key is shared by every copy of the app and has been spent, " +
            "so an upload fails; this needs no key of its own, only the account already signed " +
            "in. Putting a picture into a comment or into the body of a post still goes to " +
            "Imgur, since Reddit does not publish one until a post claims it. Where Reddit " +
            "cannot be reached the app still tries Imgur as before.",
    default = true,
) {
    category("2. Media")

    dependsOn(sharedExtensionPatch, redditCredentialsPatch, interceptHttpRequests)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        // region Say which of the two uploads is about to happen.

        // Both go through one method, and only one of them can be answered by Reddit, so the
        // caller has to say. The submit screen is told to say so immediately before it asks.
        submitPictureFingerprint.method.apply {
            val asks = instructions.indexOfFirst {
                it.opcode == Opcode.INVOKE_STATIC &&
                        it.getReference<MethodReference>()?.parameterTypes?.map { type ->
                            type.toString()
                        } == listOf(
                            "Landroid/content/Context;",
                            "Landroid/net/Uri;",
                            "Lcom/android/volley/Response\$Listener;",
                            "Lcom/android/volley/Response\$ErrorListener;",
                        )
            }
            if (asks < 0) {
                throw PatchException("The submit screen never asks for an upload")
            }

            // Takes no registers, so it cannot disturb the four being gathered for the upload.
            addInstruction(
                asks,
                "invoke-static { }, $EXTENSION_CLASS_DESCRIPTOR->$FOR_A_POST_METHOD",
            )
        }

        // endregion

        // region Take the upload itself.

        uploadPictureFingerprint.method.apply {
            val code = implementation
                ?: throw PatchException("The upload has no code to inject into")

            // The four things the method was handed, worked out from the method rather than
            // written down: the parameters are the last registers, and a static method's are
            // all of its incoming ones.
            val first = code.registerCount - parameters.size
            if (first < 1) {
                throw PatchException(
                    "The upload has ${code.registerCount} registers and no local to borrow"
                )
            }
            if (code.registerCount > 16) {
                throw PatchException("The upload is built in registers a call cannot reach")
            }

            // v0 is a local, and a local holds nothing at all until it is written, so borrowing
            // it at the very start cannot disturb anything. A parameter register could not be
            // borrowed here, since all four are read a moment later.
            addInstructionsWithLabels(
                0,
                """
                    invoke-static { v$first, v${first + 1}, v${first + 2}, v${first + 3} }, $EXTENSION_CLASS_DESCRIPTOR->$TAKE_METHOD
                    move-result v0
                    if-eqz v0, :imgur
                    return-void
                """,
                ExternalLabel("imgur", getInstruction(0)),
            )
        }

        // endregion

        // The picture is private until a post claims it, so the submission has to say it is a
        // picture rather than a link, and wait for Reddit to finish making the post.
        Fingerprint(
            definingClass = INTERCEPTOR_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)
    }
}
