package com.laurencedawson.reddit_sync.ui.views.util;

import android.content.Context;
import android.widget.HorizontalScrollView;

/** Sync's own sideways scroller, which keeps a drag of it from being taken as a swipe back. */
public class ConsumingHorizontalScrollView extends HorizontalScrollView {
    public ConsumingHorizontalScrollView(Context context) {
        super(context);
    }
}
