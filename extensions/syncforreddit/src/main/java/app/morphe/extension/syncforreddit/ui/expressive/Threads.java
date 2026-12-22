package app.morphe.extension.syncforreddit.ui.expressive;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A thread's comments as Material 3 Expressive's segmented group, as the settings are: each
 * comment a segment on the container color, 2dp from the next, the thread's first and last
 * rounded large and the rest small, and the threads apart. Drawn behind the list as its
 * background, from where each row is drawn, while the comments' own fill is made clear through
 * the hook the glass look uses ({@link #clearsTheFill()}).
 *
 * <p>A comment's actions, shown under it once tapped, are a floating toolbar: a pill on the high
 * container, in from the sides.
 */
public final class Threads {
    private Threads() {}

    private static final String LIST = "fragment_comments_recycler_view";
    private static final String INFO = "comment_row_info";
    private static final String ACTIONS = "comment_actions";

    /** @return Whether a comment's own fill is made clear, so its segment shows. */
    public static boolean clearsTheFill() {
        return ExpressiveConfig.styled() && ExpressiveConfig.comments;
    }

    /**
     * Room inside a comment's card. Sync pads a row by its Padding style alone, 16dp at most and
     * 8dp or 10dp for the smallest two, and the card is drawn 8dp in from the screen, so the
     * words had 8dp of room at best and stood against the card's edge at worst. Each side is
     * made up to the card's inset and 16dp more, Material's own for a card, and never brought
     * in. Sync pads the row again every time it is bound, so this never adds up.
     */
    public static void padded(View row) {
        if (row == null || !clearsTheFill()) return;
        float density = row.getResources().getDisplayMetrics().density;
        int wanted = Math.round((8 + 16) * density);
        int side = row.getPaddingRight();
        int more = wanted - side;
        if (more <= 0) return;
        row.setPadding(row.getPaddingLeft() + more, row.getPaddingTop(), side + more,
                row.getPaddingBottom());
    }

    private static final Map<View, Integer> drawnFrom = new app.morphe.extension.syncforreddit.ui.ScreenMap<>();
    private static final Map<View, Integer> topLevel = new app.morphe.extension.syncforreddit.ui.ScreenMap<>();
    /** Each actions row's background and margins before it was made a toolbar. */
    private static final Map<View, Object[]> actions = new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    static boolean nothingWorn() {
        return actions.isEmpty() && headers.isEmpty();
    }

    static void dress(View root, boolean on, boolean dark, float density) {
        boolean wanted = on && ExpressiveConfig.comments;
        for (View list : ExpressiveLook.all(root, LIST)) {
            if (!(list instanceof ViewGroup)) continue;
            ViewGroup rows = (ViewGroup) list;
            if (!wanted) {
                if (ExpressiveLook.wearing(list)) ExpressiveLook.giveBack(list);
                apart(rows, false, density);
                continue;
            }
            ExpressiveLook.wear(list, () -> new Segments(dark, density));
            Drawable drawn = list.getBackground();
            if (drawn instanceof Segments && ((Segments) drawn).dark != dark) {
                ExpressiveLook.giveBack(list);
                ExpressiveLook.wear(list, () -> new Segments(dark, density));
            }
            apart(rows, true, density);
            follow(rows);
            headerInTheColumn(rows, wanted, density);
        }
        if (!wanted) {
            for (View list : ExpressiveLook.all(root, LIST)) {
                if (list instanceof ViewGroup) headerInTheColumn((ViewGroup) list, false, 0);
            }
        }
        for (View bar : ExpressiveLook.all(root, ACTIONS)) {
            Object[] had = actions.get(bar);
            if (!wanted) {
                if (had != null) {
                    actions.remove(bar);
                    bar.setBackground((Drawable) had[0]);
                    if (bar.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                        ViewGroup.MarginLayoutParams at =
                                (ViewGroup.MarginLayoutParams) bar.getLayoutParams();
                        int[] margins = (int[]) had[1];
                        at.setMargins(margins[0], margins[1], margins[2], margins[3]);
                        bar.setLayoutParams(at);
                    }
                }
                continue;
            }
            if (had == null) {
                int[] margins = new int[4];
                if (bar.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams at =
                            (ViewGroup.MarginLayoutParams) bar.getLayoutParams();
                    margins = new int[] {at.leftMargin, at.topMargin, at.rightMargin,
                            at.bottomMargin};
                    int side = Math.round(16 * density);
                    at.setMargins(side, Math.round(4 * density), side, Math.round(8 * density));
                    bar.setLayoutParams(at);
                }
                actions.put(bar, new Object[] {bar.getBackground(), margins, 0});
                had = actions.get(bar);
            }
            followTheIndent(bar, density);
            // A step above the comment's segment, which in dark mode is the high container.
            int fill = dark ? Colors.containerHighest(true) : Colors.containerHigh(false);
            if (!(bar.getBackground() instanceof ButtonGroup) || (int) had[2] != fill) {
                bar.setBackground(new ButtonGroup(bar, fill, Colors.secondaryContainer(dark), density));
                had[2] = fill;
            }
            // Drawn again when a vote is cast or taken back, which Sync does without laying
            // anything out; and a cast vote's arrow in the color made for its fill.
            int votes = ButtonGroup.votes(bar, dark);
            if (had.length < 4) {
                had = new Object[] {had[0], had[1], had[2], -1};
                actions.put(bar, had);
            }
            if ((int) had[3] != votes) {
                had[3] = votes;
                bar.invalidate();
            }
        }
    }

    /**
     * The toolbar starts where its comment's words do. At a fixed 16dp it ran across a reply's
     * indent, cutting its line, and stood out of line with the reply it belongs to. Read each
     * frame, since a row is bound again at another depth as the list scrolls.
     */
    private static void followTheIndent(View bar, float density) {
        if (!(bar.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        // The list's row the bar is in.
        View row = bar;
        while (row.getParent() instanceof View
                && ((View) row.getParent()).getId() != ExpressiveLook.id(LIST)) {
            row = (View) row.getParent();
        }
        // How far in the bar's parent stands within the row.
        int offset = 0;
        for (View at = (View) bar.getParent(); at != null && at != row; ) {
            offset += at.getLeft();
            Object up = at.getParent();
            at = up instanceof View ? (View) up : null;
        }
        int indent = indentOf(row);
        if (indent < 0) return;
        int left = Math.max(Math.round(16 * density), indent - offset);
        ViewGroup.MarginLayoutParams at = (ViewGroup.MarginLayoutParams) bar.getLayoutParams();
        if (at.leftMargin != left) {
            at.leftMargin = left;
            bar.setLayoutParams(at);
        }
    }

    /**
     * Draws Sync's highlight over a comment in the shape of its segment, rather than square.
     *
     * @param row The comment's {@code CommentRow}, whose canvas this is.
     * @return Whether it was drawn, or Sync's own rectangle is wanted.
     */
    public static boolean highlight(Canvas canvas, Paint paint, View row) {
        Path shape = shapeOf(row);
        if (shape == null) return false;
        canvas.drawPath(shape, paint);
        return true;
    }

    /** The comment whose indent Sync is drawing, between the start and the end of it. */
    @Nullable
    private static java.lang.ref.WeakReference<View> drawing;

    /** Called as Sync starts drawing a comment's indent, and with nothing as it finishes. */
    public static void drawing(@Nullable View row) {
        drawing = row == null ? null : new java.lang.ref.WeakReference<>(row);
    }

    /**
     * Keeps one of Sync's indent lines inside its comment's segment. The lines run the
     * comment's whole height, which put the first of them out past a thread's rounded foot.
     * Only the line is clipped, saved and given back around it: clipping the canvas for the
     * whole of Sync's drawing left rows blank after a thread was folded and opened again.
     *
     * @return Whether the canvas was clipped, so it has to be given back.
     */
    /**
     * A website preview row's panel, a step above what it is drawn on. Sync paints it in the
     * card's color, which in this style is the comment's own segment, so the row stood on the
     * segment with no panel at all and read as an address floating in the comment.
     */
    public static int previewPanel(int sync) {
        if (!ExpressiveConfig.styled()) return sync;
        boolean dark = ExpressiveLook.dark();
        return dark ? Colors.containerHighest(true) : Colors.containerHigh(false);
    }

    /** Whether replies step in rather than carry Sync's lines: comments as groups, and the switch. */
    public static boolean stepped() {
        return clearsTheFill() && ExpressiveConfig.steppedReplies;
    }

    /**
     * How far in a row's segment starts. Every comment's at the card's 8dp inset; a reply's, with
     * replies stepped, at its own depth, the step being how much further in its words start than
     * a comment at the top of the thread, which Sync's indent works out for each depth.
     */
    static float startOf(ViewGroup list, View row, float density) {
        float side = 8 * density;
        if (!stepped()) return side;
        Integer least = topLevel.get(list);
        int indent = indentOf(row);
        if (least == null || indent < 0) return side;
        return side + Math.max(0, indent - least);
    }

    public static boolean clipLine(Canvas canvas) {
        View row = drawing == null ? null : drawing.get();
        if (row == null) return false;
        Path shape = laidOutShapeOf(row);
        if (shape == null) return false;
        canvas.save();
        canvas.clipPath(shape);
        return true;
    }

    /**
     * The rows each line clip was worked out for, with the corners it was given, so a row whose
     * corners change is drawn again. A row's drawing is recorded once and replayed, and a clip
     * read off the moment it was recorded stays with it until something asks it to draw again.
     */
    private static final Map<View, Object[]> cornered = new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    /**
     * The comment's segment in its own coordinates, from where the list lays its rows out and
     * never from what an animation is doing to them. The collapse animation clips and moves rows
     * as they fold, and a clip worked out from one of those frames was recorded into the row's
     * drawing and kept: rows were left blank after a thread was folded and opened again.
     */
    @Nullable
    private static Path laidOutShapeOf(View row) {
        if (!clearsTheFill()) return null;
        View item = row;
        float x = 0;
        float y = 0;
        while (item.getParent() instanceof View
                && ((View) item.getParent()).getId() != ExpressiveLook.id(LIST)) {
            x += item.getLeft();
            y += item.getTop();
            item = (View) item.getParent();
        }
        if (!(item.getParent() instanceof ViewGroup)) return null;
        ViewGroup list = (ViewGroup) item.getParent();
        if (indentOf(item) < 0 || item.getHeight() <= 0) return null;
        float density = row.getResources().getDisplayMetrics().density;
        boolean first = beginsAThread(list, item, density);
        boolean last = endsAThread(list, item, density);
        cornered.put(item, new Object[] {first, last, row});
        float half = density;
        float side = 8 * density;
        RectF segment = new RectF(startOf(list, item, density) - x, (first ? 0 : half) - y,
                item.getWidth() - side - x, item.getHeight() - (last ? 0 : half) - y);
        float up = (first ? 20 : 4) * density;
        float down = (last ? 20 : 4) * density;
        Path shape = new Path();
        shape.addRoundRect(segment, new float[] {up, up, up, up, down, down, down, down},
                Path.Direction.CW);
        return shape;
    }

    /** Whether the row laid out after this one begins a new thread, or there is none. */
    private static boolean endsAThread(ViewGroup list, View row, float density) {
        View next = null;
        for (int at = 0; at < list.getChildCount(); at++) {
            View other = list.getChildAt(at);
            if (other == row || other.getVisibility() != View.VISIBLE || other.getHeight() <= 0
                    || other.getTop() <= row.getTop() || indentOf(other) < 0) {
                continue;
            }
            if (next == null || other.getTop() < next.getTop()) next = other;
        }
        return next == null || beginsAThread(list, next, density);
    }

    /** Draws again any row whose corners have changed since its lines were clipped. */
    private static void recornered(ViewGroup list, float density) {
        for (int at = 0; at < list.getChildCount(); at++) {
            View item = list.getChildAt(at);
            Object[] was = cornered.get(item);
            if (was == null || indentOf(item) < 0) continue;
            boolean first = beginsAThread(list, item, density);
            boolean last = endsAThread(list, item, density);
            if (first != (Boolean) was[0] || last != (Boolean) was[1]) {
                cornered.remove(item);
                ((View) was[2]).invalidate();
            }
        }
    }

    /** The comment's segment in its own coordinates, or nothing where none is drawn. */
    @Nullable
    private static Path shapeOf(View row) {
        if (!clearsTheFill()) return null;
        // The row of the list the comment belongs to, and how far into it the comment sits.
        View item = row;
        float x = 0;
        float y = 0;
        while (item.getParent() instanceof View
                && ((View) item.getParent()).getId() != ExpressiveLook.id(LIST)) {
            x += item.getLeft();
            y += item.getTop();
            item = (View) item.getParent();
        }
        if (!(item.getParent() instanceof ViewGroup)) return null;
        ViewGroup list = (ViewGroup) item.getParent();
        float density = row.getResources().getDisplayMetrics().density;
        float[] radii = new float[8];
        RectF segment = new RectF();
        if (!segmentOf(list, item, density, segment, radii)) return null;
        // In the comment's own coordinates.
        segment.offset(-item.getX() - x, -item.getY() - y);
        Path shape = new Path();
        shape.addRoundRect(segment, radii, Path.Direction.CW);
        return shape;
    }

    /**
     * Where a row's segment is drawn in the list, and how round each corner is: the thread's first
     * and last rounded large, the rest small, a little apart.
     *
     * @return Whether the row is a comment, and so has a segment.
     */
    static boolean segmentOf(ViewGroup list, View row, float density, RectF out, float[] radii) {
        if (indentOf(row) < 0 || row.getHeight() <= 0) return false;
        boolean first = beginsAThread(list, row, density);
        View next = null;
        for (int at = 0; at < list.getChildCount(); at++) {
            View other = list.getChildAt(at);
            if (other == row || other.getVisibility() != View.VISIBLE || other.getHeight() <= 0
                    || other.getY() <= row.getY() || indentOf(other) < 0) {
                continue;
            }
            if (next == null || other.getY() < next.getY()) next = other;
        }
        boolean last = next == null || beginsAThread(list, next, density);
        float half = density;
        float side = 8 * density;
        out.set(row.getX() + startOf(list, row, density), row.getY() + (first ? 0 : half),
                row.getX() + row.getWidth() - side,
                row.getY() + drawnHeight(row) - (last ? 0 : half));
        float up = (first ? 20 : 4) * density;
        float down = (last ? 20 : 4) * density;
        float[] corners = {up, up, up, up, down, down, down, down};
        System.arraycopy(corners, 0, radii, 0, 8);
        return true;
    }

    private static float drawnHeight(View row) {
        Rect clip = row.getClipBounds();
        return clip != null ? Math.min(row.getHeight(), clip.bottom) : row.getHeight();
    }

    /** The post's row at the head of a thread, and the outline it had, where it is rounded. */
    private static final Map<View, Object[]> headers = new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    /**
     * The post at the head of a thread as a rounded card in line with the comments, where the
     * thread is a column in the middle of the screen: a thread opened on its own in tablet mode.
     * There it stood square-cornered and a little wider than the groups under it. On a phone it
     * runs from edge to edge as the page's own header, and is left so.
     */
    private static void headerInTheColumn(ViewGroup list, boolean wanted, float density) {
        for (int at = 0; at < list.getChildCount(); at++) {
            View row = list.getChildAt(at);
            if (indentOf(row) >= 0) continue;
            View buttons = row.findViewById(ExpressiveLook.id("holder_card_generic_buttons"));
            boolean post = buttons != null
                    || row.findViewById(ExpressiveLook.id("holder_card_generic_title")) != null;
            if (!post) continue;
            boolean column = wanted && row.getLeft() > 0 && row.getRight() < list.getWidth();
            Object[] had = headers.get(row);
            int side = Math.round(8 * density);
            if (column && had == null) {
                // Cut in to the groups' edges, which keeps the title where a comment's words
                // are; the buttons at its end are brought in by as much, or the cut took the
                // edge off the menu's chevron.
                Integer end = null;
                if (buttons != null) {
                    end = buttons.getPaddingRight();
                    buttons.setPadding(buttons.getPaddingLeft(), buttons.getPaddingTop(),
                            end + side, buttons.getPaddingBottom());
                }
                headers.put(row, new Object[] {row.getOutlineProvider(), row.getClipToOutline(),
                        buttons, end});
                float corner = 24 * density;
                row.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override
                    public void getOutline(View of, android.graphics.Outline outline) {
                        outline.setRoundRect(side, 0, of.getWidth() - side, of.getHeight(), corner);
                    }
                });
                row.setClipToOutline(true);
            } else if (!column && had != null) {
                headers.remove(row);
                row.setOutlineProvider((android.view.ViewOutlineProvider) had[0]);
                row.setClipToOutline((Boolean) had[1]);
                if (had[2] != null && had[3] != null) {
                    View held = (View) had[2];
                    held.setPadding(held.getPaddingLeft(), held.getPaddingTop(), (Integer) had[3],
                            held.getPaddingBottom());
                }
            }
        }
    }

    /** Redraws the segments where any row has moved since the last frame, and not otherwise. */
    private static void follow(ViewGroup list) {
        int hash = 17;
        for (int at = 0; at < list.getChildCount(); at++) {
            View row = list.getChildAt(at);
            Rect clip = row.getClipBounds();
            hash = 31 * hash + Math.round(row.getY());
            hash = 31 * hash + row.getHeight();
            hash = 31 * hash + (clip == null ? -1 : clip.bottom);
            hash = 31 * hash + (row.getVisibility() == View.VISIBLE ? 1 : 0);
        }
        Integer was = drawnFrom.put(list, hash);
        if (was == null || was != hash) {
            list.invalidate();
            recornered(list, list.getResources().getDisplayMetrics().density);
        }
    }

    /** @return How far in a comment's words begin, or -1 for a row that is not a comment. */
    static int indentOf(View row) {
        View info = row.findViewById(ExpressiveLook.id(INFO));
        if (info != null) {
            int left = 0;
            for (View at = info; at != null && at != row; ) {
                left += at.getLeft();
                Object up = at.getParent();
                at = up instanceof View ? (View) up : null;
            }
            return left;
        }
        if (row instanceof TextView && row.getClass().getSimpleName().equals("LoadingTextView")) {
            return ((TextView) row).getTotalPaddingLeft();
        }
        return -1;
    }

    /** Each comment row's own top margin, before a thread was set apart from the one above. */
    private static final Map<View, Integer> topMargins = new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    /**
     * The threads apart: a row that begins a thread is at least 8dp below the comment above it.
     * The segments only part by 2dp inside a thread and the first and last of a thread are drawn
     * flush with their rows, so where Sync leaves no room between top-level comments (its *Top
     * level comment padding* turned off) one thread ran straight into the next, and with every
     * thread collapsed the page read as one long block. Only what is missing is added, measured
     * from the room Sync already leaves: adding a fixed 12dp stacked on Sync's own padding where
     * that was on and set the threads far apart. A margin rather than a smaller segment, which
     * would have cut into the room above the author's name. Worked out every frame, since a
     * recycled row may begin a thread in one place and be a reply in the next; the row under the
     * post is left as it was.
     */
    private static void apart(ViewGroup list, boolean wanted, float density) {
        int least = Math.round(8 * density);
        View above = null;
        List<View> rows = new ArrayList<>();
        for (int at = 0; at < list.getChildCount(); at++) rows.add(list.getChildAt(at));
        java.util.Collections.sort(rows, (a, b) -> Integer.compare(a.getTop(), b.getTop()));
        for (View row : rows) {
            if (!(row.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
                above = row;
                continue;
            }
            ViewGroup.MarginLayoutParams at = (ViewGroup.MarginLayoutParams) row.getLayoutParams();
            Integer own = topMargins.get(row);
            int base = own != null ? own : at.topMargin;
            int want = base;
            if (wanted && indentOf(row) >= 0 && above != null && indentOf(above) >= 0
                    && beginsAThread(list, row, density)) {
                // The room Sync leaves, without what was added here.
                int sync = row.getTop() - (at.topMargin - base) - above.getBottom();
                want = base + Math.max(0, least - sync);
            }
            if (at.topMargin != want) {
                if (own == null) topMargins.put(row, base);
                at.topMargin = want;
                row.setLayoutParams(at);
            }
            if (!wanted && own != null && at.topMargin == base) topMargins.remove(row);
            above = row;
        }
    }

    private static boolean beginsAThread(ViewGroup list, View row, float density) {
        int indent = indentOf(row);
        if (indent < 0) return false;
        Integer least = topLevel.get(list);
        if (least == null || indent < least) {
            topLevel.put(list, indent);
            least = indent;
        }
        return indent <= least + Math.round(2 * density);
    }

    private static final class Segments extends Drawable {
        final boolean dark;
        private final float density;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF segment = new RectF();

        /**
         * Holds no view: the drawing is kept in a weak map keyed by the list it is drawn behind,
         * and a value that held its own key would keep the list, and its screen, for good. The
         * list is the drawing's callback, which Android holds weakly.
         */
        Segments(boolean dark, float density) {
            this.dark = dark;
            this.density = density;
            fill.setColor(Colors.segment(dark));
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (!(getCallback() instanceof ViewGroup)) return;
            ViewGroup list = (ViewGroup) getCallback();
            List<View> rows = new ArrayList<>();
            for (int at = 0; at < list.getChildCount(); at++) {
                View row = list.getChildAt(at);
                if (row.getVisibility() == View.VISIBLE && row.getHeight() > 0
                        && indentOf(row) >= 0) {
                    rows.add(row);
                }
            }
            if (rows.isEmpty()) return;
            // The shallowest indent first, which says what begins a thread.
            for (View row : rows) beginsAThread(list, row, density);
            float[] radii = new float[8];
            for (View row : rows) {
                if (!segmentOf(list, row, density, segment, radii)) continue;
                path.reset();
                path.addRoundRect(segment, radii, Path.Direction.CW);
                canvas.drawPath(path, fill);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(@Nullable ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
