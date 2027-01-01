package com.laurencedawson.reddit_sync.ui.views.transparent_status;

import android.content.Context;
import android.graphics.Paint;
import android.widget.FrameLayout;

/** The frame of Sync's screens, which paints the strip under the status bar. Compile only. */
public class CustomCoordinatorLayout extends FrameLayout {
    /** The strip's color once the header has gone, faded in as it goes. */
    public Paint M;
    /** Its raised color, painted over the first while the list is scrolled. */
    public Paint N;

    public CustomCoordinatorLayout(Context context) {
        super(context);
    }

    /** How much of the raised color is shown, from 0 to 1. */
    public void m0(float share) {
        throw new UnsupportedOperationException("Stub");
    }
}
