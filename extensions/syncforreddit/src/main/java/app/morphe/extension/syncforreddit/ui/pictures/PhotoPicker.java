package app.morphe.extension.syncforreddit.ui.pictures;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.ext.SdkExtensions;
import android.provider.MediaStore;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;

/**
 * Asks Android's photo picker for a picture to upload, rather than the file browser.
 *
 * <p>Sync asks for a picture with {@code ACTION_GET_CONTENT}, which opens the file browser. The
 * photo picker shows recent photos and albums, cloud photos included, and needs no storage access.
 * It is Android's own from Android 13, reaches back to Android 11 through a system update, and is
 * offered on older phones by Google Play services, which is asked for where Android has none. The
 * answer comes back to Sync exactly as the file browser's did, as one picture's address.
 *
 * @noinspection unused
 */
public final class PhotoPicker {
    /**
     * What Google Play services answers to on a phone whose Android has no photo picker, under
     * either of the two names androidx asks for, in the order it asks.
     */
    private static final String[] PLAY_SERVICES_PICKERS = {
            "androidx.activity.result.contract.action.PICK_IMAGES",
            "com.google.android.gms.provider.action.PICK_IMAGES",
    };

    private PhotoPicker() {}

    /** Overridden by the patch. */
    public static boolean isPatchIncluded() {
        return false;
    }

    /** @return The photo picker in place of Sync's request, or the request as it was. */
    public static Intent instead(Intent asked) {
        if (!isPatchIncluded() || asked == null) return asked;
        try {
            Context context = Utils.getContext();
            String action = context == null ? null : pickerAction(context);
            if (action == null) return asked;

            Intent picker = new Intent(action).setType("image/*");
            // Sync narrows some requests to the kinds of picture Reddit takes; the picker is
            // told the same.
            String[] kinds = asked.getStringArrayExtra(Intent.EXTRA_MIME_TYPES);
            if (kinds != null && kinds.length > 0) {
                picker.putExtra(Intent.EXTRA_MIME_TYPES, kinds);
            }
            Logger.printInfo(() -> "photo picker: asking " + action);
            return picker;
        } catch (Throwable ex) {
            Logger.printInfo(() -> "photo picker: using Sync's own: " + ex);
            return asked;
        }
    }

    /** @return Which photo picker there is, or {@code null} where there is none. */
    @Nullable
    @SuppressLint("NewApi")
    static String pickerAction(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 2)) {
            return MediaStore.ACTION_PICK_IMAGES;
        }
        for (String action : PLAY_SERVICES_PICKERS) {
            Intent playServices = new Intent(action).setType("image/*");
            if (context.getPackageManager().resolveActivity(playServices, 0) != null) {
                return action;
            }
        }
        return null;
    }
}
