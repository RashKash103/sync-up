package app.morphe.extension.syncforreddit.ui.notifications;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;

import java.util.Collections;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;

/**
 * Shows a download's progress as a Live Update, from Android 16 on.
 *
 * <p>Sync posts a plain progress bar while it saves a picture, a video, or an album. Android 16
 * draws an ongoing notification that asks to be promoted, and whose style is
 * {@link Notification.ProgressStyle}, as a Live Update: at the top of the shade, on the lock
 * screen, and as a chip in the status bar. Sync's notification is rebuilt that way each time it is
 * posted; everything else about it, the title and the words, is kept. Sync cancels a download when
 * its notification is swiped away, and a Live Update cannot be, so that is a button instead.
 * Sync takes it away itself however the download ends, so nothing is left on the screen.
 *
 * @noinspection unused
 */
public final class LiveDownloads {
    private static final String REQUEST_PROMOTED = "android.requestPromotedOngoing";

    private LiveDownloads() {}

    /** Overridden by the patch. */
    public static boolean isPatchIncluded() {
        return false;
    }

    /**
     * In place of {@link NotificationManager#notify(int, Notification)} for a download.
     *
     * <p>Lint asks about the notification permission here; this is Sync's own post, handed on,
     * and Sync asks for the permission itself.
     */
    @SuppressLint("NotificationPermission")
    public static void notify(NotificationManager manager, int id, Notification notification) {
        Notification posted = notification;
        if (isPatchIncluded() && Build.VERSION.SDK_INT >= 36) {
            try {
                posted = live(notification);
            } catch (Throwable ex) {
                Logger.printInfo(() -> "live downloads: posting Sync's own instead: " + ex);
            }
        }
        manager.notify(id, posted);
    }

    /** @return The percentage to show beside the chip, out of whatever Sync counts in. */
    static int percent(int progress, int max) {
        if (max <= 0) return 0;
        return Math.max(0, Math.min(100, (int) ((long) progress * 100 / max)));
    }

    @SuppressLint("NewApi")
    private static Notification live(Notification notification) {
        Context context = Utils.getContext();
        if (context == null) return notification;

        Bundle extras = notification.extras;
        int max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0);
        int progress = extras.getInt(Notification.EXTRA_PROGRESS, 0);
        boolean unknown = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
                || max <= 0;

        Notification.ProgressStyle style = new Notification.ProgressStyle()
                .setStyledByProgress(true)
                .setProgressIndeterminate(unknown);
        if (!unknown) {
            // Counted in hundredths, so a download counted in bytes and one counted in pictures
            // draw alike.
            style.setProgressSegments(
                    Collections.singletonList(new Notification.ProgressStyle.Segment(100)));
            style.setProgress(percent(progress, max));
        }

        Notification.Builder builder = Notification.Builder.recoverBuilder(context, notification)
                .setStyle(style)
                .setOngoing(true)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true);
        // Notification.Builder.setRequestPromotedOngoing, which the SDK this is built against
        // does not have yet. It writes nothing but this.
        builder.getExtras().putBoolean(REQUEST_PROMOTED, true);
        // Sync cancels a download when its notification is swiped away, which an ongoing one
        // cannot be, so the same cancel is offered as a button.
        if (notification.deleteIntent != null) {
            builder.addAction(new Notification.Action.Builder(
                    null, "Cancel", notification.deleteIntent).build());
        }
        if (!unknown) {
            builder.setShortCriticalText(percent(progress, max) + "%");
        }
        return builder.build();
    }
}
