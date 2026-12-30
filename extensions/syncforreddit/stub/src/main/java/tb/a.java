package tb;

/**
 * The base of every post row's holder in a feed: a simple row, a compact one, and every card.
 *
 * <p>Compile only. {@code k()}, the feed's callback, is protected, so it is reached by
 * reflection rather than declared here. **It has to say what it extends**: left as a plain
 * class, R8 takes a view holder for something that can never be one of these, and removes the
 * branch that asks.
 */
public class a extends androidx.recyclerview.widget.RecyclerView.c0 {
    /** The post the row was bound to. */
    public xa.d j() {
        throw new UnsupportedOperationException("Stub");
    }
}
