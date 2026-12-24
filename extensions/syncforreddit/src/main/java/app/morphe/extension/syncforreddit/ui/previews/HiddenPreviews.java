package app.morphe.extension.syncforreddit.ui.previews;

import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;

/**
 * Hidden previews drawn as a blur of the picture rather than Sync's solid cover, and spoiler
 * previews hidden too where the reader asks (issue #89).
 *
 * <p>Sync hides an NSFW preview, where its settings say to, by loading the picture as usual and
 * handing it a color filter that paints the whole of it one color: the picture is underneath all
 * along. So the filter is asked for as though the preview were not hidden, which keeps the dimming
 * of a post already read, and the view is blurred instead, with Android's own blur from
 * Android 12. Below that there is no blur to draw with, and Sync's cover stays.
 */
public final class HiddenPreviews {
    private HiddenPreviews() {}

    static final String COVER = "sync_up_preview_cover";
    static final String SPOILERS = "sync_up_cover_spoilers";
    static final String BLUR = "blur";
    static final String TAP_TO_SHOW = "sync_up_tap_to_show_preview";

    /** The posts whose preview has been tapped to show it, for as long as the app runs. */
    private static final Set<String> SHOWN = Collections.newSetFromMap(
            new LinkedHashMap<String, Boolean>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > 500;
                }
            });

    /** The post each hidden picture is of, so a tap knows which to show. */
    private static final Map<View, String> HIDING =
            new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    /** Views given the listener that takes a tap on a hidden picture. */
    private static final Map<View, Boolean> LISTENING =
            new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    /** Views blurred here, so that a view handed another post is given its sharpness back. */
    private static final Map<View, Boolean> BLURRED =
            new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    public static boolean isPatchIncluded() {
        // Overridden by patch.
        return false;
    }

    /**
     * Whether a post's preview is hidden: Sync's own answer, and a spoiler where the reader asks
     * for spoiler previews to be hidden too. Stands in for Sync's question where a preview is
     * loaded.
     */
    public static boolean hidden(@Nullable xa.d post, @Nullable View view) {
        if (post == null) return false;
        try {
            boolean hidden = post.Y()
                    || (isPatchIncluded() && SyncUpSettings.flag(SPOILERS, false) && post.T0());
            String id = post.U();
            if (hidden && id != null && SHOWN.contains(id)) hidden = false;
            if (view != null) {
                if (hidden && id != null) {
                    HIDING.put(view, id);
                    if (SyncUpSettings.flag(TAP_TO_SHOW, false)) listen(view);
                } else {
                    HIDING.remove(view);
                }
            }
            return hidden;
        } catch (Throwable ex) {
            return false;
        }
    }

    /**
     * Takes a tap on a hidden picture and shows it where it is, rather than opening it: the
     * next tap opens it as usual. Only while the picture is hidden and the switch is on;
     * otherwise every touch goes where it always did. The whole touch is taken, so a hidden
     * picture is not peeked at by holding it either.
     */
    private static void listen(View view) {
        if (LISTENING.put(view, Boolean.TRUE) != null) return;
        float[] down = new float[2];
        view.setOnTouchListener((touched, event) -> {
            String id = HIDING.get(touched);
            if (id == null || SHOWN.contains(id) || !SyncUpSettings.flag(TAP_TO_SHOW, false)) {
                return false;
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down[0] = event.getX();
                    down[1] = event.getY();
                    return true;
                case MotionEvent.ACTION_UP:
                    int slop = ViewConfiguration.get(touched.getContext()).getScaledTouchSlop();
                    if (Math.abs(event.getX() - down[0]) <= slop
                            && Math.abs(event.getY() - down[1]) <= slop) {
                        SHOWN.add(id);
                        HIDING.remove(touched);
                        uncover(touched);
                    }
                    return true;
                default:
                    return true;
            }
        });
    }

    /** Whether a post's preview is hidden for being a spoiler, where it is not NSFW. */
    static boolean spoilerHidden(xa.d post) {
        try {
            return !post.Y() && isPatchIncluded() && SyncUpSettings.flag(SPOILERS, false)
                    && post.T0();
        } catch (Throwable ex) {
            return false;
        }
    }

    /**
     * Takes the cover off a picture now. Sync puts its color filter on the picture once, as the
     * picture is set, so the filter is asked for again (which now answers as though the picture
     * were not hidden, and takes any blur off with it) and put on the picture in its place.
     */
    private static void uncover(View view) {
        if (!(view instanceof android.widget.ImageView)) return;
        android.widget.ImageView image = (android.widget.ImageView) view;
        android.graphics.ColorFilter filter = image.getColorFilter();
        android.graphics.drawable.Drawable picture = image.getDrawable();
        if (picture != null) {
            if (filter != null) picture.setColorFilter(filter);
            else picture.clearColorFilter();
        }
        image.invalidate();
    }

    /**
     * Asked as Sync works out the color filter for a picture, with whether it is hidden.
     *
     * @return Whether Sync should still cover it: false where it is blurred here instead.
     */
    public static boolean covered(View view, boolean hidden) {
        try {
            // Sync settled whether the picture is hidden as it was bound, and a tap since then
            // has shown it.
            if (hidden && isPatchIncluded() && !HIDING.containsKey(view)
                    && LISTENING.containsKey(view)) {
                hidden = false;
            }
            boolean blur = hidden && isPatchIncluded() && Build.VERSION.SDK_INT >= 31
                    && BLUR.equals(SyncUpSettings.word(COVER, "solid"));
            if (Build.VERSION.SDK_INT >= 31) {
                if (blur) {
                    view.setRenderEffect(blurFor(view));
                    BLURRED.put(view, Boolean.TRUE);
                } else if (BLURRED.remove(view) != null) {
                    view.setRenderEffect(null);
                }
            }
            return hidden && !blur;
        } catch (Throwable ex) {
            Logger.printInfo(() -> "previews: could not blur a preview: " + ex);
            return hidden;
        }
    }

    /** A blur strong enough that nothing can be made out, scaled to the picture. */
    @android.annotation.TargetApi(31)
    private static RenderEffect blurFor(View view) {
        float density = view.getResources().getDisplayMetrics().density;
        int shorter = Math.min(view.getWidth(), view.getHeight());
        float radius = shorter > 0 ? shorter / 6f : 24 * density;
        radius = Math.max(8 * density, Math.min(40 * density, radius));
        return RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP);
    }
}
