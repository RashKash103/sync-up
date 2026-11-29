package app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.upload

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.util.getReference
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

/**
 * The one way the app uploads a picture, whether it is being put into some text being written or
 * posted on its own. Both callers come through here.
 */
private val UPLOAD_PARAMETERS = listOf(
    "Landroid/content/Context;",
    "Landroid/net/Uri;",
    "Lcom/android/volley/Response\$Listener;",
    "Lcom/android/volley/Response\$ErrorListener;",
)

internal val uploadPictureFingerprint = Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    parameters = UPLOAD_PARAMETERS,
    returnType = "V",
    custom = { _, classDef -> classDef.sourceFile == "UploadManager.java" },
)

/**
 * Where the submit screen uploads a picture it is about to make a post out of — as opposed to the
 * dialog that puts an address into some text, which is the other caller and must be left alone.
 *
 * Found by the method on that screen that asks for an upload at all; there is only one.
 */
internal val submitPictureFingerprint = Fingerprint(
    custom = { method, classDef ->
        classDef.sourceFile == "SubmitFragment.java" &&
                method.instructions?.any { instruction ->
                    // The upload is asked for by its shape rather than by the name the minifier
                    // gave it: a static taking a context, a picture and the two listeners.
                    instruction.getReference<MethodReference>()
                        ?.parameterTypes?.map { it.toString() } == UPLOAD_PARAMETERS
                } == true
    },
)
