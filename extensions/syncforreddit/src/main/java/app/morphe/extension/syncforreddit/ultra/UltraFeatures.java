package app.morphe.extension.syncforreddit.ultra;

import android.content.SharedPreferences;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.syncforreddit.translate.TranslationSettings;

/**
 * What Sync keeps behind its subscription, and what of it can be had without one.
 *
 * <p>Some of it cannot: paints and tags and settings are kept on Sync's own servers, which do
 * not answer any more, and a screen offering to back up to them would only fail. What is left is
 * done entirely on the device, and is asked for the same three questions before it will run —
 * whether the copy is paid for, whether a flag was turned on from afar, and whether the account
 * reading it is one of the developer's own. None of the three has anything to say about whether
 * the feature works.
 *
 * @noinspection unused
 */
public final class UltraFeatures {
    /** What Sync calls the setting for showing a preview of a website. */
    private static final String WEBSITE_PREVIEWS = "ultra_website_previews";

    private UltraFeatures() {}

    /**
     * @return Always yes. Put where one of those three questions was asked, so that what is
     *         asked afterwards is the setting for the feature itself.
     */
    public static boolean yes() {
        return true;
    }

    /**
     * @return Always no. Put where Sync asks whether a flag was turned on from afar, at the two
     *         sites where that flag <b>arms</b> a check rather than relaxing one.
     *
     *         <p>The shape is `if (paid for) if (the flag) if (the stored purchase token names
     *         a developer account)`, and the flag being <b>off</b> is what lets a subscriber
     *         through. Answering it yes therefore routes into a check on a purchase token that
     *         a patched copy has never had, and the feature stays hidden — which is exactly
     *         what happened to <i>Select text from images</i> and <i>Paint user</i>, in every
     *         release up to this one. Answering it no is what a real subscriber gets today.
     */
    public static boolean no() {
        return false;
    }

    /**
     * @return Whether to show a preview of this address, which is the setting for it and
     *         whether there is a preview to show. Sync asks a great deal more first, none of it
     *         about the address.
     */
    public static boolean websitePreviewFor(String url) {
        // A picture or a video is drawn where it sits where that has been asked for. Sync
        // settles this before it looks at drawing one, and marks a link it has previewed as
        // dealt with, so a preview claims every gif before anything else gets to it.
        if (app.morphe.extension.syncforreddit.ui.comments.InlineCommentMediaPatch
                .claimsAsMedia(url)) {
            return false;
        }
        try {
            SharedPreferences settings =
                    TranslationSettings.store(Utils.getContext());
            return settings != null
                    && settings.getBoolean(WEBSITE_PREVIEWS, false)
                    && wc.q.c(url);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "Could not tell whether to preview " + url + ": " + ex);
            return false;
        }
    }
}
