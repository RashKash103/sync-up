package com.laurencedawson.reddit_sync.ui.views.core;

import android.content.Context;
import android.graphics.Paint;
import android.view.ViewGroup;

/** Sync's toolbar, which paints itself in two coats as the header goes. Compile only. */
public abstract class MaterialYouToolbar extends ViewGroup {
    /** Its color once the header has gone, faded in as it goes. */
    public Paint o0;
    /** Its raised color, painted over the first while the list is scrolled. */
    public Paint p0;

    public MaterialYouToolbar(Context context) {
        super(context);
    }

    /** How much of the raised color is shown, from 0 to 1. */
    public void W0(float share) {
        throw new UnsupportedOperationException("Stub");
    }
}
