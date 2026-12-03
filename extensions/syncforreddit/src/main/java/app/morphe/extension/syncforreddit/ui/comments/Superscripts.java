package app.morphe.extension.syncforreddit.ui.comments;

import android.graphics.Paint;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.LineHeightSpan;
import android.text.style.SuperscriptSpan;
import android.widget.TextView;

import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;

/**
 * Makes room for a superscript, which Android does not.
 *
 * <p><b>A comment written entirely as superscript is drawn with its top cut off.</b> Reddit's
 * `^(…)` becomes a {@link SuperscriptSpan}, which lifts the text by half its ascent and shrinks
 * it — and that is <i>all</i> it does: it does not tell the layout that the line now needs more
 * room above the baseline. The first line of a comment has nothing above it to borrow from, so
 * the raised glyphs are drawn outside the view and clipped against the author line. Reported as
 * issue #66, against a comment that is one superscript line and nothing else.
 *
 * <p><b>It is Sync's, not this bundle's</b> — measured by opening the same comment in a build
 * carrying nothing but `Spoof client` and `Enable Android debugging`, neither of which touches
 * how a comment is drawn, where it is clipped identically. It is corrected here anyway, because
 * a reader cannot read what is cut off and the correction costs one span.
 *
 * <p><b>A line height span rather than padding</b>, which was the other way to do it. Padding
 * would make room above the <i>view</i>, so it would answer the reported case and nothing else:
 * a superscript part-way down a comment is not clipped by the view, it is drawn over the line
 * above it. Asking for the height the line actually needs fixes both, and is what the span is
 * for.
 *
 * @noinspection unused
 */
public final class Superscripts {
    /**
     * How much of the text's own height a superscript is lifted by.
     *
     * <p>`SuperscriptSpan` shifts the baseline up by half the ascent of the paint it is drawn
     * with, so that is what has to be given back. Taken from the paint rather than written down,
     * since a reader choosing a larger text has a larger lift.
     */
    private static final float OF_THE_ASCENT = 0.5f;

    /**
     * The text each view was last given room for.
     *
     * <p>Giving a view its text again is what applies the span, and that is a thing to do once:
     * the view is handed its text afresh whenever its row is reused, and a check that asked only
     * whether the text holds a superscript would hand it back for ever. Held weakly and by
     * identity, so a view that has gone takes its entry with it.
     */
    private static final Map<TextView, CharSequence> given = new WeakHashMap<>();

    private Superscripts() {}

    /**
     * Called as the view is about to be handed the text that was built for it.
     *
     * <p><b>Deferred by a frame, because the text is not there yet.</b> The call sits at the
     * start of the method that sets it -- nothing can branch over index 0, which is the trap
     * this repository has already paid for twice -- so the spans are only there to read once
     * that method has run.
     */
    public static void makeRoom(Object view) {
        if (!(view instanceof TextView)) {
            return;
        }
        TextView text = (TextView) view;
        text.post(() -> room(text));
    }

    private static void room(TextView view) {
        try {
            CharSequence said = view.getText();
            if (said == null || said.length() == 0 || !(said instanceof Spanned)) {
                given.remove(view);
                return;
            }
            // Already done for exactly this text. Identity rather than equality: the same words
            // arriving again are a different build of the same comment, and the span has to be
            // laid over that one too.
            if (given.get(view) == said) {
                return;
            }

            SuperscriptSpan[] raised =
                    ((Spanned) said).getSpans(0, said.length(), SuperscriptSpan.class);
            if (raised.length == 0) {
                given.remove(view);
                return;
            }

            SpannableString room = new SpannableString(said);
            int lift = Math.round(-view.getPaint().ascent() * OF_THE_ASCENT);
            if (lift <= 0) {
                return;
            }
            for (SuperscriptSpan one : raised) {
                int from = ((Spanned) said).getSpanStart(one);
                int to = ((Spanned) said).getSpanEnd(one);
                if (from < 0 || to <= from) {
                    continue;
                }
                room.setSpan(new Room(lift), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }

            given.put(view, room);
            view.setText(room);
        } catch (Throwable ex) {
            // A comment drawn as Sync drew it is a far better outcome than one that throws.
            Logger.printInfo(() -> "superscripts: could not make room: " + ex);
        }
    }

    /** Asks every line it covers for the room a lifted glyph needs above the baseline. */
    private static final class Room implements LineHeightSpan {
        private final int lift;

        private Room(int lift) {
            this.lift = lift;
        }

        @Override
        public void chooseHeight(CharSequence text, int start, int end, int spanstartv,
                                 int lineHeight, Paint.FontMetricsInt metrics) {
            // Both, because a text view measures with `top` and draws against `ascent`, and
            // giving back only one leaves the glyphs either clipped or overlapping.
            metrics.ascent -= lift;
            metrics.top -= lift;
        }
    }
}
